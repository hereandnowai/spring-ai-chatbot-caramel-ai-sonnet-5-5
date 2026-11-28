import { FALLBACK_MESSAGES } from '../api/errorMessages';
import type { ApiError, ChatErrorCode, FieldError } from '../types/chat';

/**
 * Calls to the sign-in endpoints (specs/002-user-auth/contracts/auth-api.openapi.yaml), and the
 * CSRF handling that every state-changing request needs.
 *
 * The session lives in an HttpOnly cookie that scripts cannot read. The CSRF token is a second,
 * readable cookie: it is copied into a header at the moment of each request and never kept.
 */

const ME_URL = '/api/auth/me';
const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';

/** The signed-in user. */
export interface Me {
  id: string;
  email: string;
}

/** A refused or failed auth call, with text that is safe to show. */
export class AuthError extends Error {
  readonly code: ChatErrorCode;
  /** Empty unless particular fields were refused. */
  readonly fieldErrors: FieldError[];
  readonly retryAfterSeconds?: number;

  constructor(apiError: ApiError) {
    super(apiError.message);
    this.name = 'AuthError';
    this.code = apiError.code;
    this.fieldErrors = apiError.fieldErrors ?? [];
    this.retryAfterSeconds = apiError.retryAfterSeconds;
  }
}

/** Who is signed in: the user, or null for nobody. Any other answer is an {@link AuthError}. */
export async function me(): Promise<Me | null> {
  const response = await reach(() => fetch(ME_URL, { credentials: 'same-origin' }));
  if (response.status === 401) {
    return null;
  }
  return readUser(response);
}

/** Creates an account. On success the browser is signed in. */
export async function register(email: string, password: string): Promise<Me> {
  const response = await reach(() =>
    fetchWithCsrf('/api/auth/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify({ email, password }),
    }),
  );
  return readUser(response);
}

/**
 * `fetch` for a state-changing request: sends the session cookie and the CSRF header. If the server
 * refuses the token, it fetches a fresh one and sends the request once more. That refusal comes
 * before the server does anything, so nothing happens twice.
 *
 * The body must be one that can be sent again, such as a string.
 */
export async function fetchWithCsrf(url: string, init: RequestInit = {}): Promise<Response> {
  if (readCsrfToken() === null) {
    await requestCsrfCookie(init.signal);
  }
  const response = await sendWithCsrf(url, init);
  if (!(await isCsrfRefusal(response))) {
    return response;
  }
  await requestCsrfCookie(init.signal);
  return sendWithCsrf(url, init);
}

function sendWithCsrf(url: string, init: RequestInit): Promise<Response> {
  const headers = new Headers(init.headers);
  const token = readCsrfToken();
  if (token !== null) {
    headers.set(CSRF_HEADER, token);
  }
  return fetch(url, { ...init, headers, credentials: 'same-origin' });
}

/** The server sets the token cookie on this call, whoever is or is not signed in. */
async function requestCsrfCookie(signal: AbortSignal | null | undefined): Promise<void> {
  await fetch(ME_URL, { credentials: 'same-origin', signal });
}

function readCsrfToken(): string | null {
  const prefix = `${CSRF_COOKIE}=`;
  const cookie = document.cookie.split('; ').find((entry) => entry.startsWith(prefix));
  return cookie?.slice(prefix.length) || null;
}

async function isCsrfRefusal(response: Response): Promise<boolean> {
  if (response.status !== 403) {
    return false;
  }
  // A copy, so that the caller can still read the body.
  const body = await readJson(response.clone());
  return body?.code === 'CSRF_INVALID';
}

/** Turns a request that never got an answer into an {@link AuthError}. */
async function reach(request: () => Promise<Response>): Promise<Response> {
  try {
    return await request();
  } catch {
    throw new AuthError(fallback('INTERNAL_ERROR'));
  }
}

async function readUser(response: Response): Promise<Me> {
  const body = await readJson(response);
  if (!response.ok) {
    throw new AuthError(errorFrom(body, response.status));
  }
  if (typeof body?.id !== 'string' || typeof body.email !== 'string') {
    throw new AuthError(fallback('INTERNAL_ERROR'));
  }
  return { id: body.id, email: body.email };
}

/** The response body as a JSON object, or null when it is something else. */
async function readJson(response: Response): Promise<Record<string, unknown> | null> {
  try {
    const body: unknown = await response.json();
    return typeof body === 'object' && body !== null ? (body as Record<string, unknown>) : null;
  } catch {
    return null;
  }
}

function errorFrom(body: Record<string, unknown> | null, status: number): ApiError {
  const { code, message, retryAfterSeconds, fieldErrors } = (body ?? {}) as Partial<ApiError>;
  if (typeof code !== 'string' || typeof message !== 'string') {
    return fallback(status === 429 ? 'RATE_LIMITED' : 'INTERNAL_ERROR');
  }
  return {
    code,
    message,
    retryAfterSeconds: typeof retryAfterSeconds === 'number' ? retryAfterSeconds : undefined,
    fieldErrors: Array.isArray(fieldErrors) ? fieldErrors : undefined,
  };
}

function fallback(code: ChatErrorCode): ApiError {
  return { code, message: FALLBACK_MESSAGES[code] };
}

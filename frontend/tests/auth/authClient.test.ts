import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthError, fetchWithCsrf, me, register } from '../../src/auth/authClient';
import { FALLBACK_MESSAGES } from '../../src/api/errorMessages';

const USER = { id: '7b0e2f4c-1111-4222-8333-944455566677', email: 'ana@example.com' };

const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>();

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function setCsrfCookie(value: string) {
  document.cookie = `XSRF-TOKEN=${value}; path=/`;
}

function clearCsrfCookie() {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
}

/** The URL and options of the nth call to fetch. */
function call(n: number) {
  const [url, init] = fetchMock.mock.calls[n]!;
  return { url, init: init ?? {}, headers: new Headers(init?.headers) };
}

/** The error a promise rejects with. Fails the test if it resolves. */
async function rejectionOf(promise: Promise<unknown>): Promise<AuthError> {
  const outcome = await promise.then(
    () => undefined,
    (error: unknown) => error,
  );
  expect(outcome).toBeInstanceOf(AuthError);
  return outcome as AuthError;
}

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
  clearCsrfCookie();
});

afterEach(() => {
  vi.unstubAllGlobals();
  clearCsrfCookie();
});

describe('me', () => {
  it('returns the signed-in user, sending the session cookie', async () => {
    fetchMock.mockResolvedValue(json(200, USER));

    await expect(me()).resolves.toEqual(USER);

    expect(call(0).url).toBe('/api/auth/me');
    expect(call(0).init.credentials).toBe('same-origin');
  });

  it('returns null when nobody is signed in', async () => {
    fetchMock.mockResolvedValue(
      json(401, { code: 'UNAUTHENTICATED', message: 'Your session has expired. Please sign in again.' }),
    );

    await expect(me()).resolves.toBeNull();
  });

  it('throws on any other answer, so that a failure is not read as signed out', async () => {
    fetchMock.mockResolvedValue(json(500, { code: 'INTERNAL_ERROR', message: 'Something went wrong.' }));

    expect((await rejectionOf(me())).code).toBe('INTERNAL_ERROR');
  });

  it('throws on a success answer that is not a user', async () => {
    fetchMock.mockResolvedValue(new Response('<html></html>', { status: 200 }));

    expect((await rejectionOf(me())).code).toBe('INTERNAL_ERROR');
  });

  it('turns a network failure into an INTERNAL_ERROR', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const error = await rejectionOf(me());

    expect(error.code).toBe('INTERNAL_ERROR');
    expect(error.message).toBe(FALLBACK_MESSAGES.INTERNAL_ERROR);
  });
});

describe('fetchWithCsrf', () => {
  it('copies the cookie into the header, reading it at the time of each call', async () => {
    fetchMock.mockImplementation(async () => new Response(null, { status: 204 }));

    setCsrfCookie('first-token');
    await fetchWithCsrf('/api/chat/abc', { method: 'DELETE' });
    setCsrfCookie('second-token');
    await fetchWithCsrf('/api/chat/abc', { method: 'DELETE' });

    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(call(0).headers.get('X-XSRF-TOKEN')).toBe('first-token');
    expect(call(1).headers.get('X-XSRF-TOKEN')).toBe('second-token');
  });

  it('keeps the request as given and sends same-origin credentials', async () => {
    setCsrfCookie('token');
    fetchMock.mockResolvedValue(new Response(null, { status: 200 }));
    const signal = new AbortController().signal;

    await fetchWithCsrf('/api/chat', {
      method: 'POST',
      headers: { Accept: 'text/event-stream' },
      body: '{}',
      signal,
    });

    expect(call(0).url).toBe('/api/chat');
    expect(call(0).init).toMatchObject({ method: 'POST', body: '{}', credentials: 'same-origin' });
    expect(call(0).init.signal).toBe(signal);
    expect(call(0).headers.get('Accept')).toBe('text/event-stream');
  });

  it('asks who is signed in first when there is no token cookie', async () => {
    fetchMock.mockImplementation(async (url) => {
      if (url === '/api/auth/me') {
        setCsrfCookie('fresh-token');
        return json(401, { code: 'UNAUTHENTICATED', message: 'Signed out.' });
      }
      return new Response(null, { status: 204 });
    });

    await fetchWithCsrf('/api/auth/logout', { method: 'POST' });

    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/auth/me', '/api/auth/logout']);
    expect(call(0).init.credentials).toBe('same-origin');
    expect(call(1).headers.get('X-XSRF-TOKEN')).toBe('fresh-token');
  });

  it('refreshes the token after a 403 CSRF_INVALID and retries once', async () => {
    setCsrfCookie('stale-token');
    fetchMock
      .mockResolvedValueOnce(json(403, { code: 'CSRF_INVALID', message: 'Try again.' }))
      .mockImplementationOnce(async () => {
        setCsrfCookie('fresh-token');
        return json(200, USER);
      })
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    const response = await fetchWithCsrf('/api/chat/abc', { method: 'DELETE' });

    expect(response.status).toBe(204);
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/chat/abc', '/api/auth/me', '/api/chat/abc']);
    expect(call(2).headers.get('X-XSRF-TOKEN')).toBe('fresh-token');
  });

  it('retries only once, and hands back the second refusal with its body unread', async () => {
    setCsrfCookie('token');
    fetchMock.mockImplementation(async () => json(403, { code: 'CSRF_INVALID', message: 'Try again.' }));

    const response = await fetchWithCsrf('/api/chat', { method: 'POST' });

    expect(response.status).toBe(403);
    await expect(response.json()).resolves.toMatchObject({ code: 'CSRF_INVALID' });
    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/chat', '/api/auth/me', '/api/chat']);
  });

  it('does not retry another kind of 403', async () => {
    setCsrfCookie('token');
    fetchMock.mockResolvedValue(new Response('Forbidden', { status: 403 }));

    const response = await fetchWithCsrf('/api/chat', { method: 'POST' });

    expect(response.status).toBe(403);
    await expect(response.text()).resolves.toBe('Forbidden');
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});

describe('register', () => {
  beforeEach(() => {
    setCsrfCookie('token');
  });

  it('posts the credentials with the CSRF header and returns the new user', async () => {
    fetchMock.mockResolvedValue(json(201, USER));

    await expect(register('ana@example.com', 'a long enough password')).resolves.toEqual(USER);

    expect(call(0).url).toBe('/api/auth/register');
    expect(call(0).init).toMatchObject({ method: 'POST', credentials: 'same-origin' });
    expect(call(0).headers.get('Content-Type')).toBe('application/json');
    expect(call(0).headers.get('X-XSRF-TOKEN')).toBe('token');
    expect(JSON.parse(String(call(0).init.body))).toEqual({
      email: 'ana@example.com',
      password: 'a long enough password',
    });
  });

  it('turns a 400 body into an AuthError with its field errors', async () => {
    fetchMock.mockResolvedValue(
      json(400, {
        code: 'WEAK_PASSWORD',
        message: 'Choose a different password.',
        fieldErrors: [{ field: 'password', message: 'Use at least 12 characters.' }],
      }),
    );

    const error = await rejectionOf(register('ana@example.com', 'short'));

    expect(error.code).toBe('WEAK_PASSWORD');
    expect(error.message).toBe('Choose a different password.');
    expect(error.fieldErrors).toEqual([{ field: 'password', message: 'Use at least 12 characters.' }]);
  });

  it('turns a 409 body into an AuthError with no field errors', async () => {
    fetchMock.mockResolvedValue(
      json(409, { code: 'EMAIL_UNAVAILABLE', message: "We couldn't create an account with this email." }),
    );

    const error = await rejectionOf(register('ana@example.com', 'a long enough password'));

    expect(error.code).toBe('EMAIL_UNAVAILABLE');
    expect(error.message).toBe("We couldn't create an account with this email.");
    expect(error.fieldErrors).toEqual([]);
  });

  it('keeps the wait time of a rate limit', async () => {
    fetchMock.mockResolvedValue(
      json(429, { code: 'RATE_LIMITED', message: 'Too many attempts.', retryAfterSeconds: 30 }),
    );

    const error = await rejectionOf(register('ana@example.com', 'a long enough password'));

    expect(error.code).toBe('RATE_LIMITED');
    expect(error.retryAfterSeconds).toBe(30);
  });

  it('uses the fixed message when the error body is not readable', async () => {
    fetchMock.mockResolvedValue(new Response('Bad gateway', { status: 502 }));

    const error = await rejectionOf(register('ana@example.com', 'a long enough password'));

    expect(error.code).toBe('INTERNAL_ERROR');
    expect(error.message).toBe(FALLBACK_MESSAGES.INTERNAL_ERROR);
  });

  it('turns a network failure into an INTERNAL_ERROR', async () => {
    fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

    const error = await rejectionOf(register('ana@example.com', 'a long enough password'));

    expect(error.code).toBe('INTERNAL_ERROR');
  });
});

/** Error codes from contracts/chat-api.openapi.yaml. Keep in sync with the backend enum. */
export type ChatErrorCode =
  | 'INVALID_REQUEST'
  | 'RATE_LIMITED'
  | 'CONVERSATION_BUSY'
  | 'PROVIDER_UNAVAILABLE'
  | 'PROVIDER_RATE_LIMITED'
  | 'TIMEOUT'
  | 'INTERNAL_ERROR'
  // Sign-in, sign-up, and conversation ownership.
  | 'UNAUTHENTICATED'
  | 'INVALID_CREDENTIALS'
  | 'EMAIL_UNAVAILABLE'
  | 'WEAK_PASSWORD'
  | 'CSRF_INVALID'
  | 'CONVERSATION_NOT_FOUND';

/** One refused input field and why. */
export interface FieldError {
  field: 'email' | 'password';
  message: string;
}

/** JSON body for failures that happen before a stream starts. */
export interface ApiError {
  code: ChatErrorCode;
  message: string;
  retryAfterSeconds?: number;
  /** Sent only by the sign-in and sign-up endpoints, and only when a field was refused. */
  fieldErrors?: FieldError[];
}

/** Events decoded from the SSE stream (contracts/sse-events.md). */
export type ChatEvent =
  | { type: 'thinking'; text: string }
  | { type: 'token'; text: string }
  | { type: 'done' }
  | { type: 'error'; code: ChatErrorCode; message: string };

export type MessageRole = 'user' | 'assistant';

/**
 * Assistant replies move between these states (data-model.md). `failed` and `interrupted`
 * replies can be retried.
 */
export type MessageStatus = 'complete' | 'streaming' | 'interrupted' | 'failed';

/** Where a reply's thinking stands: arriving, ended normally, or cut off (data-model.md). */
export type ThinkingStatus = 'streaming' | 'done' | 'stopped';

export interface ChatFailure {
  code: ChatErrorCode;
  message: string;
  retryAfterSeconds?: number;
}

export interface ChatMessage {
  id: string;
  role: MessageRole;
  content: string;
  status: MessageStatus;
  error?: ChatFailure;
  /** All thinking received for this reply, in order. Assistant replies only, like the rest below. */
  thinking?: string;
  /** Present whenever `thinking` is. */
  thinkingStatus?: ThinkingStatus;
  /** Epoch ms of the first thinking event. */
  thinkingStartedAt?: number;
  /** Epoch ms when thinking ended. */
  thinkingEndedAt?: number;
}

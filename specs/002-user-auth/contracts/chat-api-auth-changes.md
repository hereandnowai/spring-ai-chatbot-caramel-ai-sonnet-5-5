# Chat API Changes for Authentication

**Base contract**: [`specs/001-tech-support-chat/contracts/chat-api.openapi.yaml`](../../001-tech-support-chat/contracts/chat-api.openapi.yaml) and [`sse-events.md`](../../001-tech-support-chat/contracts/sse-events.md)

**Auth contract**: [auth-api.openapi.yaml](auth-api.openapi.yaml)

This file lists only what changes in the chat contract. Anything not mentioned is unchanged: the request body, the 4,000-character limit, the busy rule, the provider error codes, and every SSE event.

Constitution V requires that a contract change updates the PRD first. The second task of the plan records these changes in `002-prd-user-auth.md` section 9 before any code changes.

## Signed-in user and CSRF header

| Call | Before | After |
|------|--------|-------|
| `POST /api/chat` | Public | Needs the session cookie and an `X-XSRF-TOKEN` header |
| `DELETE /api/chat/{conversationId}` | Public | Needs the session cookie and an `X-XSRF-TOKEN` header |
| `GET /api/chat/{conversationId}` | Not part of the contract | Needs the session cookie. Always `404`; no history is ever returned |

## New and changed responses

All are given before any stream starts.

| Status | Code | When | Applies to |
|--------|------|------|-----------|
| `401` | `UNAUTHENTICATED` | No session, or it expired or was ended. Also when such a request has no valid CSRF token. | all three |
| `403` | `CSRF_INVALID` | Signed in, but the CSRF header is missing or wrong. | `POST`, `DELETE` |
| `404` | `CONVERSATION_NOT_FOUND` | `POST`: the identifier belongs to another user. `DELETE`: it belongs to another user, or is unknown. `GET`: always. | all three |
| `429` | `RATE_LIMITED` | **Changed**: 20 per minute per signed-in user, not per client address. Body and `Retry-After` unchanged. | `POST` |

## Order of checks

The first failing check decides the answer. A refused request calls no model and changes no conversation.

| Order | Check | Answer |
|-------|-------|--------|
| 1 | Signed in | `401` |
| 2 | CSRF token (`POST`, `DELETE`) | `403` |
| 3 | Rate limit (`POST`) | `429` |
| 4 | Request format | `400` |
| 5 | Ownership | `404` |
| 6 | Turn already in flight (`POST`) | `409` |

## Changed behavior

- **`DELETE` of an unknown identifier** returned `204` in 001. It now returns `404`, so a user cannot tell an unknown identifier from someone else's. "New chat" ignores the result. Owner deletes still return `204`.
- **Ownership** is set by the first accepted `POST`. See [data-model.md](../data-model.md), Conversation ownership binding.
- **Identifier case**: identifiers that differ only in letter case are the same conversation.
- **Memory** is kept per user and identifier. A client cannot see this in the API.

## Error body

The shape is unchanged: `{ "code": "...", "message": "...", "retryAfterSeconds": null }`. The optional `fieldErrors` member is used only by the auth endpoints and is **omitted** here, so existing bodies and the SSE `error` event are identical to before.

`401` and `403` are written by the security filter chain, in the same shape. A `401` carries no `WWW-Authenticate` header and is never a redirect.

| Code | Fixed message |
|------|---------------|
| `UNAUTHENTICATED` | Your session has expired. Please sign in again. |
| `CSRF_INVALID` | Something went wrong with your request. Please try again. |
| `CONVERSATION_NOT_FOUND` | This conversation is no longer available. Please start a new chat. |

The frontend `ChatErrorCode` type and `errorMessages.ts` gain the same three entries. `CONVERSATION_NOT_FOUND` is not offered a Retry.

## SSE

No event is added, removed, renamed, or reshaped (`thinking`, `token`, `done`, `error`).

- A session that expires, or is ended from another tab, while a reply is streaming does not cut the stream. The reply finishes and, if it succeeds, is remembered. The next request returns `401`.
- Signing out in the tab that is streaming aborts the request from the client, which cancels the turn as in feature 001.

Both are design statements until `SessionDuringStreamTest` passes (research A-14, including its residual risk).

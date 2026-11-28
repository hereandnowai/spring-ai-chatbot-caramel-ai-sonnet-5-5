# PRD: User Authentication for the Caramel AI Tech Support Chat

Extends `001-prd.md`. That PRD lists "User authentication / accounts" as out of scope. This PRD reverses that exclusion for authentication only. Everything else in `001-prd.md` that is out of scope stays out of scope, including live account or billing lookups, human handoff, RAG, and persistent chat history.

## 1. Objective

Require users to sign in before they can use the chat assistant. Authentication gives each conversation an owner, lets the backend limit usage per user instead of per IP address, and protects the Gemma provider quota from anonymous abuse.

## 2. Background and Problem

Today the chat endpoints are public. Any client that knows the URL can send messages, and the only protections are a per-client rate limit of 20 messages per minute and a client-supplied `conversationId`. This causes three problems:

- **No ownership**: Anyone who guesses or learns a `conversationId` can read, continue, or delete that conversation.
- **Weak abuse control**: Rate limiting by IP address (or `X-Forwarded-For`) punishes users behind shared NATs and does not stop a determined caller who rotates IPs.
- **No path to account-aware support**: Personalized support, such as the live account lookups deferred in `001-prd.md`, needs a known user identity first.

## 3. Target Users

- Developers and technical teams who already use Caramel AI and want support.
- Prospective customers who want to try the assistant, who need a low-friction way to sign up.

## 4. Goals and Non-Goals

### Goals

- Only authenticated users can call the chat endpoints.
- Each conversation is bound to the user who created it, and no other user can access it.
- Sign-up, sign-in, and sign-out work in the existing React SPA without a full page reload.
- Credentials and session tokens are handled securely, and never appear in logs or in the frontend bundle.

### Non-Goals

- Single sign-on or enterprise identity providers (SAML, SCIM).
- Multi-factor authentication. This is a candidate for a later phase.
- Roles, permissions, teams, or organization accounts. All users have the same access.
- Linking a chat user to a Caramel AI platform account, API keys, or billing data.
- Persistent chat history. Chat memory stays in memory, and accounts do not change that.
- Admin UI for managing users.

## 5. Scope

### In scope (MVP)

- Email and password sign-up and sign-in.
- Sign-out.
- Session handling that keeps the user signed in across page reloads.
- Authentication required on `/api/chat` and `/api/chat/{conversationId}`.
- Conversation ownership checks.
- Per-user rate limiting.
- Frontend sign-in and sign-up screens, auth state, and handling of expired sessions.

### Out of scope (for now)

- Password reset by email (deferred).
- Social login (Google, GitHub).
- MFA and passkeys.
- Email verification gating (see Open Questions).
- Account deletion and profile editing UI.

## 6. Functional Requirements

1. **Sign up**: A visitor can create an account with an email address and a password. Duplicate emails are rejected without revealing which emails are registered, where practical.
2. **Sign in**: A registered user can sign in with email and password and lands in the chat view.
3. **Sign out**: A signed-in user can sign out. The session is invalidated on the server, and the chat view is replaced by the sign-in screen.
4. **Session persistence**: A signed-in user stays signed in across page reloads until the session expires or the user signs out.
5. **Protected endpoints**: Unauthenticated calls to `/api/chat` and `DELETE /api/chat/{conversationId}` return `401`. The frontend responds by showing the sign-in screen.
6. **Conversation ownership**: A conversation is bound to the user who first used its `conversationId`. A request for a conversation owned by another user returns `404`, so that the response does not confirm that the ID exists.
7. **Memory scoping**: Chat memory is keyed by user and `conversationId`, so two users who send the same `conversationId` get separate histories.
8. **New chat**: The existing "New chat" action keeps working for the signed-in user and clears only that user's conversation.
9. **Per-user rate limit**: The existing limit of 20 messages per minute applies per authenticated user. Unauthenticated sign-in and sign-up attempts are rate limited per client IP address and per account (see section 7): sign-up is limited to 5 per hour per client address and 5 per hour per email address; sign-in to 10 per minute per client address, plus a growing delay after 5 failures for one email.
10. **Session expiry**: When a session expires during a chat, the UI keeps the unsent text, asks the user to sign in again, and lets the user retry the message after signing in.
11. **Password reset**: Out of scope (deferred). It is not built in the MVP. If it is delivered later, a user can request a reset link by email, and use it once, within a limited time, to set a new password.

## 7. Non-Functional Requirements

### Security

- **Password storage**: Passwords are hashed with a slow, salted, adaptive algorithm (bcrypt or Argon2 through Spring Security's `PasswordEncoder`). Plain-text passwords are never stored, logged, or returned.
- **Password policy**: Minimum 12 characters, with no composition rules. A maximum length of 128 characters bounds hashing cost. Passwords are checked against a list of common passwords.
- **Session transport**: The session identifier is carried in an `HttpOnly`, `Secure`, `SameSite=Lax` (or stricter) cookie, so that frontend JavaScript cannot read it. Tokens are not stored in `localStorage`.
- **CSRF**: State-changing endpoints (`POST`, `DELETE`) are protected against CSRF. If the cookie-based session is used, a CSRF token is required on those calls.
- **Brute-force protection**: Failed sign-in attempts are rate limited per account and per client IP address, with a lockout or increasing delay. Sign-up is limited to 5 per hour per client address and 5 per hour per email address. Sign-in is limited to 10 per minute per client address, plus a growing delay after 5 failures for one email. Error messages are the same for an unknown email and a wrong password.
- **Secrets**: Any new secret (such as a session signing key or SMTP credentials) lives in the backend only. It is read from `.env` at the project root, listed with placeholder values in `.env.example`, and never reaches the frontend, API responses, or logs. This follows the constraint in `001-prd.md`.
- **Logging**: Logs never contain passwords, session identifiers, or reset tokens. Email addresses are logged only where needed for security events.
- **Transport**: Production deployment is HTTPS only. Local development over HTTP is allowed with the `Secure` cookie flag relaxed by configuration.

### Latency

- Sign-in completes within about 1 second under normal conditions, excluding the cost of the deliberately slow password hash.
- The authentication check must not delay the first streamed token noticeably, and the 2-second first-token target from `001-prd.md` still applies.

### Reliability

- Authentication state does not depend on the LLM provider. The sign-in screen works when Google AI Studio is unavailable.
- Session loss on a backend restart is acceptable only if user accounts survive (see section 8).

### Maintainability

- Authentication is a separate layer (security configuration, user service, auth controller) and does not leak into the chat service beyond receiving the authenticated user ID.
- The existing split between controller, service, and Spring AI configuration stays intact.

### Accessibility

- Auth forms are keyboard-navigable, have labeled fields, announce errors to screen readers, and support password managers (`autocomplete` attributes).

## 8. High-Level Architecture

```
React SPA --(HTTP + session cookie, CSRF token)--> Spring Boot
                                                    |-- Spring Security filter chain (authn, CSRF, rate limits)
                                                    |-- Auth controller (sign-up, sign-in, sign-out, me)
                                                    |-- User service --> user store
                                                    |-- Chat controller / service (user-scoped memory)
                                                         --> Google AI Studio --> gemma-4-26b-a4b-it
```

- **Backend**: Spring Security added to the Spring Boot app. It uses a server-side session with a cookie (the recommended default). The chat service receives the authenticated user ID and uses it to scope chat memory and ownership checks.
- **User store**: Accounts must survive restarts, unlike chat memory. This needs a durable store, which `001-prd.md` did not require. The store is PostgreSQL 17, accessed through `JdbcClient`, with the schema managed by Flyway and the development database started from `compose.yaml`. See Open Questions.
- **Frontend**: An auth context holds the signed-in user, calls `GET /api/auth/me` on load to restore state, and routes between sign-in, sign-up, and chat views. The existing SSE client sends credentials and the CSRF header, and handles `401` by returning to sign-in.
- **Dev setup**: The Vite dev server already proxies `/api` to the backend, so cookies work as same-origin in development. No CORS changes are expected.

## 9. API (Draft)

| Method | Path                         | Auth     | Description                                                          |
|--------|------------------------------|----------|----------------------------------------------------------------------|
| POST   | `/api/auth/register`         | Public   | Create an account. Body: `{ email, password }`. Returns `201` and starts a session. |
| POST   | `/api/auth/login`            | Public   | Sign in. Body: `{ email, password }`. Returns `200` and sets the session cookie. |
| POST   | `/api/auth/logout`           | Required | Invalidate the session. Returns `204`.                               |
| GET    | `/api/auth/me`               | Required | Return `{ id, email }` for the current user, or `401`.               |
| POST   | `/api/chat`                  | Required | Existing endpoint. Now scoped to the signed-in user.                 |
| DELETE | `/api/chat/{conversationId}` | Required | Existing endpoint. Clears the signed-in user's conversation.         |
| GET    | `/api/chat/{conversationId}` | Required | Always answers `404`. No history is ever returned.                   |

- `GET /api/chat/{conversationId}` needs a session and always answers `404`.
- `DELETE /api/chat/{conversationId}` of an unknown identifier answers `404`, the same as one owned by another user. The owner's delete still answers `204`.
- A caller with no session gets `401`, even without a CSRF token. The exceptions are `register` and `login`, which are public and answer `403` without a valid token.

Error responses use the `ApiError` body that the chat endpoints use: `{ "code": "...", "message": "...", "retryAfterSeconds": null }`. The auth endpoints add an optional `fieldErrors` list (`field`, `message`) for validation failures, which is omitted otherwise. A `401` is never a redirect and carries no `WWW-Authenticate` header.

| Status | Code | When |
|--------|------|------|
| `400` | `INVALID_REQUEST` | Unreadable body, missing field, malformed email, or a chat request in the wrong format. |
| `400` | `WEAK_PASSWORD` | Sign-up password is too short, too long, or on the common-password list. |
| `401` | `UNAUTHENTICATED` | No session, or it expired or was ended. |
| `401` | `INVALID_CREDENTIALS` | Sign-in with an unknown email or a wrong password. The answer is the same for both. |
| `403` | `CSRF_INVALID` | Missing or wrong CSRF token from a signed-in caller, or on `register` and `login`. |
| `404` | `CONVERSATION_NOT_FOUND` | `POST` on another user's conversation; `DELETE` of another user's or an unknown one; every `GET`. |
| `409` | `EMAIL_UNAVAILABLE` | Sign-up with an email that cannot be used. The message does not confirm that it is registered. |
| `409` | `CONVERSATION_BUSY` | A reply is still in progress on the conversation (unchanged). |
| `429` | `RATE_LIMITED` | Chat: 20 messages per minute per signed-in user. Sign-in and sign-up: the limits in section 7. Sends `Retry-After`. |
| `500` | `INTERNAL_ERROR` | Unexpected failure, for example the account store is unavailable. Nothing partial is created. |

The provider error codes of `001-prd.md` and the SSE events are unchanged.

## 10. UX Notes

- **Signed-out state**: The app opens on the sign-in screen, with a link to sign up. There is no anonymous chat.
- **Signed-in state**: The chat header shows the user's email and a "Sign out" action beside "New chat".
- **Errors**: Sign-in failures show one generic message ("Email or password is incorrect"). Validation errors on sign-up show next to the field. Rate-limit responses show a retry time.
- **Expired session**: A banner or modal explains that the session expired and keeps any draft message.

## 11. Success Criteria

- An unauthenticated request to `/api/chat` or `DELETE /api/chat/{conversationId}` returns `401`, verified by automated tests.
- A user cannot read, continue, or delete another user's conversation, even with the same `conversationId`, verified by automated tests.
- Passwords are stored only as hashes, and the session cookie is `HttpOnly`, verified by tests and by inspecting the response headers.
- A new user can sign up, chat, reload the page and still be signed in, then sign out, in one pass without errors.
- No password, session identifier, or reset token appears in logs, API responses (other than the cookie), or the production frontend build. The existing `npm run verify:no-secrets` check is extended to cover this where applicable.
- The 2-second first-token target still holds with authentication enabled.

## 12. Risks

- **Scope creep**: Authentication invites requests for roles, MFA, social login, and account pages. These are listed as non-goals to keep the MVP small.
- **New durable storage**: Adding a user database changes the deployment story, which until now needed nothing persistent. This must be agreed before implementation.
- **Email delivery** (deferred): Password reset and email verification need an SMTP provider, which adds a secret, configuration, and a failure mode. Neither is built in the MVP, so this risk is deferred with them.
- **SSE and CSRF**: The streaming `POST` must carry the CSRF token and cookie. This needs care in the existing fetch-based SSE client.
- **Bot sign-ups**: Open registration lets bots create many accounts and multiply the per-user rate limit. Mitigations include per-IP sign-up limits, email verification, or CAPTCHA.

## 13. Open Questions

- **User store**: Embedded database for development plus Postgres for production, or a single store for both? Who hosts it? **Decided (2026-11-28):** PostgreSQL 17 in every environment; production host still open.
- **Session mechanism**: Server-side session cookie (recommended, simplest with Spring Security) or stateless JWT? **Decided (2026-11-28):** server-side session cookie; no JWT.
- **Open registration**: Can anyone sign up, or is sign-up limited to an allow-list of emails or domains? **Decided (2026-11-28):** open registration; anyone can sign up.
- **Email verification**: Required before first chat, optional, or not in MVP? **Decided (2026-11-28):** not in the MVP; the baseline is 5 sign-ups per hour per client address; revisit with CAPTCHA before public deployment.
- **Password reset**: In MVP, or deferred? It requires an SMTP provider. **Decided (2026-11-28):** deferred.
- **Anonymous trial**: Should visitors get a few free messages before sign-up, which would be useful for prospective customers, or is sign-in strictly required? **Decided (2026-11-28):** no anonymous trial; sign-in is required.
- **Session lifetime**: Suggested defaults are 8 hours idle and 7 days absolute. Confirm. **Decided (2026-11-28):** 8 hours idle, 7 days absolute.
- **Conversation ownership on restart**: Chat memory is lost on restart, so ownership records are too. This is acceptable under `001-prd.md`. Confirm that no change is wanted. **Decided (2026-11-28):** ownership is lost with chat memory on restart; accepted.
- **Social login**: Is Google or GitHub sign-in expected soon enough to shape the user model now, for example by allowing accounts without a password? **Decided (2026-11-28):** social login does not shape the user model now.

# Implementation Plan: User Authentication for the Caramel AI Tech Support Chat

**Branch**: `002-user-auth` (feature folder; work is on `main`) | **Date**: 2026-11-21 | **Refreshed**: 2026-11-28 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/002-user-auth/spec.md`, built on `002-prd-user-auth.md`

## Summary

Require sign-in before anyone can use the chat. A visitor registers or signs in with an email address and a password. The backend keeps the signed-in user in a server-side session carried by an `HttpOnly` cookie, and protects every state-changing call with a CSRF token. Each conversation belongs to the user who first used its identifier, and chat memory is stored per user. The message limit moves from per address to per user, and sign-in and sign-up get their own limits.

Technical approach, with reasons in [research.md](research.md):

- **Spring Security 7.1.1** (managed by Boot 4.1.1): filter chain, SPA CSRF, session handling, logout (A-5, A-6).
- **PostgreSQL 17** through `JdbcClient`, schema by Flyway, `compose.yaml` for development, Testcontainers for tests (A-9, A-19).
- **Argon2id** password hashing (A-3).
- **Ownership** in the existing `ConversationRegistry`; memory keyed by user and conversation, still written by `ChatService` itself (A-10).
- **Limits**: the existing sliding window, reused per user, per address, and per email; a throttle for failed sign-ins (A-11, A-12).
- **Frontend**: an auth provider and three components, no router. The chat stays mounted and hidden when a session expires (A-18).
- **Password reset** is not built (A-17).

## Technical Context

**Language/Version**: Java 21 as the compile target (`java.version=21`); TypeScript 5.x. Installed: `mvn` runs on OpenJDK 27.0.1, the default `java` is 25.0.1, `openjdk@21` is also present; Node 26.13.0.

**Primary Dependencies**:
- Backend, existing: Spring Boot 4.1.1, Spring AI 2.0.1, `spring-boot-starter-webmvc`, `spring-boot-starter-validation`.
- Backend, new (versions managed by Boot unless stated): `spring-boot-starter-security`, `spring-boot-starter-jdbc`, `spring-boot-starter-flyway`, `flyway-database-postgresql`, `postgresql` (runtime), `bcprov-jdk18on` 1.87 (pinned), `spring-boot-docker-compose` (optional). Test: `spring-boot-starter-security-test`, `spring-boot-testcontainers`, `testcontainers-postgresql`, `testcontainers-junit-jupiter` (A-2).
- Frontend: no new dependencies.

**Storage**: PostgreSQL 17 for accounts. Sessions, ownership, chat memory, throttle, and rate-limit windows stay in process memory (Constitution V and VI).

**Testing**: JUnit 5, Spring Boot Test, MockMvc with Spring Security test support, Reactor `StepVerifier`, Testcontainers 2.0.5; Vitest and React Testing Library. Backend tests need a running Docker engine (installed: 29.0.1, Compose 2.40.3; the `pgvector/pgvector:pg17` image is present).

**Target Platform**: Linux server (JVM) plus a static browser bundle.

**Project Type**: Web application (backend and frontend).

**Performance Goals**: Chat view within 1 second of a correct sign-in (SC-004); first chat output within 2 seconds (SC-005); one password hash about 250 ms or less.

**Constraints**:
- No password, session ID, or CSRF token in logs, in responses other than the issuing cookie, or in the frontend bundle (FR-005, FR-013, FR-024).
- No credential in `localStorage` or `sessionStorage` (Constitution VI).
- The chat package receives only a user ID and imports nothing from Spring Security (Constitution V).
- Reply event formats do not change (FR-032).
- Authentication does not depend on the model provider (FR-028).
- `ChatService` writes memory itself; no memory advisor. `subscribeOn(boundedElastic)` stays directly after `chatResponse()`.

**Scale/Scope**: MVP, single instance. Several instances would need a shared session store and shared limiters; out of scope.

No item needs clarification. Items marked **Unverified** in research have a test or a quickstart gate.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution 2.2.0.

| # | Principle / rule | Pre-research | Post-design | How the plan satisfies it |
|---|------------------|--------------|-------------|---------------------------|
| I | Scope Discipline | PASS | PASS | Only the in-scope auth list. No password reset, social login, MFA, roles, admin UI, profile or history screens. |
| II | Secrets stay in the backend | PASS | PASS | `DB_PASSWORD` from `.env`, placeholder in `.env.example`. No signing key. No generated default user (A-15). Log-leak test and extended secret scan (A-16). |
| III | Grounded support persona | PASS | PASS | System prompt and guardrails untouched. |
| IV | Resilient, streamed provider calls | PASS | PASS | No timeout or event change. Auth never calls the provider. Expired session keeps the draft (A-18). Started replies finish (A-14). |
| V | Layered, configuration-driven design | PASS | PASS | New `auth` package. Controller passes only the user ID; a test forbids security imports in `chat`. Memory in process, keyed by user and conversation. |
| V | API contract changes update the PRD first | PASS (Task 2) | PASS (Task 2) | Task 2 records the contract in `002-prd-user-auth.md` section 9 before any code. |
| VI | Authenticated access and account security | PASS | PASS | `401` on every chat call; Argon2id only; 12 to 128 characters with a common list; `HttpOnly`, `Secure`, `SameSite=Lax`; server-side session, no JWT; 8 h and 7 d; CSRF `403`; generic sign-in error; per-address and per-account limits with growing delay; 5 sign-ups per hour per address; per-user chat limit; foreign conversation `404`. |
| VI | Store recorded in `002-prd-user-auth.md` before implementation | PASS (Task 1) | PASS (Task 1) | The first task edits section 13 and section 8. No other work starts before it. |
| VI | Four required tests before merge | PASS | PASS | `ChatEndpointsAuthTest`, `ConversationOwnershipTest`, `UserRepositoryTest`, `SessionCookieTest`. |
| Tech | Java, Spring, Spring Security, React, TypeScript; model unchanged | PASS | PASS | No change of model or integration path. |
| Tech | PostgreSQL 17 everywhere; `compose.yaml` with `pgvector/pgvector:pg17` | PASS | PASS | A-9. |
| Tech | Testcontainers with the same image; no embedded database | PASS | PASS | A-19. |
| Tech | Schema only by Flyway; auto-initialization off | PASS | PASS | `V1__create_users.sql`, `spring.sql.init.mode=never`, no JPA. |
| Tech | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` from `.env` with placeholders | PASS | PASS | A-9; foundation task updates `.env.example`. |
| Workflow | `.gitignore` excludes `.env`; no literal token in `.mcp.json` | PASS | PASS | Unchanged. |
| Workflow | Prompt changes verified with two prompts | N/A | N/A | No prompt change. |
| Workflow | Auth changes include the required tests | PASS | PASS | See Testing. |
| Workflow | `CLAUDE.md` states Docker is needed, lists `docker compose` commands, real test commands | PASS (task) | PASS (task) | Updated in the foundation phase and checked at the end. |
| Workflow | Rate limiting and bot mitigation decided before public deployment | PASS | PASS | Baseline limits planned; bot mitigation decided as 5 sign-ups per hour per address. Email verification and CAPTCHA must be revisited before public deployment. |
| Workflow | Pull request states how it was verified | N/A | N/A | Applies at review; quickstart gives the steps. |

**Gate result**: no violations and no waivers. "PASS (Task n)" means the plan's ordering satisfies the gate; it is not yet done.

## Decisions

### Kept (restated; details in research.md)

| ID | Decision |
|----|----------|
| A-1 | Server-side session. |
| A-3 | Argon2id through Spring Security's delegating `PasswordEncoder`. |
| A-4 | 12 to 128 characters, NFKC, bundled common-password list. |
| A-5 | CSRF cookie readable by the SPA, header `X-XSRF-TOKEN`, via `csrf.spa()` (present in 7.1.1). |
| A-6 | JSON `AuthController` (register, login, `me`), explicit `SecurityContextRepository` save, session ID change at sign-in, logout in the filter chain. |
| A-7, A-8 | 8 h idle, 7 d absolute; `HttpOnly`, `SameSite=Lax`, `Secure` by default, `SESSION_COOKIE_SECURE=false` documented for local HTTP. |
| A-10 | Ownership in `ConversationRegistry`, `404` for other users, memory key `userId:conversationId`. |
| A-11, A-12 | Sliding-window limits and the per-account sign-in throttle. |
| A-13 | Errors through `ApiError`: `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `EMAIL_UNAVAILABLE`, `WEAK_PASSWORD`, `INVALID_REQUEST`, `RATE_LIMITED`, plus the existing `CSRF_INVALID` and `CONVERSATION_NOT_FOUND` for `403` and `404`. JSON `401` entry point, never a redirect or HTML login page. |
| A-14 | The controller reads the user ID before the stream; `chat` never imports Spring Security (tested). |
| A-15, A-16 | No generated default user; no passwords or session IDs in logs; `verify-no-secrets` fails on browser storage in `frontend/src`. |
| A-18 | `AuthProvider` and screens, no router. |

### Changed

| ID | Decision |
|----|----------|
| A-2 | Boot-managed dependency list; only `bcprov` is pinned. Flyway comes from `spring-boot-starter-flyway`. |
| A-9 | PostgreSQL 17, `JdbcClient`, Flyway, `compose.yaml`, `start-only` Compose support. |
| A-17 | Password reset out of scope; a "future" note only. |
| A-19 | One shared Testcontainers PostgreSQL for every `@SpringBootTest`. |

### Adjustments forced by the refreshed spec or the current code

The kept decisions stand. These details had to change or be added to meet the spec as refreshed on 2026-11-28, or to fit the code after feature 003.

| ID | Adjustment | Reason |
|----|------------|--------|
| A-18 | Another account signing in discards the draft too (it was moved to the new user's box). The chat is hidden under the overlay (it stayed visible). The account is checked before every action. | FR-037, US3 scenarios 7 and 8 |
| A-6 | Anonymous calls without a CSRF token answer `401`, including sign-out. | Spec Clarifications, Constitution VI |
| A-11 | Added a sign-up limit per email address. | FR-022, US5 scenario 5 |
| A-12 | Attempts are reserved atomically; the failure count survives long delays. | SC-008 |
| A-14 | Asynchronous dispatches are permitted so a started reply finishes. | Spec Clarifications, FR-032 |
| A-10 | Identifiers compared in lower case; turn bookkeeping checks the owner; `GET` on a conversation answers `404`. | US4 scenarios 7 and 8; feature 003 `commitTurn` |
| A-11 | Limit filters match the decoded path. | The current URI comparison can be bypassed with percent-encoding |

## Design

### Backend request path

```text
Spring Security chain
  SessionAbsoluteTimeoutFilter      expired session removed
  SecurityContextHolderFilter       user loaded from the session
  CsrfFilter                        403, or 401 for an anonymous caller (not register/login)
  LogoutFilter                      POST /api/auth/logout, authenticated only, 204
  AuthorizationFilter               ASYNC, ERROR permitted; register, login public; rest authenticated
Servlet filters
  AuthRateLimitFilter               per address on register and login
  RateLimitFilter                   per user on POST /api/chat
Controllers
  AuthController -> AuthService -> LoginThrottle, PasswordPolicy, UserRepository
  ChatController -> ChatService(userId, ...) -> ConversationRegistry, ChatMemory, ChatClient
```

### `auth` package (new)

| Class | Responsibility |
|-------|----------------|
| `SecurityConfig` | Filter chain; beans for `PasswordEncoder`, `UserDetailsService`, `AuthenticationManager`, `SecurityContextRepository`, CSRF repository, and session strategy; JSON `401` and `403` handlers. `formLogin` and `httpBasic` off, request cache off, logout also clears `JSESSIONID`. |
| `AuthController` | `register` (`201`), `login` (`200`), `me`; establishes the session; its own exception handlers; request records as nested types with redacting `toString`. |
| `AuthService` | Normalization, per-email sign-up limit, validation, hash and insert, authentication with the throttle. Its rejection exception is a nested type. |
| `UserRepository` | `JdbcClient` insert and find by email. |
| `PasswordPolicy` | NFKC, length, common list. |
| `LoginThrottle` | Per-email delay, using the injected `Clock`. |
| `AuthenticatedUser` | Principal (`id`, `email`); erases the hash after authentication. |
| `SessionAbsoluteTimeoutFilter` | 7-day limit. Not a component. |

### Changes to existing code

| File | Change |
|------|--------|
| `chat/ChatService` | `stream(userId, conversationId, message)` and `clear(userId, conversationId)`. Lower-cases the identifier. History, `remember`, and `clear` use the key `userId:conversationId`. Passes `userId` to the registry. The reactive chain, deadlines, thinking routing, and write-on-success order are unchanged. `clear` throws `ConversationNotFoundException` when the caller owns nothing under the identifier. |
| `chat/ConversationRegistry` | Entry gains a final owner. `tryBeginTurn(userId, id)` throws for another owner, before the busy check. `attachTurn`, `endTurn`, `commitTurn` ignore entries of other users. `remove(userId, id)` removes only the owner's entry in one atomic map operation, disposes the turn afterwards, and reports whether it removed one. `idleBefore` returns owner and identifier pairs. |
| `chat/ConversationExpiryTask` | Clears by pair; ignores a pair already gone. |
| `chat/ConversationNotFoundException` | New. |
| `chat/ChatErrorCode` | Six new codes (A-13). |
| `web/ChatController` | Takes `@AuthenticationPrincipal AuthenticatedUser`, converts the ID to a string before calling the service. Adds the `GET /{conversationId}` mapping that always answers `404`. SSE encoding unchanged. |
| `web/ApiError` | Optional `fieldErrors`, omitted from JSON when empty. |
| `web/RateLimitFilter` | Keys by user ID; uses `SlidingWindowLimiter`; decoded path match. |
| `web/AuthRateLimitFilter`, `web/ClientAddress` | New. The address rule moves into `ClientAddress`, shared by the filters. |
| `limit/SlidingWindowLimiter` | New, extracted from `RateLimitFilter`; thread-safe purge. |
| `web/GlobalExceptionHandler` | `404` for `ConversationNotFoundException`; re-throw security exceptions; `statusFor` covers the new codes. |
| `config/SupportProperties` | `rateLimit` gains the three auth limits; new `auth` group (data-model.md, New settings). |
| `application.properties` | Datasource, Flyway-only schema, Compose, session and cookie, `support.auth.*`, `logging.level.org.springframework.security=WARN`. |

### Frontend

| File | Responsibility |
|------|----------------|
| `src/auth/AuthProvider.tsx` | Status `loading`, `signedOut`, `signedIn`; user (email and ID); expired and error state; register, sign in, sign out, retry restore; account check before actions. Exports `useAuth`. |
| `src/auth/authClient.ts` | `register`, `login`, `logout`, `me`; `credentials: 'same-origin'`; reads the `XSRF-TOKEN` cookie and sends `X-XSRF-TOKEN` on `POST` and `DELETE`; fetches the cookie with `me` if missing; on `403` refreshes and retries once. |
| `src/components/SignInForm.tsx` | Email and `current-password`; generic error; retry time; disabled support text; link to sign-up. Used full screen and as the overlay. |
| `src/components/SignUpForm.tsx` | Email and `new-password`; field errors from `fieldErrors`; retry time; link to sign-in. |
| `src/components/AccountHeader.tsx` | Email and "Sign out"; shows a failed sign-out with retry. |
| `src/App.tsx` | Chooses busy, restore error, forms, or chat. Keys the chat by user ID. Hides it (`hidden`, inert) under the overlay. |
| `src/components/ChatWindow.tsx` | Header gains `AccountHeader`; aborts the reply before sign-out. |
| `src/components/Composer.tsx` | Becomes controlled; no longer clears itself. |
| `src/hooks/useChat.ts` | Owns `draft`; optional `ensureSession` and `onSessionExpired` arguments; restores state on `SessionExpiredError`; aborts on unmount; exposes `stop`. Without the arguments it behaves as today, so existing hook tests stay unchanged. |
| `src/api/chatClient.ts` | Sends the CSRF header on `POST` and `DELETE`; `401` becomes `SessionExpiredError`; one retry after `403`; `clearConversation` ignores `404`. |
| `src/api/errorMessages.ts`, `src/types/chat.ts`, `src/components/ErrorBanner.tsx` | New codes; no Retry for `CONVERSATION_NOT_FOUND`. |
| `src/styles.css` | Forms, header, overlay. |
| `scripts/verify-no-secrets.mjs` | Also fails on `localStorage` or `sessionStorage` in `src/`. |

State transitions are in [data-model.md](data-model.md), Frontend state.

## Project Structure

### Documentation (this feature)

```text
specs/002-user-auth/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── auth-api.openapi.yaml
│   └── chat-api-auth-changes.md
├── checklists/requirements.md
├── spec.md
└── tasks.md                     # From /speckit-tasks. The current file is stale.
```

### Source code

New files are marked `+`, changed files `~`.

```text
compose.yaml                                                   +
.env.example                                                   ~ DB_*, SESSION_COOKIE_SECURE
002-prd-user-auth.md                                           ~ Tasks 1 and 2
CLAUDE.md, README.md                                           ~ Docker, compose commands, settings

backend/
├── pom.xml                                                    ~
├── src/main/java/ai/caramel/support/
│   ├── auth/                                                  +
│   │   ├── SecurityConfig.java
│   │   ├── AuthController.java
│   │   ├── AuthService.java
│   │   ├── UserRepository.java
│   │   ├── PasswordPolicy.java
│   │   ├── LoginThrottle.java
│   │   ├── AuthenticatedUser.java
│   │   └── SessionAbsoluteTimeoutFilter.java
│   ├── limit/SlidingWindowLimiter.java                        +
│   ├── chat/                                                  (no security imports)
│   │   ├── ChatService.java, ConversationRegistry.java        ~
│   │   ├── ConversationExpiryTask.java, ChatErrorCode.java    ~
│   │   └── ConversationNotFoundException.java                 +
│   ├── config/SupportProperties.java                          ~
│   └── web/
│       ├── ChatController.java, ApiError.java                 ~
│       ├── RateLimitFilter.java, GlobalExceptionHandler.java  ~
│       └── AuthRateLimitFilter.java, ClientAddress.java       +
├── src/main/resources/
│   ├── application.properties                                 ~
│   ├── db/migration/V1__create_users.sql                      +
│   └── auth/common-passwords.txt                              +
└── src/test/java/ai/caramel/support/
    ├── TestcontainersConfiguration.java, AuthTestSupport.java +
    ├── auth/                                                  +
    ├── chat/, web/                                            + new, ~ existing
    └── live/                                                  ~

frontend/
├── scripts/verify-no-secrets.mjs                              ~
├── src/
│   ├── auth/AuthProvider.tsx, authClient.ts                   +
│   ├── components/SignInForm.tsx, SignUpForm.tsx,             +
│   │              AccountHeader.tsx
│   ├── components/ChatWindow.tsx, Composer.tsx,               ~
│   │              ErrorBanner.tsx
│   ├── api/chatClient.ts, errorMessages.ts                    ~
│   ├── hooks/useChat.ts, types/chat.ts                        ~
│   └── App.tsx, main.tsx, styles.css                          ~
└── tests/                                                     + auth tests; existing unchanged
```

**Structure Decision**: The web-application layout (`backend/`, `frontend/`) is kept. `ai.caramel.support.auth` sits beside `chat`, `web`, and `config`. `chat` takes a user ID string and does not know how it was obtained.

## Implementation Order (input to `/speckit-tasks`)

Each phase ends with the build and its tests passing.

| Order | Content | Stories |
|-------|---------|---------|
| **Task 1** | Edit `002-prd-user-auth.md` **section 13** and **section 8**. Section 13 records: PostgreSQL 17 in every environment (production host still open); server-side session; 8 h idle and 7 d absolute; password reset deferred; no email verification, with the 5 per hour sign-up limit as baseline; open registration; no anonymous trial; ownership lost on restart accepted; social login not shaping the model. Section 8 replaces the embedded-database and JPA recommendation with PostgreSQL 17, `JdbcClient`, Flyway, and `compose.yaml`. | gate |
| Task 2 | Bring the rest of the PRD in line before any code: sections 5, 6, and 7 (reset deferred, sign-up limits), section 9 (remove reset endpoints; `GET` `404`, unknown `DELETE` `404`, status and code list), section 12 (email risk deferred). | gate |
| Phase A: database | Database dependencies, `compose.yaml`, datasource settings, `.env.example`, `V1` migration, `TestcontainersConfiguration` and its import in the nine tests, `CLAUDE.md` Docker note. Existing tests pass. | |
| Phase B: security base | Security and Argon2 dependencies, `SecurityConfig`, principal, repository, policy, encoder, JSON `401` and `403`, session settings, `ApiError` and codes, `AuthTestSupport`, existing tests sign in. Required tests for `401` and hash storage. | 1, 4 |
| Phase C: accounts | Register, login, `me`, logout, absolute timeout, `HttpOnly` test; frontend provider, client, forms, header, CSRF in `chatClient`. First usable slice. | 1, 2, 3 |
| Phase D: ownership | Registry owner, composite key, `404` paths, expiry task, `404` tests, frontend message. | 4 |
| Phase E: expired sessions | `SessionExpiredError`, draft in `useChat`, overlay, account check, unmount abort, stream-and-session tests. | 3 |
| Phase F: limits | Limiter extraction, per-user chat limit, address and email limits, throttle, retry time in the UI. | 5 |
| Phase G: hardening | Log-leak test, secret-scan extension, import-scan test (if not earlier), accessibility pass, quickstart run, `CLAUDE.md` and `README.md` check. | all |

Between phases B and C the browser app cannot chat, because the backend requires a session before the sign-in screens exist.

## Testing

### Existing tests that start the full context

Each adds `@Import(TestcontainersConfiguration.class)`. Paths are under `backend/src/test/java/ai/caramel/support/`.

| Test | Other changes |
|------|---------------|
| `chat/ConversationIsolationTest` | user ID, composite key |
| `chat/MemoryWindowTest` | user ID, composite key |
| `web/ClearConversationTest` | sign in, CSRF, composite key, unknown `DELETE` is `404` |
| `web/ConversationBusyTest` | sign in, CSRF |
| `web/StreamingFlushTest` | sign up over HTTP, send cookies and token |
| `web/ApiKeyLeakTest` | sign in, CSRF |
| `live/ProviderSmokeIT` | import only |
| `live/ThinkingSmokeIT` | import only |
| `live/GuardrailEvalIT` | user ID |

### Other existing tests

| Test | Change |
|------|--------|
| `web/ChatControllerStreamTest` (`@WebMvcTest`) | Import `SecurityConfig`, mock `UserRepository`, sign in, CSRF, new `stream` arguments. No container. SSE expectations unchanged. |
| `web/RateLimitFilterTest` | Keys by user. |
| `chat/ChatServiceStreamTest`, `ChatServiceFailureTest`, `ChatServiceThinkingTest` | user ID, composite key |
| `chat/ConversationRegistryCommitTest`, `ConversationExpiryTest` | owner arguments |
| `TestSettings` | new settings |

`config/*` tests and `NativeThoughtClassifierTest` are expected to stay as they are. No test is removed, skipped, or weakened. Existing frontend tests are unchanged.

### New tests

| Area | Tests |
|------|-------|
| Required by Constitution VI | `web/ChatEndpointsAuthTest` (both endpoints, with and without a token, no model call), `chat/ConversationOwnershipTest` (read, continue, delete, upper-case identifier, history intact), `auth/UserRepositoryTest` (hash only, same password gives different hashes), `auth/SessionCookieTest` (`HttpOnly`, `SameSite`, `Secure`, no ID in body or URL) |
| Auth | `AuthControllerTest` (including duplicate and concurrent sign-up, account store failure, provider failure), `PasswordPolicyTest`, `PasswordEncoderTest`, `LoginThrottleTest`, `CsrfTest` (including the new cookie after sign-in), `SessionExpiryTest`, `AuthLogLeakTest` (includes the generated-password line) |
| Web and chat | `AuthRateLimitFilterTest` (address limits, encoded path), `SessionDuringStreamTest` (expiry and logout mid-stream; client abort writes no memory), `ChatLayerHasNoSecurityImportsTest` |
| Frontend | `authClient`, `chatClient` CSRF and `401`, `AuthProvider`, both forms, header, overlay hides content, same and different user, account check, `useChat` draft and retry on `401` |

## Risks and open items

| Item | Effect | Handling |
|------|--------|----------|
| Sign-out during a stream: a reply may complete on the server before the abort is noticed | The turn is remembered, which the spec says it should not be | Test the normal case; narrow race accepted for now (A-14). Review before merge. |
| Account change between the account check and the send | A first message could go to the new account | Millisecond window, accepted (A-18). |
| Throttle lets an attacker keep an account delayed | Annoyance, at most 15 minutes at a time | Accepted in the spec. Revisit before public deployment. |
| Sign-up reveals that an address is registered | Account enumeration through sign-up | Spec trade-off until email verification exists. |
| Production PostgreSQL host | Blocks deployment, not development | Owner decides. |
| Email verification or CAPTCHA | Required to be revisited before public open registration | Owner decides. |

## Complexity Tracking

No constitution violations. Additions beyond a plain Spring Security setup:

| Addition | Why needed | Simpler alternative rejected because |
|----------|-----------|--------------------------------------|
| `SessionAbsoluteTimeoutFilter` | The container tracks idle time only (FR-011). | A longer idle limit would let an active session live forever. |
| `SlidingWindowLimiter` | Four limits need the same logic. | Copies would multiply code and tests. |
| Common-password file | FR-004 needs a list. | An external service adds privacy and availability risk. |
| `bcprov` | Argon2 needs it. | bcrypt cannot honor 128 characters without a pre-hash. |
| Account check before each chat action | FR-037. | Relying on `404` ownership does not protect the first message of a new conversation. |
| `GET` conversation mapping that only returns `404` | US4 scenario 7; otherwise the call answers `500`. | Leaving it unmapped fails the required test. |

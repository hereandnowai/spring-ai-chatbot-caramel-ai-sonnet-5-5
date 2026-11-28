# Research: User Authentication for the Caramel AI Tech Support Chat

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-11-21 | **Refreshed**: 2026-11-28

Entries use the format Decision, Rationale, Alternatives, Evidence. Evidence labels:

- **Verified**: checked on 2026-11-28 against the repository, the jars in the local Maven cache (with `javap`, the `verify-spring-ai.sh` script, or the jar's configuration metadata), or the installed toolchain.
- **Unverified**: depends on a running app or on behaviour that was not executed. Each has a gate in [quickstart.md](quickstart.md) or a named test.

IDs use an `A-` prefix so they do not collide with the `R-` entries in `specs/001-tech-support-chat/research.md`.

## Changes in this refresh

| ID | What changed | Source |
|----|--------------|--------|
| A-2 | New dependency list (PostgreSQL, Flyway, Testcontainers, Docker Compose support). Mail starter removed. | Requested |
| A-9 | User store is PostgreSQL 17 with Flyway, for development, tests, and production. | Requested, Constitution 2.2.0 |
| A-17 | Password reset is out of scope. Reset mentions removed from A-1, A-6, A-11, A-16, and A-18. | Requested |
| A-19 | Tests run on a shared Testcontainers database. | Requested |
| A-5 | Uses `csrf.spa()`. The extra CSRF cookie filter is dropped. | Requested check, verified |
| A-13 | One `ApiError` body. Codes `WEAK_PASSWORD` and `INVALID_REQUEST` replace the separate auth error types. | Requested |
| A-18 | Frontend files as requested. Another account signing in now discards the draft, and the chat is hidden while signed out. | Requested, and spec FR-037 and Clarifications 2026-11-28 |
| A-6 | Sign-out without a session is `401`. Anonymous requests without a CSRF token are `401`. | Spec Clarifications 2026-11-28 |
| A-10 | Identifiers compared in lower case. Turn bookkeeping checks the owner. Reading a conversation is `404`. | Feature 003 code, spec US4 scenario 7 |
| A-11, A-12 | Sign-up is also limited per email address. The throttle reserves attempts and keeps its count while delays run. | Spec FR-022, FR-023, SC-008 |
| A-14 | Asynchronous dispatches are permitted, so a started reply always finishes. | Spec Clarifications 2026-11-28 |
| A-3, A-7, A-8, A-15, A-16 | Decision kept. Evidence updated, and implementation details added. | Verification |
| A-1, A-4, A-12 | Decision kept. | |

## A-1. Session mechanism

- **Decision**: Server-side session in the servlet container, carried by an `HttpOnly` cookie. The session lives in process memory.
- **Rationale**: Constitution VI requires a cookie carrying the session credential, and sign-out must end the session on the server (FR-012). A server-side session can be invalidated at once. It needs no signing key, so there is no new signing secret to protect. Loss of sessions on restart is accepted by the PRD (section 7, Reliability) because accounts survive.
- **Alternatives**:
  - Stateless JWT in a cookie. Rejected: cannot be revoked on sign-out without a deny-list, which is server-side state anyway. Constitution 2.2.0 also forbids JWT.
  - Spring Session with a database. Rejected for the MVP: adds a table and a dependency to solve horizontal scale-out, which is out of scope (plan, Scale/Scope).
- **Evidence**: Constitution VI requires a server-side servlet session. **Verified** against the document.

## A-2. Dependencies

- **Decision**: Spring Boot 4.1.1 manages every version. No version is written on a managed artifact.

  | Scope | Artifact | Version |
  |-------|----------|---------|
  | compile | `org.springframework.boot:spring-boot-starter-security` | managed |
  | compile | `org.springframework.boot:spring-boot-starter-jdbc` | managed |
  | compile | `org.springframework.boot:spring-boot-starter-flyway` | managed |
  | compile | `org.flywaydb:flyway-database-postgresql` | managed |
  | runtime | `org.postgresql:postgresql` | managed |
  | compile | `org.bouncycastle:bcprov-jdk18on` (Argon2) | `1.87`, pinned in a `bouncycastle.version` property |
  | optional, development only | `org.springframework.boot:spring-boot-docker-compose` | managed |
  | test | `org.springframework.boot:spring-boot-starter-security-test` | managed |
  | test | `org.springframework.boot:spring-boot-testcontainers` | managed |
  | test | `org.testcontainers:testcontainers-postgresql` | managed |
  | test | `org.testcontainers:testcontainers-junit-jupiter` | managed |

  In Boot 4, Flyway auto-configuration comes with `spring-boot-starter-flyway`. Adding `flyway-core` alone does nothing, so `flyway-core` is never declared directly.
- **Rationale**: One source of versions. `bcprov` is the only library Boot does not manage.
- **Alternatives**: `spring-boot-starter-mail` (was for password reset, now out of scope, A-17). `spring-security-test` declared directly (the security test starter already brings it, plus the MockMvc security auto-configuration).
- **Evidence**: **Verified**.
  - All managed artifact names are in `spring-boot-dependencies` 4.1.1, which sets Spring Security 7.1.1, Flyway 12.4.0, PostgreSQL driver 42.7.13, and Testcontainers 2.0.5. `bcprov` is not in it.
  - `spring-boot-starter-flyway` brings `spring-boot-starter-jdbc` and `spring-boot-flyway`, which brings `flyway-core`.
  - `spring-boot-starter-security-test` brings `spring-boot-security-test` and `spring-security-test`.
  - 1.87 is the latest `bcprov-jdk18on` on Maven Central (checked 2026-11-28).
  - The jars are now in the local Maven cache. Whether the project's dependency tree resolves cleanly is **Unverified** until the POM changes (quickstart step 3).

## A-3. Password hashing

- **Decision**: Argon2id through Spring Security's `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`, wrapped in a `DelegatingPasswordEncoder` so a later change of algorithm needs no migration. The delegating encoder is built explicitly with the id `argon2@SpringSecurity_v5_8` as its encoding id, because `PasswordEncoderFactories.createDelegatingPasswordEncoder()` would encode with bcrypt.
- **Rationale**: The policy allows passwords of up to 128 characters (FR-003). bcrypt only uses the first 72 bytes, so it would silently ignore the tail of a long password, or reject it, depending on the library version. Argon2 has no such limit and is permitted by Constitution VI. The Spring defaults (16 MiB memory, 2 iterations, parallelism 1) keep one hash in the tens of milliseconds, well inside the 1-second sign-in target (SC-004), and the per-address limit (A-11) bounds how many hashes one caller can force.
- **Alternatives**:
  - bcrypt with a SHA-256 pre-hash to avoid the 72-byte limit. Rejected: extra custom code that a reviewer must verify, to avoid one extra dependency.
  - bcrypt without a pre-hash and a 72-byte maximum. Rejected: contradicts the 128-character maximum in the spec.
- **Evidence**: The encoder factory methods are **Verified** in `spring-security-crypto` 7.1.1. The 72-byte bcrypt limit is a property of the algorithm, stated from general knowledge (**Unverified**; the 128-character round-trip in quickstart step 3 covers the chosen encoder). Argon2 timing on the target machine is **Unverified**: measure in quickstart step 14. If one hash exceeds about 250 ms, lower the memory parameter.

## A-4. Password policy and the common-password list

- **Decision**:
  - Normalize the password with Unicode NFKC before hashing and before checking, so the same text typed on different systems gives the same hash.
  - Count length in Unicode code points, 12 to 128.
  - Check against a bundled list in `backend/src/main/resources/auth/common-passwords.txt`, loaded once into a set at startup. The list is compared case-insensitively and holds only entries of 12 characters or more, because shorter ones are already rejected by the length rule.
- **Rationale**: A bundled list has no runtime dependency, no privacy exposure, and no outage mode. Filtering to 12 or more characters keeps the file small.
- **Alternatives**: The Have I Been Pwned range API. Rejected: sends a hash prefix of every new password to a third party, and sign-up would fail whenever that service is down, which breaks the reliability goal.
- **Evidence**: **Verified** (downloaded 2026-11-28). Source: SecLists, `https://raw.githubusercontent.com/danielmiessler/SecLists/master/Passwords/Common-Credentials/100k-most-used-passwords-NCSC.txt`. Licence: MIT, Copyright (c) 2018 Daniel Miessler (`https://raw.githubusercontent.com/danielmiessler/SecLists/master/LICENSE`), which permits redistribution. The file header records the source and carries the whole licence text. The bundled file keeps the entries of 12 characters or more, lower-cased and de-duplicated. The same normalization applies at sign-in, or a correct password would be refused.

## A-5. CSRF with a cookie session and a single-page app

- **Decision**: Use `http.csrf(csrf -> csrf.spa().csrfTokenRepository(repository))`, where `repository` is one `CookieCsrfTokenRepository.withHttpOnlyFalse()` bean. The frontend copies the `XSRF-TOKEN` cookie value into an `X-XSRF-TOKEN` header on every `POST` and `DELETE`. A missing or invalid token returns `403` on signed-in requests, sign-up, and sign-in (see A-6 for anonymous chat calls). No extra CSRF cookie filter is written.
- **Rationale**: This is the Spring pattern for a separate single-page app, and Security 7 ships it as one call. The CSRF cookie is not the session credential, so making it readable by scripts does not weaken A-1. The first call the app makes on load is `GET /api/auth/me`, which returns `401` for a visitor and still sets the cookie.
- **Details that matter**:
  - The `spa()` request handler loads the token on every request that passes the CSRF filter, so the cookie is set whenever it is missing, including on the `401` for `me`.
  - Spring rotates the token at sign-in only through a session authentication strategy. The custom sign-in controller (A-6) must call a `CsrfAuthenticationStrategy` itself. That strategy's default handler does not load the new token, so it is given an `XorCsrfTokenRequestAttributeHandler` with a `null` request attribute name. Without this, the sign-in response would delete the cookie and set no new one.
  - Sign-out clears the token cookie. A client with no cookie calls `me` before its next `POST`.
  - The frontend reads the cookie before each request and never caches it, so rotation is harmless.
  - The streaming chat `POST` uses `fetch`, so it can set the header (PRD section 12, "SSE and CSRF").
  - On a `403` the client calls `GET /api/auth/me` once to get a fresh cookie and retries the request once, before any bytes are streamed.
- **Alternatives**: Disable CSRF and rely on `SameSite=Lax`. Rejected: Constitution VI requires a CSRF token on state-changing calls. `CookieCsrfTokenRepository.withHttpOnlyFalse()` with a hand-written SPA request handler: the fallback if `spa()` were missing, not needed.
- **Evidence**: **Verified** in `spring-security-config` and `spring-security-web` 7.1.1: `CsrfConfigurer.spa()` exists; it installs the cookie repository and an XOR handler whose request attribute name is `null`, which makes the token load eagerly; `CsrfAuthenticationStrategy.setRequestHandler` exists. The runtime behaviour is gated by `CsrfTest` and quickstart steps 5 and 9.

## A-6. Auth endpoints and the security filter chain

- **Decision**: A JSON `AuthController` handles register, login, and `me`. Login calls a standard `AuthenticationManager` built on `DaoAuthenticationProvider`, a `UserDetailsService` backed by `UserRepository`, and the `PasswordEncoder` from A-3. On success (and after register) the controller runs the session strategy (change the session ID, rotate the CSRF token), records `signedInAt`, and saves the `SecurityContext` to the session explicitly through `HttpSessionSecurityContextRepository`. Logout uses the filter chain's logout support (`POST /api/auth/logout`, response `204`, session cookie cleared). Authorization rules: `register` and `login` are public. Everything else requires authentication.
- **Filter chain rules**:
  - Entry point and access-denied handler write JSON. No redirect, no HTML login page, no `WWW-Authenticate`. Form login and HTTP Basic stay off.
  - The request cache is disabled, so a refused anonymous request creates no session.
  - A CSRF failure from a caller who is not signed in is answered `401 UNAUTHENTICATED`, except on `register` and `login`, which answer `403`.
  - The logout matcher also requires an authenticated caller, so sign-out without a live session falls through to `401`.
- **Rationale**: `DaoAuthenticationProvider` already hides "user not found" behind the same `BadCredentialsException` as a wrong password, and runs a dummy hash for an unknown user so the response time does not reveal registration (FR-008). Security 6 and later no longer saves the context to the session automatically for custom login code, so the explicit save is required. Changing the session ID on login prevents session fixation. The CSRF filter runs before authorization, so without the two rules above an anonymous call with no token would get `403`, while the spec and Constitution VI require `401`.
- **Alternatives**: Spring's built-in form login. Rejected: it redirects on success and failure, which does not suit a JSON API. `204` for sign-out without a session: rejected, because PRD section 9 marks sign-out as requiring authentication and US2 scenario 9 expects a dead session to be refused.
- **Evidence**: `DaoAuthenticationProvider(UserDetailsService)`, `ChangeSessionIdAuthenticationStrategy`, `CompositeSessionAuthenticationStrategy`, `LogoutConfigurer.logoutRequestMatcher`, and `HttpStatusReturningLogoutSuccessHandler` are **Verified** in Security 7.1.1. Behaviour is gated by the controller, CSRF, and endpoint tests.

## A-7. Session lifetime

- **Decision**:
  - Idle limit: `server.servlet.session.timeout=8h`.
  - Absolute limit: `SessionAbsoluteTimeoutFilter` reads a `signedInAt` session attribute, set at sign-in from the injected `Clock`, and invalidates the session when it is older than 7 days.
  - Both values are configuration properties.
- **Placement**: The filter is added inside the security chain before `SecurityContextHolderFilter`, so an expired session is gone before the context is loaded and the request ends in the normal `401`. It is created by `SecurityConfig` and is not a `@Component`, so Boot does not register it a second time. As a `OncePerRequestFilter` it skips asynchronous dispatches, so it cannot cut a reply that is streaming.
- **Rationale**: The container tracks idle time. It does not track total age from sign-in, so the absolute limit needs a small filter. Using the injected `Clock` lets tests advance time with the existing `MutableClock`.
- **Testing**: `MutableClock` drives the absolute limit only. The idle limit belongs to the container: a test asserts that a new session reports 28,800 seconds, and quickstart step 11 checks real expiry with a one-minute setting.
- **Evidence**: `MutableClock` exists in `backend/src/test/java/ai/caramel/support/`, and `server.servlet.session.timeout` is in Boot 4.1.1 metadata (**Verified**).

## A-8. Cookie attributes and local development

- **Decision**: `server.servlet.session.cookie.http-only=true`, `same-site=lax`, and `secure=${SESSION_COOKIE_SECURE:true}`. `.env.example` documents `SESSION_COOKIE_SECURE=false` for local HTTP development when a browser or `curl` refuses a secure cookie on plain HTTP. Sessions are tracked by cookie only (`server.servlet.session.tracking-modes=cookie`), so a session ID is never written into a URL.
- **Rationale**: Constitution VI allows relaxing `Secure` for local development by configuration only. Defaulting to `true` makes the unsafe state opt-in. Chrome and Firefox treat `http://localhost` as a trustworthy origin and accept secure cookies there, so the default should work with the Vite dev server.
- **Evidence**: Property names **Verified** in Boot 4.1.1 metadata. Browser behaviour for `localhost` is **Unverified** here (quickstart steps 6 and 10). Safari is known to differ, so the documented override covers it.

## A-9. User store

- **Decision**:
  - PostgreSQL 17 in every environment, through Spring's `JdbcClient`. No JPA, no Hibernate.
  - Schema only through Flyway. `backend/src/main/resources/db/migration/V1__create_users.sql` creates the `users` table in [data-model.md](data-model.md). `spring.sql.init.mode=never`.
  - Development database: `compose.yaml` at the repository root.

    | Item | Value |
    |------|-------|
    | Service | `postgres` |
    | Image | `pgvector/pgvector:pg17` |
    | Port | `5432`, published on `127.0.0.1` only |
    | Volume | named volume mounted at `/var/lib/postgresql/data` |
    | Healthcheck | `pg_isready` for the configured user and database |
    | `POSTGRES_DB` | `caramel` |
    | `POSTGRES_USER` | from `.env`: `${DB_USERNAME:-caramel}` |
    | `POSTGRES_PASSWORD` | from `.env`: `${DB_PASSWORD:?set DB_PASSWORD in .env}` |

  - Application settings:

    ```properties
    spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/caramel}
    spring.datasource.username=${DB_USERNAME:caramel}
    spring.datasource.password=${DB_PASSWORD:}
    spring.datasource.hikari.connection-timeout=5000
    spring.sql.init.mode=never
    spring.docker.compose.lifecycle-management=start-only
    spring.docker.compose.file=../compose.yaml
    ```

- **Details that matter**:
  - `.env` is the one source for the user name and password: Compose maps `DB_USERNAME` and `DB_PASSWORD` onto the container's `POSTGRES_*` names, so the two cannot drift apart.
  - A blank `DB_URL=` line in `.env` would override the default with an empty string. `.env.example` therefore ships `DB_URL` commented out.
  - The compose service carries no `org.springframework.boot.service-connection` label. Boot then only starts the container, and the `spring.datasource.*` values above are what the application uses.
  - The compose file path is relative to the working directory, which is `backend/` for `mvn spring-boot:run` and `run.sh`. An IDE run from the repository root must set the working directory to `backend/`.
  - Compose support is left out of the repackaged jar by default and skipped in tests by default. Production uses `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` only. Who hosts production PostgreSQL is still open.
  - The 5-second connection timeout turns an unreachable database into a quick, friendly error instead of Hikari's 30-second wait.
  - PostgreSQL applies `POSTGRES_PASSWORD` only when the volume is first created. Changing `DB_PASSWORD` later needs the password changed in the database, or the volume removed.
- **Rationale**: Constitution 2.2.0 fixes PostgreSQL 17, the compose image, Flyway, and the `.env` names. One small table does not justify an object-relational mapper. The `pgvector` image lets later features use vectors without changing images.
- **Alternatives**: Spring Data JPA (heavier, and Hibernate DDL features must be off anyway). An embedded database for development (forbidden by the constitution). `schema.sql` initialization (forbidden: Flyway only). A `postgres` image without `pgvector` (would force an image change in a later feature).
- **Gate**: Constitution VI requires the store to be recorded in `002-prd-user-auth.md` before implementation. This is the first task in the plan.
- **Evidence**: **Verified**: `spring.docker.compose.lifecycle-management` (values `none`, `start-only`, `start-and-stop`; default `start-and-stop`), `spring.docker.compose.file`, and `spring.docker.compose.skip.in-tests` (default `true`) in the Boot 4.1.1 metadata and `DockerComposeProperties`; the Maven plugin's `excludeDockerCompose` default `true`; the compose connection factory matches a label or the image name `postgres`, which `pgvector/pgvector` is not; the image is present locally. Starting the stack and running the migration are **Unverified** (quickstart step 2).

## A-10. Conversation ownership and memory scoping

- **Decision**:
  - `ConversationRegistry` stores the owner's user ID with each conversation. The first accepted request for an identifier binds it to that user.
  - Any request by a different user for a bound identifier raises `ConversationNotFoundException`, mapped to `404`. The owner check comes before the busy check, so a stranger never sees `409`.
  - The chat service receives the user ID as a plain argument. Chat memory is stored under the key `userId + ":" + conversationId`.
  - The binding is created atomically, so two users racing for a new identifier cannot both own it.
  - `DELETE` for an unknown identifier returns `404`, like a not-owned one, so a probing user cannot tell the two apart.
  - The binding is released when the owner clears the conversation, when the idle expiry removes it, or on restart. Sign-out does not release it.
- **Fit with the current code** (feature 003, manual memory):
  - `ChatService` is still the only writer of memory, with no memory advisor. It reads history and writes the finished turn under the composite key.
  - `commitTurn` keeps its guarantee: removal and the memory write exclude each other. Removal by owner must stay a single atomic map operation, and the in-flight turn is disposed after it, outside the lock.
  - `attachTurn`, `endTurn`, and `commitTurn` also take the user ID and do nothing when the entry belongs to someone else. Without this, a cancelled turn of user A could end user B's turn after A cleared the identifier and B claimed it.
  - `ConversationExpiryTask` receives owner and identifier pairs from `idleBefore`, and ignores a pair that was cleared in the meantime.
- **Identifier case**: The service lower-cases the identifier before any use. The format check accepts both cases, so without this a second user could send A's identifier in upper case and get a new conversation instead of `404`.
- **Reading a conversation**: No history is ever returned. `GET /api/chat/{conversationId}` is mapped only to answer `404` for every signed-in caller. Without the mapping the call would reach the catch-all handler and answer `500`.
- **Rationale**: The `404` rule (Constitution VI) and "separate histories for the same identifier" (the first spec draft) conflict: a refused user never gets a history. The binding gives the `404`. The composite memory key is defense in depth, so even a registry bug cannot let two users share a history.
- **Residual risk**: A user who probes with an unused identifier binds it. Probing therefore reveals whether an identifier is in use, but only for guessable identifiers. The web client generates random v4 UUIDs with `crypto.randomUUID()` (122 bits), so guessing a real user's identifier is not feasible. A caller who picks a predictable identifier can have it probed. This is accepted (spec Clarifications 2026-11-21).
- **Alternatives**: Memory keyed by identifier alone. Rejected: removes defense in depth. A registry in a database. Rejected: Constitution V forbids persisting ownership bindings.
- **Evidence**: **Verified** in the code: `ConversationRegistry` is keyed by `conversationId`, `tryBeginTurn` uses `computeIfAbsent`, `commitTurn` uses `computeIfPresent`, `ChatService.remember` writes through `ChatMemory.add`, and only `DELETE` is mapped on `/{conversationId}`. The `500` for an unmapped method is inferred from the catch-all handler (**Unverified**; `ConversationOwnershipTest` covers the read case).

## A-11. Rate limits

- **Decision**:
  - Extract the sliding-window logic from `RateLimitFilter` into a reusable `SlidingWindowLimiter` (package `ai.caramel.support.limit`, used by the web filters and the auth service).
  - Chat: the filter keys on the authenticated user ID instead of the client address. Default stays at 20 per minute.
  - Auth per client address: `AuthRateLimitFilter` limits `POST /api/auth/login` (10 per minute) and `/register` (5 per hour).
  - Sign-up per email address: 5 per hour, applied by `AuthService` to the submitted address in lower case, registered or not, before any other check, so refused attempts count too.
  - Sign-in per account is the failed-attempt throttle (A-12).
  - All values are configurable.
- **Details that matter**:
  - Both filters match the decoded path (`PathPatternRequestMatcher`), not the raw request URI. The current URI string comparison can be bypassed with a percent-encoded letter. A test covers it.
  - The client address follows the 001 rule.
- **Rationale**: The existing filter already implements the contract (`429` with `Retry-After` and a body). Reusing it avoids a second implementation. The security chain runs before ordinary servlet filters, so the user is authenticated when the chat limiter runs, and a request refused for CSRF never reaches a limiter. No new dependency is needed. A token-bucket library would behave differently from the sliding window already shipped and tested.
- **Trade-off**: A per-address sign-up limit penalizes users behind a shared network. Sign-ups are rare, and the constitution names it as the baseline bot mitigation. Email verification and CAPTCHA must be revisited before public deployment.
- **Evidence**: Existing filter reviewed (**Verified**). Filter order relative to Spring Security and the encoded-path behaviour are **Unverified** until the tests run.

## A-12. Brute-force protection per account

- **Decision**: A `LoginThrottle` in process memory tracks failed sign-ins per normalized email address, whether or not the address is registered. After 5 failures in 15 minutes, further attempts are refused with `429` and a `Retry-After`. The wait starts at 30 seconds and doubles with each further failure, capped at 15 minutes. A success clears the count.
- **Details that matter**:
  - An attempt reserves a place atomically before the password is checked, so parallel guesses cannot all pass: while failures plus attempts in progress reach 5, further ones are refused, and after a delay only one attempt runs at a time.
  - Attempts refused during a delay are not failures and do not extend it.
  - Once a delay has started, the count is kept until 15 minutes pass after the delay ends with no further failure. A plain 15-minute window would drop old failures during long delays and shorten the next delay.
  - A failure of the account store releases the reservation and is not counted. `DaoAuthenticationProvider` reports it as `InternalAuthenticationServiceException`, which the service must turn into `INTERNAL_ERROR`, not into "wrong password".
- **Rationale**: Tracking unregistered addresses like registered ones keeps the response identical, so the throttle does not leak registration (FR-008). A capped, increasing delay, not a permanent lockout, limits what an attacker gains by deliberately locking a victim out.
- **Known weakness**: An attacker can keep a chosen account delayed, up to 15 minutes at a time, by sending bad attempts. Accepted for the MVP and recorded in the spec Assumptions. Mitigations for later: per-address plus per-account tracking, MFA, or CAPTCHA.
- **Evidence**: Thresholds come from the spec. State is lost on restart (accepted).

## A-13. Error responses and the existing exception handler

- **Decision**:
  - Every error uses the existing `ApiError` body. It gains an optional `fieldErrors` list that is left out of the JSON when empty, so chat error bodies and the SSE `error` event keep their exact shape (FR-032).
  - `ChatErrorCode`, the enum `ApiError` already uses, gains:

    | Code | Status | Where |
    |------|--------|-------|
    | `UNAUTHENTICATED` | 401 | any protected call |
    | `INVALID_CREDENTIALS` | 401 | sign-in |
    | `EMAIL_UNAVAILABLE` | 409 | sign-up |
    | `WEAK_PASSWORD` | 400 | sign-up |
    | `CSRF_INVALID` | 403 | forged or tokenless request |
    | `CONVERSATION_NOT_FOUND` | 404 | chat |

    `INVALID_REQUEST` (400) and `RATE_LIMITED` (429) are reused with auth-specific message text.
  - A JSON entry point returns `401 UNAUTHENTICATED` with no `WWW-Authenticate` header, never a redirect and never an HTML login page. A JSON access-denied handler returns `403 CSRF_INVALID` (A-6 gives the anonymous exception).
  - `AuthController` handles its own failures with controller-level exception handlers, so a malformed auth body does not get the chat message about message length.
  - `GlobalExceptionHandler` maps `ConversationNotFoundException` to `404` and re-throws `AccessDeniedException` and `AuthenticationException`.
- **Rationale**: One body shape means one frontend parser. `GlobalExceptionHandler` has a catch-all `@ExceptionHandler(Exception.class)` that returns `500`; a security exception reaching it would turn a `401` or `403` into a `500`.
- **Alternatives**: A separate `AuthApiError` and `AuthErrorCode` (the earlier plan; two shapes for one purpose). Renaming `ChatErrorCode` (touches many files for no behaviour change).
- **Evidence**: **Verified**: the catch-all handler, `ApiError` as the SSE `error` payload in `ChatController.toSse`, and the exhaustive `statusFor` switch, which the compiler will require to cover the new codes.

## A-14. Authentication with streamed responses

- **Decision**: The controller reads the user ID from the authenticated principal on the request thread before the stream starts, and passes it to the service as a string. The reactive pipeline never touches the security context. The chat package imports nothing from Spring Security, enforced by a test that scans its sources. The security chain permits `ASYNC` and `ERROR` dispatches.
- **Rationale**: Security 6 and later also authorizes asynchronous dispatches. A streamed reply finishes through an asynchronous dispatch, so a session that expired or was ended during the stream would fail that check and break the reply. The spec requires the reply to finish. An asynchronous dispatch can only be started by the server for a request that already passed authorization.
- **Sign-out during a stream**: The same tab aborts its request before calling sign-out. The server cancels the turn when its next write fails, and a cancelled turn writes no memory (existing behaviour). A sign-out from another tab does not abort anything, so that reply finishes and is remembered, as the spec requires.
- **Residual risk**: If a reply completes on the server in the instant between the abort and the next write, it is remembered although the user saw it stop. The memory stays private to its owner. Closing this would need a new cancel operation in the contract. `SessionDuringStreamTest` checks the normal case.
- **Alternatives**: Authorize asynchronous dispatches (cuts replies). Cancel all of a user's turns on sign-out (would also stop replies in other tabs and browsers).
- **Evidence**: `dispatcherTypeMatchers` is **Verified** in Security 7.1.1. Behaviour over a real connection is **Unverified**: `SessionDuringStreamTest` and quickstart step 11.

## A-15. Default generated user

- **Decision**: Define our own `UserDetailsService` bean, so Spring Boot's default in-memory user is not created. Add a test that fails if the log output contains "Using generated security password".
- **Rationale**: Without a custom user service, Boot creates a user with a random password and prints it to the log at startup. That would put a credential in the log (Constitution II).
- **Evidence**: **Verified**: `org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration` in Boot 4.1.1 backs off when an `AuthenticationManager`, `AuthenticationProvider`, `UserDetailsService`, or `AuthenticationManagerResolver` bean exists. The log assertion is the safety net.

## A-16. Logging and the secret scan

- **Decision**:
  - Set `logging.level.org.springframework.security=WARN` explicitly.
  - Log one line per security event (sign-up, sign-in failure, throttle) with the user ID or, where needed, the email address. Never log passwords, session IDs, or CSRF tokens.
  - Request records and `AuthenticatedUser` override `toString` so a password or hash cannot be printed by accident. The password hash is erased from the session principal after sign-in.
  - Database exceptions can quote an email address or SQL. The existing handlers log only the exception class, and auth code does the same.
  - A test captures log output while it signs up, signs in, and fails a sign-in, and fails if the password or session ID appears.
  - Extend `frontend/scripts/verify-no-secrets.mjs` so it also fails if any file in `frontend/src` mentions `localStorage` or `sessionStorage` (Constitution VI). It scans `src/`, because library code in `dist/` may mention these names for unrelated reasons.
- **Evidence**: Existing script reviewed (**Verified**). It scans only `dist/` today, and `src/` currently mentions neither name.

## A-17. Password reset: out of scope

- **Decision**: Not built in this iteration. No endpoint, table, token, mail dependency, SMTP setting, or reset screen. The sign-in screen shows the disabled text "Contact support to reset your password" (FR-036).
- **Rationale**: Spec Clarifications 2026-11-28 and Constitution I.
- **Future note**: When it is delivered, keep reset tokens single-use and time-limited, store only their hash, keep them out of logs and server-visible URLs, answer the same for registered and unregistered addresses, end the user's other sessions, choose an email provider, and add the table through a new Flyway migration. The spec keeps the requirements under "Out of scope (future)".

## A-18. Frontend structure

- **Decision**:
  - No router library. `AuthProvider` holds a status (`loading`, `signedOut`, `signedIn`) and the user, and `App` chooses between the busy indicator, the sign-in or sign-up form, and the chat.
  - `authClient.ts` owns the CSRF helper: it reads the `XSRF-TOKEN` cookie and builds the `X-XSRF-TOKEN` header. `chatClient.ts` imports it. Both send `credentials: 'same-origin'`.
  - `chatClient.ts` turns a `401` into a `SessionExpiredError`.
  - On that error, `useChat` keeps the unsent draft and the transcript, and `App` shows the sign-in form as an overlay (FR-015). The chat stays mounted but hidden and inert, because no conversation content may be visible or reachable while signed out (US3 scenario 7).
  - The chat is keyed by user ID. The same user signing in again sees it unchanged. A different user gets a new chat, and the earlier transcript and draft are discarded (FR-037).
  - Before every send, retry, new chat, and sign-out, the tab asks `me` who is signed in. `401` opens the overlay and nothing is sent or cleared. Another account switches the tab to a new chat and nothing is sent.
  - Explicit sign-out aborts any reply in progress, then clears all chat state.
- **Rationale**: Keeping the chat mounted is the simplest way to satisfy FR-015. A router would add a dependency for three screens. Keying by user makes the discard rule structural rather than a list of fields to reset.
- **Residual risk**: Another tab could change the account in the milliseconds between the `me` check and the send. A conversation already used by the first account is still protected by the `404` rule. Closing the gap would need the client to state the expected user in the request, which changes the contract.
- **Accessibility**: Labeled inputs, `autocomplete` values (`email`, `new-password`, `current-password`), errors next to their field and announced through a live region, focus moved to the first invalid field, and focus moved into the overlay when it opens and back to the message box when it closes (FR-029, FR-030, FR-035).
- **Evidence**: **Verified** in the code: `useChat` holds the transcript and conversation identifier but not the draft; `Composer` holds the draft and clears it on submit, so the draft must move into the hook; `reset` clears synchronously.

## A-19. Testing strategy and effect on existing tests

- **Decision**:
  - One shared `backend/src/test/java/ai/caramel/support/TestcontainersConfiguration.java`, annotated `@TestConfiguration(proxyBeanMethods = false)`, with a `@Bean @ServiceConnection` method returning an `org.testcontainers.postgresql.PostgreSQLContainer` built from `DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")`.
  - Every `@SpringBootTest` imports it with `@Import(TestcontainersConfiguration.class)`.
  - One container for the whole run: the instance is held in a static field and its `stop()` is overridden to do nothing, because Boot closes container beans when a test context closes. Testcontainers' cleanup container removes it after the JVM exits.
  - The container is started with a higher `max_connections` (300), because each cached test context keeps its own connection pool against the same database.
  - Tests share the database, so each test uses its own random email addresses.
  - `AuthTestSupport` signs a MockMvc request in as a given user and adds the CSRF token. Tests over a real port sign up through the API.
  - Add the tests required by Constitution VI.
- **Existing tests affected** (**Verified** by reading them; the full list of edits is in [plan.md](plan.md), Testing):
  - Need the import: `ConversationIsolationTest`, `MemoryWindowTest`, `ClearConversationTest`, `ConversationBusyTest`, `StreamingFlushTest`, `ApiKeyLeakTest`, `ProviderSmokeIT`, `ThinkingSmokeIT`, `GuardrailEvalIT`.
  - Must pass a user ID or use the composite memory key: `ChatServiceStreamTest`, `ChatServiceFailureTest`, `ChatServiceThinkingTest`, `ConversationIsolationTest`, `MemoryWindowTest`, `ConversationRegistryCommitTest`, `ConversationExpiryTest`, `ClearConversationTest`, `GuardrailEvalIT`.
  - Must authenticate and send a CSRF token: `ChatControllerStreamTest` (a `@WebMvcTest`: it also imports `SecurityConfig` and mocks `UserRepository`, and needs no container), `ClearConversationTest`, `ConversationBusyTest`, `StreamingFlushTest`, `ApiKeyLeakTest`.
  - `RateLimitFilterTest` keys by user instead of address. `TestSettings` gains the new settings.
- **Rule**: Existing tests change only to sign in first and to reflect the spec's "Changes to Earlier Features" table. None is removed, skipped, or weakened.
- **Required new tests** (Constitution VI): `401` on both chat endpoints when unauthenticated; `404` for another user's read, continue, and delete; password stored as a hash only; session cookie has `HttpOnly`.
- **Prerequisite**: Backend tests need a running Docker engine.
- **Alternatives**: A new container per test context (slow). `@Testcontainers` fields in every test class (repeats setup, and one container per class). An embedded database (forbidden).
- **Evidence**: **Verified** in 2.0.5 and Boot 4.1.1: the new class is `org.testcontainers.postgresql.PostgreSQLContainer` (the old `org.testcontainers.containers` one still exists and must not be used); `@ServiceConnection` and a JDBC container connection factory exist; the lifecycle post-processor closes container beans on destruction. Reuse across contexts is **Unverified** until the suite runs.

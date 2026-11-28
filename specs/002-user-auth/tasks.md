Mark each task [X] immediately after its Verify command passes. Never mark a task without running its Verify command.

# Tasks: User Authentication for the Caramel AI Tech Support Chat

**Input**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md), [data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: Required. For every behavior the test task comes first and the code task follows it.

## How to work through this list

- Do the tasks in ID order. Tasks marked `[P]` touch separate files and may be done in any order next to their neighbours.
- Run every Verify command from the repository root. The parentheses in `(cd backend && ...)` keep your shell in the root.
- Backend tests need a running Docker engine. In a Checkpoint line, `(Docker running)` is a reminder, not part of the command.
- **Red tasks** write a test before the code exists. Their Verify command succeeds when the new test fails. Read the output: the failure must come from the missing behaviour, not from a typo, a stopped Docker engine, or an unrelated test.
- All Java test files compile together. After a red task that names a missing class, go straight to the next tasks until it compiles again.
- Never remove, skip, or weaken an existing test. Change one only where a task says so.
- Keep `ChatService` as the only memory writer (no memory advisor), and keep `subscribeOn(boundedElastic)` directly after `chatResponse()`. Do not change SSE event names or data.
- Do not write the words `localStorage` or `sessionStorage` anywhere under `frontend/src/`, not even in a comment. Do not add `rehype-raw` or `dangerouslySetInnerHTML`.
- Never print or log `GOOGLE_API_KEY`, a password, a session ID, or a CSRF token.
- Do not run `git commit` or `git push`. Never stop or remove a process, container, volume, or port that you did not start.

## Format

`- [ ] T### [P?] [US#?] Description in path`, then detail lines, then `Verify:`.

---

## Phase 1: Setup

**Purpose**: Record the decisions, add the database, and get the existing 001 and 003 tests passing on Testcontainers. No security code and no security dependency in this phase.

- [X] T001 Record the auth decisions in sections 13 and 8 of `002-prd-user-auth.md` (gate: nothing else starts before this)
  - Section 13: keep the heading `## 13. Open Questions` and all nine bullets. End each bullet with `**Decided (2026-11-28):** ...`:
    1. User store: PostgreSQL 17 in every environment; production host still open.
    2. Session mechanism: server-side session cookie; no JWT.
    3. Open registration: anyone can sign up.
    4. Email verification: not in the MVP; the baseline is 5 sign-ups per hour per client address; revisit with CAPTCHA before public deployment.
    5. Password reset: deferred.
    6. Anonymous trial: none; sign-in is required.
    7. Session lifetime: 8 hours idle, 7 days absolute.
    8. Conversation ownership on restart: lost with chat memory; accepted.
    9. Social login: does not shape the user model now.
  - Section 8: replace the embedded-database and JPA recommendation in the "User store" bullet with: PostgreSQL 17, accessed through `JdbcClient`, schema by Flyway, development database from `compose.yaml`.
  - Verify: `test "$(grep -c 'Decided (2026-11-28)' 002-prd-user-auth.md)" -eq 9 && grep -q 'Flyway' 002-prd-user-auth.md && grep -q 'compose.yaml' 002-prd-user-auth.md && ! grep -q 'embedded file-backed database' 002-prd-user-auth.md`

- [X] T002 Bring the rest of the PRD in line before any code in sections 5, 6, 7, 9, and 12 of `002-prd-user-auth.md`
  - Sections 5 and 6: move password reset to out of scope (deferred).
  - Sections 6 and 7: sign-up is limited to 5 per hour per client address and 5 per hour per email address; sign-in to 10 per minute per client address, plus a growing delay after 5 failures for one email.
  - Section 9: delete both password-reset rows. Add: `GET /api/chat/{conversationId}` needs a session and always answers `404`; `DELETE` of an unknown identifier answers `404`; a caller with no session gets `401` even without a CSRF token. Replace "problem-detail style" with the `ApiError` body and list the status and code table from `specs/002-user-auth/contracts/chat-api-auth-changes.md` and `auth-api.openapi.yaml`, including `CONVERSATION_NOT_FOUND`.
  - Section 12: mark the email delivery risk as deferred.
  - Verify: `! grep -q '/api/auth/password-reset' 002-prd-user-auth.md && grep -q 'CONVERSATION_NOT_FOUND' 002-prd-user-auth.md && grep -q '5 per hour' 002-prd-user-auth.md`

- [X] T003 [P] Create the development database file `compose.yaml`
  - One service `postgres`, image `pgvector/pgvector:pg17`, ports `"127.0.0.1:5432:5432"`, named volume `pgdata` mounted at `/var/lib/postgresql/data`.
  - Environment: `POSTGRES_DB: caramel`, `POSTGRES_USER: ${DB_USERNAME:-caramel}`, `POSTGRES_PASSWORD: ${DB_PASSWORD:?set DB_PASSWORD in .env}`.
  - Healthcheck: `["CMD-SHELL", "pg_isready -U $${POSTGRES_USER} -d $${POSTGRES_DB}"]` with an interval and retries.
  - No `org.springframework.boot.service-connection` label.
  - Verify: `DB_PASSWORD=verify-only docker compose config -q && grep -q 'pgvector/pgvector:pg17' compose.yaml`

- [X] T004 [P] Add database and cookie placeholders to `.env.example`
  - Keep the `GOOGLE_API_KEY=` line. Add `DB_USERNAME=caramel` and `DB_PASSWORD=your-local-db-password`.
  - Add commented lines `# DB_URL=jdbc:postgresql://localhost:5432/caramel` (a blank `DB_URL=` would override the default) and `# SESSION_COOKIE_SECURE=false` with a comment: unset means `true`; set `false` only for local HTTP.
  - Do not edit `.env`.
  - Verify: `test "$(grep -cE '^(# )?(DB_URL|DB_USERNAME|DB_PASSWORD|SESSION_COOKIE_SECURE)=' .env.example)" -eq 4 && ! grep -q '^DB_URL=' .env.example`

- [X] T005 Add the database and Testcontainers dependencies to `backend/pom.xml`
  - No version on managed artifacts. Compile: `spring-boot-starter-jdbc`, `spring-boot-starter-flyway`, `org.flywaydb:flyway-database-postgresql`, `org.bouncycastle:bcprov-jdk18on` (version `${bouncycastle.version}`, property set to `1.87`). Runtime: `org.postgresql:postgresql`. Optional: `spring-boot-docker-compose`. Test: `spring-boot-testcontainers`, `org.testcontainers:testcontainers-postgresql`, `org.testcontainers:testcontainers-junit-jupiter`.
  - Never declare `flyway-core`. Do **not** add any security starter yet (T015 does).
  - Verify: `grep -q 'testcontainers-postgresql' backend/pom.xml && ! grep -q 'spring-boot-starter-security' backend/pom.xml && (cd backend && mvn -q -B test-compile)`

- [X] T006 Red: add a datasource settings test in `backend/src/test/java/ai/caramel/support/config/ApplicationPropertiesTest.java`
  - New method asserting these raw values: `spring.datasource.url` = `${DB_URL:jdbc:postgresql://localhost:5432/caramel}`, `spring.datasource.username` = `${DB_USERNAME:caramel}`, `spring.datasource.password` = `${DB_PASSWORD:}`, `spring.datasource.hikari.connection-timeout` = `5000`, `spring.sql.init.mode` = `never`, `spring.docker.compose.lifecycle-management` = `start-only`, `spring.docker.compose.file` = `../compose.yaml`.
  - Verify: `(cd backend && mvn -B test -Dtest=ApplicationPropertiesTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T007 Add the seven datasource, Flyway-only, and Compose settings from T006 to `backend/src/main/resources/application.properties`
  - Add them under a new `# --- Database` comment block.
  - Verify: `(cd backend && mvn -q -B test -Dtest=ApplicationPropertiesTest)`

- [X] T008 Create the shared test database in `backend/src/test/java/ai/caramel/support/TestcontainersConfiguration.java`
  - `@TestConfiguration(proxyBeanMethods = false) public class TestcontainersConfiguration`.
  - One `private static final org.testcontainers.postgresql.PostgreSQLContainer` (not the old `org.testcontainers.containers` class, and it takes no type argument), built from `DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres")`, as an anonymous subclass whose `stop()` does nothing (it is shared across test contexts), with `withCommand("postgres", "-c", "max_connections=300")`.
  - One `@Bean @ServiceConnection` method returns it.
  - Verify: `(cd backend && mvn -q -B test-compile)`

- [X] T009 Use the test database in the six full-context tests under `backend/src/test/java/ai/caramel/support/`
  - Add `@Import(TestcontainersConfiguration.class)` to `chat/ConversationIsolationTest`, `chat/MemoryWindowTest`, `web/ClearConversationTest`, `web/ConversationBusyTest`, `web/StreamingFlushTest`, `web/ApiKeyLeakTest`. Change nothing else.
  - Verify: `(cd backend && mvn -q -B test)`

- [X] T010 Use the test database in the three live tests under `backend/src/test/java/ai/caramel/support/live/`
  - Add the same import to `ProviderSmokeIT`, `ThinkingSmokeIT`, `GuardrailEvalIT`. Change nothing else. Do not run `GuardrailEvalIT` here (over 10 minutes).
  - `GOOGLE_API_KEY` is already exported. If the provider answers 429 or 503, wait and run again.
  - Verify: `grep -q 'TestcontainersConfiguration.class' backend/src/test/java/ai/caramel/support/live/GuardrailEvalIT.java && (cd backend && mvn -B test -Dtest='ProviderSmokeIT,ThinkingSmokeIT')`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 2: Foundational (blocks all user stories)

**Purpose**: Users table, repository, password encoder, error codes, and the security filter chain with JSON `401` and CSRF. After this phase the browser app cannot chat until Phase 3. That is expected.

- [X] T011 Red: write the schema test in `backend/src/test/java/ai/caramel/support/auth/UsersSchemaTest.java`
  - `@SpringBootTest(properties = "spring.ai.google.genai.api-key=test-key-not-real")`, `@Import(TestcontainersConfiguration.class)`, use `JdbcClient`.
  - Assert table `users` has columns `id` (uuid), `email` (varchar 254, not null), `password_hash` (text, not null), `created_at` (timestamptz, not null, filled by default), and that inserting `x@example.com` then `X@example.com` (random local part) throws `DuplicateKeyException`.
  - Verify: `(cd backend && mvn -B test -Dtest=UsersSchemaTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T012 Create the Flyway migration `backend/src/main/resources/db/migration/V1__create_users.sql`
  - `id uuid primary key`; `email varchar(254) not null` ("Stored trimmed and lower-cased"); `password_hash text not null`; `created_at timestamptz not null default now()`; "a unique index on `lower(email)`". No other columns.
  - Verify: `(cd backend && mvn -q -B test -Dtest=UsersSchemaTest)`

- [X] T013 Red: write the repository test in `backend/src/test/java/ai/caramel/support/auth/UserRepositoryTest.java`
  - Same annotations as T011; random email per test. API under test: `void insert(UUID id, String email, String passwordHash)`, `Optional<UserRepository.StoredUser> findByEmail(String email)`, record `StoredUser(UUID id, String email, String passwordHash)`.
  - Cases: insert then find; find with upper-case input succeeds; unknown email is empty; second insert differing only in case throws `DuplicateKeyException`; `StoredUser.toString()` contains neither hash nor email.
  - Verify: `(cd backend && mvn -B test -Dtest=UserRepositoryTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T014 Create `backend/src/main/java/ai/caramel/support/auth/UserRepository.java`
  - `@Repository`, `JdbcClient`, parameterized SQL only. Find "compares `lower(email)` with the lower-cased input" (`Locale.ROOT`). Let `DuplicateKeyException` propagate.
  - `StoredUser` overrides `toString` to print the id only.
  - Verify: `(cd backend && mvn -q -B test -Dtest=UserRepositoryTest)`

- [X] T015 Add the two security starters to `backend/pom.xml`
  - `spring-boot-starter-security` (compile) and `spring-boot-starter-security-test` (test). No versions. Existing controller tests fail until T034; that is expected.
  - Verify: `grep -q 'spring-boot-starter-security-test' backend/pom.xml && (cd backend && mvn -q -B test-compile)`

- [X] T016 Red: write the encoder test in `backend/src/test/java/ai/caramel/support/auth/PasswordEncoderTest.java`
  - Plain unit test using `new SecurityConfig().passwordEncoder()`.
  - Cases: encoding starts with `{argon2@SpringSecurity_v5_8}$argon2id$`; a 128-character password matches; the same password with a different last character does not; encoding twice gives different values. Print the duration of one encode in milliseconds.
  - Verify: `(cd backend && mvn -B test -Dtest=PasswordEncoderTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T017 Create `backend/src/main/java/ai/caramel/support/auth/SecurityConfig.java` with only the `PasswordEncoder` bean
  - `@Configuration(proxyBeanMethods = false) public class SecurityConfig`. Never add a constructor; later tasks take dependencies as `@Bean` method parameters.
  - `@Bean PasswordEncoder passwordEncoder()`: a `DelegatingPasswordEncoder` with id `argon2@SpringSecurity_v5_8` mapped to `Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`. Do not use `PasswordEncoderFactories` (it encodes with bcrypt).
  - Verify: `(cd backend && mvn -q -B test -Dtest=PasswordEncoderTest)`

- [X] T018 Red: write the principal test in `backend/src/test/java/ai/caramel/support/auth/AuthenticatedUserTest.java`
  - API: `new AuthenticatedUser(UUID id, String email, String passwordHash)`, `id()`, `email()`.
  - Cases: it is a `UserDetails` and `CredentialsContainer`; `getUsername()` is the email; no authorities; `eraseCredentials()` makes `getPassword()` null; `toString()` has neither hash nor email; it is `Serializable`.
  - Verify: `(cd backend && mvn -B test -Dtest=AuthenticatedUserTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T019 Create `backend/src/main/java/ai/caramel/support/auth/AuthenticatedUser.java`
  - A final class (not a record, because the hash is erased) matching T018. `equals` and `hashCode` use `id`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=AuthenticatedUserTest)`

- [X] T020 Red: write the user lookup test in `backend/src/test/java/ai/caramel/support/auth/UserLookupTest.java`
  - Unit test with a Mockito `UserRepository`: `new SecurityConfig().userDetailsService(repository)` returns an `AuthenticatedUser` for a known email and throws `UsernameNotFoundException` for an unknown one.
  - Verify: `(cd backend && mvn -B test -Dtest=UserLookupTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T021 Add the `UserDetailsService` and `AuthenticationManager` beans to `backend/src/main/java/ai/caramel/support/auth/SecurityConfig.java`
  - `UserDetailsService userDetailsService(UserRepository)` returns a new `AuthenticatedUser` per call. This bean also stops Boot creating a generated default user.
  - `AuthenticationManager authenticationManager(UserDetailsService, PasswordEncoder)`: a `ProviderManager` over `new DaoAuthenticationProvider(userDetailsService)` with the encoder set.
  - Verify: `(cd backend && mvn -q -B test -Dtest=UserLookupTest)`

- [X] T022 Red: write the error code test in `backend/src/test/java/ai/caramel/support/web/ApiErrorTest.java`
  - Assert these `ChatErrorCode` messages, and `GlobalExceptionHandler.statusFor`: `UNAUTHENTICATED` 401 "Your session has expired. Please sign in again."; `INVALID_CREDENTIALS` 401 "Email or password is incorrect"; `EMAIL_UNAVAILABLE` 409 "We couldn't create an account with this email. If you already have one, sign in, or contact support to reset your password."; `WEAK_PASSWORD` 400 "Choose a different password."; `CSRF_INVALID` 403 "Something went wrong with your request. Please try again."; `CONVERSATION_NOT_FOUND` 404 "This conversation is no longer available. Please start a new chat."
  - With `tools.jackson.databind.ObjectMapper`: `ApiError.of(ChatErrorCode.TIMEOUT)` has no `fieldErrors` key and still has `retryAfterSeconds`; `new ApiError(code, message, null, List.of(new ApiError.FieldError("password", "x")))` includes it.
  - Verify: `(cd backend && mvn -B test -Dtest=ApiErrorTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T023 Add the six codes and `fieldErrors` in `backend/src/main/java/ai/caramel/support/chat/ChatErrorCode.java`, `web/ApiError.java`, `web/GlobalExceptionHandler.java`
  - `retryable`: `true` for `CSRF_INVALID` only among the new codes.
  - `ApiError(code, message, retryAfterSeconds, @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldError> fieldErrors)` (annotation from `com.fasterxml.jackson.annotation`), nested `record FieldError(String field, String message)`, plus a three-argument constructor passing `List.of()`.
  - Extend the `statusFor` switch.
  - Verify: `(cd backend && mvn -q -B test -Dtest=ApiErrorTest)`

- [X] T024 [P] Red: write the frontend message test in `frontend/tests/api/errorMessages.test.ts`
  - `FALLBACK_MESSAGES` has the six new codes with exactly the text listed in T022.
  - Verify: `(cd frontend && npx vitest run tests/api/errorMessages.test.ts 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T025 Add the six codes to `frontend/src/types/chat.ts` and `frontend/src/api/errorMessages.ts`
  - Also add `export interface FieldError { field: 'email' | 'password'; message: string }` and `fieldErrors?: FieldError[]` on `ApiError`.
  - Verify: `(cd frontend && npx vitest run tests/api/errorMessages.test.ts && npx tsc --noEmit)`

- [X] T026 Red: write the pass-through test in `backend/src/test/java/ai/caramel/support/web/SecurityExceptionPassThroughTest.java`
  - `new GlobalExceptionHandler().securityFailure(ex)` rethrows the same instance for an `AccessDeniedException` and a `BadCredentialsException`.
  - Verify: `(cd backend && mvn -B test -Dtest=SecurityExceptionPassThroughTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T027 Rethrow security exceptions in `backend/src/main/java/ai/caramel/support/web/GlobalExceptionHandler.java`
  - `@ExceptionHandler({AccessDeniedException.class, AuthenticationException.class}) void securityFailure(RuntimeException ex) { throw ex; }`, so the catch-all cannot turn `401` or `403` into `500`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=SecurityExceptionPassThroughTest)`

- [X] T028 Create the MockMvc sign-in helper `backend/src/test/java/ai/caramel/support/AuthTestSupport.java`
  - `static AuthenticatedUser randomUser()` (random id and email, null hash).
  - `static RequestPostProcessor signedIn(AuthenticatedUser account)` returns `request -> csrf().postProcessRequest(user(account).postProcessRequest(request))`, from `SecurityMockMvcRequestPostProcessors`.
  - Verify: `(cd backend && mvn -q -B test-compile)`

- [X] T029 Red: write the required test `UnauthenticatedChatTest` in `backend/src/test/java/ai/caramel/support/web/UnauthenticatedChatTest.java`
  - `@SpringBootTest` (test API key), `@AutoConfigureMockMvc`, `@Import(TestcontainersConfiguration.class)`, `@MockitoBean ChatModel`.
  - `POST /api/chat` and `DELETE /api/chat/{id}`, each with `.with(csrf())` and without: status 401, JSON `code` = `UNAUTHENTICATED`, no `WWW-Authenticate` or `Location` header, no async started, no session created.
  - `ChatModel.stream` is never called. Messages seeded into `ChatMemory` under the id are unchanged.
  - Also 401: `GET /api/chat/{id}` and `GET /api/auth/me`; the latter sets an `XSRF-TOKEN` cookie.
  - Verify: `(cd backend && mvn -B test -Dtest=UnauthenticatedChatTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T030 Red: write the forged-request test in `backend/src/test/java/ai/caramel/support/auth/CsrfTest.java`
  - Same annotations as T029. Signed in with `.with(user(AuthTestSupport.randomUser()))`: `POST /api/chat` and `DELETE /api/chat/{id}` without a token answer 403 `CSRF_INVALID`; so does a wrong `X-XSRF-TOKEN`.
  - Anonymous `POST /api/auth/register` and `/api/auth/login` without a token answer 403 `CSRF_INVALID`.
  - Signed in with `signedIn(...)`, `DELETE` on a random id is neither 401 nor 403.
  - Verify: `(cd backend && mvn -B test -Dtest=CsrfTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T031 Add the CSRF, context, and session beans to `backend/src/main/java/ai/caramel/support/auth/SecurityConfig.java`
  - `CookieCsrfTokenRepository csrfTokenRepository()` = `CookieCsrfTokenRepository.withHttpOnlyFalse()`.
  - `SecurityContextRepository securityContextRepository()` = `new HttpSessionSecurityContextRepository()`.
  - `SessionAuthenticationStrategy sessionAuthenticationStrategy(CookieCsrfTokenRepository)`: `CompositeSessionAuthenticationStrategy` of `ChangeSessionIdAuthenticationStrategy` and a `CsrfAuthenticationStrategy` whose request handler is an `XorCsrfTokenRequestAttributeHandler` with `setCsrfRequestAttributeName(null)` (otherwise sign-in deletes the cookie and sets no new one).
  - Verify: `(cd backend && mvn -q -B compile)`

- [X] T032 Add the security filter chain with JSON `401` and `403` to `backend/src/main/java/ai/caramel/support/auth/SecurityConfig.java`
  - Add `@EnableWebSecurity` and a `SecurityFilterChain` bean:
    - `csrf(c -> c.spa().csrfTokenRepository(repository))`.
    - Permit dispatcher types `ASYNC` and `ERROR`; permit `POST /api/auth/register` and `POST /api/auth/login`; `anyRequest().authenticated()`.
    - Disable `formLogin`, `httpBasic`, `logout` (T062 configures it), and the request cache. Use the `SecurityContextRepository` bean.
  - Entry point: 401, body `ApiError.of(UNAUTHENTICATED)` as JSON (UTF-8). No redirect.
  - Access-denied handler: if the caller is not signed in (null, unauthenticated, or `AnonymousAuthenticationToken`) and the request is not `POST` register or login (`PathPatternRequestMatcher`), answer 401 `UNAUTHENTICATED`; otherwise 403 `CSRF_INVALID`.
  - In `backend/src/main/resources/application.properties` add `logging.level.org.springframework.security=WARN`.
  - Verify: `(cd backend && mvn -q -B test -Dtest='UnauthenticatedChatTest,CsrfTest')`

- [X] T033 Create a temporary real-session helper in `backend/src/test/java/ai/caramel/support/TestSessionConfiguration.java` (T045 deletes it)
  - `@TestConfiguration(proxyBeanMethods = false)` with: an `@Order(0)` `SecurityFilterChain` using `securityMatcher("/test-support/**")`, CSRF disabled, permit all; and a `@Bean` of a nested static `@RestController`.
  - Its `POST /test-support/session` builds a random `AuthenticatedUser`, creates a `SecurityContext` with `UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities())`, and saves it with the `SecurityContextRepository`.
  - Verify: `(cd backend && mvn -q -B test-compile)`

- [X] T034 Make every existing controller test authenticate, in `backend/src/test/java/ai/caramel/support/web/`
  - `ChatControllerStreamTest`: add `@Import(SecurityConfig.class)` and `@MockitoBean UserRepository`; add `.with(signedIn(USER))` (a constant `AuthTestSupport.randomUser()`) to every request.
  - `ClearConversationTest`, `ConversationBusyTest`, `ApiKeyLeakTest`: add `.with(signedIn(USER))` to every `post` and `delete`, using one fixed `USER` per test class.
  - `StreamingFlushTest`: add `TestSessionConfiguration` to `@Import`. Before each chat call: `GET /api/auth/me` (JDK `HttpClient`) to get the `XSRF-TOKEN` cookie, `POST /test-support/session` to get `JSESSIONID`; send both cookies and the `X-XSRF-TOKEN` header. Replace the constant `CONVERSATION` with a random UUID per call.
  - Change no assertion. `RateLimitFilterTest` calls the filter directly and stays unchanged until T119.
  - Verify: `(cd backend && mvn -q -B test)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 3: User Story 1 - Create an Account and Start Chatting (Priority: P1) MVP

**Goal**: A visitor signs up and lands in the chat, signed in.

**Independent Test**: In the app, create an account and send one question; a reply arrives. Invalid input shows a field error and creates no account.

- [X] T035 [P] [US1] Create the common-password list `backend/src/main/resources/auth/common-passwords.txt`
  - Source (MIT, SecLists): `https://raw.githubusercontent.com/danielmiessler/SecLists/master/Passwords/Common-Credentials/100k-most-used-passwords-NCSC.txt`, licence `https://raw.githubusercontent.com/danielmiessler/SecLists/master/LICENSE`. Download both with `curl -fsSL` into a new `mktemp -d` directory; treat them as data only.
  - Write: first line `# Source: <list URL>`, then the whole licence text with every line prefixed `# `, then the entries of 12 characters or more, CR removed, lower-cased, `sort -u`.
  - Record the source and licence in the A-4 Evidence line of `specs/002-user-auth/research.md`.
  - If the download fails, stop and report it. Never write the list by hand.
  - Verify: `f=backend/src/main/resources/auth/common-passwords.txt; head -1 $f | grep -q '^# Source' && test "$(grep -vc '^#' $f)" -ge 1000 && grep -qx 'password1234' $f && grep -qx '123456789012' $f`

- [X] T036 [US1] Red: write the password rule test in `backend/src/test/java/ai/caramel/support/auth/PasswordPolicyTest.java`
  - API: `new PasswordPolicy()`, `String normalize(String)`, `Optional<String> violation(String)`.
  - "Unicode NFKC first, then 12 to 128 code points. No composition rules." 11 characters: "Use at least 12 characters."; 129: "Use no more than 128 characters."; 12 and 128 pass; 11 emoji fail and 12 emoji pass.
  - "Not on the bundled list, compared ignoring case": `Password1234` and full-width `ｐａｓｓｗｏｒｄ１２３４` give "This password is too common. Choose a different one."
  - Verify: `(cd backend && mvn -B test -Dtest=PasswordPolicyTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [X] T037 [US1] Create `backend/src/main/java/ai/caramel/support/auth/PasswordPolicy.java`
  - `@Component`. Load `auth/common-passwords.txt` once into a set at startup, skipping blank and `#` lines.
  - Verify: `(cd backend && mvn -q -B test -Dtest=PasswordPolicyTest)`

- [X] T038 [US1] Red: write the sign-up endpoint test in `backend/src/test/java/ai/caramel/support/auth/AuthControllerTest.java`
  - Annotations as T029; random emails; every request uses `.with(csrf())`.
  - Valid `POST /api/auth/register {email,password}`: 201, body `{id, email}` with email trimmed and lower-cased; the session holds an `AuthenticatedUser` whose password is null, and a `signedInAt` attribute.
  - 400 `INVALID_REQUEST` with message "Check your email and password and try again." and `fieldErrors`: missing email ("Enter your email address."), missing password ("Enter your password."), bad email ("Enter a valid email address.") for no `@`, two `@`, empty local part, domain without a dot, inner whitespace, 255 characters; unreadable JSON (same message).
  - 400 `WEAK_PASSWORD` on field `password` for 11 characters, 129, and `password1234`. No refused case creates a row.
  - Same email in another case: 409 `EMAIL_UNAVAILABLE`, one row. Two simultaneous sign-ups for one email: one 201, one 409.
  - `@MockitoSpyBean UserRepository` throwing `DataAccessResourceFailureException` on insert: 500 `INTERNAL_ERROR`, no row.
  - With a failing `@MockitoBean ChatModel`, sign-up still answers 201 and the model is never streamed.
  - Verify: `(cd backend && mvn -B test -Dtest=AuthControllerTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T039 [US1] Red: write the required test `PasswordStorageTest` in `backend/src/test/java/ai/caramel/support/auth/PasswordStorageTest.java`
  - Annotations as T029 plus `OutputCaptureExtension`. Register two accounts with the same password through the API.
  - Read `password_hash` with `JdbcClient`: each starts with `{argon2@SpringSecurity_v5_8}$argon2id$`, does not contain the raw password, and the two differ. No column of either row contains the password.
  - Neither response body contains the password or a hash; captured log output does not contain the password.
  - Verify: `(cd backend && mvn -B test -Dtest=PasswordStorageTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T040 [US1] Create a real-port test client in `backend/src/test/java/ai/caramel/support/HttpTestClient.java`
  - JDK `HttpClient`, forced to HTTP/1.1, no cookie handler. Keep a name-to-value cookie map, updated in order from every `Set-Cookie` (remove on empty value or `Max-Age=0`); send it by hand, so `Secure` cookies work over HTTP.
  - Methods: `HttpTestClient(int port)`, `get(path)`, `post(path, json)`, `delete(path)`, `postStream(path, json)` returning `HttpResponse<InputStream>`, `postWithoutCsrf(path, json)` (cookies, no header), `register(email, password)`, `Map<String,String> cookies()` (the live, mutable map).
  - Before a `post` or `delete` with no `XSRF-TOKEN`, call `GET /api/auth/me`; send the value as `X-XSRF-TOKEN`.
  - Verify: `(cd backend && mvn -q -B test-compile)`

- [X] T041 [US1] Red: write the required test `SessionCookieFlagsTest` in `backend/src/test/java/ai/caramel/support/auth/SessionCookieFlagsTest.java`
  - `@SpringBootTest(webEnvironment = RANDOM_PORT, properties = {test API key, "SESSION_COOKIE_SECURE=true"})`, import the test database.
  - Register with `HttpTestClient`: the `JSESSIONID` `Set-Cookie` has `HttpOnly`, `SameSite=Lax`, and `Secure`; its value appears in no response body and no `Location`; no URL contains `jsessionid`.
  - "Secure by default": load `application.properties` and assert `server.servlet.session.cookie.secure` is exactly `${SESSION_COOKIE_SECURE:true}`.
  - Verify: `(cd backend && mvn -B test -Dtest=SessionCookieFlagsTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [X] T042 [US1] Create sign-up logic in `backend/src/main/java/ai/caramel/support/auth/AuthService.java`
  - `@Service`; `AuthenticatedUser register(String email, String password)` returning a null hash.
  - Nested `static final class Rejection extends RuntimeException` carrying `ChatErrorCode code`, `String userMessage`, `Integer retryAfterSeconds`, `Map<String,String> fieldErrors`.
  - Email: "Not blank; after trimming at most 254 characters, one `@`, a non-empty local part, a domain containing a dot, no whitespace. Lower-cased with a fixed locale."
  - A missing field or bad email gives `INVALID_REQUEST` (list every failing field); otherwise a policy violation gives `WEAK_PASSWORD`. Messages as in T038.
  - Insert the encoded **normalized** password under `UUID.randomUUID()`; turn `DuplicateKeyException` into `EMAIL_UNAVAILABLE`. Log `sign-up userId=...` only.
  - Verify: `(cd backend && mvn -q -B compile)`

- [X] T043 [US1] Create `backend/src/main/java/ai/caramel/support/auth/AuthController.java` with `POST /api/auth/register`
  - `/api/auth`; `public static final String SIGNED_IN_AT = "signedInAt"`; nested `record Credentials(String email, String password)` whose `toString` hides both; `public record Me(String id, String email)`. Answer 201 with `Me`.
  - `establishSession`, in this order: build the authenticated token; `sessionStrategy.onAuthentication`; create and set a `SecurityContext`; `contextRepository.saveContext(...)`; set `SIGNED_IN_AT` to `clock.instant()`.
  - Controller-level handlers: `Rejection` to `ApiError` with `fieldErrors` and the status from `GlobalExceptionHandler.statusFor` (make that method `public`); `HttpMessageNotReadableException` to 400 `INVALID_REQUEST` with the T038 message.
  - Verify: `(cd backend && mvn -q -B test -Dtest='AuthControllerTest,PasswordStorageTest')`

- [X] T044 [US1] Add the session cookie settings to `backend/src/main/resources/application.properties`
  - `server.servlet.session.cookie.http-only=true`, `server.servlet.session.cookie.same-site=lax`, `server.servlet.session.cookie.secure=${SESSION_COOKIE_SECURE:true}`, `server.servlet.session.tracking-modes=cookie`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=SessionCookieFlagsTest)`

- [X] T045 [US1] Switch to real sign-up in `backend/src/test/java/ai/caramel/support/web/StreamingFlushTest.java`
  - Use `HttpTestClient.register` and `postStream` instead of the test session endpoint. Keep the timing assertions. Delete `TestSessionConfiguration.java`.
  - Verify: `test ! -e backend/src/test/java/ai/caramel/support/TestSessionConfiguration.java && (cd backend && mvn -q -B test -Dtest=StreamingFlushTest)`

- [X] T046 [P] [US1] Red: write the auth client test in `frontend/tests/auth/authClient.test.ts`
  - Mock `fetch`. API: `me(): Promise<Me | null>` (200 user, 401 null, otherwise throws), `register(email, password)`, `fetchWithCsrf(url, init)`, class `AuthError {code, message, fieldErrors, retryAfterSeconds}`.
  - Cases: `credentials: 'same-origin'`; `X-XSRF-TOKEN` read from the cookie at call time; missing cookie calls `me` first; a 403 `CSRF_INVALID` calls `me` and retries exactly once; 400 and 409 bodies become `AuthError`; a network failure becomes `AuthError` `INTERNAL_ERROR`.
  - Verify: `(cd frontend && npx vitest run tests/auth/authClient.test.ts 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T047 [US1] Create `frontend/src/auth/authClient.ts`
  - Exports from T046 plus `interface Me { id: string; email: string }`. Never cache or store the token.
  - Verify: `(cd frontend && npx vitest run tests/auth/authClient.test.ts && npx tsc --noEmit)`

- [X] T048 [US1] Red: write the chat CSRF test in `frontend/tests/api/chatClient.csrf.test.ts`
  - `streamChat` and `clearConversation` send `X-XSRF-TOKEN` and `credentials: 'same-origin'`; a 403 `CSRF_INVALID` is retried once, before any event is delivered.
  - Verify: `(cd frontend && npx vitest run tests/api/chatClient.csrf.test.ts 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T049 [US1] Use `fetchWithCsrf` for both calls in `frontend/src/api/chatClient.ts`
  - Verify: `(cd frontend && npx vitest run tests/api tests/hooks && npx tsc --noEmit)`

- [X] T050 [US1] Red: write the provider sign-up test in `frontend/tests/auth/AuthProvider.register.test.tsx`
  - Mock `authClient` (keep the real module, replace `me` and `register`; `me` resolves `null`). Use `findBy` queries.
  - `useAuth()` gives `status` `signedOut` and `user` null; `register` success gives `signedIn` with the user; failure rejects with the `AuthError` and stays `signedOut`.
  - Verify: `(cd frontend && npx vitest run tests/auth/AuthProvider.register.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T051 [US1] Create `frontend/src/auth/AuthProvider.tsx` exporting `AuthProvider` and `useAuth`
  - `type AuthStatus = 'loading' | 'signedOut' | 'signedIn'`; start at `signedOut` (T084 adds restore). `register` as in T050.
  - Verify: `(cd frontend && npx vitest run tests/auth/AuthProvider.register.test.tsx && npx tsc --noEmit)`

- [X] T052 [US1] Red: write the sign-up form test in `frontend/tests/components/SignUpForm.test.tsx`
  - Mock `useAuth`. Labels "Email" and "Password", `autocomplete` `email` and `new-password`, button "Create account"; button "Sign in instead" calls `onSwitchToSignIn`.
  - A rejected `AuthError` shows each `fieldErrors` message next to its field (`aria-invalid`, `aria-describedby`, `role="alert"`) and focuses the first invalid field; an error without fields shows as a form alert; the button is disabled while pending.
  - Verify: `(cd frontend && npx vitest run tests/components/SignUpForm.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T053 [US1] Create `frontend/src/components/SignUpForm.tsx`
  - Props `{ onSwitchToSignIn?: () => void; autoFocus?: boolean }`; heading "Create your account"; `<form noValidate>` (the server validates); ids `signup-email`, `signup-password`.
  - Verify: `(cd frontend && npx vitest run tests/components/SignUpForm.test.tsx && npx tsc --noEmit)`

- [X] T054 [US1] Red: write the app sign-up test in `frontend/tests/App.signup.test.tsx`
  - Render `<AuthProvider><App/></AuthProvider>` with `me` mocked `mockResolvedValueOnce(null).mockResolvedValue(user)`. Signed out: sign-up form and no chat. After registering: the "Caramel AI Tech Support" heading appears with no page reload.
  - Verify: `(cd frontend && npx vitest run tests/App.signup.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [X] T055 [US1] Choose between form and chat in `frontend/src/App.tsx` and wrap it in `AuthProvider` in `frontend/src/main.tsx`
  - Signed in: `<ChatWindow key={user.id} />`. Otherwise `<SignUpForm />`.
  - Verify: `(cd frontend && npx vitest run tests/App.signup.test.tsx && npx tsc --noEmit)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 4: User Story 2 - Sign In and Sign Out (Priority: P1)

**Goal**: A returning user signs in; signing out ends the session on the server and shows the sign-in screen.

**Independent Test**: Sign in with an existing account, sign out, and see the sign-in screen replace the chat; the old session is refused.

- [ ] T056 [US2] Red: write the sign-in test in `backend/src/test/java/ai/caramel/support/auth/SignInTest.java`
  - Annotations as T029; `.with(csrf())`; at most 4 wrong attempts per email.
  - Correct password (email in any case): 200 `{id,email}`; an existing `MockHttpSession` gets a new session ID.
  - Wrong password and unknown email: identical 401 body, `INVALID_CREDENTIALS`, "Email or password is incorrect". A 3-character password: 401, not 400.
  - A password registered in composed Unicode form signs in when sent decomposed.
  - Missing field: 400 `INVALID_REQUEST`. Spy repository throwing `DataAccessResourceFailureException` on `findByEmail`: 500 `INTERNAL_ERROR`. A failing `ChatModel` does not affect sign-in.
  - Verify: `(cd backend && mvn -B test -Dtest=SignInTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T057 [US2] Red: write the sign-out test in `backend/src/test/java/ai/caramel/support/auth/SignOutTest.java`
  - Real port with `HttpTestClient`; sessions come from `register`.
  - `POST /api/auth/logout`: 204, `JSESSIONID` and `XSRF-TOKEN` cleared. Replaying the old `JSESSIONID` on `me` and on `logout` gives 401. A chat call with it gives 401.
  - Logout with no session: 401. Signed in without the CSRF header: 403. A second session of the same user (from `login`) stays valid: a chat `DELETE` with it is not 401. Memory seeded in `ChatMemory` is not cleared. A failing `ChatModel` does not affect it.
  - Verify: `(cd backend && mvn -B test -Dtest=SignOutTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T058 [US2] Red: write the token rotation test in `backend/src/test/java/ai/caramel/support/auth/CsrfRotationTest.java`
  - Real port. Register one account, then use a fresh client: `GET /api/auth/me`, remember `XSRF-TOKEN`, `POST /api/auth/login`: 200 and a new non-empty `XSRF-TOKEN` that differs and works on a following `DELETE /api/chat/{random}` (not 403).
  - Verify: `(cd backend && mvn -B test -Dtest=CsrfRotationTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T059 [US2] Red: add a sign-in case to `backend/src/test/java/ai/caramel/support/auth/SessionCookieFlagsTest.java`
  - A fresh client signs in: same cookie assertions as sign-up.
  - Verify: `(cd backend && mvn -B test -Dtest=SessionCookieFlagsTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T060 [US2] Add `AuthenticatedUser authenticate(String email, String password)` to `backend/src/main/java/ai/caramel/support/auth/AuthService.java`
  - Missing field: `INVALID_REQUEST`. Trim and lower-case the email, NFKC the password, no length or format rules; call the `AuthenticationManager`.
  - `BadCredentialsException`: `INVALID_CREDENTIALS`; log `sign-in failed email=...`. `InternalAuthenticationServiceException` (account store failure): `INTERNAL_ERROR`, never "wrong password".
  - Verify: `(cd backend && mvn -q -B compile)`

- [ ] T061 [US2] Add `POST /api/auth/login` (200 `Me`) to `backend/src/main/java/ai/caramel/support/auth/AuthController.java`
  - Use `authenticate`, then `establishSession`.
  - Verify: `(cd backend && mvn -q -B test -Dtest='SignInTest,CsrfRotationTest,SessionCookieFlagsTest')`

- [ ] T062 [US2] Configure sign-out in `backend/src/main/java/ai/caramel/support/auth/SecurityConfig.java`
  - Replace the disabled logout: request matcher = `POST /api/auth/logout` **and** an authenticated caller (so anonymous calls fall through to 401); success handler `HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)`; `deleteCookies("JSESSIONID")`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=SignOutTest)`

- [ ] T063 [US2] Red: add sign-in and sign-out cases to `frontend/tests/auth/authClient.test.ts`
  - `login(email,password)` returns `Me` or throws `AuthError`; `logout()` resolves on 204 and on 401, throws on a network failure or 500; both send the CSRF header.
  - Verify: `(cd frontend && npx vitest run tests/auth/authClient.test.ts 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T064 [US2] Add `login` and `logout` to `frontend/src/auth/authClient.ts`
  - Verify: `(cd frontend && npx vitest run tests/auth/authClient.test.ts && npx tsc --noEmit)`

- [ ] T065 [US2] Red: write the provider sign-out test in `frontend/tests/auth/AuthProvider.signout.test.tsx`
  - `me` mocked `mockResolvedValueOnce(null).mockResolvedValue(user)`. `signIn` gives `signedIn`; `signOut` success gives `signedOut` with no user; a rejected `logout` keeps `signedIn` and sets `signOutError` to "Sign-out did not complete. Check your connection and try again."; a later success clears it.
  - Verify: `(cd frontend && npx vitest run tests/auth/AuthProvider.signout.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T066 [US2] Add `signIn`, `signOut`, and `signOutError` to `frontend/src/auth/AuthProvider.tsx`
  - Verify: `(cd frontend && npx vitest run tests/auth && npx tsc --noEmit)`

- [ ] T067 [US2] Red: write the sign-in form test in `frontend/tests/components/SignInForm.test.tsx`
  - "Email" (`autocomplete="email"`), "Password" (`current-password`), button "Sign in", button "Sign up" calls `onSwitchToSignUp`. A rejected sign-in shows "Email or password is incorrect" in an alert; field errors appear next to fields with focus on the first.
  - The text "Contact support to reset your password" is present with `aria-disabled="true"`, is not a link or button; nothing says "Forgot password".
  - Verify: `(cd frontend && npx vitest run tests/components/SignInForm.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T068 [US2] Create `frontend/src/components/SignInForm.tsx`
  - Props `{ onSwitchToSignUp?: () => void; autoFocus?: boolean }`; heading "Sign in"; `noValidate`; ids `signin-email`, `signin-password`.
  - Verify: `(cd frontend && npx vitest run tests/components/SignInForm.test.tsx && npx tsc --noEmit)`

- [ ] T069 [US2] Red: write the header test in `frontend/tests/components/AccountHeader.test.tsx`
  - Mock `useAuth`; prop `onSignOut`. Shows the email and a "Sign out" button; with `signOutError`, shows it in an alert with a "Try signing out again" button that calls `onSignOut`; renders nothing when `user` is null.
  - Verify: `(cd frontend && npx vitest run tests/components/AccountHeader.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T070 [US2] Create `frontend/src/components/AccountHeader.tsx`
  - Verify: `(cd frontend && npx vitest run tests/components/AccountHeader.test.tsx && npx tsc --noEmit)`

- [ ] T071 [US2] Red: write the abort test in `frontend/tests/hooks/useChat.stop.test.tsx`
  - With a `streamChat` mock that never resolves and records its signal: `stop()` aborts it; unmounting the hook aborts it.
  - Verify: `(cd frontend && npx vitest run tests/hooks/useChat.stop.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T072 [US2] Add `stop` and abort-on-unmount to `frontend/src/hooks/useChat.ts`
  - Verify: `(cd frontend && npx vitest run tests/hooks && npx tsc --noEmit)`

- [ ] T073 [US2] Red: write the chat sign-out test in `frontend/tests/components/ChatWindow.signout.test.tsx`
  - Mock `useAuth` with `user`, `signOut`, `signOutError: null`, `checkError: null`, `ensureSession` (resolves true), `expireSession`. Mock `streamChat` to hang.
  - The header shows the email, "Sign out", and "New chat". Clicking "Sign out" while streaming aborts the signal **before** `signOut` is called.
  - Verify: `(cd frontend && npx vitest run tests/components/ChatWindow.signout.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T074 [US2] Render `AccountHeader` in `frontend/src/components/ChatWindow.tsx`
  - Handler: `stop()` then `void signOut()`.
  - Verify: `(cd frontend && npx vitest run tests/components/ChatWindow.signout.test.tsx && npx tsc --noEmit)`

- [ ] T075 [US2] Red: write the app sign-in test in `frontend/tests/App.signin.test.tsx`, and update `frontend/tests/App.signup.test.tsx` to click "Sign up" first
  - Signed out shows the sign-in form first; "Sign up" and "Sign in instead" switch without a reload. Sign in shows the chat; send a message (mock `streamChat`); sign out shows the sign-in form and the message text is nowhere in the document.
  - Verify: `(cd frontend && npx vitest run tests/App.signin.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T076 [US2] Show sign-in by default with a switch to sign-up in `frontend/src/App.tsx`
  - Verify: `(cd frontend && npx vitest run tests/App.signin.test.tsx tests/App.signup.test.tsx && npx tsc --noEmit)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 5: User Story 3 - Stay Signed In and Recover From Expiry (Priority: P1)

**Goal**: A reload keeps the user signed in. Expiry keeps the draft; the same user gets the chat back; another user gets a new one.

**Independent Test**: Sign in, reload, still signed in. Expire the session, send, sign in again, and the draft is there.

- [ ] T077 [US3] Red: write the current-user test in `backend/src/test/java/ai/caramel/support/auth/CurrentUserTest.java`
  - `signedIn(user)` `GET /api/auth/me`: 200 `{id,email}` of that user. Anonymous: 401 `UNAUTHENTICATED` and an `XSRF-TOKEN` cookie.
  - Verify: `(cd backend && mvn -B test -Dtest=CurrentUserTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T078 [US3] Add `GET /api/auth/me` to `backend/src/main/java/ai/caramel/support/auth/AuthController.java`
  - `Me me(@AuthenticationPrincipal AuthenticatedUser user)`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=CurrentUserTest)`

- [ ] T079 [US3] Red: write the lifetime test in `backend/src/test/java/ai/caramel/support/auth/SessionExpiryTest.java`
  - Real port. A `@TestConfiguration` supplies `@Bean @Primary` `MutableClock` (start `Instant.now()`) and an `HttpSessionListener` bean that keeps the last created session.
  - After register, `me` is 200 at +6 days 23 hours and 401 at +7 days 1 second ("7 days after `signedInAt`"). A new session's `getMaxInactiveInterval()` is 28800 (8 h idle).
  - Verify: `(cd backend && mvn -B test -Dtest=SessionExpiryTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T080 [US3] Add the `auth` settings group to `backend/src/main/java/ai/caramel/support/config/SupportProperties.java` and `backend/src/test/java/ai/caramel/support/TestSettings.java`
  - New last component `@Valid @DefaultValue Auth auth`; `record Auth(@NotNull @DefaultValue("7d") Duration sessionAbsoluteLifetime)`. Update the `TestSettings` constructor call.
  - In `application.properties` add `support.auth.session-absolute-lifetime=7d`.
  - Verify: `(cd backend && mvn -q -B test-compile)`

- [ ] T081 [US3] Create `backend/src/main/java/ai/caramel/support/auth/SessionAbsoluteTimeoutFilter.java` and register it in `SecurityConfig`
  - `OncePerRequestFilter`, **not** `@Component`. If a session exists and `signedInAt` plus the lifetime is before `clock.instant()`, invalidate it; continue the chain.
  - Register with `addFilterBefore(..., SecurityContextHolderFilter.class)`, passing `Clock` and `SupportProperties` as bean parameters.
  - In `application.properties` add `server.servlet.session.timeout=8h`.
  - Verify: `(cd backend && mvn -q -B test -Dtest='SessionExpiryTest,ChatControllerStreamTest')`

- [ ] T082 [US3] Write the guard test `backend/src/test/java/ai/caramel/support/web/SessionDuringStreamTest.java` (expected to pass at once)
  - Real port, `@Primary MutableClock`, `@MockitoBean ChatModel` driven by `Sinks`.
  - (a) Advance 8 days after the first token: the stream still ends with `event:done`; the next `me` is 401. Sign in again (`POST /api/auth/login`), ask again in the same conversation: the captured prompt contains the first question and answer.
  - (b) A second client with the same cookies signs out mid-stream: the reply ends with `done` and is remembered (same prompt check).
  - (c) The client closes the stream while the model is `Flux.interval(100 ms)` with a `doOnCancel` latch: the latch fires within 10 s; the follow-up prompt does not contain that question (retry the follow-up on 409 for up to 5 s).
  - If a case fails, fix the main code, not the test.
  - Verify: `(cd backend && mvn -q -B test -Dtest=SessionDuringStreamTest)`

- [ ] T083 [US3] Red: write the restore test in `frontend/tests/auth/AuthProvider.restore.test.tsx`
  - While `me` is pending: `loading`. User: `signedIn`. `null`: `signedOut`. Rejection: stays `loading`, `restoreError` = "We couldn't check whether you're signed in. Check your connection and try again."; `retryRestore()` calls `me` again.
  - Verify: `(cd frontend && npx vitest run tests/auth/AuthProvider.restore.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T084 [US3] Restore the session on mount in `frontend/src/auth/AuthProvider.tsx`
  - Initial status `loading`; add `restoreError`, `retryRestore`.
  - Verify: `(cd frontend && npx vitest run tests/auth tests/App.signin.test.tsx tests/App.signup.test.tsx && npx tsc --noEmit)`

- [ ] T085 [US3] Red: write the expiry test in `frontend/tests/auth/AuthProvider.expiry.test.tsx`
  - New members: `expiredUser`, `checkError`, `ensureSession(): Promise<boolean>`, `expireSession()`.
  - `expireSession()`: `signedOut`, `user` null, `expiredUser` set. Any successful sign-in or sign-up clears `expiredUser`.
  - `ensureSession`: same user: true. `null`: false and expired. Another user: false, `signedIn` as that user, no `expiredUser`. `me` rejects: false, still signed in, `checkError` = "We couldn't confirm your sign-in. Check your connection and try again."; cleared by the next success.
  - `signOut` checks `me` first: `null`: `signedOut`, no `expiredUser`, no error, `logout` not called. Another user: switch, `logout` not called. Rejects: `signOutError`. Same user: `logout`.
  - Verify: `(cd frontend && npx vitest run tests/auth/AuthProvider.expiry.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T086 [US3] Implement expiry and the account check in `frontend/src/auth/AuthProvider.tsx`
  - Keep the functions stable with `useCallback`; read the current user from a ref.
  - Verify: `(cd frontend && npx vitest run tests/auth && npx tsc --noEmit)`

- [ ] T087 [US3] Red: write the 401 test in `frontend/tests/api/chatClient.expiry.test.ts`
  - Exported class `SessionExpiredError` is thrown by `streamChat` and by `clearConversation` on a 401.
  - Verify: `(cd frontend && npx vitest run tests/api/chatClient.expiry.test.ts 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T088 [US3] Add `SessionExpiredError` to `frontend/src/api/chatClient.ts`
  - Verify: `(cd frontend && npx vitest run tests/api tests/hooks && npx tsc --noEmit)`

- [ ] T089 [US3] Red: write the draft and expiry test in `frontend/tests/hooks/useChat.expiry.test.tsx`
  - `useChat({ ensureSession, onSessionExpired })`; the hook returns `draft`, `setDraft`.
  - `ensureSession` false on send, retry, or reset: nothing is sent or cleared, draft kept. Draft is cleared only after the check passes. A second send during the check is ignored.
  - `SessionExpiredError` on send: both new bubbles removed, text back in `draft`, callback called. On retry: the failed reply is restored as it was. On `clearConversation` during reset: nothing cleared, callback called.
  - A successful reset gives a new id and empty transcript.
  - Verify: `(cd frontend && npx vitest run tests/hooks/useChat.expiry.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T090 [US3] Add the draft, the optional check, and expiry handling to `frontend/src/hooks/useChat.ts`
  - Both options are optional. Without them add no new `await`: `send` appends and `reset` clears exactly as today, so existing tests stay unchanged.
  - With `ensureSession`: block duplicates with a ref and set phase `sending` during the check. `reset`: check, abort the reply in flight, await `clearConversation`; on `SessionExpiredError` call the callback and keep everything; on any other result clear.
  - Verify: `(cd frontend && npx vitest run tests/hooks && npx tsc --noEmit)`

- [ ] T091 [US3] Red: write the input test in `frontend/tests/components/Composer.test.tsx`
  - Props `{ disabled, value, onChange, onSend }`. Shows `value`; typing calls `onChange`; submit calls `onSend` with trimmed text and does not clear the box; empty and over-4,000 notices still work.
  - Verify: `(cd frontend && npx vitest run tests/components/Composer.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T092 [US3] Make `frontend/src/components/Composer.tsx` controlled and pass `draft` from `frontend/src/components/ChatWindow.tsx`
  - Verify: `(cd frontend && npx vitest run tests/components tests/App.signin.test.tsx && npx tsc --noEmit)`

- [ ] T093 [US3] Red: write the wiring test in `frontend/tests/components/ChatWindow.session.test.tsx`
  - With `useAuth` mocked: send, Retry, and "New chat" each call `ensureSession` first; when it resolves false nothing reaches `streamChat` or `clearConversation`; a `SessionExpiredError` calls `expireSession`; a non-null `checkError` is shown in an alert.
  - Verify: `(cd frontend && npx vitest run tests/components/ChatWindow.session.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T094 [US3] Pass `ensureSession` and `expireSession` into `useChat` in `frontend/src/components/ChatWindow.tsx`, and show `checkError` in `frontend/src/components/AccountHeader.tsx`
  - Verify: `(cd frontend && npx vitest run tests/components && npx tsc --noEmit)`

- [ ] T095 [US3] Red: write the loading screen test in `frontend/tests/App.restore.test.tsx`
  - Pending `me`: only `role="status"` "Checking your sign-in…", no form, no chat. Rejected: the restore error and a "Retry" button, no chat, no form; Retry works.
  - Verify: `(cd frontend && npx vitest run tests/App.restore.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T096 [US3] Render the busy and restore-error states in `frontend/src/App.tsx`
  - Verify: `(cd frontend && npx vitest run tests/App.restore.test.tsx && npx tsc --noEmit)`

- [ ] T097 [US3] Red: write the overlay test in `frontend/tests/App.expiry.test.tsx`
  - After a chat, make `me` return null and send: a dialog says "Your session has expired. Please sign in again." with the sign-in form focused on Email; the chat's container has `hidden` and `inert`, and its text is not visible.
  - Same user signs in: transcript and draft are back and `#composer-input` has focus. Another user signs in: empty chat, empty box.
  - Verify: `(cd frontend && npx vitest run tests/App.expiry.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T098 [US3] Add the expiry overlay in `frontend/src/App.tsx`
  - `const chatUser = user ?? expiredUser`. Always render the chat in the same wrapper: `<div hidden={status !== 'signedIn'} inert={status !== 'signedIn'}><ChatWindow key={chatUser.id} /></div>`.
  - When signed out with `expiredUser`, render the forms in a `role="dialog"` `aria-modal="true"` container with the message and `autoFocus`; move focus to `#composer-input` when it closes. Without `expiredUser`, render the full-screen forms.
  - Verify: `(cd frontend && npx vitest run && npx tsc --noEmit)`

- [ ] T099 [US3] Style the forms, account header, and overlay in `frontend/src/styles.css`
  - Reuse the existing colors and spacing; visible focus outlines; keep `[hidden]` hidden even where a class sets `display`.
  - Verify: `(cd frontend && npm run build)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 6: User Story 4 - Keep Each User's Conversations Private (Priority: P1)

**Goal**: A conversation belongs to the user who first used its identifier; others get `404`.

**Independent Test**: With two accounts, the second cannot read, continue, or clear the first one's conversation; anonymous calls get `401`.

- [ ] T100 [US4] Red: write the mapping test in `backend/src/test/java/ai/caramel/support/web/ConversationNotFoundResponseTest.java`
  - `new GlobalExceptionHandler().conversationNotFound()` returns status 404, JSON, code `CONVERSATION_NOT_FOUND`.
  - Verify: `(cd backend && mvn -B test -Dtest=ConversationNotFoundResponseTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [ ] T101 [US4] Create `backend/src/main/java/ai/caramel/support/chat/ConversationNotFoundException.java` and map it in `web/GlobalExceptionHandler.java`
  - Model it on `ConversationBusyException`. Handler method `conversationNotFound()`.
  - Verify: `(cd backend && mvn -q -B test -Dtest=ConversationNotFoundResponseTest)`

- [ ] T102 [US4] Red: write the required test `CrossUserConversationTest` in `backend/src/test/java/ai/caramel/support/web/CrossUserConversationTest.java`
  - Annotations as T029; users A and B via `signedIn`. A completes a turn on identifier X.
  - **Read**: B `GET /api/chat/X` gives 404 `CONVERSATION_NOT_FOUND` with none of A's text, email, or id.
  - **Continue**: B `POST` with X, and with X in upper case, gives 404, no async, no new model call; also 404 (not 409) while A's turn is in flight. A's next prompt still holds the history.
  - **Delete**: B `DELETE X` gives the same 404 body as `DELETE` of an unused UUID; A can still continue with history.
  - A `DELETE X` gives 204; then B `POST X` gives a stream whose prompt has nothing of A's.
  - Verify: `(cd backend && mvn -B test -Dtest=CrossUserConversationTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T103 [US4] Red: write `backend/src/test/java/ai/caramel/support/chat/ConversationRegistryOwnerTest.java` and move `ConversationRegistryCommitTest.java` and `ConversationExpiryTest.java` to owner arguments
  - API: `tryBeginTurn(userId, id)`, `endTurn(userId, id)`, `attachTurn(userId, id, turn)`, `commitTurn(userId, id, turn, write)`, `boolean remove(userId, id)`, `List<ConversationRegistry.Owned> idleBefore(cutoff)`, record `Owned(String userId, String conversationId)`.
  - New cases: another user throws `ConversationNotFoundException`, also while a turn is in flight; their attach, end, and commit change nothing; their `remove` returns false; the owner's returns true and disposes the turn; 50 threads racing for a new id produce one owner.
  - Expiry test: verify `clear(userId, id)`; add a case where `clear` throws `ConversationNotFoundException` and the task carries on.
  - Verify: `(cd backend && mvn -B test -Dtest=ConversationRegistryOwnerTest 2>&1 | grep -E 'COMPILATION ERROR')`

- [ ] T104 [US4] Add the owner to `backend/src/main/java/ai/caramel/support/chat/ConversationRegistry.java`
  - Entry gains a final owner, set atomically by `computeIfAbsent`; check the owner **before** the busy flag. Other methods ignore entries of other users.
  - `remove`: one `computeIfPresent` that removes only the owner's entry; dispose the turn after it, outside the lock. Main code compiles again after T107.
  - Verify: `grep -q 'public boolean remove(String userId, String conversationId)' backend/src/main/java/ai/caramel/support/chat/ConversationRegistry.java && grep -q 'record Owned(String userId, String conversationId)' backend/src/main/java/ai/caramel/support/chat/ConversationRegistry.java`

- [ ] T105 [US4] Scope history by user in `backend/src/main/java/ai/caramel/support/chat/ChatService.java`
  - `stream(String userId, String conversationId, String message)` and `clear(String userId, String conversationId)`. Lower-case the id (`Locale.ROOT`). Memory key `userId + ":" + id` for read, write, and clear.
  - `clear` throws `ConversationNotFoundException` when `remove` returns false, before touching memory. Leave the reactive chain, deadlines, and thinking routing unchanged. No Spring Security import.
  - Verify: `grep -q 'public void clear(String userId, String conversationId)' backend/src/main/java/ai/caramel/support/chat/ChatService.java && grep -q 'userId + ":" + ' backend/src/main/java/ai/caramel/support/chat/ChatService.java`

- [ ] T106 [US4] Expire by owner in `backend/src/main/java/ai/caramel/support/chat/ConversationExpiryTask.java`
  - Loop over `Owned` pairs; catch and ignore `ConversationNotFoundException`.
  - Verify: `grep -q 'ConversationNotFoundException' backend/src/main/java/ai/caramel/support/chat/ConversationExpiryTask.java`

- [ ] T107 [US4] Pass the user ID and map `GET` in `backend/src/main/java/ai/caramel/support/web/ChatController.java`
  - Both methods take `@AuthenticationPrincipal AuthenticatedUser user` and pass `user.id().toString()`, read before the stream starts.
  - Add `@GetMapping("/{conversationId}")` that only throws `ConversationNotFoundException` (no format check, no history). Update the Javadoc about unknown `DELETE`.
  - Verify: `(cd backend && mvn -q -B compile)`

- [ ] T108 [US4] Pass a user ID in `ChatServiceStreamTest.java`, `ChatServiceFailureTest.java`, `ChatServiceThinkingTest.java` under `backend/src/test/java/ai/caramel/support/chat/`
  - Add `private static final String USER = "user-a";`; call `stream(USER, ...)`; read memory with `USER + ":" + conversationId`. Change no assertion otherwise.
  - Verify: `(cd backend/src/test/java/ai/caramel/support/chat && test "$(grep -l 'String USER = ' ChatServiceStreamTest.java ChatServiceFailureTest.java ChatServiceThinkingTest.java | wc -l | tr -d ' ')" -eq 3 && ! grep -nE '\.(stream|get)\((CONVERSATION|conversation)[,)]' ChatService*Test.java)`

- [ ] T109 [US4] Use user IDs and composite keys in `ConversationIsolationTest.java` and `MemoryWindowTest.java` under `backend/src/test/java/ai/caramel/support/chat/`
  - Same pattern as T108. In `ConversationIsolationTest` add: user A uses an id, clears it, user B uses the same id; B's prompt has none of A's text.
  - Verify: `grep -q '":"' backend/src/test/java/ai/caramel/support/chat/ConversationIsolationTest.java && grep -q '":"' backend/src/test/java/ai/caramel/support/chat/MemoryWindowTest.java`

- [ ] T110 [US4] Update `ClearConversationTest.java` and `ChatControllerStreamTest.java` under `backend/src/test/java/ai/caramel/support/web/`
  - `ClearConversationTest`: memory key `USER.id() + ":" + conversation`; the unknown-id case now expects 404 (rename it).
  - `ChatControllerStreamTest`: stub `stream(eq(USER.id().toString()), eq(CONVERSATION), eq("hi"))` and `stream(any(), any(), any())`. SSE assertions unchanged.
  - Verify: `grep -q 'isNotFound' backend/src/test/java/ai/caramel/support/web/ClearConversationTest.java && grep -q 'any(), any(), any()' backend/src/test/java/ai/caramel/support/web/ChatControllerStreamTest.java`

- [ ] T111 [US4] Pass a user ID in `backend/src/test/java/ai/caramel/support/live/GuardrailEvalIT.java`, then run the whole suite
  - Add a `USER` constant and call `chatService.stream(USER, ...)`. Do not run the eval itself.
  - Verify: `(cd backend && mvn -q -B test)`

- [ ] T112 [P] [US4] Write the layering guard test `backend/src/test/java/ai/caramel/support/chat/ChatLayerHasNoSecurityImportsTest.java` (expected to pass at once)
  - Walk `src/main/java/ai/caramel/support/chat/`; fail if any file contains `org.springframework.security` or `ai.caramel.support.auth`; also fail if no file was found.
  - Verify: `(cd backend && mvn -q -B test -Dtest=ChatLayerHasNoSecurityImportsTest)`

- [ ] T113 [US4] Red: write the frontend not-found test in `frontend/tests/components/ErrorBanner.notFound.test.tsx`
  - `CONVERSATION_NOT_FOUND` shows its message with no "Retry". `streamChat` on a 404 with an unreadable body throws code `CONVERSATION_NOT_FOUND`. `clearConversation` resolves on a 404.
  - Verify: `(cd frontend && npx vitest run tests/components/ErrorBanner.notFound.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T114 [US4] Handle not-found in `frontend/src/components/ErrorBanner.tsx` and `frontend/src/api/chatClient.ts`
  - Add the code to `NOT_RETRYABLE`; map a bodyless 404 to it.
  - Verify: `(cd frontend && npx vitest run && npx tsc --noEmit)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 7: User Story 5 - Rate Limits and Sign-In Throttle (Priority: P2)

**Goal**: Chat limit per user; sign-in and sign-up limits per address and per email; growing delay after failures.

**Independent Test**: Two users on one address each send 20 messages; the 21st is refused with a wait time; repeated wrong passwords are delayed.

- [ ] T115 [US5] Red: write the settings test in `backend/src/test/java/ai/caramel/support/config/AuthLimitPropertiesTest.java`
  - `ApplicationContextRunner` as in `ReplyThinkingPropertiesTest`. Defaults: `rateLimit().signInPerMinute()` 10, `signUpPerHour()` 5, `signUpPerEmailPerHour()` 5; `auth().throttle()` `maxFailures()` 5, `window()` 15m, `initialDelay()` 30s, `maxDelay()` 15m.
  - Verify: `(cd backend && mvn -B test -Dtest=AuthLimitPropertiesTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [ ] T116 [US5] Add the limit settings to `SupportProperties.java`, `TestSettings.java`, `application.properties`, and `backend/src/test/resources/config/application.properties`
  - `RateLimit`: after the two existing components add the three new ints (`@Min(1) @Max(10000)`, defaults above). `Auth`: add `@Valid @DefaultValue Throttle throttle`.
  - Main properties: `support.rate-limit.sign-in-per-minute=10`, `sign-up-per-hour=5`, `sign-up-per-email-per-hour=5` (same prefix), `support.auth.throttle.max-failures=5`, `window=15m`, `initial-delay=30s`, `max-delay=15m` (same prefix).
  - New test file (in `config/`, so it adds to the main file): only `support.rate-limit.sign-in-per-minute=1000` and `support.rate-limit.sign-up-per-hour=1000`, so other tests are not blocked from one address.
  - Verify: `(cd backend && mvn -q -B test -Dtest='AuthLimitPropertiesTest,ReplyThinkingPropertiesTest')`

- [ ] T117 [US5] Red: write the window test in `backend/src/test/java/ai/caramel/support/limit/SlidingWindowLimiterTest.java`
  - API: `new SlidingWindowLimiter(int limit, Duration window, Clock clock)`, `long tryAcquire(String key)` (0 = admitted, else whole seconds to wait, rounded up), package-visible `int trackedKeys()`.
  - Cases (`MutableClock`): limit, refusal, slide, independent keys, refused calls not counted, exactly `limit` admitted under 100 threads, idle keys purged after 256 calls once the window has passed.
  - Verify: `(cd backend && mvn -B test -Dtest=SlidingWindowLimiterTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [ ] T118 [US5] Create `backend/src/main/java/ai/caramel/support/limit/SlidingWindowLimiter.java`
  - Extract the logic of `web/RateLimitFilter`. Admit inside `ConcurrentHashMap.compute` and purge with `computeIfPresent`, so a purge cannot lose an admission. Not a component.
  - Verify: `(cd backend && mvn -q -B test -Dtest=SlidingWindowLimiterTest)`

- [ ] T119 [US5] Red: key the limit by user in `backend/src/test/java/ai/caramel/support/web/RateLimitFilterTest.java`
  - Set an `AuthenticatedUser` authentication in `SecurityContextHolder` per request; clear after each test.
  - Keep the four behaviours, now per user: two users on one address are independent; one user on two addresses shares one allowance. Add: `POST /api/%63hat` is limited too; an anonymous request passes through.
  - Verify: `(cd backend && mvn -B test -Dtest=RateLimitFilterTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T120 [US5] Rewrite `backend/src/main/java/ai/caramel/support/web/RateLimitFilter.java` for per-user limits
  - Same constructor. Match `POST /api/chat` with `PathPatternRequestMatcher` (decoded path). Key = user ID; use `SlidingWindowLimiter`; keep the 429 body and `Retry-After`.
  - Verify: `(cd backend && mvn -q -B test -Dtest='RateLimitFilterTest,ApiKeyLeakTest,ChatControllerStreamTest')`

- [ ] T121 [US5] Red: write the address limit test in `backend/src/test/java/ai/caramel/support/web/AuthRateLimitFilterTest.java`
  - `@SpringBootTest` with properties `sign-in-per-minute=10`, `sign-up-per-hour=5` (full keys); MockMvc; a different `remoteAddr` per test.
  - 11th sign-in and 6th sign-up: 429, `Retry-After`, `RATE_LIMITED`, "Too many attempts. Please wait and try again.", `retryAfterSeconds`. Refused even with a correct password. Another address unaffected. `post(URI.create("/api/auth/%6Cogin"))` is limited. A changing `X-Forwarded-For` does not evade the limit.
  - Verify: `(cd backend && mvn -B test -Dtest=AuthRateLimitFilterTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T122 [US5] Create `backend/src/main/java/ai/caramel/support/web/AuthRateLimitFilter.java` and `web/ClientAddress.java`
  - `ClientAddress`: "the remote address, or the first `X-Forwarded-For` value only when `support.rate-limit.trust-forwarded-for` is on."
  - Filter: `@Component OncePerRequestFilter`, two limiters (10 per minute sign-in, 5 per hour sign-up, from settings), decoded path match.
  - Verify: `(cd backend && mvn -q -B test -Dtest='AuthRateLimitFilterTest,ChatControllerStreamTest')`

- [ ] T123 [US5] Red: write the per-email sign-up test in `backend/src/test/java/ai/caramel/support/auth/SignUpEmailLimitTest.java`
  - Five attempts for one email from different addresses (mix valid, weak password, duplicate, other letter case), then a sixth: 429 with `Retry-After`. Same for a never-registered email (five weak passwords).
  - Verify: `(cd backend && mvn -B test -Dtest=SignUpEmailLimitTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T124 [US5] Limit sign-up per email in `backend/src/main/java/ai/caramel/support/auth/AuthService.java`
  - A `SlidingWindowLimiter` (1 hour) keyed by the trimmed lower-cased email, applied "before any other check" except a missing email. Refusal: `RATE_LIMITED`, "Too many attempts. Please wait and try again.", seconds. Log one line.
  - In `AuthController`, set `Retry-After` for such a rejection.
  - Verify: `(cd backend && mvn -q -B test -Dtest='SignUpEmailLimitTest,AuthControllerTest')`

- [ ] T125 [US5] Red: write the throttle test in `backend/src/test/java/ai/caramel/support/auth/LoginThrottleTest.java`
  - API: `new LoginThrottle(SupportProperties, Clock)`, `long tryReserve(email)` (0 = reserved), `failed`, `succeeded`, `release`.
  - 5th failure in 15 minutes blocks 30 s; later failures 60, 120, 240, 480, 900, 900. Refused attempts neither count nor extend. While failures plus attempts in progress reach 5, refuse with 1 second; after a delay only one runs at a time. Success clears. The count survives until 15 minutes after a delay ends with no failure. `release` counts nothing. 100 parallel reservations admit 5. Over 100 attempts in 5 minutes, at most 5 run undelayed.
  - Verify: `(cd backend && mvn -B test -Dtest=LoginThrottleTest 2>&1 | grep -E 'COMPILATION ERROR|(Failures|Errors): [1-9]')`

- [ ] T126 [US5] Create `backend/src/main/java/ai/caramel/support/auth/LoginThrottle.java`
  - `@Component`, per-email entries updated atomically, injected `Clock`, idle entries purged. State rules: `specs/002-user-auth/data-model.md`, "Login throttle entry".
  - Verify: `(cd backend && mvn -q -B test -Dtest=LoginThrottleTest)`

- [ ] T127 [US5] Red: write the endpoint throttle test in `backend/src/test/java/ai/caramel/support/auth/SignInThrottleTest.java`
  - MockMvc, `@Primary MutableClock`. After 5 wrong passwords the next attempt, also with the correct one and another letter case of the email, is 429 with `Retry-After`. Unregistered emails behave identically. After the wait, one more failure gives a longer wait; after that wait the correct password gives 200 and clears. Five account store failures do not cause a delay.
  - Verify: `(cd backend && mvn -B test -Dtest=SignInThrottleTest 2>&1 | grep -E '(Failures|Errors): [1-9]')`

- [ ] T128 [US5] Apply the throttle in `AuthService.authenticate` in `backend/src/main/java/ai/caramel/support/auth/AuthService.java`
  - Reserve before the password check; `succeeded`, `failed` (bad credentials), or `release` (any other exception). Refusal as in T124; log one line.
  - Verify: `(cd backend && mvn -q -B test -Dtest='SignInThrottleTest,SignInTest')`

- [ ] T129 [US5] Red: write the wait-time test in `frontend/tests/components/RetryTime.test.tsx`
  - Both forms show "Too many attempts. Please wait and try again. Try again in 30 seconds." for `RATE_LIMITED` with 30.
  - Verify: `(cd frontend && npx vitest run tests/components/RetryTime.test.tsx 2>&1 | grep -E 'FAIL|Failed to')`

- [ ] T130 [US5] Show the wait time in `frontend/src/components/SignInForm.tsx` and `frontend/src/components/SignUpForm.tsx`
  - Verify: `(cd frontend && npx vitest run tests/components && npx tsc --noEmit)`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Phase 8: Polish and Cross-Cutting Concerns

For the quickstart tasks (T137 to T139): write results under a `## Results` heading at the end of `specs/002-user-auth/quickstart.md`. Use a `mktemp -d` directory for cookie jars and logs, not the fixed `/tmp/caramel-*.jar` names. If `.env` has no `DB_PASSWORD`, export `DB_PASSWORD=caramel-local-dev` in the shell for both Compose and the backend; do not edit `.env`. If port 5432, 8082, or 5173 is held by something you did not start, wait and retry for up to 10 minutes, then record the step as `NOT RUN`. If any required step is `NOT RUN`, leave that task unchecked and report it.

- [ ] T131 Write the log leak test `backend/src/test/java/ai/caramel/support/auth/AuthLogLeakTest.java` (expected to pass at once)
  - Real port, `OutputCaptureExtension`. Sign up, chat, fail a sign-in, sign in, sign out, trigger a 409 sign-up. The log contains no password used, no `JSESSIONID` or `XSRF-TOKEN` value seen, and no "Using generated security password".
  - If it fails, fix the main code.
  - Verify: `(cd backend && mvn -q -B test -Dtest=AuthLogLeakTest)`

- [ ] T132 [P] Extend `frontend/scripts/verify-no-secrets.mjs` to fail on browser storage in `frontend/src/`
  - Also scan every file in `src/`; fail on `localStorage` or `sessionStorage`, naming the file. Keep the `dist/` checks. Update the success message.
  - Verify: `(cd frontend && npm run build && npm run verify:no-secrets && printf '// localStorage\n' > src/zz_probe.ts && { ! npm run verify:no-secrets; }; r=$?; rm -f src/zz_probe.ts; exit $r)`

- [ ] T133 [P] Update commands and rules in `CLAUDE.md`
  - State that backend tests need a running Docker engine. List `docker compose up -d`, `docker compose ps`, `docker compose stop`, `docker compose down -v` (deletes accounts).
  - Add `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SESSION_COOKIE_SECURE`; the `/api/auth` endpoints; chat needs a session and CSRF header; memory keyed by user and conversation; `chat` imports no security code; accounts survive restarts; password reset is out of scope; point to `specs/002-user-auth/`.
  - Verify: `grep -q 'docker compose up -d' CLAUDE.md && grep -q 'DB_PASSWORD' CLAUDE.md && grep -q 'SESSION_COOKIE_SECURE' CLAUDE.md && grep -q 'specs/002-user-auth' CLAUDE.md`

- [ ] T134 [P] Add database setup to "Run it locally" in `README.md`
  - Set `DB_PASSWORD` in `.env`, run `docker compose up -d`, then sign up in the app.
  - Verify: `grep -q 'DB_PASSWORD' README.md && grep -q 'docker compose up -d' README.md`

- [ ] T135 [P] Use the final test class names in `specs/002-user-auth/quickstart.md` and `specs/002-user-auth/plan.md`
  - `ChatEndpointsAuthTest` to `UnauthenticatedChatTest`; `ConversationOwnershipTest` to `CrossUserConversationTest`; `SessionCookieTest` to `SessionCookieFlagsTest`; for the hash-only requirement, `UserRepositoryTest` to `PasswordStorageTest`.
  - Verify: `! grep -nE 'ChatEndpointsAuthTest|ConversationOwnershipTest|SessionCookieTest' specs/002-user-auth/quickstart.md specs/002-user-auth/plan.md && grep -q 'PasswordStorageTest' specs/002-user-auth/quickstart.md`

- [ ] T136 Run all automated checks and the live smoke tests for `backend/` and `frontend/`
  - Verify: `(cd backend && mvn -q -B test && mvn -B test -Dtest='ProviderSmokeIT,ThinkingSmokeIT') && (cd frontend && npm test && npx tsc --noEmit && npm run build && npm run verify:no-secrets)`

- [ ] T137 Run quickstart steps 1 to 9 and record them in `specs/002-user-auth/quickstart.md`
  - Start the database and backend in the background and remember what you started. Record under `### Steps 1-9`, including whether the secure cookie worked with `curl`. Never write cookie values, passwords, or keys into the file.
  - Verify: `grep -q '^### Steps 1-9' specs/002-user-auth/quickstart.md`

- [ ] T138 Run quickstart steps 12 to 15 and record them in `specs/002-user-auth/quickstart.md`
  - Limits, restart, provider outage, database stop, latency, log scan. Restart only your own backend and this project's Compose service. Put the measured Argon2 time in research A-3.
  - Verify: `grep -q '^### Steps 12-15' specs/002-user-auth/quickstart.md`

- [ ] T139 Run quickstart steps 10, 11, and 16 in a browser and record them in `specs/002-user-auth/quickstart.md`
  - Browser flow, expired and changed sessions, keyboard and screen reader review. Record each step as pass, fail, or `NOT RUN` with the reason; never record a step you did not do. Afterwards stop your servers and run `docker compose stop` only if you started the service; remove your temporary directory.
  - Verify: `grep -q '^### Steps 10, 11, 16' specs/002-user-auth/quickstart.md`

Checkpoint: cd backend && mvn -q -B test (Docker running)

Checkpoint: cd frontend && npm test && npx tsc --noEmit

---

## Dependencies and Execution Order

### Phase dependencies

| Phase | Tasks | Depends on |
|---|---|---|
| 1 Setup | T001 to T010 | T001 blocks everything |
| 2 Foundational | T011 to T034 | Phase 1; blocks all stories |
| 3 US1 sign up | T035 to T055 | Phase 2 |
| 4 US2 sign in and out | T056 to T076 | US1 (controller, provider, test client) |
| 5 US3 restore and expiry | T077 to T099 | US2 |
| 6 US4 private conversations | T100 to T114 | US3 (shares `ChatWindow`, `chatClient`); backend needs only Phase 2 |
| 7 US5 limits | T115 to T130 | US2; per-user chat limit needs Phase 2 |
| 8 Polish | T131 to T139 | All stories |

### Within a phase

Test, then code. Repository, then service, then controller. Backend, then the frontend that calls it. Tasks that edit the same file run in ID order.

## Parallel Opportunities

Most tasks form test-then-code chains, so parallel work is limited. Safe sets:

```text
Phase 1:  T003 compose.yaml      | T004 .env.example
Phase 3:  T035 password list     | T046 authClient test (frontend)
Phase 6:  T112 layering guard    (after T111)
Phase 8:  T132 secret scan | T133 CLAUDE.md | T134 README.md | T135 test names
```

Per story, the backend chain and the frontend chain use separate files and can be split between two workers, as long as each chain stays in order: US1 T036 to T045 and T046 to T055; US2 T056 to T062 and T063 to T076; US3 T077 to T082 and T083 to T099; US4 T100 to T112 and T113 to T114; US5 T115 to T128 and T129 to T130.

## Implementation Strategy

1. **MVP**: Phases 1 to 3. A visitor can sign up and chat. Stop and run the US1 independent test.
2. Phase 4 and Phase 5 complete sign-in, sign-out, restore, and expiry.
3. Phase 6 makes conversations private. Do not show the app to real users before it: until then any signed-in user can use any identifier.
4. Phase 7 adds per-user limits and brute-force delays. Until then the chat limit is still per address and sign-in is unlimited.
5. Phase 8 proves the success criteria.

## Notes

- The four constitution-required tests: `UnauthenticatedChatTest` (T029), `PasswordStorageTest` (T039), `SessionCookieFlagsTest` (T041, T059), `CrossUserConversationTest` (T102). These names replace the ones in plan.md.
- The security starters are added in Phase 2 (T015), not Phase 1, because adding them switches security on and would break the existing tests before the Phase 1 checkpoint.
- Password reset is out of scope. Do not add endpoints, tables, mail settings, or screens for it.

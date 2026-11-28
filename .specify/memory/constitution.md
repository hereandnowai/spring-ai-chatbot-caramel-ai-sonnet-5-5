<!--
SYNC IMPACT REPORT (temporary scratch for human review; remove before committing)

Version change: 2.1.0 → 2.2.0
Bump rationale: MINOR. Feature 002 "user authentication" (refreshed) resolves open TODOs
(including TODO(USER_STORE)) and adds technology constraints and one quality gate. No principle
or rule is removed.

Modified principles (no titles renamed):
  - I. Scope Discipline → "Password reset by email (future)" added to the out-of-scope list.
  - VI. Authenticated Access and Account Security → expanded. Server-side servlet session in the
    HttpOnly cookie, no JWT; 8 hours idle and 7 days absolute; password reset out of scope for
    this iteration (the reset-token rule stays for later delivery); per-IP sign-up limit of 5 per
    hour as the baseline bot mitigation; email verification and CAPTCHA out of scope, to be
    revisited before public deployment with open registration; user store is PostgreSQL 17.
  - II, III, IV, V → unchanged.

Changed sections:
  - Technology and Configuration Constraints: PostgreSQL 17 in every environment; compose.yaml
    with pgvector/pgvector:pg17; Testcontainers with the same image; no H2 or other embedded
    database; Flyway-only schema changes; DDL auto-generation and schema auto-initialization off;
    DB_URL, DB_USERNAME, DB_PASSWORD from .env. Replaces the "open decision" store wording.
  - Development Workflow and Quality Gates: backend tests need a running Docker engine; CLAUDE.md
    must say so and list the docker compose commands.

Added sections: none. Removed sections: none.

Follow-ups (not edited by this command):
  - 002-prd-user-auth.md Section 13: record the answers for user store, session mechanism,
    session lifetime, password reset, and email verification. The store MUST be recorded there
    before implementation (Principle VI).
  - 002-prd-user-auth.md, other text that now conflicts or is incomplete (Governance requires PRD
    changes in the same change): Section 5 (password reset listed as in scope), Section 6
    requirement 11, Section 8 (recommends an embedded development database), Section 9
    (password-reset endpoints), Section 12 (email delivery risk), and the 5 per hour per-IP
    sign-up limit (Sections 6 and 7).
  - CLAUDE.md: state that backend tests need a running Docker engine and list the docker compose
    commands; add PostgreSQL, Flyway, and the DB_* settings; add password reset to the
    out-of-scope list; note that user accounts survive a restart.
  - .env.example: add placeholders for DB_URL, DB_USERNAME, and DB_PASSWORD.

Still open (not decided here):
  - Production database hosting.
  - Open registration or an allow-list (002 Section 13).
  - Anonymous trial: Principle VI already requires sign-in for chat; 002 Section 13 still lists
    the question.
  - Social login readiness of the user model (social login itself stays out of scope).
  - Whether the 5 per hour sign-up limit counts all attempts or only created accounts.
  - Conversation ownership on restart: recorded as process-local; 002 Section 13 still asks for
    confirmation.
  - Ratification date 2026-11-14 is an assumption (date of first adoption). Confirm.
-->

# Caramel AI Tech Support Chat Assistant Constitution

## Core Principles

### I. Scope Discipline

The MVP scope is defined by `001-prd.md` Section 4, as extended by `002-prd-user-auth.md`. The MVP
MUST include: streamed multi-turn chat, persona and guardrails, a new-chat reset, error states with
retry, and user authentication (sign-up, sign-in, sign-out, session persistence, and per-user access
control) as specified in `002-prd-user-auth.md`.

The following are out of scope and MUST NOT be built unless the user explicitly requests them in
the current task:

- Live account or billing lookups.
- Linking a chat user to a Caramel AI platform account, API keys, or billing data.
- Human agent handoff or ticketing.
- RAG over company documents.
- Persistent chat history across sessions.
- Social login, single sign-on, or enterprise identity (SAML, SCIM).
- Multi-factor authentication.
- Roles, permissions, teams, or organization accounts.
- An admin UI for managing users.
- Password reset by email (future).

**Rationale**: Fixed scope keeps the MVP shippable and prevents speculative infrastructure. Auth is
the one exclusion reversed in v2.0.0, and only for the scope in `002-prd-user-auth.md`.

### II. Secrets Stay in the Backend

All secrets MUST be read by the backend only. This includes the Google AI Studio key
(`GOOGLE_API_KEY`), any session signing key, and any SMTP credentials. The backend loads them from
a `.env` file at the project root at startup, or from the shell or container environment.

- No secret MUST appear in frontend code, API responses, logs, error messages, or
  browser-visible network traffic. The session cookie is the only credential the browser receives.
- Passwords, session identifiers, and reset tokens MUST NOT appear in frontend code, logs, or API
  responses (see Principle VI).
- `.env` MUST be git-ignored and MUST NOT be committed.
- `.env.example` MUST be committed with a placeholder value for every secret, for example
  `GOOGLE_API_KEY=your-key-here`.
- Source code MUST NOT hardcode any secret.
- The production frontend build MUST pass `npm run verify:no-secrets`.

**Rationale**: The PRD success criteria require that the key never be visible in client code or
traffic. A leaked key cannot be cleanly removed from version history.

### III. Grounded Support Persona

The assistant MUST respond as Caramel AI technical support. Its scope is LLM inferencing: API
usage, model selection, errors, rate limits, latency, billing questions, and integration issues.

- Requests unrelated to that scope MUST be declined politely and redirected to in-scope help.
- The assistant MUST NOT invent account-specific data, pricing, quotas, SLAs, or policies.
- When the assistant lacks reliable information, it MUST say so and point the customer to official
  Caramel AI documentation or the support channel they already use.
- Persona, scope, and guardrail rules MUST live in the backend system prompt. The UI MUST NOT
  alter them.
- Thinking (the model's reasoning, see Principle IV) is shown to customers, so every guardrail in
  this principle MUST apply to it as well as to the answer.
- The system prompt MUST NOT contain anything that would be unsafe to show to a customer.

**Rationale**: A general-purpose LLM fabricates confident answers about pricing and account facts
unless explicit guardrails forbid it. Fabricated billing information damages customer trust.

### IV. Resilient, Streamed Provider Calls

- Assistant replies MUST be streamed from the backend to the client over Server-Sent Events (SSE)
  and rendered token by token.
- The first token SHOULD be visible within approximately 2 seconds under normal conditions.
- Every call to the model provider MUST have an explicit timeout set in configuration.
- Provider failures (unavailable service, timeout, rate limit) MUST be mapped to friendly,
  non-technical messages. Raw provider errors MUST NOT reach the user.
- When the backend or model is unavailable, the UI MUST show an error state with a retry action.
- Sign-in, sign-out, and session restore MUST NOT depend on the model provider. They MUST keep
  working when the provider is unavailable.
- When a session expires during a chat, the UI MUST keep the unsent draft, ask the user to sign in
  again, and let the user resend the message after signing in.
- The backend MAY request the model's reasoning ("thinking"). Thinking MUST be streamed as its own
  SSE event type named `thinking`, and MUST NEVER be mixed into `token` (answer) events.
- The UI MUST render thinking in a separate bubble above the answer bubble. That bubble MUST be
  visually distinct and collapsible with an accessible toggle, and screen readers MUST NOT announce
  it while it streams.
- Thinking MUST NOT be written to chat memory and MUST NOT be sent back to the model on later
  turns. Only the user's message and the final answer text are remembered.
- Thinking is controlled by configuration (`support.reply.thinking.enabled`, default `true`). With
  it off, the chat MUST behave exactly as it did before thinking was introduced.
- The first-token latency target (approximately 2 seconds) applies to the first visible output,
  whether that output is thinking or answer.

**Rationale**: Streaming is the main mechanism for perceived latency. Explicit timeouts prevent
hung sessions and unbounded waits. Auth that depends on the provider would lock users out during
provider outages.

### V. Layered, Configuration-Driven Design

- The backend MUST keep these layers separate:
  - Controller: HTTP and SSE endpoints.
  - Service: ChatClient orchestration, system prompt, and conversation handling.
  - Spring AI configuration: model, API key binding, and chat memory.
  - Authentication: security configuration, user service, and auth controller.
- Controllers MUST NOT call the model directly.
- The chat service MUST receive only the authenticated user ID. It MUST NOT depend on how
  authentication is implemented.
- The model name `gemma-4-26b-a4b-it` MUST be set in application properties and MUST NOT be
  hardcoded.
- Conversation memory MUST use Spring AI chat memory, held in process memory and keyed by the
  authenticated user ID and the client-supplied `conversationId`. Conversation memory and
  conversation ownership bindings MUST NOT be written to disk or a database in the MVP.
- The API contract MUST match `001-prd.md` Section 8, as extended by `002-prd-user-auth.md`
  Section 9. `POST /api/chat` with body `{ conversationId, message }` returns an SSE stream.
  `DELETE /api/chat/{conversationId}` clears that conversation's memory. Both require an
  authenticated session. Any change to the contract MUST update the PRD first.
- The SSE contract of `POST /api/chat` now includes the `thinking` event (Principle IV).
  `001-prd.md` Section 8 and `specs/001-tech-support-chat/contracts/sse-events.md` MUST be updated
  before implementation, as the existing contract rule requires.

**Rationale**: Separating layers keeps the persona, the model choice, and the auth mechanism
independently changeable. Externalized configuration lets the model be swapped without code
changes.

### VI. Authenticated Access and Account Security

- Every chat endpoint MUST require an authenticated session. An unauthenticated call MUST return
  `401`. This MUST be enforced on the backend. Hiding the UI is not sufficient.
- Passwords MUST be stored only as hashes from a slow, salted, adaptive algorithm (bcrypt or
  Argon2, through Spring Security's `PasswordEncoder`). Plain-text passwords MUST NOT be stored,
  logged, or returned.
- Passwords MUST be 12 to 128 characters. Composition rules MUST NOT be imposed. Passwords on a
  common-password list MUST be rejected.
- Session credentials MUST be carried in an `HttpOnly`, `Secure`, `SameSite=Lax` (or stricter)
  cookie. Session tokens MUST NOT be stored in `localStorage` or `sessionStorage`. The `Secure`
  flag MAY be relaxed for local HTTP development, by configuration only.
- The session MUST be a server-side servlet session carried by that `HttpOnly` cookie. JWT MUST
  NOT be used.
- A session MUST expire after 8 hours idle, and no later than 7 days after sign-in (absolute
  lifetime), even if it stays active.
- Because sessions are cookie-based, state-changing requests (`POST`, `DELETE`) MUST carry a valid
  CSRF token. A missing or invalid token MUST return `403`.
- Sign-in failures MUST return the same message for an unknown email and for a wrong password.
  Sign-in and sign-up attempts MUST be rate limited per client IP address and per account. Failed
  sign-ins MUST trigger a lockout or increasing delay.
- The baseline bot sign-up mitigation for now is a sign-up limit of 5 per hour per client IP
  address. Email verification and CAPTCHA are out of scope, and both MUST be revisited before any
  public deployment with open registration.
- Chat usage MUST be rate limited per authenticated user, not per IP address.
- A conversation MUST be bound to the user who first used its `conversationId`. Any other user's
  request for that conversation MUST return `404`, not `403`, so the response does not reveal that
  the ID exists.
- Logs MUST NOT contain passwords, session identifiers, or reset tokens. Email addresses MAY be
  logged only for security events.
- Password reset is out of scope for this iteration (Principle I). If password reset is delivered,
  reset tokens MUST be single-use and time-limited.
- User accounts MUST persist across backend restarts in a durable store, which is PostgreSQL 17
  (see Technology and Configuration Constraints). The store technology MUST be recorded in
  `002-prd-user-auth.md` before implementation.
- Before merge, automated tests MUST cover: `401` for unauthenticated calls to both chat endpoints;
  `404` for cross-user read, continue, and delete; password storage as a hash only; and the session
  cookie's `HttpOnly` flag.

**Rationale**: Anonymous access let anyone with a `conversationId` read or delete that
conversation, and let anonymous callers consume the provider quota. Per-user limits remove the
shared-NAT penalty of per-IP limits. Generic sign-in errors prevent account enumeration.

## Technology and Configuration Constraints

- Backend: Java with Spring Boot, Spring AI, and Spring Security.
- Frontend: React with TypeScript, as a single-page application.
- Model: `gemma-4-26b-a4b-it`, served by Google AI Studio. Using any other model requires amending
  this constitution.
- The Spring AI integration path (Google GenAI starter or OpenAI-compatible endpoint), the
  `.env` loading mechanism, and the exact API key variable name MUST be decided and recorded in
  `001-prd.md` before the model is wired into the application.
- Provider connect and response timeouts MUST be set in application properties.
- Chat memory and conversation ownership bindings are process-local. A server restart clears them.
  This is an accepted MVP limitation, not a defect.
- User accounts are the one durable data store in the MVP. They MUST persist across restarts
  (Principle VI) and MUST be stored in PostgreSQL 17 in every environment. This decision MUST be
  recorded in `002-prd-user-auth.md` before implementation.
- Local development MUST run the database from a Docker Compose file at the repository root
  (`compose.yaml`), using the image `pgvector/pgvector:pg17`, so later features can use the vector
  extension without changing images.
- Automated tests MUST use Testcontainers with the same image. H2 and other embedded databases
  MUST NOT be used.
- The database schema MUST be created and changed ONLY by versioned Flyway migrations in
  `backend/src/main/resources/db/migration` (`V1__...`, `V2__...`). Hibernate DDL auto-generation
  and library schema auto-initialization MUST be turned off.
- Database connection settings MUST come from `.env` (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`),
  with placeholders in `.env.example`. Automated tests take their connection settings from
  Testcontainers.

## Development Workflow and Quality Gates

- A root `.gitignore` MUST exist before the first commit, and it MUST exclude `.env`.
- `.mcp.json` MUST NOT contain literal credentials. It MUST reference an environment variable
  instead, and that token MUST NOT be copied into any other file.
- Any change to the system prompt, persona, or guardrails MUST be verified against Principle III
  with at least two prompts: one off-topic request and one question about pricing or account
  data that the assistant has no source for.
- Any change to authentication, sessions, or conversation ownership MUST include the automated
  tests listed in Principle VI.
- Backend tests need a running Docker engine (Testcontainers). `CLAUDE.md` MUST say so and MUST
  list the `docker compose` commands.
- Pull requests MUST state how the change was verified.
- Before any public deployment, rate limiting and abuse protection for the chat and auth endpoints
  MUST be decided and implemented. Per-user chat limits and per-IP plus per-account sign-in and
  sign-up limits form the baseline. Bot sign-up mitigation (stricter sign-up limits, email
  verification, or CAPTCHA) MUST be decided before public deployment with open registration.
- Once the Spring Boot and React projects are scaffolded, `CLAUDE.md` MUST be updated with the real
  build, lint, and test commands, including how to run a single test. Until then, no build or test
  commands may be assumed.

## Governance

This constitution supersedes other practices in this repository where they conflict.
`001-prd.md` and `002-prd-user-auth.md` are the sources of truth for scope and design. `CLAUDE.md`
provides runtime guidance for agents and MUST NOT contradict this constitution.

**Amendment procedure**: An amendment is a change to this file. It MUST include an updated Sync
Impact Report, a stated rationale, and the version bump type. It requires maintainer approval
before merge. Any PRD change that alters a principle MUST be made in the same change.

**Versioning policy** (semantic versioning):
- MAJOR: removing or redefining a principle or governance rule in a backward-incompatible way.
- MINOR: adding a principle or section, or materially expanding guidance.
- PATCH: clarifications, wording, typo fixes, and non-semantic refinements.

**Compliance review**: Every pull request and code review MUST verify compliance with Principles
I through VI and with the Technology and Quality Gates sections. Each violation MUST be fixed, or
waived in the pull request with a recorded reason. Any complexity beyond the PRDs MUST be justified
in writing.

**Version**: 2.2.0 | **Ratified**: 2026-11-14 | **Last Amended**: 2026-11-28

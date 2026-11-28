# Quickstart: Validating User Authentication

**Plan**: [plan.md](plan.md) | **Contracts**: [contracts/](contracts/) | **Data model**: [data-model.md](data-model.md)

A validation guide: how to prove the feature works end to end once it is built. It contains no implementation code. The files and settings named below do not all exist yet. Steps marked **Gate** resolve an item that [research.md](research.md) marks **Unverified**; run them early.

Run commands from the repository root unless a step changes directory.

## 1. Prerequisites and configuration

- Java 21 or newer, Maven 3.9, Node 22 or newer.
- A running Docker engine with Docker Compose. It is needed for the development database and for backend tests.
- Ports 5432, 8082, and 5173 free.
- `curl`. `uuidgen` for step 7.
- A Google AI Studio key for steps that send a real chat message. Automated tests use a stubbed model.

Add to `.env` (placeholders are in `.env.example`):

| Variable | Value for local work |
|----------|----------------------|
| `GOOGLE_API_KEY` | your key, as before |
| `DB_PASSWORD` | any local password. Required. |
| `DB_USERNAME` | optional, default `caramel` |
| `DB_URL` | leave commented out; default `jdbc:postgresql://localhost:5432/caramel` |
| `SESSION_COOKIE_SECURE` | leave unset (`true`). Set `false` only if your browser or `curl` will not send a secure cookie over local HTTP. |

**Expected**: `.env` is still git-ignored, and `.env.example` holds no real value.

## 2. Start the database, backend, and frontend (Gate)

```bash
docker compose up -d
docker compose ps
```

**Expected**: service `postgres` (image `pgvector/pgvector:pg17`) becomes `healthy`.

Second terminal:

```bash
cd backend && mvn spring-boot:run 2>&1 | tee ../backend.log
```

**Expected**: it listens on 8082, the log shows Flyway applying `V1__create_users`, and Spring Boot does not start a second database (the service is already running). `backend.log` is git-ignored; steps 8 and 15 read it.

```bash
grep -i "generated security password" backend.log || echo "none (good)"
```

Third terminal:

```bash
cd frontend && npm run dev
```

**Expected**: the app is on `http://localhost:5173/`. `./run.sh` also works for the last two; with Docker running, the backend starts the database itself if it is stopped.

## 3. Build and encoder (Gate)

```bash
cd backend && mvn -q -B -DskipTests package
cd backend && mvn -B test -Dtest=PasswordEncoderTest
```

**Expected**: the build resolves the new dependencies. A 128-character password round-trips, and one that differs only in its last character is refused (research A-3).

## 4. Automated tests

```bash
cd backend && mvn -q -B test
cd frontend && npm test
cd frontend && npx tsc --noEmit
```

**Expected**: all pass. One PostgreSQL container serves the whole backend run (watch `docker ps`). The live `*IT` classes are not part of this run; run them by name with `GOOGLE_API_KEY` exported, as `CLAUDE.md` describes.

The four tests Constitution VI requires, each runnable with `mvn -B test -Dtest=<Class>` from `backend/`:

| Requirement | Test class | Manual check |
|-------------|-----------|--------------|
| `401` for unauthenticated calls to both chat endpoints | `ChatEndpointsAuthTest` | step 5 |
| Session cookie is `HttpOnly` | `SessionCookieTest` | step 6 |
| `404` for another user's read, continue, and delete | `ConversationOwnershipTest` | step 7 |
| Password stored as a hash only | `UserRepositoryTest` | step 8 |

## 5. Check 1: `401` on both chat endpoints

Define the helpers used from here on:

```bash
B=http://localhost:8082
A=/tmp/caramel-a.jar; C=/tmp/caramel-b.jar; rm -f $A $C
token() { awk '$6=="XSRF-TOKEN"{print $7}' "$1"; }
CID=$(uuidgen | tr 'A-Z' 'a-z')
```

```bash
curl -si -c $A -b $A $B/api/auth/me
curl -si -b $A -H "X-XSRF-TOKEN: $(token $A)" -H 'Content-Type: application/json' \
  -d "{\"conversationId\":\"$CID\",\"message\":\"hi\"}" $B/api/chat
curl -si -b $A -X DELETE -H "X-XSRF-TOKEN: $(token $A)" $B/api/chat/$CID
curl -si -H 'Content-Type: application/json' \
  -d "{\"conversationId\":\"$CID\",\"message\":\"hi\"}" $B/api/chat
curl -si -X DELETE $B/api/chat/$CID
```

**Expected**: every call answers `401` with code `UNAUTHENTICATED`, with and without a token. No `WWW-Authenticate`, no redirect, no `Set-Cookie: JSESSIONID`, no event stream. The first call sets `XSRF-TOKEN`.

## 6. Check 2: `HttpOnly` session cookie (Gate)

```bash
curl -si -b $A -c $A -H "X-XSRF-TOKEN: $(token $A)" -H 'Content-Type: application/json' \
  -d '{"email":"Ana@Example.com","password":"correct-horse-battery-staple-42"}' $B/api/auth/register
```

**Expected**: `201`, body `{"id":"...","email":"ana@example.com"}`, a `Set-Cookie: JSESSIONID=...` with `HttpOnly`, `SameSite=Lax`, and `Secure` (unless relaxed), and a new `XSRF-TOKEN` cookie. The session ID is not in the body.

Then confirm the cookie is sent back: `curl -si -b $A -c $A $B/api/auth/me` answers `200`. If it answers `401`, set `SESSION_COOKIE_SECURE=false`, restart the backend, and record that here.

Create the second user the same way, using jar `$C` (call `me` first to get its token), with `bo@example.com` and the **same password**.

## 7. Check 3: another user gets `404` (read, continue, delete)

| Step | Call | Expected |
|------|------|----------|
| 1 | User A `POST /api/chat` with `CID`: "My project is called Falcon." | `200`, event stream ending in `done` |
| 2 | User B `GET /api/chat/$CID` | `404 CONVERSATION_NOT_FOUND`, nothing about A |
| 3 | User B `POST /api/chat` with `CID` | `404`, no stream |
| 4 | User B `POST /api/chat` with `CID` in upper case | `404` |
| 5 | User B `DELETE /api/chat/$CID` | `404` |
| 6 | User B `DELETE /api/chat/<unused uuid>` | `404`, the same body as step 5 |
| 7 | User A asks "What is my project called?" on `CID` | The answer uses step 1 |
| 8 | User A `DELETE /api/chat/$CID` | `204` |
| 9 | User B `POST /api/chat` with `CID`: "What is my project called?" | `200`, with no knowledge of step 1 |

```bash
curl -si -b $A -H "X-XSRF-TOKEN: $(token $A)" -H 'Content-Type: application/json' \
  -d "{\"conversationId\":\"$CID\",\"message\":\"My project is called Falcon.\"}" $B/api/chat
curl -si -b $C $B/api/chat/$CID
curl -si -b $C -X DELETE -H "X-XSRF-TOKEN: $(token $C)" $B/api/chat/$CID
```

## 8. Check 4: password stored only as a hash

```bash
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "select email, password_hash from users"'
grep -F 'correct-horse-battery-staple-42' backend.log || echo "none (good)"
```

**Expected**: each hash starts with `{argon2@SpringSecurity_v5_8}$argon2id$`, the two users with the same password have different values, and the readable password is nowhere in the table or the log.

## 9. CSRF, sign-in errors, sign-out (Gate)

| Check | Expected |
|-------|----------|
| Signed in, `POST /api/chat` or `DELETE` without `X-XSRF-TOKEN` | `403 CSRF_INVALID` |
| `register` or `login` without the header | `403 CSRF_INVALID` |
| `login`, wrong password | `401 INVALID_CREDENTIALS`, "Email or password is incorrect" |
| `login`, unregistered email | Same status, code, and message |
| `register` with `ana@example.com` again | `409 EMAIL_UNAVAILABLE`, neutral message |
| `register` with 11 characters, 129 characters, or a listed common password | `400 WEAK_PASSWORD` with a `password` field error |
| `logout` with the session and token | `204`, cookies cleared |
| Reuse the signed-out session ID on `me` and on `logout` | `401` |

Sign in again before continuing, and re-read the token from the jar: it changes at sign-in.

## 10. Browser flow (US1 to US3, SC-003)

1. Open `http://localhost:5173/`. A busy indicator, then the sign-in screen with the disabled text "Contact support to reset your password" and no "Forgot password?" link.
2. Switch to sign-up and back (no reload). Sign up with a new address. The chat opens; the header shows the email, "Sign out", and "New chat".
3. Send "How do I handle a 429 error?". Output starts within about 2 seconds.
4. Reload. Still signed in, new empty chat.
5. Developer tools: `JSESSIONID` is `HttpOnly`; local and session storage hold nothing from this app. Record whether Chrome and Firefox accepted the secure cookie on `http://localhost` (research A-8).
6. Sign out. The sign-in screen replaces the chat. Press Back: no conversation content.

**Expected**: steps 2 to 6 finish in under 3 minutes without errors.

## 11. Expired and changed sessions (Gate)

Restart the backend with a one-minute idle limit:

```bash
cd backend && SERVER_SERVLET_SESSION_TIMEOUT=1m mvn spring-boot:run
```

| Scenario | Steps | Expected |
|----------|-------|----------|
| Draft kept | Sign in, chat once, wait over a minute, type a message, send | Sign-in overlay saying the session expired. No conversation content visible or reachable by Tab. Nothing sent. |
| Same user returns | Sign in again | Transcript and draft are back; send works |
| Retry and New chat while expired | Let it expire with a failed reply on screen, choose each | Overlay; nothing sent, nothing cleared |
| Another user | Expire with a draft, sign in as a different user | Empty chat, no earlier messages, empty message box |
| Expiry during a reply | Start a long reply just before the limit | The reply finishes; the next send shows the overlay |
| Sign out in another tab | Two tabs, long reply in tab 1, sign out in tab 2 | Tab 1's reply finishes; its next action shows sign-in |
| Account changed in another tab | Tab 1 holds user A's chat and a draft; in tab 2 sign out and sign in as B; send in tab 1 | Nothing sent; tab 1 shows an empty chat for B |
| Sign out during a reply | Choose "Sign out" while streaming, then sign in again | The reply stopped and nothing from it appears (`SessionDuringStreamTest` checks memory) |
| Service unreachable | Stop the backend, choose "Sign out", then reload | "Sign-out did not complete" with retry, still shown as signed in; after reload an error with Retry and no chat |

Restart the backend with the default timeout afterwards.

## 12. Limits and throttle (US5, SC-008, SC-009)

Restart the backend first to clear the in-memory counters.

1. User A sends 21 messages within a minute: the 21st gets `429` with `Retry-After`.
2. User B, from the same address, sends one: it succeeds.
3. Six wrong passwords for one email within a minute: after the fifth, `429` with `Retry-After`, also for the correct password. After the wait, another failure gives a longer wait.
4. The same with an unregistered email: the same answers.
5. A sixth sign-up request within an hour from one address: `429`. (The per-email limit across addresses is covered by `AuthRateLimitFilterTest` and the auth service tests.)

## 13. Restart and provider outage (SC-007, SC-012)

1. `docker compose restart postgres` and restart the backend. The old browser session returns to sign-in, and the same email and password work.
2. Start the backend with `GOOGLE_API_KEY=invalid` in the shell. Sign-up, sign-in, reload, and sign-out all work; sending a message shows the existing retry message.
3. `docker compose stop postgres` while the backend runs. Sign-in shows a friendly error within a few seconds and can be retried after `docker compose start postgres`. The failures did not count toward the sign-in delay.

## 14. Latency (Gate, SC-004, SC-005)

- `curl -s -o /dev/null -w '%{time_total}\n'` on a correct sign-in: under 1 second, including hashing.
- Time one hash in `PasswordEncoderTest`: about 250 ms or less. If slower, lower the Argon2 memory setting and record the value in research A-3.
- Send 10 messages as a signed-in user: at least 9 show first output within 2 seconds.

## 15. Secret and log scan (SC-006)

```bash
cd frontend && npm run build && npm run verify:no-secrets
```

**Expected**: passes. The script now also fails if `frontend/src` mentions `localStorage` or `sessionStorage`.

```bash
for jar in /tmp/caramel-a.jar /tmp/caramel-b.jar; do
  for name in JSESSIONID XSRF-TOKEN; do
    v=$(awk -v n="$name" '$6==n{print $7}' "$jar")
    [ -n "$v" ] && grep -qF "$v" backend.log && echo "LEAK: $name from $jar"
  done
done
grep -F 'correct-horse-battery-staple-42' backend.log || echo "no password (good)"
```

**Expected**: no `LEAK` line and no password.

## 16. Accessibility (SC-010)

With the keyboard only, complete sign-up, sign-in, and sign-out. With a screen reader, submit a wrong password and an invalid sign-up.

**Expected**: every field is labeled and reachable, errors are announced and shown next to their field, focus moves into the overlay and back, the disabled support text is read, and a password manager offers to fill and save (`email`, `current-password`, `new-password`).

## Clean up

Stop the servers you started. `docker compose stop` keeps the accounts; `docker compose down -v` deletes them. Remove `/tmp/caramel-*.jar`.

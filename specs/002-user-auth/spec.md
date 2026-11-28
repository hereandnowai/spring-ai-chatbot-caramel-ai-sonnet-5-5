# Feature Specification: User Authentication for the Caramel AI Tech Support Chat

**Feature Branch**: `002-user-auth` (no git branch created by this step; work is on `main`)

**Created**: 2026-11-21

**Updated**: 2026-11-28 (refresh of the same feature)

**Status**: Draft

**Input**: User description (2026-11-21): "create a new spec 002 inside @specs/ using @002-prd-user-auth.md". Refresh (2026-11-28): "Email and password sign-up and sign-in for the Caramel AI tech-support chat, so that only signed-in users can use the chatbot. Every chat endpoint requires a session. Sessions survive page reloads. Sign-out ends the session on the server. Each user's conversations are private. Rate limits are per user for chat, and per address and per account for sign-in and sign-up." The refresh also defers password reset, names PostgreSQL as the account store, keeps the reply event formats unchanged, and adds a scenario for each test the project constitution requires.

**Builds on**: [Feature 001: Tech Support Chat](../001-tech-support-chat/spec.md) and [Feature 003: Thinking and Answer Bubbles](../003-thinking-answer-bubbles/spec.md), both implemented. Product requirements are in `002-prd-user-auth.md`. In this document, "001 FR-xxx" and "003 FR-xxx" refer to those specifications.

## Clarifications

### Session 2026-11-21 (carried forward)

The previous version had no section with this heading. These decisions were recorded in its planning notes and contracts, and still apply.

- Q: Another user's request for a conversation is refused as "not found", yet two users who use the same identifier were also to get separate histories. Which holds? → A: "Not found" holds. FR-018 means histories can never mix, and User Story 4 scenarios 3 and 4 describe two users with separate conversations, and a second user reusing an identifier after the owner cleared it.
- Q: How is clearing a conversation identifier that nobody owns answered? → A: "Not found", the same as for another user's conversation, so the two cannot be told apart. This replaces the 001 behaviour of reporting success. "New chat" ignores the result, so customers see no difference.
- Q: Sending a message with an unused identifier succeeds and one owned by someone else is refused, so probing can show that an identifier is in use. Is that acceptable? → A: Yes. The chat page creates random identifiers that cannot practically be guessed. The refusal reveals nothing about the owner or the content.

### Session 2026-11-28

Requested for this refresh:

- Q: Is password reset part of this feature? → A: No. User Story 6 and FR-025 to FR-027 moved to [Out of scope (future)](#out-of-scope-future). The sign-in screen shows the disabled text "Contact support to reset your password" and no "Forgot password?" link.
- Q: Where are accounts kept, and what stays in process memory? → A: Accounts are kept in PostgreSQL, as the project constitution requires, and survive restarts. Sessions, conversation ownership, and chat memory stay in process memory in this feature. Feature 004 persists conversations.
- Q: May sign-in change how a reply is streamed? → A: No. The `thinking`, `token`, `done`, and `error` event formats are unchanged. A session that expires mid-stream is handled as described in FR-015.

Decided during this refresh. No one was available to answer questions, so each point was decided with the most reasonable option. Change any of them before planning if needed.

- Q: What happens to a reply that is streaming when its session expires, or is ended from another tab? → A: The reply finishes, because the request was signed in when it began. If it succeeds, it is remembered as usual. No event is added or changed. The next request is refused and FR-015 applies.
- Q: Is the conversation visible after the session has expired? → A: No. It is hidden until the user signs in again, because the user is signed out (FR-031). The page keeps the conversation and the unsent text, and shows them again when the same user signs in.
- Q: A different account signs in after a session expired. What happens to the conversation and the unsent text? → A: Both are discarded. The earlier plan put the unsent text into the new user's message box, which would show one user's words to another.
- Q: A tab shows one user's chat while the browser has since signed in as someone else. What happens? → A: At its next action, before sending anything, the tab discards its conversation and unsent text and shows a new chat for the current account (FR-037).
- Q: A chat request has no session and also no valid anti-forgery (CSRF) token. Is it answered 401 or 403? → A: 401. The constitution requires 401 for every unauthenticated chat call. The 403 refusal for a missing or invalid token applies to signed-in requests, and to sign-up and sign-in requests.
- Q: The constitution requires a "404 for cross-user read" test, but nothing returns conversation history. What does "read" mean? → A: No history-reading operation is added. An attempt by another user to read a conversation is answered "not found" and returns none of its content. Any reading operation added later, including by feature 004, must keep this rule.
- Q: What do the per-address and per-account sign-up and sign-in limits equal, and what counts? → A: Sign-up: 5 per hour per client address (set by the constitution) and 5 per hour per email address. Sign-in: 10 per minute per client address, plus the failed-attempt delay in FR-023 per account. Every sign-up and sign-in attempt that the service checks counts, including ones refused by a validation rule. "Account" means the submitted email address, ignoring letter case, whether or not it is registered.
- Q: Do attempts refused during a brute-force delay count as further failures? → A: No. They do not extend the delay, so every delay ends on its own. In SC-008, "each further attempt" means each further failed attempt that is processed after a delay.
- Q: Someone who keeps failing on purpose can keep an account delayed. Is that accepted? → A: Yes, for the MVP. FR-023 rules out a permanent lockout: each delay is at most 15 minutes. The weakness is listed in Assumptions and must be revisited before public deployment.
- Q: Which carried-over requirements mention password reset, and how do they read now? → A: FR-004 now covers sign-up only. FR-006 and the already-registered edge case direct the user to sign in or contact support. FR-014 drops "resetting a password" and names sign-up and sign-in. FR-024 and SC-006 keep their wording about reset tokens, so the rule is in place if reset is delivered.
- Q: Which sessions does sign-out end, and what does it erase? → A: Only the session of the browser where it was chosen. A user may be signed in on several browsers. The page discards the conversation and unsent text. Conversation memory on the service is not cleared by sign-out. It stays private to its owner until cleared, expired, or lost on restart.
- Q: What if sign-out is chosen while a reply is streaming? → A: The reply stops, nothing from it appears afterwards, and the turn is not remembered.
- Q: What if sign-out or restoring the session fails because the service cannot be reached? → A: An error with a retry action is shown. The app does not claim the user is signed out, and does not show the chat while restoring has failed.

Decided during planning (2026-11-28). No one was available to answer questions.

- Q: A tab cannot tell a session that expired from one ended by sign-out in another tab. What does it do on its next request? → A: It treats both as expiry (FR-015): nothing is sent, the sign-in screen is shown, and the conversation stays hidden. The same user signing in sees it again; a different user gets a new chat (FR-037).
- Q: Are two conversation identifiers that differ only in letter case the same identifier? → A: Yes. Otherwise another user could change the case of an identifier and be accepted instead of refused as "not found" (FR-017).

Decided during task generation (2026-11-28). No one was available to answer questions.

- Q: What does a tab do when the account check before sending, retrying, or starting a new chat cannot reach the service, or fails for a reason other than "not signed in"? → A: Nothing is sent or cleared, the unsent text is kept, and an error asks the user to try again, because FR-037 cannot be met without the check. Before sign-out, the same failure is shown as "sign-out did not complete".

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Create an Account and Start Chatting (Priority: P1)

A prospective customer who has never used the assistant visits the chat, creates an account with an email address and a password, and lands directly in the chat view, signed in, ready to ask a question.

**Why this priority**: Sign-up is the entry point for every user. Without it, no one can use the assistant once authentication is required.

**Independent Test**: Starting from the sign-in screen, create a new account, send one in-scope question, and confirm a reply arrives. No other story needs to be built to run this test.

**Acceptance Scenarios**:

1. **Given** a visitor is on the sign-in screen, **When** they choose "Sign up" and enter a valid email address and a password of at least 12 characters, **Then** the account is created and the chat view opens with the user signed in, without a full page reload.
2. **Given** a visitor enters an email address that is not well formed, **When** they submit the sign-up form, **Then** an error message appears next to the email field and no account is created.
3. **Given** a visitor enters a password shorter than 12 characters, **When** they submit the sign-up form, **Then** an error message appears next to the password field and no account is created.
4. **Given** a visitor enters a password that appears on the common-passwords list, **When** they submit the sign-up form, **Then** they are asked to choose a different password and no account is created.
5. **(Required test: password stored only as a hash)** **Given** a visitor has created an account, **When** the stored account record, the service logs, and the service's responses are inspected, **Then** the password is stored only as a hash from a slow, salted, adaptive one-way method, the readable password appears nowhere, and two accounts with the same password have different stored values.
6. **Given** a visitor is on the sign-in screen, **When** they switch to the sign-up screen and back again, **Then** each screen appears without a full page reload.
7. **Given** an account has been created, **When** the service restarts, **Then** the user can sign in with the same email address and password.

---

### User Story 2 - Sign In and Sign Out (Priority: P1)

A returning customer signs in with their email and password to reach the chat. When they finish, they sign out, and the chat is replaced by the sign-in screen.

**Why this priority**: Returning users are the main audience. Sign-out is required so that shared devices do not expose a conversation.

**Independent Test**: With an existing account, sign in, confirm the chat view opens, sign out, and confirm the sign-in screen replaces the chat without a page reload.

**Acceptance Scenarios**:

1. **Given** a registered user is on the sign-in screen, **When** they enter the correct email and password, **Then** the chat view opens.
2. **Given** a registered user enters a wrong password, **When** they submit, **Then** they see one generic message, "Email or password is incorrect", and remain on the sign-in screen.
3. **Given** an email address that is not registered, **When** a visitor submits it with any password, **Then** they see the same generic message as in Acceptance Scenario 2.
4. **Given** a signed-in user, **When** they choose "Sign out", **Then** their session ends, and the chat view is replaced by the sign-in screen.
5. **Given** a user has signed out, **When** they use the browser's back navigation to return to the chat view, **Then** no conversation content is shown and they are asked to sign in.
6. **(Required test: `HttpOnly` session cookie)** **Given** a visitor signs up or a registered user signs in, **When** the response headers are inspected, **Then** the session cookie is marked `HttpOnly`, `SameSite=Lax` or stricter, and `Secure` (which only configuration may relax, for local development), and the session credential appears in no response body and no browser storage.
7. **Given** a signed-in user, **When** the chat view is shown, **Then** its header shows the user's email address and a "Sign out" button.
8. **Given** a visitor is on the sign-in screen, **When** they look for help with a forgotten password, **Then** they see the disabled text "Contact support to reset your password", and there is no "Forgot password?" link or reset form.
9. **Given** a user has signed out, **When** a request is made with the session they signed out of, **Then** the service refuses it as not signed in.

---

### User Story 3 - Stay Signed In Across Reloads and Recover From Expiry (Priority: P1)

A signed-in customer reloads the page or returns later and is still signed in. If their session expires while they are typing a message, they are asked to sign in again and can send the message they had written without retyping it.

**Why this priority**: Customers switch tabs and reload often while troubleshooting. Repeated sign-ins or lost drafts would make the product frustrating during incidents.

**Independent Test**: Sign in, reload the page, and confirm the user is still signed in. Then let the session expire, type a message, submit it, sign in again, and confirm the draft is retained and can be sent.

**Acceptance Scenarios**:

1. **Given** a signed-in user, **When** they reload the page, **Then** the chat view opens without asking them to sign in again.
2. **Given** a signed-in user who has been idle beyond the idle limit, **When** they next send a message, **Then** the chat shows a message that the session has expired, asks them to sign in, and keeps the unsent text.
3. **Given** a session has expired with an unsent draft, **When** the user signs in again, **Then** the draft is still in the message box and can be sent without retyping.
4. **Given** the page is loading and it is not yet known whether the user is signed in, **When** the user looks at the page, **Then** only a busy indicator is shown, with neither the chat nor the sign-in screen.
5. **Given** the page is loading and the service cannot be reached, **When** restoring the session fails, **Then** an error with a retry action is shown and the chat stays hidden.
6. **Given** a reply is streaming, **When** the session expires before it ends, **Then** the reply finishes with its events unchanged, and the user's next request is handled as described in FR-015.
7. **Given** the app has found that the session expired, **When** the sign-in prompt is shown, **Then** no conversation content is visible or reachable until the user signs in, and after the same user signs in the conversation is shown again.
8. **Given** user A's session has expired with a conversation and a draft on the page, **When** user B signs in on that page, **Then** user B sees a new, empty chat with none of user A's messages or draft.

---

### User Story 4 - Keep Each User's Conversations Private (Priority: P1)

Each customer's conversation belongs only to them. Another user who learns or guesses the same conversation identifier cannot read, continue, or clear it. A visitor who is not signed in cannot use the chat at all.

**Why this priority**: Without ownership, anyone with a conversation identifier can read or alter another customer's support history, and anonymous traffic can consume the AI service quota.

**Independent Test**: Create two accounts. Have the first account send a message with a given conversation identifier. Have the second account send, read, and clear that same identifier, and confirm it is refused as not found. Separately, send a message while signed out and confirm it is refused.

**Acceptance Scenarios**:

1. **Given** a visitor who is not signed in, **When** they try to send a message or clear a conversation, **Then** the request is refused and the sign-in screen is shown.
2. **Given** user A has a conversation with identifier X, **When** user B sends a message using identifier X, **Then** user B's request is refused as "not found", and the response does not reveal that identifier X exists.
3. **Given** user A and user B each have their own conversation, **When** each sends messages, **Then** each sees only their own history, and neither user's earlier messages influence the other's replies.
4. **Given** user A clears conversation X, **When** user B later uses identifier X, **Then** user B starts a new, empty conversation with none of user A's earlier messages.
5. **(Required test: 401, send)** **Given** a request with no valid session (never signed in, signed out, or expired), **When** `POST /api/chat` is called directly, bypassing the screens, **Then** it is answered `401`, no reply stream starts, nothing is sent to the AI service, and no conversation is created or changed.
6. **(Required test: 401, clear)** **Given** a request with no valid session and an existing conversation X, **When** `DELETE /api/chat/{id}` is called directly for X, **Then** it is answered `401` and conversation X is unchanged.
7. **(Required test: 404, read)** **Given** user A has a conversation with identifier X, **When** signed-in user B attempts to read conversation X, **Then** the request is answered `404` and returns none of user A's messages and nothing about user A.
8. **(Required test: 404, continue)** **Given** user A has a conversation with identifier X, **When** signed-in user B calls `POST /api/chat` with identifier X, **Then** it is answered `404`, no reply stream starts, nothing is sent to the AI service, and user A's history is unchanged.
9. **(Required test: 404, delete)** **Given** user A has a conversation with identifier X, **When** signed-in user B calls `DELETE /api/chat/{id}` for X, **Then** it is answered `404`, the same answer as for an identifier that does not exist, and user A can still continue conversation X with its history intact.

---

### User Story 5 - Fair Usage and Brute-Force Protection (Priority: P2)

Each signed-in customer has their own message allowance, so one customer sharing a client address with others is not blocked by someone else's usage. Repeated failed sign-in attempts against one account are slowed down, so an attacker cannot guess passwords quickly.

**Why this priority**: Per-user limits replace the current per-address limit, which penalizes users behind shared networks. Brute-force protection is needed before the service is opened to public sign-up, but it does not block the first working version of sign-up and chat.

**Independent Test**: From one client address, have two accounts each send messages up to the limit and confirm both succeed. Then send one more message from one account and confirm it is refused with a retry time. Separately, submit repeated wrong passwords for one account and confirm later attempts are delayed.

**Acceptance Scenarios**:

1. **Given** a signed-in user has sent 20 messages within one minute, **When** they send a 21st, **Then** the message is refused with a message showing how long to wait before retrying.
2. **Given** two users share the same client address, **When** each sends 20 messages within one minute, **Then** both succeed, because the limit applies to each user, not to the address.
3. **Given** wrong passwords are submitted repeatedly for one account, **When** the fifth failed attempt occurs within 15 minutes, **Then** further attempts for that account are delayed, with the delay increasing after each further failure, up to 15 minutes.
4. **Given** one client address sends sign-in or sign-up requests faster than the allowed rate, **When** the limit is exceeded, **Then** further requests are refused with a retry time until the limit window passes.
5. **Given** 5 sign-up attempts for one email address within an hour, sent from different client addresses, **When** a further attempt arrives for that address, **Then** it is refused with a retry time, whether or not the address is registered.

---

### Edge Cases

- What happens when a visitor signs up with an email address that is already registered? The sign-up is refused with a neutral message that directs the user to sign in, or to contact support to reset their password. See Assumptions for the trade-off this creates.
- What happens when the same email address is entered with different letter case (for example, "Ana@Example.com" and "ana@example.com")? Both refer to the same account.
- What happens when the AI service is unavailable? Sign-up, sign-in, sign-out, and the sign-in screen still work. Only sending a message shows the existing retry message from `001-prd.md`.
- What happens when the service restarts? User accounts survive the restart. Active sessions and conversations do not, so users must sign in again and start their chats over.
- What happens when a user signs out in one browser tab while the chat is open in another? The other tab shows the sign-in screen on its next request and does not continue the conversation.
- What happens when a user sends a message at the exact moment their session expires? The message is not sent, the draft is kept, and the user is asked to sign in.
- What happens when a password is exactly 12 characters or exactly 128 characters? Both are accepted. A password of 129 characters or more is refused with a message stating the maximum length.
- What happens when two sign-ups for the same email address arrive at the same moment? Only one account is created. The other attempt gets the same neutral message as for a registered address.
- What happens when the account store is unavailable? Sign-up and sign-in show a friendly error and can be retried. No partial account is created, and the failure is not reported or counted as a wrong password.
- What happens when "Retry" or "New chat" is chosen after the session has expired? Nothing reaches the AI service and nothing is cleared. The user is asked to sign in, and can choose the action again afterwards.
- What happens when "Sign out" is chosen after the session has already expired? The sign-in screen is shown and the page discards the conversation and draft, without an error.
- What happens when "Sign out" is chosen while a reply is streaming? The reply stops, nothing from it appears afterwards, and the turn is not remembered.
- What happens when sign-out cannot reach the service? The user is told that sign-out did not complete and can retry. The app does not show them as signed out.
- What happens when another account signs in on the same browser while a tab still shows the earlier user's chat? Before that tab sends anything, it discards the earlier conversation and draft and shows a new chat for the current account.

## Requirements *(mandatory)*

### Functional Requirements

**Sign-up and sign-in**

- **FR-001**: Visitors MUST be able to create an account with an email address and a password, without an invitation or an allow-list.
- **FR-002**: Email addresses MUST be checked for a well-formed address before an account is created. Two addresses that differ only in letter case MUST be treated as the same address.
- **FR-003**: Passwords MUST be at least 12 characters and at most 128 characters long. No character-composition rules (such as required symbols or digits) apply.
- **FR-004**: Passwords that appear on a published common-passwords list MUST be refused at sign-up.
- **FR-005**: Passwords MUST never be stored, displayed, logged, or returned in readable form.
- **FR-006**: Sign-up for an email address that is already registered MUST be refused with a neutral message that does not confirm the address is registered and directs the user to sign in, or to contact support to reset their password.
- **FR-007**: A registered user MUST be able to sign in with their email address and password and land in the chat view.
- **FR-008**: A failed sign-in MUST show one generic message, "Email or password is incorrect", that is identical for an unregistered email address and a wrong password.
- **FR-009**: Sign-up, sign-in, and sign-out MUST all work in the existing chat application without a full page reload.

**Sessions**

- **FR-010**: A signed-in user MUST stay signed in across page reloads until the session expires or the user signs out.
- **FR-011**: A session MUST end after 8 hours without activity, or 7 days after sign-in, whichever comes first.
- **FR-012**: A signed-in user MUST be able to sign out. Signing out MUST end the session on the service, not only in the browser, and MUST replace the chat view with the sign-in screen.
- **FR-013**: Session credentials MUST NOT be readable by page scripts, and MUST NOT appear in responses other than the response that issues the session.
- **FR-014**: Requests that change data (creating an account, signing in, sending a message, clearing a conversation, signing out) MUST be protected against forged requests from other websites.
- **FR-015**: When a session expires during a chat, the unsent text MUST be kept, the user MUST be asked to sign in again, and the user MUST be able to send the kept text after signing in.

**Access control and conversation ownership**

- **FR-016**: Sending a message and clearing a conversation MUST be refused for any request that is not from a signed-in user, and the sign-in screen MUST be shown.
- **FR-017**: Each conversation MUST belong to the user who first uses its identifier. Any other user's request for that identifier MUST be refused as "not found", so the response does not reveal whether the identifier exists.
- **FR-018**: Conversation memory MUST be kept separately for each user and conversation identifier, so that the histories of two users can never mix, even if the same identifier is used by both at different times.
- **FR-019**: The "New chat" action MUST clear only the signed-in user's conversation.
- **FR-020**: User accounts MUST survive a service restart and MUST be stored in PostgreSQL, as the project constitution requires. Sessions, conversation ownership, and chat memory are held in process memory in this feature and are not required to survive a restart.
- **FR-037**: The chat page MUST NOT send one account's conversation or unsent text as another account, or show it to someone who signs in on that page as another account. When a different account signs in after an expiry, or when a tab's next action finds that the browser is now signed in as another account, the page MUST discard the conversation and unsent text it holds before sending anything, and start a new conversation.

**Rate limits and brute-force protection**

- **FR-021**: Each signed-in user MUST be limited to 20 messages per minute. Users who exceed the limit MUST see how long to wait before retrying.
- **FR-022**: Sign-in and sign-up requests MUST be rate limited per client address and per account (the submitted email address, ignoring letter case, whether or not it is registered). Sign-up MUST be limited to 5 attempts per hour per client address and 5 per hour per email address. Sign-in MUST be limited to 10 attempts per minute per client address, and per email address as set out in FR-023.
- **FR-023**: After five failed sign-in attempts for one email address within 15 minutes, further attempts for that address MUST be delayed, with the delay increasing after each further failure, up to 15 minutes. The delay MUST NOT block a correct sign-in from another client indefinitely.
- **FR-024**: Logs MUST NOT contain passwords, session credentials, or reset tokens. Email addresses MAY be logged only where needed to record a security event.

FR-025 to FR-027 (password reset) are deferred to [Out of scope (future)](#out-of-scope-future). Their numbers are not reused.

**Screens and signed-in view**

- **FR-033**: The signed-in chat header MUST show the user's email address and a "Sign out" button, alongside the existing "New chat" action.
- **FR-034**: While the session is being restored on page load, the app MUST show a busy indicator and neither the chat nor the sign-in screen. If restoring fails for any reason other than not being signed in, the app MUST show an error with a retry action and keep the chat hidden.
- **FR-035**: The sign-in and sign-up fields MUST identify themselves to browsers and password managers: `email` for the email field, `current-password` for the sign-in password, and `new-password` for the sign-up password.
- **FR-036**: The sign-in screen MUST show the text "Contact support to reset your password", presented as disabled: readable (including by screen readers), not a link, and doing nothing when activated.

**Reliability, accessibility, and other behavior**

- **FR-028**: Sign-in and sign-up MUST keep working when the AI service is unavailable.
- **FR-029**: Authentication forms MUST be fully usable with a keyboard, have labeled fields, announce errors to screen readers, and support password managers.
- **FR-030**: Validation errors MUST appear next to the field they refer to. Rate-limit responses MUST show a retry time.
- **FR-031**: The product MUST NOT offer anonymous chat. A visitor who is not signed in sees only the sign-in and sign-up screens.
- **FR-032**: Authentication MUST NOT change the format of any reply event (`thinking`, `token`, `done`, `error`): none is added, removed, renamed, or reshaped. Refusals for missing sign-in, forged requests, ownership, and rate limits MUST be given before a reply stream starts. A session that expires mid-stream is handled as described in FR-015.

### Tests Required Before Merge

The project constitution requires automated tests for these four behaviors.

| Required test | Acceptance scenarios |
|---|---|
| `401` for unauthenticated calls to both chat endpoints | User Story 4, scenarios 5 and 6 |
| `404` for another user's read, continue, and delete | User Story 4, scenarios 7, 8, and 9 |
| Password stored only as a hash | User Story 1, scenario 5 |
| Session cookie is `HttpOnly` | User Story 2, scenario 6 |

### Changes to Earlier Features

Every 001 and 003 requirement not listed here is unchanged.

| Earlier item | Change made by this feature |
|---|---|
| Anonymous chat (001, 003) | Sending a message and clearing a conversation require sign-in. |
| 001 FR-016 and 003 FR-037 (20 messages per minute per client) | The limit applies per signed-in user, not per client address. |
| 001 clearing an unknown conversation (reported as success) | Reported as "not found". "New chat" still behaves the same on screen. |
| 001 and 003 conversation memory | Kept per user and conversation identifier, and owned by one user. |
| Reply events (001, 003) | No change (FR-032). |
| Existing automated tests | May change only to sign in first and to reflect the changes in this table. None may be removed, newly skipped, or weakened otherwise. |

### Key Entities

- **User Account**: A person who can use the chat. Has a unique email address (case-insensitive), a protected password credential, and a creation date. Accounts have no roles, teams, or permission levels; all users have the same access. The only data this feature keeps across restarts.
- **Session**: A period during which a user is signed in on a given browser. Belongs to one user account, and ends on sign-out, after inactivity, or at its absolute limit. Lost on restart.
- **Conversation**: A chat thread identified by a conversation identifier. Owned by exactly one user account. Its memory and ownership are held in the service and are lost on restart.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% of attempts to send a message or clear a conversation without being signed in are refused, verified by automated tests.
- **SC-002**: In tests with two accounts using the same conversation identifier, no account can read, continue, or clear the other account's conversation. Zero such cases occur.
- **SC-003**: A new visitor can create an account, send a message, reload the page and remain signed in, and sign out, in one session, in under 3 minutes and with no errors.
- **SC-004**: After a correct sign-in, the chat view is shown to the user within 1 second under normal conditions, not counting the deliberate delay that protects passwords.
- **SC-005**: With sign-in enabled, the first part of a chat reply still appears within 2 seconds under normal conditions, the same target as `001-prd.md`.
- **SC-006**: Automated scans find zero passwords, session credentials, or reset tokens in logs, in responses returned to users (other than the response that issues the session), or in publicly downloadable application code.
- **SC-007**: With the AI service unavailable, 100% of sign-up, sign-in, and sign-out attempts in tests still complete as expected.
- **SC-008**: Under a test of 100 wrong-password attempts against one account within 5 minutes, no more than 5 attempts are processed without delay, and the delay increases with each further attempt.
- **SC-009**: Two users on the same client address can each send 20 messages within one minute without either being refused. The 21st message from one user is refused with a retry time, and the other user is not affected.
- **SC-010**: Users can complete sign-in, sign-out, and sign-up using only a keyboard and a screen reader, verified by an accessibility review of the authentication screens.
- **SC-011**: 100% of existing checks on reply event names and data pass with those expectations unchanged.
- **SC-012**: 100% of accounts created before a service restart can sign in after it.

## Assumptions

The following defaults were chosen where the PRD left a question open. Each one can be changed during `/speckit-clarify`.

- **Open registration**: Anyone can sign up. No allow-list of emails or domains. (Confirms the PRD's "A visitor can create an account" requirement.)
- **Email verification**: Not required in the MVP. Bot sign-ups are limited by the per-client-address sign-up rate limit (FR-022). Verification gating is deferred. The constitution requires email verification and CAPTCHA to be revisited before any public deployment with open registration.
- **Anonymous trial**: Not in the MVP. Sign-in is required before any chat (FR-031).
- **Duplicate email on sign-up**: Without email verification, a sign-up for a registered address is refused with a neutral message (FR-006). This means someone can tell whether an address is registered by trying to sign up with it. Full concealment would require verification. This trade-off is accepted for the MVP and should be confirmed.
- **Session lifetime**: 8 hours idle and 7 days absolute (FR-011). These are the PRD's suggested defaults.
- **Brute-force thresholds**: Five failed sign-ins per email address within 15 minutes, then increasing delay up to 15 minutes (FR-023). Chosen to avoid a permanent lockout that an attacker could use to block a real user. An attacker who keeps failing can still keep a chosen account delayed; this is accepted for the MVP.
- **Rate-limit state**: Message limits, sign-in and sign-up limits, and brute-force delays are held in process memory and reset on restart. Client addresses are determined as in feature 001.
- **Persistent accounts**: User accounts must survive restarts (FR-020). Chat memory and sessions do not. The constitution fixes PostgreSQL as the account store and requires that choice to be recorded in `002-prd-user-auth.md` before implementation.
- **Conversation ownership on restart**: Ownership records are lost on restart along with chat memory. This is accepted under `001-prd.md` and is confirmed as not requiring change.
- **Email case**: Email addresses are compared without regard to letter case (FR-002).
- **Single sign-in method**: Each user has one account and one password. No other sign-in methods are supported.
- **Forgotten passwords**: "Contact support" means the support channel the customer already uses. The app shows no contact address, and this feature gives support staff no tool for resetting a password.
- **Dependencies**: The chat behavior and its quality targets come from `001-tech-support-chat` and `003-thinking-answer-bubbles`; "first part of a chat reply" in SC-005 means the first visible output, thinking or answer. Sign-up and sign-in depend on the account store. `002-prd-user-auth.md` still lists password reset as in scope and must be brought in line before implementation, as the constitution requires.

### Out of Scope

- Social login (Google, GitHub), single sign-on, and enterprise identity providers.
- Multi-factor authentication and passkeys.
- Email verification gating and CAPTCHA.
- Account deletion and profile editing screens.
- Roles, permissions, teams, and organization accounts.
- Linking a chat user to a Caramel AI platform account, API keys, or billing data.
- Live account or billing lookups.
- Persistent chat history across sessions or restarts, and any operation that returns past conversations (feature 004 covers saving conversations).
- An administrative screen for managing users.
- Password reset by email (below).

## Out of scope (future)

Password reset is not built in this feature. Its earlier text is kept here for later delivery and creates no requirement or test now. When it is delivered, the common-passwords rule (FR-004) and forged-request protection (FR-014) apply to it, reset tokens must stay out of logs (FR-024), and the disabled text in FR-036 is replaced.

### User Story 6 - Reset a Forgotten Password (Priority: P3)

A customer who has forgotten their password requests a reset link by email, opens it, and sets a new password. The link works only once and only for a limited time.

**Why this priority**: Password reset is listed in the MVP scope, but sign-up, sign-in, and chat work without it. It depends on an email delivery service that is not yet chosen.

**Independent Test**: Request a reset for an existing account, use the link from the email to set a new password, sign in with the new password, and confirm the same link is refused on a second use.

**Acceptance Scenarios**:

1. **Given** a visitor enters an email address on the "Forgot password" form, **When** they submit it, **Then** they see the same confirmation message whether or not the address is registered.
2. **Given** a registered user opens a valid reset link, **When** they enter a new password that meets the password rules, **Then** the password is changed and they can sign in with it.
3. **Given** a reset link has already been used, **When** someone opens it again, **Then** the reset is refused and the user is directed to request a new link.
4. **Given** a reset link is older than its time limit, **When** the user opens it, **Then** the reset is refused and the user is directed to request a new link.
5. **Given** a password has just been reset, **When** the account had other active sessions, **Then** those sessions are ended.

### Password Reset Requirements

- **FR-025**: A visitor MUST be able to request a password reset link by email. The confirmation shown MUST be the same whether or not the address is registered.
- **FR-026**: A reset link MUST be usable once and MUST expire 60 minutes after it is issued.
- **FR-027**: A successful password reset MUST end all other active sessions for that account.

### Related Edge Case, Entity, and Assumptions

- What happens when a reset link is opened by someone other than the account owner? The link is still honored if it is valid, since the link itself is the proof of access. This is accepted because reset links are sent only to the registered address.
- **Password Reset Request**: A single-use, time-limited reset link issued to a registered email address. Becomes unusable once used or after 60 minutes.
- **Session** (addition): ends for every other session of the same user after a password reset.
- **Reset link lifetime**: 60 minutes, single use (FR-026).
- **Dependency**: Password reset depends on an email delivery service, which is an external dependency.

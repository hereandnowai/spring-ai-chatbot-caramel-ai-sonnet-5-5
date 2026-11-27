# Feature Specification: Separate Thinking and Answer Bubbles

**Feature Branch**: `003-thinking-answer-bubbles` (no git branch created by this step; work is on `main`)

**Created**: 2026-11-28

**Status**: Draft

**Input**: User description: "Show the assistant's thinking in its own bubble and the final answer in a separate bubble in the Caramel AI tech-support chat. Render answers as safe Markdown. Keep failures, retry, new chat, and rate limits working. Thinking is delivered as a separate `thinking` event, is never stored in conversation memory, and can be switched off by configuration. This feature extends feature 001 and keeps every 001 requirement that it does not change."

**Extends**: [Feature 001: Caramel AI Tech Support Chat Assistant](../001-tech-support-chat/spec.md). In this document, "001 FR-xxx" and "001 SC-xxx" refer to that specification. "Today" means the behaviour delivered by feature 001.

## Clarifications

### Session 2026-11-28

No one was available to answer questions, so each point below was decided with the most reasonable option. Change any of them before planning if needed.

- Q: When thinking is off, "the chat behaves exactly as it does today". Does that also turn off answer formatting? → A: No. The statement covers thinking only. Answer formatting (User Story 3) applies whether thinking is on or off.
- Q: What does N measure in "Thought for N seconds"? → A: The time on the customer's screen from the first thinking text to the first answer text, rounded to whole seconds, with a minimum of 1.
- Q: What is shown while thinking has arrived but no answer text yet? → A: The thinking bubble only. The answer bubble appears with the first answer text, or earlier if the reply fails or is interrupted, so that it can carry the error and Retry.
- Q: What happens if a reply finishes after thinking but with no answer text? → A: It is treated as a failed reply: the existing general error message and Retry appear, the thinking bubble is marked "Stopped", and the turn is not remembered.
- Q: If the reply fails after the answer has started, so thinking had already finished, how is the thinking bubble labelled? → A: "Stopped". The label describes the outcome of the whole reply. The bubble stays expanded or collapsed as it was.
- Q: How are images and unusual link types in answers handled? → A: Images are never loaded or displayed; their description is shown as text. Only web and email links are clickable.
- Q: May the service keep thinking text anywhere, such as in logs? → A: No. Thinking is passed to the customer and then discarded.
- Q: "All existing 001 tests still pass": may a test be edited if the internal design changes? → A: Only its setup or the internal mechanics it relies on. No 001 test may be removed or newly skipped, and no check of customer-visible or memory behaviour may be weakened.

### Session 2026-11-28 (planning)

Decided during planning, again with no one available to ask. Evidence is in [research.md](research.md).

- Q: Is the in-progress label "Thinking" (User Story 1, FR-002) or "Thinking..." (planning direction)? → A: "Thinking...", which contains the required word.
- Q: What if a reply finishes with no answer text and no thinking either? → A: It is a failed reply, handled as in FR-034, so an empty answer is never shown as complete or remembered.
- Q: The configured model produces thinking even when it is not asked to. What do FR-024 and "as it did before thinking was introduced" require? → A: With thinking off, the service asks for none and discards whatever arrives. No reasoning is shown anywhere, including inside the answer, where the current build very likely shows it. The waiting state lasts until the answer starts.
- Q: Very long replies are cut by the length limit with thinking on and off alike. Does this break FR-025 or SC-010? → A: No for FR-025, which compares on with off, and both have the same room. SC-010 applies to the evaluation test sets. A longer request may still be cut, and this is a known limit.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - See the Thinking Separately From the Answer (Priority: P1)

A customer sends a technical question. A "Thinking" bubble appears under their message and fills with the assistant's reasoning as it is produced. When the answer begins, the thinking bubble stops, shows "Thought for N seconds", and collapses. The answer then streams into its own bubble below. The customer can open the thinking bubble again whenever they want to see how the answer was reached.

**Why this priority**: This is the purpose of the feature. Customers see progress sooner and can check the reasoning without it being confused with the answer.

**Independent Test**: With thinking on, send a question that produces thinking. Confirm the thinking bubble fills progressively, collapses with a duration label when the answer starts, the answer appears in a separate bubble, and the thinking bubble can be opened and closed with the keyboard alone.

**Acceptance Scenarios**:

1. **Given** thinking is on and the customer has sent a question, **When** thinking text arrives, **Then** an expanded bubble labelled "Thinking" appears under their message and its text grows progressively.
2. **Given** thinking is streaming, **When** the first answer text arrives, **Then** the thinking bubble stops, is labelled "Thought for N seconds", and collapses, and the answer streams into a separate answer bubble below it.
3. **Given** a collapsed thinking bubble, **When** the customer activates its button with a pointer, the Enter key, or the Space key, **Then** it expands and shows the full thinking text; activating it again collapses it.
4. **Given** a thinking bubble in either state, **When** assistive technology reads its button, **Then** the reported expanded or collapsed state (`aria-expanded`) matches what is on screen.
5. **Given** thinking is streaming, **When** the customer collapses the bubble, **Then** it stays collapsed while more thinking arrives.
6. **Given** a customer using a screen reader, **When** a reply is produced, **Then** the streaming thinking text is not announced, and the answer is announced as it is today.
7. **Given** a conversation with several replies, **When** the customer opens an earlier thinking bubble, **Then** it shows the thinking for that reply only.
8. **Given** an earlier reply that had thinking, **When** the customer asks a follow-up, **Then** the assistant answers using the earlier questions and answers, and none of the earlier thinking is remembered or sent to the model.

---

### User Story 2 - Chat Normally When There Is No Thinking (Priority: P1)

An operator has turned thinking off, or the assistant produces no thinking for a particular reply. The customer sees no thinking bubble, and the chat behaves as it does today.

**Why this priority**: Thinking depends on a setting and on what the model returns. The chat must never show an empty or broken bubble, and operators need a safe way to turn the feature off.

**Independent Test**: Turn thinking off and run a multi-turn conversation, including a failure and a retry. Then turn it on and simulate a reply with no thinking. In both cases confirm no thinking bubble appears and behaviour matches feature 001.

**Acceptance Scenarios**:

1. **Given** thinking is off, **When** a customer sends a question, **Then** no thinking bubble appears and the waiting indicator and streamed answer behave as they do today.
2. **Given** thinking is on, **When** a reply contains no thinking, **Then** no thinking bubble appears for that reply.
3. **Given** thinking is off, **When** the model returns thinking anyway, **Then** none of it reaches the customer's browser.
4. **Given** thinking is on, **When** the only thinking received is empty or blank, **Then** no thinking bubble appears.
5. **Given** thinking is off, **When** the customer asks follow-ups, hits an error, retries, or starts a new chat, **Then** each behaves as in feature 001.

---

### User Story 3 - Read Well-Formatted Answers (Priority: P2)

A developer asks how to call the API or compare options. The answer shows headings, lists, tables, and code in a readable form. They copy a code example with one button and open a linked page without losing the chat.

**Why this priority**: Support answers often contain code, steps, and comparisons that are hard to follow as raw text. It improves every answer but the chat works without it.

**Independent Test**: Feed an answer that contains each supported kind of formatting, a link, and raw HTML. Confirm the formatting is shown, Copy places the exact code on the clipboard, the link opens in a new tab, and the HTML appears as text.

**Acceptance Scenarios**:

1. **Given** an answer containing paragraphs, headings, ordered and unordered lists, a table, inline code, and a fenced code block, **When** it is displayed, **Then** each appears in its formatted form.
2. **Given** an answer with a fenced code block, **When** the customer activates its "Copy" button, **Then** exactly the code in that block is placed on the clipboard and the customer is told it was copied.
3. **Given** an answer containing a link, **When** the customer activates it, **Then** the page opens in a new tab, the link carries `rel="noopener noreferrer"`, and the chat stays as it was.
4. **Given** an answer containing `<img src=x onerror=alert(1)>` and `<script>` content, **When** it is displayed, **Then** both appear as visible text, nothing runs, and no element is created from them.
5. **Given** thinking that contains formatting marks or HTML, **When** it is displayed, **Then** it appears as plain text exactly as received.
6. **Given** a customer message containing formatting marks, **When** it is displayed, **Then** it appears as typed, as it does today.
7. **Given** a streaming answer with an unfinished construct, such as an open code block, **When** more text arrives, **Then** the answer stays readable throughout and is correctly formatted once complete.

---

### User Story 4 - Failures and Actions Keep Working (Priority: P2)

A reply fails or is cut off while the assistant is thinking or answering, or the customer changes their mind and starts a new chat. The customer sees what happened, can retry, and never gets stale or mixed content.

**Why this priority**: Thinking adds a new stage in which things can go wrong. Error recovery from feature 001 must keep working in that stage too.

**Independent Test**: Simulate a failure during thinking and another during answering, retry each, choose "New chat" while thinking, and trigger the rate-limit, busy, timeout, and provider errors.

**Acceptance Scenarios**:

1. **Given** thinking is streaming and no answer text has arrived, **When** the reply fails or is interrupted, **Then** the thinking bubble is marked "Stopped" and an answer bubble shows the existing error banner with Retry.
2. **Given** an answer is streaming, **When** the reply fails or is interrupted, **Then** the partial answer stays and is marked incomplete, the answer bubble shows the existing error banner with Retry, and the thinking bubble is marked "Stopped".
3. **Given** a failed reply, **When** the customer chooses Retry, **Then** its thinking and answer bubbles are cleared, the same question is sent again without being retyped or shown twice, and a fresh reply starts.
4. **Given** thinking is streaming, **When** the customer chooses "New chat", **Then** the reply stops, the screen clears, nothing from the stopped reply appears afterwards, and the next message starts a fresh conversation.
5. **Given** a rate-limit, busy, timeout, or provider error, **When** it occurs, **Then** the customer sees the same message, wait hint, and retry choice as in feature 001.

---

### Edge Cases

- Thinking arrives after the answer has started: it is added to the end of the thinking bubble. The bubble is not reopened, its label does not change, and the answer is not affected. If the customer has it open, the new text appears there.
- The first thinking of a reply arrives after the answer has started: a thinking bubble is added above the answer, already collapsed, labelled "Thought for 1 second".
- Thinking and answer text arrive together: each goes to its own bubble, and none of one appears in the other.
- Thinking is very long: the bubble stops growing at a maximum height and the text scrolls inside it, including with the keyboard. While thinking streams, the newest text stays in view unless the customer has scrolled back.
- The thinking stream is empty or contains only blank text: no thinking bubble is shown.
- A reply ends after thinking with no answer text: it is handled as a failure (see Clarifications), so the customer is never left with thinking and no explanation.
- A failure happens before any output, including a rejected request: no thinking bubble appears and the error is shown as today.
- Thinking takes a long time: the 60-second reply limit covers thinking and answer together. Thinking counts as output, so the customer is not shown a timeout for a missing first output while thinking is arriving.
- A follow-up question: the assistant remembers earlier questions and answers but not earlier thinking. If a follow-up depends on something that appeared only in thinking, the assistant asks for the context rather than claiming to remember it.
- A client built before this feature, which does not know the `thinking` event: it ignores that event and still shows the complete answer.
- The customer types or sends while the assistant is thinking: input is disabled until the reply completes or fails, as for a streaming answer today.
- The page is reloaded or closed: thinking is lost along with the rest of the conversation.
- An answer contains a link with any other address type, such as one that would run script: it is shown as text and cannot be activated.
- An answer refers to an image: nothing is fetched or displayed; the image description is shown as text.
- A table or code line is wider than the bubble: it scrolls sideways within the bubble and does not widen the chat.
- Copying fails, for example because the browser blocks clipboard access: the customer is told it failed, and the code can still be selected by hand.

## Requirements *(mandatory)*

### Functional Requirements

**Thinking bubble**

- **FR-001**: When thinking is on and a reply contains thinking, the system MUST show it in a thinking bubble that is visually distinct from the answer bubble, placed under the customer's message and above the answer.
- **FR-002**: Thinking text MUST appear progressively as it is produced. The bubble MUST be expanded and labelled "Thinking" while thinking is in progress.
- **FR-003**: Before any output arrives, the waiting state MUST be as it is today. While only thinking has arrived, no empty answer bubble is shown.
- **FR-004**: When the first answer text arrives, the thinking bubble MUST stop its in-progress state, show "Thought for N seconds" ("1 second" when N is 1), and collapse. N is measured as defined in Clarifications.
- **FR-005**: The answer MUST stream into its own answer bubble below the thinking bubble.
- **FR-006**: Customers MUST be able to expand and collapse every thinking bubble, in every state, with a button that works by pointer and keyboard and reports its expanded or collapsed state (`aria-expanded`) and the content it controls.
- **FR-007**: Apart from the single automatic collapse in FR-004, only the customer changes whether a thinking bubble is open. New thinking text MUST NOT reopen a collapsed bubble.
- **FR-008**: Screen readers MUST NOT announce thinking text while it streams, including thinking that arrives after the answer has started. The answer bubble MUST be announced as it is today.
- **FR-009**: A thinking bubble MUST have a maximum display height, with longer text scrolling inside it as described in Edge Cases.
- **FR-010**: Thinking MUST be shown as plain text that keeps its line breaks. Formatting marks, HTML, and links in thinking MUST NOT be interpreted.
- **FR-011**: No thinking bubble may be shown when thinking is off, when a reply has none, or when it is empty or blank.
- **FR-012**: Thinking that arrives after the answer has started MUST be added to that reply's thinking bubble as described in Edge Cases.
- **FR-013**: Each reply's thinking MUST stay with that reply and remain available on the page until New chat or reload.

**Reply delivery**

- **FR-014**: Thinking MUST be delivered as its own event type, named `thinking`, whose data is a JSON string, encoded the same way as `token` events.
- **FR-015**: `token` events MUST carry answer text only. Thinking MUST NEVER appear in them, and answer text MUST NOT appear in `thinking` events.
- **FR-016**: Thinking and answer text MUST be passed on as soon as they arrive. A reply stream may mix the two, and still ends with exactly one completion or error event. The existing `token`, `done`, and `error` events keep their meaning and format.
- **FR-017**: A client that does not recognise the `thinking` event MUST still be able to show the complete answer, by ignoring unknown events.

**Memory, privacy, and guardrails**

- **FR-018**: Thinking MUST NOT be written to conversation memory or sent back to the model on later turns. For each successfully completed turn, only the customer's message and the final answer text are remembered.
- **FR-019**: A failed, interrupted, or cancelled turn MUST add nothing to conversation memory, so a retry does not duplicate the turn.
- **FR-020**: The running service MUST NOT keep thinking anywhere else, including logs or any lasting storage.
- **FR-021**: The scope, accuracy, and disclosure rules of feature 001 (001 FR-008 to FR-012, FR-018, and FR-019) MUST apply to thinking as well as to answers.
- **FR-022**: The assistant's standing instructions MUST NOT contain anything that would be unsafe for a customer to see, because thinking may reflect them.

**Configuration**

- **FR-023**: Operators MUST be able to turn thinking on or off with a configuration setting (`support.reply.thinking.enabled`), without changing code. The default is on. A change may require a service restart.
- **FR-024**: When thinking is off, the service MUST NOT ask the model for thinking, MUST NOT send any thinking to the customer even if the model returns some, and the chat MUST behave as it did before thinking was introduced.
- **FR-025**: Turning thinking on MUST NOT reduce the room available for the answer: an answer that would be complete with thinking off MUST NOT be cut short because thinking used up the reply's length allowance.

**Answer formatting**

- **FR-026**: Answers MUST be displayed with Markdown formatting for paragraphs, headings, ordered and unordered lists, tables, inline code, and fenced code blocks, both while streaming and when complete.
- **FR-027**: Every fenced code block MUST have a "Copy" button, usable by pointer and keyboard, that copies exactly the code in that block and tells the customer whether copying succeeded.
- **FR-028**: Web and email links in answers MUST open in a new tab with `rel="noopener noreferrer"`. Links with any other address type MUST NOT be clickable.
- **FR-029**: Raw HTML in model output MUST NEVER be rendered as HTML. It MUST appear as text, with no script execution and no injected elements.
- **FR-030**: Images referenced in answers MUST NOT be loaded or displayed.
- **FR-031**: Wide tables and code blocks MUST scroll within the answer bubble.
- **FR-032**: Customer messages MUST continue to be shown as plain text.

**Failures, retry, new chat, and limits**

- **FR-033**: When a reply fails or is interrupted while thinking or answering, the existing error banner and Retry MUST appear on the answer bubble, and any thinking bubble for that reply MUST be marked "Stopped". Thinking already received stays available.
- **FR-034**: A reply that finishes after thinking with no answer text MUST be treated as failed, as decided in Clarifications.
- **FR-035**: Retry MUST clear both the thinking and the answer of the failed reply and start the reply again.
- **FR-036**: "New chat" during thinking MUST stop the reply, clear the screen and the conversation's memory, and prevent any later text from the stopped reply from appearing.
- **FR-037**: Error messages, retry behaviour, input limits, and the limit of 20 messages per minute per client MUST remain as in feature 001, including the rate-limit, busy, timeout, and provider errors.
- **FR-038**: The 60-second reply limit (001 FR-015) MUST cover thinking and answer together. Any shorter limit on waiting for the first output MUST be met by either thinking or answer text.

### Changes to Feature 001 Requirements

Every 001 requirement not listed here is unchanged.

| 001 item | Change made by this feature |
|---|---|
| FR-002 (progressive reply) | Applies to thinking and answer alike. |
| FR-003, SC-001 (first part within 2 seconds) | "First part" now means the first visible output, whether thinking or answer. |
| FR-004 (conversation stays visible) | Also covers thinking bubbles; answers are now formatted. |
| FR-005, FR-007 (conversation memory) | Memory holds customer messages and final answers only, never thinking. |
| FR-008 to FR-012, FR-018, FR-019, SC-004, SC-007 (guardrails and disclosure) | Also apply to thinking. |
| FR-015, SC-008 (60-second limit, no indefinite wait) | The limit covers thinking and answer together; thinking with no answer ends as a failure. |

### Key Entities *(include if feature involves data)*

- **Reply** (extends the 001 entity): The assistant's response to one customer message. Has an answer and optionally thinking. Its status (complete, streaming, interrupted, or failed) is as in 001.
- **Thinking**: The model's reasoning for one reply. Plain text that grows as it arrives, with a state (in progress, finished, or stopped) and a duration. It exists only on the customer's page and is never remembered or saved.
- **Answer**: The final reply text, formatted for display. It is the only part of a reply that conversation memory keeps.
- **Conversation memory** (unchanged owner and lifetime): Ordered customer messages and final answers for one conversation.
- **Thinking setting**: An operator's on or off choice that applies to all replies.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Under normal conditions, the first visible output of a reply (thinking or answer) appears within 2 seconds of submission for at least 95% of messages.
- **SC-002**: Across all automated tests, including mixed and late thinking, failed turns, and follow-ups, 0 characters of thinking appear in an answer bubble, in stored conversation memory, in what is sent to the model on later turns, or in the service's logs.
- **SC-003**: 100% of the existing feature 001 tests pass, with none removed, newly skipped, or weakened.
- **SC-004**: In tests where model output contains `<img src=x onerror=alert(1)>` and `<script>`, both appear as text in 100% of cases, with 0 scripts run and 0 elements created from them.
- **SC-005**: In 100% of tests with thinking off, absent, or blank, 0 thinking bubbles appear.
- **SC-006**: Using only a keyboard, 100% of thinking bubbles can be opened and closed, and the reported state matches the screen in every check.
- **SC-007**: In 100% of simulated failures during thinking and during answering, the customer sees the existing error message and Retry on the answer bubble and a thinking bubble marked "Stopped"; after Retry the question appears once with exactly one reply.
- **SC-008**: Every supported kind of formatting displays correctly in 100% of tests, and Copy yields text identical to the code block.
- **SC-009**: With thinking on, in the off-topic, pricing, and account test sets, 0 thinking texts or answers state an unsupported price, quota, or account fact or contain a credential, and the 001 SC-003 target for off-topic declines is still met.
- **SC-010**: With thinking on, 0 answers in the evaluation test sets are cut short by the reply length limit.

## Assumptions

- Feature 001 is implemented and is the baseline. User accounts and sign-in (feature 002) are not part of this feature: it neither adds nor requires them, and the per-client message limit stays as it is.
- Whether the configured model supplies thinking has not been verified. Planning must verify it and decide how thinking is obtained. Whatever the method, every requirement here applies; if no thinking is available, User Story 2 describes the result.
- Thinking is shown as the model produces it. It is not edited, summarised, translated, or filtered before display, and its language and quality are not guaranteed.
- Thinking may paraphrase the assistant's standing instructions. This is accepted because the project constitution requires those instructions to hold nothing unsafe to show. Any change to them must be checked against the guardrails, as the constitution requires.
- The maximum thinking height is about a dozen lines of text; planning sets the exact value.
- Code colouring (syntax highlighting) and a Copy button for thinking are not required.
- The measured response time in SC-001 depends on the model provider and is checked with live messages rather than automated tests alone.
- The project constitution requires the API description in `001-prd.md` Section 8 and the 001 event contract to include the `thinking` event before implementation starts.
- Out of scope: saving thinking or conversations to a database (feature 004 covers that), showing thinking for reloaded chats, and letting the customer choose how much the assistant thinks. All feature 001 exclusions also still apply to this feature.

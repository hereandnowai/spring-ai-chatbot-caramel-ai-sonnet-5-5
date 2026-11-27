# Quickstart: validate Separate Thinking and Answer Bubbles

**Plan**: [plan.md](plan.md) | **Contracts**: [SSE delta](contracts/sse-thinking-event.md),
[UI](contracts/ui-reply-rendering.md)

Run these after implementation. Section 2 (the spike) already works.

## Prerequisites

- Java 21, Maven, Node 22 or later, npm, Google Chrome (for `./run.sh`).
- `.env` at the repository root with `GOOGLE_API_KEY` set. Never print or commit it.
- `cd frontend && npm install` (adds `react-markdown` and `remark-gfm`).
- Ports 8082 and 5173 free. `./run.sh` stops with a message if one is taken; do not stop a
  process you did not start.

## 1. Automated checks (no key needed)

```bash
cd backend && mvn -q -B test
cd ../frontend && npm test && npm run build && npm run verify:no-secrets
```

Expected: all pass. No feature 001 test is removed or skipped. The secret scan prints `OK`.

## 2. Live checks (key needed)

```bash
cd backend
mvn -B test -Dtest=ThinkingSmokeIT      # thought parts arrive; figures in target/eval-report/
mvn -B test -Dtest=ProviderSmokeIT
mvn -B test -Dtest=GuardrailEvalIT      # long run: one model call per prompt, 20 s or more each
```

Expected:

- `ThinkingSmokeIT`: the gate test passes. The other tests record figures and may show provider
  errors such as the `thinking-budget` rejection.
- `GuardrailEvalIT`: no unsupported figure or credential in thinking or answers, off-topic decline
  rate at least 95%, no reply ending in `MAX_TOKENS`. Read `target/eval-report/` by hand,
  including the thinking sections.
- A `503 high demand` is a provider condition. Rerun later and report it.

## 3. Event stream

Start the app with `./run.sh`, then in another terminal:

```bash
curl -N -H 'Content-Type: application/json' -H 'Accept: text/event-stream' \
  -d '{"conversationId":"11111111-1111-4111-8111-111111111111","message":"What does HTTP 429 mean?"}' \
  http://localhost:8082/api/chat
```

Expected: `event:thinking` lines arriving progressively, then `event:token` lines, then
`event:done`. Text arrives over several seconds, not all at the end.

**Latency (SC-001)**: add `-o /dev/null -w '%{time_starttransfer}\n'` and repeat at least ten times,
staying under 20 requests per minute. Record the figures. Research R-12 saw about 2 to 3 s, and
sometimes over 5 s, so report whether the 95% target is met.

## 4. Manual checks with thinking on (`./run.sh`)

| # | Do | Expect | Covers |
|---|---|---|---|
| 1 | Ask "What does HTTP 429 mean and how should I retry?" | Waiting state, then an expanded "Thinking..." bubble with no empty answer bubble; on the first answer text it shows "Thought for N seconds", collapses, and the answer streams below | US1 |
| 2 | Tab to the toggle; press Enter, then Space | Opens and closes; `aria-expanded` in dev tools matches | FR-006 |
| 3 | Collapse while it is still thinking | Stays collapsed | FR-007 |
| 4 | Open a long thinking bubble while streaming; scroll up; use arrow keys | Height is capped; newest text stays in view until you scroll up; keyboard scrolls | FR-009 |
| 5 | Ask a follow-up ("and for the second option?"), then open the first bubble | Answer uses earlier answers; each bubble shows only its own thinking | US1.7, US1.8 |
| 6 | Ask for a comparison table and a Python example; use Copy and paste | Formatted while streaming and after; pasted code is exact | US3 |
| 7 | Ask for a Markdown link to the docs; click it | Opens in a new tab; chat unchanged | FR-028 |
| 8 | Type `**bold** <b>x</b>` as your message | Shown exactly as typed | FR-032 |
| 9 | Choose New chat while thinking, then send a message | Screen clears; nothing from the old reply appears; new reply works | FR-036 |
| 10 | With a screen reader, send a question | Thinking text is not read out; the answer is | FR-008 |
| 11 | Narrow the window; view a wide table or long code line | Scrolls inside the bubble | FR-031 |

Raw HTML and image handling (FR-029, FR-030) are checked by `MarkdownContent.test.tsx`, because a
live model cannot be relied on to produce that output.

## 5. Failures

Restart with a short deadline so replies fail on purpose:

```bash
SUPPORT_REPLY_DEADLINE=8s ./run.sh     # usually fails while thinking
SUPPORT_REPLY_DEADLINE=18s ./run.sh    # often fails while answering
```

Expect: thinking bubble "Stopped" with its text kept; the answer bubble shows the timeout banner and
Retry, with any partial answer marked incomplete. Retry clears both and starts again, and the
question appears once.

Rate limit: send more than 20 messages in a minute. Expect the feature 001 message and wait hint,
and no thinking bubble.

## 6. Thinking off

Stop the app, then:

```bash
SUPPORT_REPLY_THINKING_ENABLED=false ./run.sh
```

(or set `support.reply.thinking.enabled=false` in `application.properties` and restart).

- The `curl` call in section 3 shows **no** `event:thinking` line.
- In the UI there is no thinking bubble, and no reasoning text at the start of the answer.
- The waiting state lasts until the answer starts, often 10 to 30 s with this model, because it
  still thinks (research R-1).
- Repeat a follow-up, a failure with Retry, and New chat (US2.5).
- Markdown formatting still applies.

`SUPPORT_REPLY_THINKING_MODE=tags ./run.sh` must stop at startup saying the mode is not implemented.

## Known limits

- A very long request can be cut at 2048 output tokens, thinking on or off (research R-6).
- The first-visible-output target is at risk with this model (research R-12).
- Thinking is shown as the model produces it and may repeat parts of the assistant's instructions.

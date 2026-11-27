# Implementation Plan: Separate Thinking and Answer Bubbles

**Branch**: `003-thinking-answer-bubbles` (work is on `main`) | **Date**: 2026-11-28 |
**Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/003-thinking-answer-bubbles/spec.md`, extending
[feature 001](../001-tech-support-chat/plan.md)

## Summary

Show the model's reasoning in its own collapsible bubble, the answer in a second bubble rendered as
safe Markdown, and keep every failure, retry, new-chat, and limit behaviour.

The gating spike is done. `gemma-4-26b-a4b-it` returns native thought parts through the Spring AI
Google GenAI starter, flagged `isThought`, so the **native path** is used and the tagged-text
fallback is not built. The service reads every generation from `.stream().chatResponse()`, emits
`Thinking` or `Token` events, and writes chat memory itself, with the answer only, after a turn
succeeds. The browser gets a new SSE `thinking` event.

The spike also found things that change the design ([research.md](research.md)):

| Finding | Consequence |
|---|---|
| The model thinks even when thoughts are not requested | Thinking-off mode must drop thought parts in the service (R-1) |
| Today's `.content()` call very likely shows that reasoning inside the answer | Fixed by this feature (R-1) |
| At 1024 output tokens a long question returned no answer at all | Limit becomes 2048 (R-6) |
| Removing the memory advisor leaves the blocking provider call on the request thread | Add `subscribeOn(boundedElastic)` (R-4) |
| The 55 s SDK timeout cuts a stream before the 60 s deadline | Provider timeout becomes 65 s (R-5) |
| First visible output usually took 2.0 to 2.9 s, and 5.4 s in 2 of 13 runs | SC-001 is at risk (R-12) |

## Technical Context

**Language/Version**: Java 21; TypeScript 5.6 on Node (22 or later)

**Primary Dependencies**:
- Backend: Spring Boot 4.1.1, Spring AI 2.0.1 (`spring-ai-starter-model-google-genai`),
  `google-genai` 1.65.0. No new dependency.
- Frontend: React 19, Vite 6. **New**: `react-markdown@^10.1.0`, `remark-gfm@^4.0.1`.

**Storage**: None. Process-local `MessageWindowChatMemory`. Thinking is never stored.

**Testing**: JUnit 5, Mockito, `StepVerifier`, MockMvc; Vitest and React Testing Library. Live
`*IT` tests run only by name with `GOOGLE_API_KEY` set. Baseline on 2026-11-28: 34 backend tests
pass in the default suite. The frontend baseline was not run (`node_modules` not installed).

**Target Platform**: Linux or macOS server (JVM) plus a static browser bundle.

**Project Type**: Web application (backend + frontend).

**Performance Goals**: First visible output (thinking or answer) within 2 s for 95% of messages
(SC-001, at risk, R-12). Every reply ends within 60 s.

**Constraints**: API key backend-only. Thinking never in memory, logs, or `token` events. No raw
HTML rendering. First-output timeout 30 s, deadline 60 s, provider timeout 65 s. 2048 output
tokens. 20 messages per minute per client.

**Scale/Scope**: Unchanged MVP: single instance, in-process state.

No item is left as NEEDS CLARIFICATION.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.* Constitution v2.1.0.

| # | Principle | Pre-research | Post-design | How the plan satisfies it |
|---|---|---|---|---|
| I | Scope Discipline | PASS | PASS | Thinking bubbles and Markdown are explicitly requested (spec, constitution 2.1.0). No persistence, RAG, tools, or auth work. The unused fallback splitter is not built. |
| II | Secrets in backend | PASS | PASS | No new secret. Key handling unchanged. The build must pass `verify:no-secrets`. Model output is rendered without raw HTML. The spike redacts the key from provider errors. |
| III | Grounded persona | PASS | PASS | Persona stays in `support-system.st`, unchanged. The prompt holds nothing unsafe to show. Guardrail evals now check thinking as well as answers (R-11). |
| IV | Resilient streamed calls | PASS | PASS | Separate `thinking` event, never in `token`. Separate collapsible bubble, silent to screen readers while streaming. Thinking never in memory. `support.reply.thinking.enabled`, default true. Explicit timeouts, error mapping, and retry kept. Latency "SHOULD" is a recorded risk (R-12). |
| V | Layered, config-driven | PASS (contract update required) | PASS (contract update required) | `web` only encodes events; `chat` holds routing and memory; `config` holds beans and properties. Model name stays a property. Memory is Spring AI `ChatMemory`. The contract change is required work below, **before feature code**. |
| VI | Authenticated access | PASS (not affected) | PASS (not affected) | No endpoint, session, ownership, or rate-limit change. |

**Existing gap, not caused or widened by this feature**: the code has no authentication yet
(feature 002 is specified, not built), so the running application does not meet Principle VI, and
memory is keyed by `conversationId` only, not by user and conversation as Principle V says. The
spec excludes feature 002 from this work. The gates above judge this feature's changes.

| Constraint or quality gate | Status |
|---|---|
| Technology and model unchanged; timeouts in properties | PASS |
| Prompt or guardrail change verified with off-topic and pricing prompts | PASS: prompt unchanged; evals run anyway because thinking becomes visible |
| `CLAUDE.md` current | Required work below |
| Pull request states how it was verified | At merge |

**Gate result**: no violations. The contract and document updates are required work.

## Required contract and document updates (first tasks, before feature code)

| File | Change |
|---|---|
| `001-prd.md` Section 8 | `POST /api/chat` streams `thinking`, `token`, `done`, `error`; thinking is not remembered; `support.reply.thinking.enabled` |
| `specs/001-tech-support-chat/contracts/sse-events.md` | `stream = *(thinking / token) (done / error)`; add the `thinking` event; first **visible output** latency and timeout wording; replace "restore memory on failure" with "write memory only on success"; empty answer is an error ([delta](contracts/sse-thinking-event.md)) |
| `specs/001-tech-support-chat/contracts/chat-api.openapi.yaml` | Description of the 200 response names `thinking` (text only; no schema change) |
| `CLAUDE.md` architecture notes | `thinking` event; answer-only memory written by `ChatService` (no memory advisor); thinking setting; "first visible output" latency; the three changed properties; `ThinkingSmokeIT` command; correct `prd.md` references to `001-prd.md` |

## Design

### Backend

1. **Routing** (R-2): `.stream().chatResponse()`, all of `getResults()`, classified by
   `ReplyPartClassifier` (R-8). Empty text skipped.
2. **Pipeline order**: see [data-model.md](data-model.md). Three points matter:
   `subscribeOn(boundedElastic)` directly after `chatResponse()`; both deadlines **before** thoughts
   are filtered out; memory commit **before** `Done`.
3. **Memory** (R-3): no `MessageChatMemoryAdvisor`; history passed with `.messages(..)` then
   `.user(..)`; one `add` of user and answer on success, through
   `ConversationRegistry.commitTurn`; `restoreMemory` removed. Busy and cancel behaviour unchanged.
   Any failure after the turn is claimed must still end the turn, so work after the claim happens
   inside the reactive chain.
4. **Blank answer** (R-9): `Failed(INTERNAL_ERROR)`, nothing written.
5. **Thinking off** (R-7): `.options(GoogleGenAiChatOptions.builder().includeThoughts(false))` plus
   server-side filtering.
6. **HTTP**: `ChatEvent.Thinking` maps to SSE `thinking` with JSON-string data. The pre-stream rule
   still looks only at a first `Failed` event with a provider code.
7. **Properties**: see the table in [data-model.md](data-model.md).

### Frontend

1. `types/chat.ts`: `thinking` event; `thinking`, `thinkingStatus`, `thinkingStartedAt`,
   `thinkingEndedAt`.
2. `api/sseParser.ts`: decode `thinking` like `token`.
3. `hooks/useChat.ts`: the transitions in [data-model.md](data-model.md). A thinking event moves the
   phase to `streaming`. Retry clears thinking and content. Events from an aborted request are
   ignored, and its cleanup must not release a newer request.
4. `components/ThinkingBubble.tsx` (new) and `components/MessageBubble.tsx`: per the
   [UI contract](contracts/ui-reply-rendering.md).
5. `components/MarkdownContent.tsx` (new): per R-14. Assistant answers only; user messages stay
   plain text. The streaming cursor sits after the Markdown block.
6. `styles.css`: thinking bubble, Markdown spacing, `white-space: normal` for Markdown inside the
   `pre-wrap` bubble, `min-width: 0` and horizontal scroll for tables and code.

## Project Structure

### Documentation (this feature)

```text
specs/003-thinking-answer-bubbles/
├── spec.md
├── plan.md                          # this file
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── sse-thinking-event.md        # delta to the 001 SSE contract
│   └── ui-reply-rendering.md
├── checklists/requirements.md
└── tasks.md                         # from /speckit-tasks
```

### Source Code (changes only)

```text
backend/src/main/java/ai/caramel/support/
├── chat/
│   ├── ChatEvent.java               # + Thinking
│   ├── ChatService.java             # chatResponse routing, own memory writes
│   ├── ConversationRegistry.java    # + commitTurn
│   ├── ReplyPartClassifier.java     # new
│   └── NativeThoughtClassifier.java # new
├── config/
│   ├── ChatClientConfig.java        # memory advisor removed
│   ├── ReplyClassifierConfig.java   # new: bean chosen by thinking.mode
│   └── SupportProperties.java       # + Reply.Thinking; provider default 65s
└── web/ChatController.java          # + thinking event
backend/src/main/resources/application.properties
backend/src/test/java/ai/caramel/support/live/ThinkingSmokeIT.java   # written during planning

frontend/
├── package.json, package-lock.json  # two dependencies
├── src/types/chat.ts, src/api/sseParser.ts, src/hooks/useChat.ts, src/styles.css
├── src/components/MessageBubble.tsx
├── src/components/ThinkingBubble.tsx    # new
├── src/components/MarkdownContent.tsx   # new
└── tests/                               # see below
```

**Structure Decision**: The existing two-project layout and the `web` / `chat` / `config` layers.

## Test Strategy

Tests are written with the code they cover. No feature 001 test is removed, skipped, or weakened;
only setup and internal mechanics change.

### Backend unit and web (mocked `ChatModel`, no key)

| Class | Status | Covers |
|---|---|---|
| `chat/ChatServiceThinkingTest` | new | Thought and answer in the **same** response and in **separate** ones, late thinking: event types and order. After `Done` memory is exactly `[UserMessage, AssistantMessage(answer only)]`. Follow-up prompt is system, history, user, with no thought text. Failed and cancelled turns leave seeded memory unchanged and free the conversation. Thoughts-only and empty completions end as `INTERNAL_ERROR`. Empty text skipped. Thinking off: no `Thinking` events; prompt options have `includeThoughts=false` and keep model, temperature, and token limit. Thinking alone meets the first-output timeout, on and off. A blocking model does not block `subscribe()`. A canary thought never appears in captured logs. |
| `chat/ConversationRegistryCommitTest` | new | `commitTurn` runs for the current turn, not after `remove`, not for an older turn; New chat racing completion leaves memory empty |
| `config/ReplyThinkingPropertiesTest` | new | Defaults `enabled=true`, `mode=native`; binding; `mode=tags` fails startup |
| `chat/ChatServiceStreamTest` | update | Remove advisor from setup; existing assertions kept |
| `chat/ChatServiceFailureTest` | update | Same; failed-turn memory assertion kept |
| `chat/MemoryWindowTest` | update | Window assertions kept; also assert answers are stored |
| `chat/ConversationIsolationTest` | update | Isolation assertions kept; also assert exact stored messages |
| `TestSettings` | update | New `Thinking` component; helper for thinking off |
| `web/ChatControllerStreamTest` | update | New case: `event:thinking` frames with JSON-string data, newline escaped, ordered before `token`; failure after thinking is an in-stream `error`; 503 case unchanged |
| `web/StreamingFlushTest` | update | New case: a stub that blocks its subscribing thread, as the SDK does; `thinking` arrives well before `done` |

Unchanged: `ClearConversationTest`, `ConversationBusyTest`, `ApiKeyLeakTest`,
`RateLimitFilterTest`, `ConversationExpiryTest`, `GenAiClientTransportTest`.

`ThinkingTagSplitterTest` is not written, because the fallback path is not built.

### Backend live (opt-in)

| Class | Status | Covers |
|---|---|---|
| `live/ThinkingSmokeIT` | written, gate passes | R-1 gate and measurements |
| `live/ProviderSmokeIT` | update | Assert on non-thought generations; `getResult()` is now a thought |
| `live/GuardrailEvalIT` | update | Collect thinking separately; figure and credential checks on both; prompt fragment fails answers and is reported for thinking; fail on a final `MAX_TOKENS`; bounded retry on provider errors |

### Frontend (Vitest)

| File | Status | Covers |
|---|---|---|
| `tests/api/sseParser.test.ts` | update | `thinking` decoded, split across chunks, newline round trip, bad data ignored, unknown events ignored |
| `tests/hooks/useChat.thinking.test.tsx` | new | Append; ends on first token with timestamps; late thinking; stopped on error, rejection, and dropped stream; `failed` status with thinking only; retry clears; nothing after New chat |
| `tests/components/ThinkingBubble.test.tsx` | new | `aria-expanded` and `aria-controls` toggling by pointer, Enter, Space; collapsed once the answer starts; stays collapsed under new text; stays as is when stopped; labels incl. "1 second"; `aria-live="off"`; HTML shown as text |
| `tests/components/MessageBubble.thinking.test.tsx` | new | No bubble for absent or blank thinking; no empty answer bubble while only thinking; error and Retry on the answer bubble; user text stays plain |
| `tests/components/MarkdownContent.test.tsx` | new | Headings, lists, table, inline and fenced code, unfinished fence; Copy success and failure with exact text; link attributes; blocked schemes; image becomes alt text; `<img src=x onerror=alert(1)>` and `<script>` visible as text with no element created |

Then `npm run build && npm run verify:no-secrets`.

### Success criteria coverage

| Criteria | Verified by |
|---|---|
| SC-001 | Timed live check, [quickstart](quickstart.md) section 3 |
| SC-002 | `ChatServiceThinkingTest`, `useChat.thinking.test.tsx` |
| SC-003 | Default suites |
| SC-004, SC-008 | `MarkdownContent.test.tsx` |
| SC-005, SC-006, SC-007 | Frontend component and hook tests |
| SC-009, SC-010 | `GuardrailEvalIT` plus review of its report |

## Suggested implementation order

1. Contract and document updates.
2. Properties, `ChatEvent.Thinking`, classifier.
3. `ChatService`, registry, config, controller, with backend tests.
4. Parser, types, hook; then bubbles; then Markdown.
5. Live evals, quickstart checks, measured figures.

The backend ships safely on its own: the current UI ignores the `thinking` event.

## Risks

| Risk | Mitigation |
|---|---|
| SC-001 not met (R-12); with thinking off the wait is 10 to 30 s or more | Measure and report; no available setting reduces model thinking |
| Very long replies cut at 2048 tokens and shown as complete (R-6) | Documented; eval checks the test sets |
| Gemma's thinking breaks a guardrail (R-11) | Eval; add one prompt sentence and rerun if needed |
| Frequent provider 503s | Existing error and Retry; bounded retry in live tests only |
| A cancelled provider call runs until its next chunk | As today; bounded by the 65 s HTTP timeout |
| Nested `aria-live="off"` support varies | Manual screen reader check |

## Complexity Tracking

No constitution violations. Items beyond the technical direction, each small:

| Addition | Why needed | Simpler alternative rejected because |
|---|---|---|
| `subscribeOn(boundedElastic)` | Measured 22.8 s blocking `subscribe()` without it (R-4) | Relying on the advisor's side effect is impossible once it is removed |
| `ConversationRegistry.commitTurn` | New chat racing completion could restore cleared memory (R-3) | A cancelled flag still leaves a gap between check and write |
| Provider timeout 55 s → 65 s | Long streams were cut with the wrong error (R-5) | Keeping 55 s breaks the 60 s timeout message |
| Blank reply without thinking also fails | Never store an empty answer (R-9) | A special case would allow an empty "complete" reply |
| `ProviderSmokeIT` update | It would assert on thought text | Leaving it checks the wrong text |
| `mode` property with one implementation | Required by the direction; keeps the fallback pluggable (R-8) | Building the unused splitter adds code and a prompt change |

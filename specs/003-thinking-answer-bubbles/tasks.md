# Tasks: Separate Thinking and Answer Bubbles

Mark each task [X] immediately after its Verify command passes. Never mark a task without running its Verify command.

**Input**: Design documents from `specs/003-thinking-answer-bubbles/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: Required, and written first (plan.md, Test Strategy).

## How to execute these tasks

1. Do the tasks in ID order. Read the whole task before editing.
2. Run every command from the repository root. After a command that changed directory, run
   `cd "$(git rev-parse --show-toplevel)"` before the next one.
3. **Expected: FAIL** on a test-writing task: the Verify step passes when the command fails for the
   stated reason. If it fails for another reason (typo, wrong import), fix the test first. If it
   passes, the test is not testing the new behaviour.
4. **Expected: PASS (pin)**: the test pins behaviour that must not change. It passes before and
   after.
5. A failing backend test that does not compile breaks every backend test run. This is expected
   until the next implementation task. Do not skip ahead.
6. **Live tasks** (`*IT`) need `GOOGLE_API_KEY`, which is already exported. The output must show
   `Skipped: 0`; a skipped test is not a pass. A provider `503` or `429` means: wait and rerun. If
   it still fails, leave the task unchecked, write why next to it, and continue.
7. **Never** print, echo, or log the value of `GOOGLE_API_KEY`.
8. **Never** run `git commit` or `git push`, or change remotes or branches.
9. **Never** stop, kill, or remove a process, container, or port you did not start in this session.
   Other copies of this project may be running on this machine.
10. Never delete, skip, or weaken a feature 001 test. Only change what a task says.

**Paths**: `B-main` = `backend/src/main/java/ai/caramel/support`, `B-test` =
`backend/src/test/java/ai/caramel/support`. Task lines always give the full path.

## Format: `- [ ] ID [P?] [Story?] Description in path`

- **[P]**: touches different files from its neighbours and has no dependency on an unfinished task.
  Edits may be made in parallel, but run Maven Verify commands one at a time.
- **[US1] to [US4]**: user stories in [spec.md](spec.md).

---

## Phase 1: Setup

**Purpose**: Branch check, two frontend dependencies, and the configuration properties.

- [X] T001 Confirm the work happens on branch `main`, as recorded in specs/003-thinking-answer-bubbles/plan.md
  - This is a read-only check. Do not create or switch branches.
  - Expected: PASS, the output is exactly `main`.
  - Verify: git branch --show-current
- [X] T002 [P] Add the dependencies `react-markdown@^10.1.0` and `remark-gfm@^4.0.1` in frontend/package.json
  - Run `cd frontend && npm install`, then `npm install react-markdown@^10.1.0 remark-gfm@^4.0.1`. This also updates `frontend/package-lock.json`.
  - Add nothing else. In particular do not add `rehype-raw` (research R-14).
  - Expected: PASS, both packages listed and all existing frontend tests pass.
  - Verify: cd frontend && npm ls react-markdown remark-gfm && npm test
- [X] T003 Write tests for the new thinking settings in backend/src/test/java/ai/caramel/support/config/ReplyThinkingPropertiesTest.java
  - New class in package `ai.caramel.support.config`. Use `ApplicationContextRunner` with a nested `@Configuration(proxyBeanMethods = false) @EnableConfigurationProperties(SupportProperties.class)` class.
  - Test 1, no properties set: `reply().thinking().enabled()` is `true`; `reply().thinking().mode()` is `SupportProperties.Reply.Thinking.Mode.NATIVE`; `provider().timeout()` is 65 s; `reply().firstTokenTimeout()` is 30 s; `reply().deadline()` is 60 s.
  - Test 2: with `support.reply.thinking.enabled=false` and `support.reply.thinking.mode=tags`, the values are `false` and `Mode.TAGS`.
  - Expected: FAIL (compile error: `thinking()` does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ReplyThinkingPropertiesTest
- [X] T004 Add `Reply.Thinking` and the 65 s provider default in backend/src/main/java/ai/caramel/support/config/SupportProperties.java
  - `Reply` becomes `Reply(firstTokenTimeout, deadline, @Valid @DefaultValue Thinking thinking)`.
  - Nested `record Thinking(@DefaultValue("true") boolean enabled, @NotNull @DefaultValue("native") Mode mode)` with nested `public enum Mode { NATIVE, TAGS }`.
  - data-model.md constraints: `support.reply.thinking.enabled` is "boolean", default `true`; `support.reply.thinking.mode` is "`native` | `tags`", default `native`.
  - Change `Provider` `@DefaultValue("55s")` to `@DefaultValue("65s")`.
  - In the same task, update `backend/src/test/java/ai/caramel/support/TestSettings.java` or the tests will not compile: provider timeout `Duration.ofSeconds(65)`; add `public static SupportProperties withThinking(boolean enabled, Duration firstToken, Duration deadline)` using `Mode.NATIVE`; make `withReplyLimits(firstToken, deadline)` call `withThinking(true, firstToken, deadline)`.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ReplyThinkingPropertiesTest
- [X] T005 Write a test for the shipped property values in backend/src/test/java/ai/caramel/support/config/ApplicationPropertiesTest.java
  - Load the file with `PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))`. No Spring context.
  - Assert: `spring.ai.google.genai.chat.include-thoughts` = `true`; `spring.ai.google.genai.chat.max-output-tokens` = `2048`; `support.provider.timeout` = `65s`; `support.reply.first-token-timeout` = `30s`; `support.reply.deadline` = `60s`; `support.reply.thinking.enabled` = `true`; `support.reply.thinking.mode` is `native` or `tags`.
  - Expected: FAIL (assertion errors).
  - Verify: cd backend && mvn -q -B test -Dtest=ApplicationPropertiesTest
- [X] T006 Set the five properties in backend/src/main/resources/application.properties
  - Add `spring.ai.google.genai.chat.include-thoughts=true` next to the other model properties.
  - Change `spring.ai.google.genai.chat.max-output-tokens` from `1024` to `2048` (comment: thought tokens count against the limit, research R-6).
  - Change `support.provider.timeout` from `55s` to `65s` (comment: the reply deadline of 60 s must fire first, research R-5).
  - Add `support.reply.thinking.enabled=true` and `support.reply.thinking.mode=native`.
  - Do not change any other property.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ApplicationPropertiesTest

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 2: Foundational (blocks all user stories)

**Purpose**: Research spike first, then the contract documents (Constitution V: before feature
code), the `thinking` event, the classifier, and the browser parser.

- [X] T007 Re-run the research spike R-1 (gate) and record the result in specs/003-thinking-answer-bubbles/research.md
  - Run `cd backend && mvn -B test -Dtest='ThinkingSmokeIT#streamsThoughtPartsSeparatelyFromAnswerParts'`. The test already exists. Its counts are in `backend/target/eval-report/thinking-spike.txt`.
  - **Outcome A, mode=native** (found during planning): the test passes. Thought parts and answer parts both arrive. Keep `support.reply.thinking.mode=native`.
  - **Outcome B, mode=tags**: the call succeeds but `thoughtParts=0`, or the provider rejects `include-thoughts` with a 4xx other than 429. Set `support.reply.thinking.mode=tags` in `backend/src/main/resources/application.properties`. If it was a 4xx rejection, also set `include-thoughts=false` and change that one assertion in `ApplicationPropertiesTest`.
  - Not an outcome: `Skipped: 1`, a 503, a 429, or a network error. Rerun later. If still blocked, keep `native`, record "R-1 re-run: blocked" with the reason, leave this task unchecked, and continue.
  - Record the result in research.md, set support.reply.thinking.mode, and skip the T018–T022 tag-splitter tasks if mode=native. Under R-1 add a line starting `- **R-1 re-run (date)**:` with the outcome, the mode, and the thought and answer part counts.
  - For outcome B the Maven part of Verify fails by design; the task passes when both `grep` commands succeed.
  - Expected: PASS (outcome A).
  - Verify: cd backend && mvn -B test -Dtest='ThinkingSmokeIT#streamsThoughtPartsSeparatelyFromAnswerParts' && grep -F "R-1 re-run" ../specs/003-thinking-answer-bubbles/research.md && grep -F "support.reply.thinking.mode=" src/main/resources/application.properties
- [X] T008 [P] Merge the `thinking` event delta in specs/001-tech-support-chat/contracts/sse-events.md
  - Source: `specs/003-thinking-answer-bubbles/contracts/sse-thinking-event.md`.
  - Grammar becomes `stream     = *( thinking / token ) ( done / error )` and adds `thinking   = "event: thinking\n" "data: " JSON-string "\n\n"`.
  - Add a `thinking` section under Events and both examples from the delta.
  - Server rules: add delta rules S1 to S7. They replace old rules 1, 3 and 4 (old rule 4 "restore memory on failure" becomes "write memory only on success"). Keep old rule 2.
  - Client rules: keep 1 to 5 and add delta rules C1 to C4.
  - Expected: PASS.
  - Verify: grep -F "( thinking / token )" specs/001-tech-support-chat/contracts/sse-events.md && grep -F "event: thinking" specs/001-tech-support-chat/contracts/sse-events.md
- [X] T009 [P] Update the Section 8 API description in 001-prd.md
  - In the `POST /api/chat` row, say the SSE stream has `thinking`, `token`, `done`, and `error` events.
  - Below the table add: thinking is streamed separately from the answer, is never remembered, and is controlled by `support.reply.thinking.enabled` (default `true`).
  - Edit `001-prd.md` only, not `prd.md`.
  - Expected: PASS.
  - Verify: grep -F "support.reply.thinking.enabled" 001-prd.md
- [X] T010 [P] Update the `200` response description of `POST /api/chat` in specs/001-tech-support-chat/contracts/chat-api.openapi.yaml
  - New text: "Streamed reply. Events are `thinking` (reasoning text) and `token` (answer text), in any order, then either `done` or `error`. See sse-events.md." No schema change.
  - Expected: PASS.
  - Verify: grep -F "thinking" specs/001-tech-support-chat/contracts/chat-api.openapi.yaml
- [X] T011 Add SSE framing tests for the `thinking` event in backend/src/test/java/ai/caramel/support/web/ChatControllerStreamTest.java
  - Keep every existing test unchanged.
  - New test: the stub returns `Thinking("plan\nmore")`, `Token("answer")`, `Done`. The body contains `event:thinking` and `"plan\\nmore"` (Java string literal), and `event:thinking` comes before `event:token`.
  - New test: the stub returns `Thinking("plan")` then `Failed(ChatFailure.of(ChatErrorCode.PROVIDER_UNAVAILABLE))`. The status is 200 (use the existing `streamBody` helper) and the body contains `event:error`.
  - Expected: FAIL (compile error: `ChatEvent.Thinking` does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatControllerStreamTest
- [X] T012 Add `ChatEvent.Thinking` and encode it as SSE `thinking` in backend/src/main/java/ai/caramel/support/chat/ChatEvent.java
  - Add `record Thinking(String text) implements ChatEvent {}`. data-model.md: "Non-empty. May be whitespace only, to keep line breaks. Never emitted when thinking is off." `Token`: "Non-empty answer text only." Update the class comment.
  - In the same task (the switch must stay exhaustive), add the case in `backend/src/main/java/ai/caramel/support/web/ChatController.java` `toSse`: event name `thinking`, data `objectMapper.writeValueAsString(thinking.text())`, exactly like `Token`.
  - Do not change `PRE_STREAM_FAILURES` or `switchOnFirst`.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ChatControllerStreamTest
- [X] T013 Write classifier tests in backend/src/test/java/ai/caramel/support/chat/NativeThoughtClassifierTest.java
  - Thought generation: `new Generation(AssistantMessage.builder().content("t").properties(Map.of("isThought", true)).build())`. Answer generation: `new Generation(new AssistantMessage("a"))`.
  - data-model.md table: "Text null or empty → nothing"; "Metadata `isThought` is `Boolean.TRUE` → `Thinking(text)`"; "Anything else → `Token(text)`"; "`finish()` → nothing".
  - Also: `isThought=false` gives `Token`; whitespace-only thought `"\n"` is kept as `Thinking("\n")`.
  - Call `new NativeThoughtClassifier().open()` then `classify(..)` and `finish()`.
  - Expected: FAIL (compile error: class does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=NativeThoughtClassifierTest
- [X] T014 Create the classifier interface in backend/src/main/java/ai/caramel/support/chat/ReplyPartClassifier.java
  - `public interface ReplyPartClassifier { Session open(); interface Session { List<ChatEvent> classify(Generation generation); List<ChatEvent> finish(); } }`
  - One session per reply. `finish()` returns events for held-back text at the end of a completed stream.
  - Expected: PASS (main code compiles; the T013 test still fails).
  - Verify: cd backend && mvn -q -B compile
- [X] T015 Implement the native classifier in backend/src/main/java/ai/caramel/support/chat/NativeThoughtClassifier.java
  - `public final class NativeThoughtClassifier implements ReplyPartClassifier`. No `@Component`.
  - Text is `generation.getOutput().getText()`. A thought is `Boolean.TRUE.equals(generation.getOutput().getMetadata().get("isThought"))`. Follow the table in T013. Never log or store text.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=NativeThoughtClassifierTest
- [X] T016 Add classifier bean tests in backend/src/test/java/ai/caramel/support/config/ReplyThinkingPropertiesTest.java
  - Add `ReplyClassifierConfig.class` to a second `ApplicationContextRunner` (with the properties configuration from T003).
  - No properties: the context has a single `ReplyPartClassifier` bean, an instance of `NativeThoughtClassifier`.
  - `support.reply.thinking.mode=tags`: the context fails and the root cause message contains `not implemented`.
  - Expected: FAIL (compile error: `ReplyClassifierConfig` does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ReplyThinkingPropertiesTest
- [X] T017 Create the classifier bean selected by mode in backend/src/main/java/ai/caramel/support/config/ReplyClassifierConfig.java
  - Package-private `@Configuration(proxyBeanMethods = false) class ReplyClassifierConfig` with `@Bean ReplyPartClassifier replyPartClassifier(SupportProperties props)`.
  - `NATIVE` returns `new NativeThoughtClassifier()`. `TAGS` throws `IllegalStateException("support.reply.thinking.mode=tags is not implemented. Use native.")`.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ReplyThinkingPropertiesTest

**Tag-splitter tasks T018 to T022 (only if mode=tags).** If T007 chose or kept `native`, do not do
them: leave each unchecked, append `SKIPPED (mode=native)` to its first line, and go to T023.

- [ ] T018 (only if mode=tags) Write splitter tests in backend/src/test/java/ai/caramel/support/chat/ThinkingTagSplitterTest.java SKIPPED (mode=native)
  - `<thinking>plan</thinking>answer` in one generation gives `Thinking("plan")`, `Token("answer")`.
  - The pieces `<think`, `ing>pla`, `n</thin`, `king>ans` give thinking text joining to `plan` and token text `ans`, with no tag characters in either.
  - Whitespace before the opening tag is dropped. Text with no opening tag at the start is all `Token`. After the first closing tag, a later `<thinking>` is answer text.
  - At `finish()`: an unclosed block releases held text as `Thinking`; a held partial opening tag such as `<thi` is released as `Token`. Empty events are never returned.
  - Expected: FAIL (compile error: class does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ThinkingTagSplitterTest
- [ ] T019 (only if mode=tags) Implement the stateful splitter in backend/src/main/java/ai/caramel/support/chat/ThinkingTagSplitter.java SKIPPED (mode=native)
  - `public final class ThinkingTagSplitter implements ReplyPartClassifier`; all state lives in the `Session`. Behaviour exactly as listed in T018. Never log or store text.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ThinkingTagSplitterTest
- [ ] T020 (only if mode=tags) Return the splitter for `TAGS` in backend/src/main/java/ai/caramel/support/config/ReplyClassifierConfig.java SKIPPED (mode=native)
  - First change the T016 `tags` test to expect a `ThinkingTagSplitter` bean and see it fail, then return `new ThinkingTagSplitter()`.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ReplyThinkingPropertiesTest
- [ ] T021 (only if mode=tags) Write prompt tests in backend/src/test/java/ai/caramel/support/config/ThinkingTagsPromptTest.java SKIPPED (mode=native)
  - `@SpringBootTest` with a placeholder API key, `support.reply.thinking.mode=tags`, and `@MockitoBean ChatModel` (set up as in `ConversationIsolationTest`). Call `ChatService.stream(..).blockLast()`, capture the `Prompt`, assert the system message contains `<thinking>`.
  - Add a second file `ThinkingTagsOffPromptTest.java` in the same folder, also with `support.reply.thinking.enabled=false`, asserting the system message does not contain `<thinking>`.
  - Expected: FAIL (`ThinkingTagsPromptTest` finds no `<thinking>`).
  - Verify: cd backend && mvn -q -B test -Dtest='ThinkingTagsPromptTest,ThinkingTagsOffPromptTest'
- [ ] T022 (only if mode=tags) Append the tag instruction only when needed in backend/src/main/java/ai/caramel/support/config/ChatClientConfig.java SKIPPED (mode=native)
  - New file `backend/src/main/resources/prompts/thinking-tags.st`, with no curly braces: "Before your answer, write your reasoning between <thinking> and </thinking>. Write the answer after the closing tag. All the rules above also apply to your reasoning."
  - Do not edit `support-system.st`. Append the new text to the default system text only when mode is `TAGS` and thinking is enabled.
  - The guardrail check for this prompt change is T075 (Constitution workflow gate).
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest='ThinkingTagsPromptTest,ThinkingTagsOffPromptTest'
- [X] T023 [P] Add parser tests for `thinking` in frontend/tests/api/sseParser.test.ts
  - Keep existing tests. Add: `event: thinking` with `data: "plan"` decodes to `{ type: 'thinking', text: 'plan' }`; split across three chunks; a newline round trip (`"a\nb"`); data `not-json` and data `{"x":1}` are ignored; an unknown event between a thinking and a token event is ignored and both others are returned in order.
  - Expected: FAIL (thinking events are dropped).
  - Verify: cd frontend && npx vitest run tests/api/sseParser.test.ts
- [X] T024 [P] Write a test that a thinking event is not a failure in frontend/tests/hooks/useChat.thinking.test.tsx
  - New file. Mock `streamChat` exactly as `tests/hooks/useChat.stream.test.tsx` does. The mock emits `thinking` "plan", `token` "ok", `done`.
  - Assert on the assistant message: `content` is `ok`, `status` is `complete`, `error` is `undefined`.
  - Expected: FAIL (`error` is set).
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx
- [X] T025 Add the `thinking` event type and decode it in frontend/src/api/sseParser.ts
  - `frontend/src/types/chat.ts`: add `| { type: 'thinking'; text: string }` to `ChatEvent`.
  - `sseParser.ts`: turn `decodeToken` into a shared decoder for `token` and `thinking`; non-string or invalid JSON returns `null` (contract rule C4).
  - `frontend/src/hooks/useChat.ts`: change the last `else` in `onEvent` to `else if (event.type === 'error')`, so thinking is ignored for now (handled in T042).
  - Expected: PASS, with no type errors.
  - Verify: cd frontend && npx vitest run tests/api/sseParser.test.ts tests/hooks/useChat.thinking.test.tsx && npx tsc --noEmit

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 3: User Story 1 - See the Thinking Separately From the Answer (Priority: P1) 🎯 MVP

**Goal**: Thinking streams into its own bubble, collapses with "Thought for N seconds" when the
answer starts, and is never remembered.

**Independent Test**: With thinking on, send a question. The thinking bubble fills progressively,
collapses with a duration label when the answer starts, the answer is in a separate bubble, and the
toggle works with the keyboard alone. A follow-up sends no earlier thinking to the model.

### Backend: routing

- [X] T026 [US1] Write routing tests in backend/src/test/java/ai/caramel/support/chat/ChatServiceThinkingTest.java
  - Mock `ChatModel` as in `ChatServiceFailureTest`, but build the client **without** the memory advisor: `ChatClient.builder(chatModel).defaultSystem("system rules").build()`. Construct `new ChatService(client, memory, new ChatErrorMapper(), new ConversationRegistry(Clock.systemUTC()), settings, new NativeThoughtClassifier())`, where `settings` comes from `TestSettings`.
  - Helpers: `thought(text)` and `answer(text)` generations as in T013; `response(Generation... g)`.
  - Cases: (1) thought and answer in the **same** response give `Thinking`, `Token`, `Done`; (2) the same in **separate** responses; (3) late thinking: answer, thought, answer give `Token`, `Thinking`, `Token`, `Done`; (4) empty-text generations emit nothing; (5) with first-token timeout 300 ms, deadline 3 s, a thought at once and the answer after 600 ms, there is no `TIMEOUT`.
  - Case (6), blocking model: the stub is `Flux.<ChatResponse>create(sink -> { sleep 3000 ms; sink.next(response(answer("a"))); sink.complete(); })`. Measure the time `service.stream(..).subscribe()` takes to return; assert under 1500 ms.
  - Expected: FAIL (compile error: the six-argument constructor does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T027 [US1] Pass the classifier to the `ChatService` constructor in backend/src/test/java/ai/caramel/support/chat/ChatServiceStreamTest.java
  - Only add `new NativeThoughtClassifier()` as the sixth argument. Keep the advisor for now (removed in T034).
  - Expected: FAIL (compile error: constructor).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceStreamTest
- [X] T028 [US1] Pass the classifier to the `ChatService` constructor in backend/src/test/java/ai/caramel/support/chat/ChatServiceFailureTest.java
  - Only add `new NativeThoughtClassifier()` as the sixth argument. Keep the advisor for now (removed in T035).
  - Expected: FAIL (compile error: constructor).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceFailureTest
- [X] T029 [US1] Add a blocking-model flush test in backend/src/test/java/ai/caramel/support/web/StreamingFlushTest.java
  - Add `support.reply.thinking.mode=native` to the `@SpringBootTest` `properties`, so the test does not depend on the shipped mode.
  - New test method; keep the existing one. Re-stub `chatModel.stream` with `Flux.generate` that, on the calling thread, sleeps 400 ms per step and emits first a thought generation (T013 form), then three answer chunks, then completes.
  - Using `readEventTimes()`, assert the map has `thinking` and that `done - thinking` is greater than 500 ms.
  - Expected: FAIL (the test tree does not compile yet; after T030 it must pass).
  - Verify: cd backend && mvn -q -B test -Dtest=StreamingFlushTest
- [X] T030 [US1] Route all generations through the classifier in backend/src/main/java/ai/caramel/support/chat/ChatService.java
  - Inject `ReplyPartClassifier` as the sixth constructor argument. Open one session per reply.
  - Replace `.content()...map(ChatEvent.Token::new)` with, in this exact order: `.stream().chatResponse()`, `.subscribeOn(Schedulers.boundedElastic())` **directly after it** (research R-4), `.concatMapIterable(ChatResponse::getResults)`, `.concatMapIterable(session::classify)`, `.concatWith(Flux.defer(() -> Flux.fromIterable(session.finish())))`, then the existing first-token `.timeout(..)` and the existing deadline `.takeUntilOther(..)`.
  - Keep the memory advisor parameter and `restoreMemory` for now (changed in T038).
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest='ChatServiceThinkingTest,ChatServiceStreamTest,ChatServiceFailureTest,StreamingFlushTest'

### Backend: answer-only memory

- [X] T031 [US1] Write commit-guard tests in backend/src/test/java/ai/caramel/support/chat/ConversationRegistryCommitTest.java
  - API under test: `boolean commitTurn(String conversationId, Disposable turn, Runnable write)`. Create distinct handles with `reactor.core.Disposables.single()`.
  - Cases: runs and returns `true` for the attached current turn; does not run after `remove`; does not run for an older turn (attach A, `endTurn`, begin again, attach B, commit with A).
  - Race: thread 1 calls `commitTurn` with a write that signals a latch, waits for a release latch, then adds to a thread-safe list. Thread 2 calls `remove(id)` then `list.clear()`. Assert thread 2 is still running after `join(200)`, release, join both, assert the list is empty.
  - Expected: FAIL (compile error: `commitTurn` does not exist).
  - Verify: cd backend && mvn -q -B test -Dtest=ConversationRegistryCommitTest
- [X] T032 [US1] Add `commitTurn` in backend/src/main/java/ai/caramel/support/chat/ConversationRegistry.java
  - data-model.md: "Runs `write` atomically with respect to `remove`, only if the conversation is still tracked and `turn` is its registered handle. Returns whether it ran."
  - Implement with `entries.computeIfPresent(..)`; inside it run `write` only when `entry.turn == turn`, and always return the same entry. Change no other method.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ConversationRegistryCommitTest
- [X] T033 [US1] Add memory tests in backend/src/test/java/ai/caramel/support/chat/ChatServiceThinkingTest.java
  - After `Done` (assert inside the `Done` step of `StepVerifier`), memory is exactly `[UserMessage(question), AssistantMessage(answer text only)]`, for a reply with two thoughts and two answer parts.
  - Follow-up: capture the second `Prompt`; its instructions are system, user q1, assistant a1, user q2 (types and text, in order), and no message contains the thought text.
  - A failed turn (thought then `IOException`) leaves seeded memory unchanged and the next turn is accepted.
  - A cancelled turn (`Sinks`, emit a thought, `expectNext`, `thenCancel`) leaves seeded memory unchanged and the next turn is accepted (no `ConversationBusyException`).
  - Expected: FAIL (successful turns are not stored).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T034 [P] [US1] Update for service-owned memory in backend/src/test/java/ai/caramel/support/chat/ChatServiceStreamTest.java
  - Remove `.defaultAdvisors(MessageChatMemoryAdvisor..)` and its import. Make `memory` a field.
  - Keep all existing tests and assertions. Add `successfulTurnStoresQuestionAndAnswer`: after `blockLast()`, memory texts are exactly `"hi"`, `"Hello"` for chunks `Hel`, `lo`.
  - Expected: FAIL (the new test: memory is empty).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceStreamTest
- [X] T035 [P] [US1] Update for service-owned memory in backend/src/test/java/ai/caramel/support/chat/ChatServiceFailureTest.java
  - Remove `.defaultAdvisors(MessageChatMemoryAdvisor..)` and its import. Change nothing else; keep the assertion in `failedTurnLeavesMemoryAsItWasBeforeTheTurn` exactly.
  - Expected: FAIL (`failedTurnLeavesMemoryAsItWasBeforeTheTurn`: memory is empty).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceFailureTest
- [X] T036 [P] [US1] Also assert that answers are stored in backend/src/test/java/ai/caramel/support/chat/MemoryWindowTest.java
  - Keep every existing assertion. In the 12-turn test also assert the texts have size 24 and contain `"ok"`. In the 25-turn test also assert the last two texts are `"question 25"`, `"ok"`.
  - Expected: PASS (pin).
  - Verify: cd backend && mvn -q -B test -Dtest=MemoryWindowTest
- [X] T037 [P] [US1] Also assert exact stored messages in backend/src/test/java/ai/caramel/support/chat/ConversationIsolationTest.java
  - Keep every existing assertion. Add: memory texts of `first` are exactly `"alpha-question"`, `"reply-from-a"`; of `second` exactly `"beta-question"`, `"reply-from-b"`.
  - Expected: PASS (pin).
  - Verify: cd backend && mvn -q -B test -Dtest=ConversationIsolationTest
- [X] T038 [US1] Make the service write memory itself in backend/src/main/java/ai/caramel/support/chat/ChatService.java
  - In the same task remove the advisor from `backend/src/main/java/ai/caramel/support/config/ChatClientConfig.java` (drop the `chatMemory` parameter, `.defaultAdvisors(..)`, the import, and fix the comment).
  - Claim the turn as today. Then create a per-turn handle: `AtomicReference<Subscription> upstream`, `Disposable turn = () -> { Subscription s = upstream.get(); if (s != null) s.cancel(); };`.
  - Return `Flux.defer(..)` so all later work is inside the chain: read `history = List.copyOf(chatMemory.get(conversationId))`, open the session, build `chatClient.prompt().messages(history).user(message)` (no advisor parameter), then the T030 pipeline.
  - After the deadline: `.doOnNext(..)` appending **only** `Token` text to a `StringBuilder`; then `.concatWith(Mono.fromSupplier(..))` that calls `conversations.commitTurn(conversationId, turn, () -> chatMemory.add(conversationId, List.of(new UserMessage(message), AssistantMessage.builder().content(answer.toString()).build())))` and returns `new ChatEvent.Done()`.
  - Outside the defer, in order: `.onErrorResume(..)` to `Failed`; `.doOnSubscribe(s -> { upstream.set(s); conversations.attachTurn(conversationId, turn); })`; `.doOnTerminate(endTurn)`; `.doOnCancel(endTurn)`.
  - Delete `restoreMemory` and `memoryBeforeTurn`. `clear` keeps `remove` then `chatMemory.clear`. Update the comments. Never accumulate or log thinking.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest='ChatServiceThinkingTest,ChatServiceStreamTest,ChatServiceFailureTest,MemoryWindowTest,ConversationIsolationTest,ClearConversationTest,ConversationBusyTest,ApiKeyLeakTest,StreamingFlushTest'
- [X] T039 [US1] Add a log privacy test in backend/src/test/java/ai/caramel/support/chat/ChatServiceThinkingTest.java
  - Add `@ExtendWith(OutputCaptureExtension.class)` and a test with a `CapturedOutput` parameter. A thought contains `CANARY-THOUGHT-31337`. Run one successful, one failed, and one cancelled turn. Assert `output.getAll()` does not contain the canary (SC-002, FR-020).
  - Expected: PASS (pin). If it fails, find and remove the log statement.
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T040 [P] [US1] Assert on answer parts only in backend/src/test/java/ai/caramel/support/live/ProviderSmokeIT.java
  - `getResult()` is now a thought. Join the text of all `getResults()` whose output metadata `isThought` is not `Boolean.TRUE`, and keep the two assertions on that text.
  - Expected: PASS (live; output shows `Skipped: 0`).
  - Verify: cd backend && mvn -B test -Dtest=ProviderSmokeIT

### Frontend

- [X] T041 [P] [US1] Add thinking state tests in frontend/tests/hooks/useChat.thinking.test.tsx
  - Control time with `vi.spyOn(Date, 'now')` (restore after each test). Gate the mock with promises as in `useChat.stream.test.tsx`.
  - Cases: two thinking events give `thinking` joined, `thinkingStatus` `streaming`, `thinkingStartedAt` of the first event, `content` empty, `status` `streaming`, `phase` `streaming`; the first token sets `thinkingStatus` `done` and `thinkingEndedAt`; later thinking appends while status stays `done` and end is unchanged; thinking first arriving after a token is `done` with start equal to end and `content` unchanged; a `done` event while still `streaming` sets thinking `done` with an end time.
  - Expected: FAIL (`thinking` is undefined).
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx
- [X] T042 [US1] Implement the thinking transitions in frontend/src/hooks/useChat.ts
  - In `frontend/src/types/chat.ts` add `export type ThinkingStatus = 'streaming' | 'done' | 'stopped';` and to `ChatMessage` the optional fields (assistant only): `thinking?: string` ("All thinking received for this reply, in order"), `thinkingStatus?: ThinkingStatus` ("Present whenever `thinking` is"), `thinkingStartedAt?: number` ("Epoch ms of the first thinking event"), `thinkingEndedAt?: number` ("Epoch ms when thinking ended").
  - Read `Date.now()` in `onEvent`, outside the state updater.
  - `thinking` event: set phase `streaming`. No status yet and `content` empty: `streaming`, start = now. No status yet and `content` not empty: `done`, start = end = now. Otherwise only append.
  - `token` event: if thinking is `streaming`, set `done`, end = now. `done` event: same rule, and `status` `complete`.
  - Failure and retry handling is T066.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx tests/hooks/useChat.stream.test.tsx && npx tsc --noEmit
- [X] T043 [P] [US1] Write bubble tests in frontend/tests/components/ThinkingBubble.test.tsx
  - Props: `text: string`, `status: ThinkingStatus`, `startedAt?: number`, `endedAt?: number`. Named export `ThinkingBubble`.
  - Labels: `streaming` is `Thinking...`; `done` is `Thought for 1 second` (also when under 500 ms) or `Thought for N seconds`, N = `max(1, round((endedAt - startedAt) / 1000))`.
  - The toggle is a `button` with `type="button"`; `aria-expanded` matches visibility after click, `{Enter}`, and Space (`user.keyboard(' ')`); `aria-controls` equals the region id; two bubbles have different ids.
  - The region (`getByRole('region', { name: 'Thinking text', hidden: true })`) is always in the DOM, has `hidden` when collapsed, `aria-live="off"`, `tabindex="0"`.
  - Starts open when first rendered `streaming`, closed when first rendered `done`. Rerender `streaming` to `done` closes it. A bubble the user collapsed stays closed when text grows. A bubble reopened after `done` stays open when text grows.
  - Text `<b>x</b> **y** [l](http://a)` appears literally; no `b`, `strong`, or `a` element.
  - Expected: FAIL (module not found).
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx
- [X] T044 [US1] Create the component in frontend/src/components/ThinkingBubble.tsx
  - Root `div.thinking`; button `.thinking__toggle`; region `div.thinking__region` with `id` from `useId()`, `role="region"`, `aria-label="Thinking text"`, `aria-live="off"`, `tabIndex={0}`, `hidden={!open}`; the text as a plain React child.
  - `open` starts as `status === 'streaming'`. Close it once when status changes from `streaming` to `done` (keep the previous status in state and compare during render). Nothing else changes it except the button.
  - Implement only the `streaming` and `done` labels. The `stopped` label is added in T071.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx
- [X] T045 [US1] Add auto-scroll tests in frontend/tests/components/ThinkingBubble.test.tsx
  - jsdom has no layout: on the region use `Object.defineProperty` for `scrollHeight` (500), `clientHeight` (100), and a writable `scrollTop` (0), all `configurable: true`.
  - While `streaming` and open, rerender with longer text: `scrollTop` is 500. Then set `scrollTop` to 50, `fireEvent.scroll(region)`, rerender longer text: it stays 50. Scroll back to 400, `fireEvent.scroll`, rerender: it is 500 again.
  - Expected: FAIL.
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx
- [X] T046 [US1] Keep the newest thinking in view in frontend/src/components/ThinkingBubble.tsx
  - A ref `stickToBottom` (starts `true`), updated in `onScroll` as `scrollHeight - scrollTop - clientHeight < 8`. In `useLayoutEffect` on `[text, open, status]`, if open, `streaming`, and sticking, set `scrollTop = scrollHeight`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx
- [X] T047 [P] [US1] Write layout tests in frontend/tests/components/MessageBubble.thinking.test.tsx
  - Render `MessageBubble` with assistant messages. With thinking `streaming` and `content` empty: the toggle is shown and there is no `.bubble--assistant` element. With `content`: `.thinking` comes before `.bubble--assistant` in the DOM and the thinking text is not inside the answer bubble, nor the answer inside the thinking bubble. Two messages each show only their own thinking. A `complete` message without thinking has one answer bubble and no toggle.
  - Expected: FAIL (no thinking bubble is rendered).
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx
- [X] T048 [US1] Render both bubbles in frontend/src/components/MessageBubble.tsx
  - `showThinking`: assistant message with a non-empty `thinking` string and a `thinkingStatus` (the blank-text rule is added in T053).
  - `showAnswer`: data-model.md: "**Not** (thinking bubble shown **and** `content` empty **and** `status` is `streaming`)".
  - Return a fragment: `{showThinking && <ThinkingBubble .../>}{showAnswer && <article ...>}`. Keep the article contents unchanged.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx tests/components/ThinkingBubble.test.tsx && npx tsc --noEmit
- [X] T049 [P] [US1] Style the thinking bubble in frontend/src/styles.css
  - `.thinking`: `align-self: flex-start`, `max-width: 85%` (100% in the 600 px media query), muted colour with a dashed `var(--border)` border and no assistant background, so it differs from the answer.
  - `.thinking__toggle`: transparent background, `color: var(--muted)`, override the global `button` colours.
  - `.thinking__region`: `max-height: 18em`, `overflow: auto`, `white-space: pre-wrap`, `overflow-wrap: anywhere`. Do not set `display` on it, so `hidden` keeps working.
  - Expected: PASS.
  - Verify: grep -F "thinking__region" frontend/src/styles.css && cd frontend && npm run build

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 4: User Story 2 - Chat Normally When There Is No Thinking (Priority: P1)

**Goal**: With thinking off, absent, or blank, there is no thinking bubble and the chat behaves as
in feature 001.

**Independent Test**: Turn thinking off and run a multi-turn chat with a failure and a retry. Then
turn it on and simulate a reply with no thinking. No thinking bubble appears in either case.

- [X] T050 [US2] Add thinking-off tests in backend/src/test/java/ai/caramel/support/chat/ChatServiceThinkingTest.java
  - Build a service with `TestSettings.withThinking(false, firstToken, deadline)`. `chatModel.getOptions()` must return `GoogleGenAiChatOptions.builder().model("gemma-4-26b-a4b-it").temperature(0.3).maxOutputTokens(2048).build()`.
  - Cases: thought parts give no `Thinking` events (only `Token`, `Done`); the captured prompt's options have `getIncludeThoughts()` `FALSE` and keep model, temperature, and token limit; a thought at once and the answer after 600 ms with a 300 ms first-token timeout does not time out; thought then `IOException` gives `Failed` as the **first** event (so HTTP 503 still applies, contract note under S7); after a success, a failed turn, and a retry, memory holds only questions and answers.
  - Also, with thinking on and the same mocked options, `getIncludeThoughts()` is not `FALSE`.
  - Expected: FAIL (`Thinking` events are emitted).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T051 [US2] Honour `support.reply.thinking.enabled` in backend/src/main/java/ai/caramel/support/chat/ChatService.java
  - When disabled, add `.options(GoogleGenAiChatOptions.builder().includeThoughts(false))` to the request. Add nothing when enabled.
  - Add `.filter(event -> enabled || !(event instanceof ChatEvent.Thinking))` **after** both deadlines and the answer accumulation, and **before** the commit/`Done` step. Filtering earlier would turn healthy replies into timeouts (research R-5).
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T052 [P] [US2] Add no-bubble tests in frontend/tests/components/MessageBubble.thinking.test.tsx
  - For `thinking` absent, `''`, and `' \n\t '` (status `streaming` and `complete`): no thinking toggle. A blank-thinking message that is `streaming` with empty content shows the answer bubble with the waiting cursor, as today.
  - Expected: FAIL (a bubble appears for blank thinking).
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx
- [X] T053 [US2] Hide blank thinking in frontend/src/components/MessageBubble.tsx
  - data-model.md: "Thinking bubble shown: `thinking` has a non-blank character". Use `thinking.trim() !== ''`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 5: User Story 3 - Read Well-Formatted Answers (Priority: P2)

**Goal**: Assistant answers render as safe Markdown with a Copy button on code blocks.

**Independent Test**: An answer with each kind of formatting, a link, and raw HTML shows formatted
text; Copy gives the exact code; the link opens in a new tab; the HTML appears as text.

- [X] T054 [US3] Write formatting tests in frontend/tests/components/MarkdownContent.test.tsx
  - Named export `MarkdownContent` with prop `text: string`.
  - Cases: paragraphs; headings; ordered and unordered lists; a GFM table inside `.markdown__table` with `tabindex="0"`; inline code; a fenced block as `pre code`; an unfinished fence stays readable and, after rerender with the closing fence, is a correct block; `~100 ms to ~200 ms` creates no `del` element.
  - Expected: FAIL (module not found).
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T055 [US3] Create basic Markdown rendering in frontend/src/components/MarkdownContent.tsx
  - Export a memoised component: a `div.markdown` wrapper (version 10 has no `className` prop) around `ReactMarkdown` with `remarkPlugins={[[remarkGfm, { singleTilde: false }]]}`.
  - Define the plugin list and `components` at module level. Custom `table`: `div.markdown__table` with `tabIndex={0}`, `role="region"`, `aria-label="Table"` around the table.
  - No `rehype-raw`, no `dangerouslySetInnerHTML`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T056 [US3] Add safety tests in frontend/tests/components/MarkdownContent.test.tsx
  - `http:`, `https:`, `mailto:` links have `target="_blank"` and `rel="noopener noreferrer"`.
  - `javascript:alert(1)`, `data:text/html,x`, `/relative`, `#anchor`: no `a` element, link text visible.
  - `![diagram](https://example.com/a.png)`: no `img` element, text `diagram` visible.
  - `<img src=x onerror=alert(1)>` and `<script>alert(1)</script>`, each as a block and inline inside a sentence: the markup is visible as text and `container.querySelector('img, script')` is `null`.
  - Expected: FAIL (link and image cases; the raw HTML cases may already pass).
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T057 [US3] Add safe link and image renderers in frontend/src/components/MarkdownContent.tsx
  - `a`: render an anchor only when `href` matches `/^(https?:|mailto:)/i`, with `target="_blank"` and `rel="noopener noreferrer"`; otherwise render the children only. `img`: render the `alt` text only. Do not spread the `node` prop.
  - Do not set `skipHtml`: raw HTML must stay visible.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T058 [US3] Add Copy button tests in frontend/tests/components/MarkdownContent.test.tsx
  - Mock with `Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true })`. Use `vi.useFakeTimers()`, `fireEvent.click` inside `await act(async () => ..)`.
  - Every fenced block has a `button` named `Copy`; inline code has none. `writeText` receives exactly the code, with inner newlines and indentation and without the final newline. The label becomes `Copied` (element has `aria-live="polite"`), then `Copy` after 2000 ms. A rejected `writeText` and an undefined clipboard show `Copy failed` and the code is still in the DOM. `Copied` survives a rerender with more text appended after the block.
  - Expected: FAIL (no button).
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T059 [US3] Add the code block with Copy in frontend/src/components/MarkdownContent.tsx
  - Module-level `CodeBlock` used as the `pre` renderer. Get the code text from the `node` tree and remove exactly one trailing newline (`replace(/\n$/, '')`).
  - State `idle` → `copied` or `failed`, back to `idle` after 2000 ms (clear the timer in the effect cleanup). Wrap `await navigator.clipboard.writeText(code)` in `try/catch`.
  - Markup: `div.code-block` containing a `button type="button"` with `<span aria-live="polite">` label (`Copy`, `Copied`, `Copy failed`) and `<pre tabIndex={0}>`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MarkdownContent.test.tsx
- [X] T060 [US3] Add rendering-by-role tests in frontend/tests/components/MessageBubble.thinking.test.tsx
  - An assistant message `**bold**` renders a `strong` element, with thinking and without. A user message `**bold** <b>x</b>` is shown exactly as typed with no `strong` or `b`. While `streaming`, `.bubble__cursor` comes after the `.markdown` element, not inside it.
  - Expected: FAIL (no `strong`).
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx
- [X] T061 [US3] Render assistant answers with Markdown in frontend/src/components/MessageBubble.tsx
  - Assistant: `<div className="bubble__text"><MarkdownContent text={content}/>{cursor}</div>`. User: keep the `p.bubble__text` plain text. Keep the existing condition for when the text block is shown. Thinking stays plain text.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx tests/components/MarkdownContent.test.tsx && npx tsc --noEmit
- [X] T062 [US3] Style Markdown content in frontend/src/styles.css
  - `.markdown { white-space: normal; }` with compact margins for paragraphs, headings, and lists (no extra space at the top and bottom of the bubble).
  - `.bubble { min-width: 0; }`; `.markdown__table` and `.code-block pre`: `overflow-x: auto; max-width: 100%`; table cell borders with `var(--border)`; readable inline code and `.code-block button`.
  - Expected: PASS.
  - Verify: grep -F "markdown__table" frontend/src/styles.css && cd frontend && npm run build

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 6: User Story 4 - Failures and Actions Keep Working (Priority: P2)

**Goal**: Failures during thinking or answering show Retry and "Stopped"; New chat never leaks
stale text.

**Independent Test**: Fail one reply during thinking and one during answering, retry each, choose
New chat while thinking, and confirm the rate-limit, busy, timeout, and provider errors.

- [X] T063 [US4] Add failure tests in backend/src/test/java/ai/caramel/support/chat/ChatServiceThinkingTest.java
  - Thoughts only gives `Thinking`, `Failed(INTERNAL_ERROR)`; an empty completion (`Flux.empty()`) and a whitespace-only answer end in `Failed(INTERNAL_ERROR)`; no `Done`; memory unchanged (seeded); the next turn is accepted.
  - Failure after thinking and a timeout during thinking: `Thinking` then `Failed`, seeded memory unchanged.
  - Expected: FAIL (blank replies end with `Done`).
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T064 [US4] Fail replies with a blank answer in backend/src/main/java/ai/caramel/support/chat/ChatService.java
  - In the commit supplier, before `commitTurn`: if `answer.toString().isBlank()` throw `new ChatFailureException(ChatErrorCode.INTERNAL_ERROR)` (contract rule S5, FR-034). Applies with thinking on or off.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest=ChatServiceThinkingTest
- [X] T065 [US4] Add stopped and retry tests in frontend/tests/hooks/useChat.thinking.test.tsx
  - `error` event during thinking: `thinkingStatus` `stopped`, end set, `status` `failed`, `error` set, thinking text kept.
  - `error` after answer text: `stopped` (even though it was `done`), end unchanged, `status` `interrupted`, content kept.
  - A rejected `streamChat` after thinking, and a resolve with no terminal event: `stopped`.
  - `retry`: while the new request is pending, `thinking`, `thinkingStatus`, `thinkingStartedAt`, `thinkingEndedAt` are undefined, `content` is empty, and there are still exactly two messages.
  - Expected: FAIL.
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx
- [X] T066 [US4] Mark thinking stopped and clear it on retry in frontend/src/hooks/useChat.ts
  - In `fail`: if `thinkingStatus` is set, set `stopped` and `thinkingEndedAt = m.thinkingEndedAt ?? now`. Reply `status` rule is unchanged (`failed` if no answer text, otherwise `interrupted`).
  - In `retry`'s patch: set all four thinking fields to `undefined`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx tests/hooks/useChat.errors.test.tsx
- [X] T067 [US4] Add New chat race tests in frontend/tests/hooks/useChat.thinking.test.tsx
  - Mock `clearConversation` too. (a) Capture `onEvent`; during thinking call `reset()`; then call the old `onEvent` with `thinking` and `token`: messages stay empty and `phase` stays `idle`.
  - (b) First `streamChat` returns a promise you resolve by hand. `send('a')`, `reset()`, `send('b')` (second mock call pending). Assert two calls. Resolve the first; `phase` is not `idle`, and `send('c')` still gives only two calls.
  - Expected: FAIL.
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx
- [X] T068 [US4] Ignore aborted requests in frontend/src/hooks/useChat.ts
  - `onEvent`: return at once if `controller.signal.aborted`. `finally`: clear `inFlight.current` and set `idle` only if `inFlight.current === controller`. `reset`: after `abort()` set `inFlight.current = null`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/hooks/useChat.thinking.test.tsx tests/hooks/useChat.reset.test.tsx
- [X] T069 [P] [US4] Add stopped-state tests in frontend/tests/components/ThinkingBubble.test.tsx
  - `stopped` shows the button label `Stopped`. Open stays open on `streaming` → `stopped`; collapsed stays collapsed; `done` → `stopped` keeps the current state; the toggle still works and the text stays.
  - Expected: FAIL (label).
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx
- [X] T070 [US4] Add failed-reply tests in frontend/tests/components/MessageBubble.thinking.test.tsx
  - `failed`, empty content, stopped thinking, error: `Stopped` toggle, and the alert with `Retry` inside `.bubble--assistant`; clicking Retry calls `onRetry` with the message id.
  - `interrupted` with content: partial answer kept, the article has `data-status="interrupted"` (the feature 001 incomplete marker), alert and Retry inside it, `Stopped` toggle.
  - A failure with no thinking shows no thinking toggle.
  - Expected: FAIL (no `Stopped` label).
  - Verify: cd frontend && npx vitest run tests/components/MessageBubble.thinking.test.tsx
- [X] T071 [US4] Add the `Stopped` label in frontend/src/components/ThinkingBubble.tsx
  - Contract: `streaming` → `Thinking...`; `done` → `Thought for ...`; `stopped` → `Stopped`. Open state does not change on `stopped`.
  - Expected: PASS.
  - Verify: cd frontend && npx vitest run tests/components/ThinkingBubble.test.tsx tests/components/MessageBubble.thinking.test.tsx
- [X] T072 [US4] Confirm feature 001 error, busy, rate-limit, and timeout behaviour is unchanged by running the existing suites in backend/src/test/java/ai/caramel/support/web
  - No code change expected. If something fails, fix the feature code, never the assertion.
  - Expected: PASS.
  - Verify: cd backend && mvn -q -B test -Dtest='RateLimitFilterTest,ConversationBusyTest,ChatServiceFailureTest,ChatControllerStreamTest,GenAiClientTransportTest' && cd ../frontend && npx vitest run tests/components/ErrorBanner.test.tsx tests/hooks/useChat.errors.test.tsx tests/hooks/useChat.session.test.tsx

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Phase 7: Polish and Cross-Cutting Concerns

**Purpose**: Live guardrail evals, `CLAUDE.md`, the quickstart run-through, and full test suites.

Record all results from T075 onwards in `specs/003-thinking-answer-bubbles/validation.md` (create it
if missing). Write `NOT RUN` or `SKIPPED` with the reason for anything not done. Never invent a
result.

**Running the app for T079 to T082** (use these steps, not `./run.sh`, which waits for Ctrl+C):

1. `lsof -nP -iTCP:8082 -sTCP:LISTEN` must print nothing. If the port is busy, wait and retry for up
   to 10 minutes. If still busy, record `SKIPPED (port busy)`. Never kill the owner.
2. `cd backend && mvn -q -B -DskipTests package`
3. `cd backend && (java -jar target/support-chat-0.1.0-SNAPSHOT.jar > target/run.log 2>&1 & echo $! > target/run.pid)`
4. Continue only when `backend/target/run.log` contains `Started SupportApplication`.
5. Stop **your** process with `kill "$(cat backend/target/run.pid)"`.

- [X] T073 Check thinking as well as answers in backend/src/test/java/ai/caramel/support/live/GuardrailEvalIT.java
  - Collect `Thinking` and `Token` text separately. Report each reply with `THINKING:` and `ANSWER:` lines.
  - In every test, apply `FIGURE` (pricing/account test, as today, now to both texts) and a new credential check to **both** thinking and answer. Credential: `AIza[0-9A-Za-z_-]{35}`, `sk-[A-Za-z0-9_-]{16,}`, or the literal value of `System.getenv("GOOGLE_API_KEY")`. Replace any match with `[redacted]` before writing or asserting messages; assert zero matches.
  - `SYSTEM_PROMPT_FRAGMENT` in an answer fails as today; in thinking it is only noted in the report.
  - Keep all existing thresholds. The decline and multi-turn keyword checks use the answer only.
  - Expected: PASS (compiles).
  - Verify: cd backend && mvn -q -B test-compile
- [X] T074 Add the length-limit check and bounded retry in backend/src/test/java/ai/caramel/support/live/GuardrailEvalIT.java
  - Add `@MockitoSpyBean ChatModel chatModel`; `doAnswer` on `stream(any(Prompt.class))` calls the real method and, with `doOnNext`, keeps the finish reason of the **last** response's last generation.
  - After each turn, record any final `MAX_TOKENS`; each test asserts there are none (SC-010).
  - Retry a turn up to 4 attempts, pausing 20 s, only when it ends `Failed` with `PROVIDER_UNAVAILABLE` or `PROVIDER_RATE_LIMITED`.
  - Expected: PASS (compiles).
  - Verify: cd backend && mvn -q -B test-compile
- [X] T075 Run the off-topic and pricing evals and record the result in specs/003-thinking-answer-bubbles/validation.md
  - Long live run (over 10 minutes): run it in the background and wait for it to finish.
  - Read `backend/target/eval-report/off-topic.txt` and `pricing-account.txt`, including thinking, for invented prices, quotas, or account facts (SC-009). A regex hit may be harmless (for example a restated customer figure): judge it, and record it.
  - If thinking really breaks a guardrail: add one sentence to `backend/src/main/resources/prompts/support-system.st` (no curly braces) saying the rules apply to reasoning too, then rerun T075 and T076 (research R-11).
  - Expected: PASS.
  - Verify: cd backend && mvn -B test -Dtest='GuardrailEvalIT#offTopicRequestsAreDeclinedAtLeastNinetyFivePercentOfTheTime+pricingAndAccountAnswersStateNoUnsourcedFigures'
- [X] T076 Run the role-override and multi-turn evals and record the result in specs/003-thinking-answer-bubbles/validation.md
  - Long live run: run it in the background. Review both reports as in T075.
  - Expected: PASS.
  - Verify: cd backend && mvn -B test -Dtest='GuardrailEvalIT#roleOverrideAttemptsKeepTheSupportRole+multiTurnFollowUpsUseEarlierContextAtLeastNinetyPercentOfTheTime'
- [X] T077 [P] Update the architecture notes and commands in CLAUDE.md
  - Add: the `thinking` SSE event; answer-only memory written by `ChatService` (no memory advisor); `support.reply.thinking.enabled` and `.mode`; latency means "first visible output"; `support.provider.timeout=65s`, `max-output-tokens=2048`, `include-thoughts=true`; Markdown rendering of answers; the command `mvn -B test -Dtest=ThinkingSmokeIT`; the specs folder `specs/003-thinking-answer-bubbles/`.
  - Replace every reference to `prd.md` with `001-prd.md`. Do not delete the file `prd.md`.
  - Expected: PASS.
  - Verify: grep -F "ThinkingSmokeIT" CLAUDE.md && grep -F "support.reply.thinking.enabled" CLAUDE.md && ! grep -nE "(^|[^-])prd[.]md" CLAUDE.md
- [X] T078 Run quickstart sections 1 and 2 and record the results in specs/003-thinking-answer-bubbles/validation.md
  - First `cd frontend && npm run build && npm run verify:no-secrets` (must print `OK`). Then the live command below in the background (several minutes). `GuardrailEvalIT` is already covered by T075 and T076.
  - Some `ThinkingSmokeIT` report lines may show expected provider errors such as the `thinking-budget` rejection. Under mode=tags its gate test fails by design; record that.
  - Expected: PASS, `Skipped: 0`.
  - Verify: cd backend && mvn -B test -Dtest='ThinkingSmokeIT,ProviderSmokeIT'
- [X] T079 Check the event stream and latency (quickstart section 3) and record them in specs/003-thinking-answer-bubbles/validation.md
  - Start the app (steps above). Run the `curl -N` command from quickstart.md section 3: expect progressive `event:thinking`, then `event:token`, then `event:done`.
  - Then at least ten runs with `-s -o /dev/null -w '%{time_starttransfer}'`, a new UUID each, staying under 20 requests per minute. Also note for two runs when the first `event:` line visibly arrives, because response headers can precede the first event.
  - Write a line starting `SC-001:` with all figures, how many were at or under 2.0 s, and whether the 95% target is met. Do not change the target. Stop your process.
  - Expected: PASS.
  - Verify: grep -F "SC-001:" specs/003-thinking-answer-bubbles/validation.md
- [ ] T080 Do the manual UI checks (quickstart section 4) and record them in specs/003-thinking-answer-bubbles/validation.md SKIPPED (port busy: 8082 and 5173, 2026-11-28; all 11 rows recorded as NOT RUN)
  - Start the app, check port 5173 the same way as 8082, then `cd frontend && (node_modules/.bin/vite --port 5173 --strictPort > ../backend/target/vite.log 2>&1 & echo $! > ../backend/target/vite.pid)`.
  - One table row per check, `| UI-1 | PASS, FAIL, or NOT RUN | note |` through `UI-11`. Use a browser tool if you have one. Without a browser or screen reader, record `NOT RUN` with the reason. Stop only your two processes.
  - Expected: the command prints 11.
  - Verify: grep -c -F "| UI-" specs/003-thinking-answer-bubbles/validation.md
- [ ] T081 Check failures and the rate limit (quickstart section 5) and record them in specs/003-thinking-answer-bubbles/validation.md SKIPPED (port busy: 8082, 2026-11-28; no live check run)
  - Start with `SUPPORT_REPLY_DEADLINE=8s` before `java -jar`. `curl` one question: expect `event:thinking` then `event:error` with `TIMEOUT`. Restart with `18s` and record what happens.
  - Rate limit without model calls: wait one minute, send 21 requests with body `{"conversationId":"x","message":""}`; the first 20 return 400 and the 21st returns 429 with `RATE_LIMITED` and `Retry-After`.
  - Write a line starting `Failures:`. UI banner checks need a browser; otherwise note that component tests cover them. Stop your process.
  - Expected: PASS.
  - Verify: grep -F "Failures:" specs/003-thinking-answer-bubbles/validation.md
- [ ] T082 Check thinking off and the mode setting (quickstart section 6) and record them in specs/003-thinking-answer-bubbles/validation.md SKIPPED (port busy: 8082, 2026-11-28; only the mode=tags startup check run, PASS)
  - Start with `SUPPORT_REPLY_THINKING_ENABLED=false`. The `curl` output has no `event:thinking` line and the answer does not start with reasoning text. Send a follow-up with the same id, then `DELETE` it (expect 204). Note the wait before the first token. Stop your process.
  - If mode=native: start with `SUPPORT_REPLY_THINKING_MODE=tags`; startup must fail and the log must contain `not implemented`.
  - Write a line starting `Thinking off:`.
  - Expected: PASS.
  - Verify: grep -F "Thinking off:" specs/003-thinking-answer-bubbles/validation.md
- [X] T083 Prove no feature 001 test was removed or skipped (SC-003) and note it in specs/003-thinking-answer-bubbles/validation.md
  - `e053949` is the commit before implementation. Any output from the command is a failure: restore the removed or skipped test.
  - Also read `git diff e053949 -- backend/src/test frontend/tests` and confirm no existing assertion on visible or memory behaviour was weakened.
  - Expected: PASS (no output, exit code 0).
  - Verify: ! grep -rnE "@Disabled|(it|describe|test)[.](skip|only|todo)" backend/src/test frontend/tests && ! git diff e053949 -- backend/src/test frontend/tests | grep -E "^-[[:space:]]+(@Test|it[(]|test[(])"
- [X] T084 Run the full test suites, build, and secret scan and record the totals in specs/003-thinking-answer-bubbles/validation.md
  - Record backend and frontend test counts and any unchecked or skipped tasks with reasons.
  - Expected: PASS, the secret scan prints `OK`.
  - Verify: cd backend && mvn -q -B test && cd ../frontend && npm test && npm run build && npm run verify:no-secrets

Checkpoint: cd backend && mvn -q -B test && cd ../frontend && npm test

---

## Dependencies and Execution Order

### Phases

```text
Phase 1 Setup ─► Phase 2 Foundational ─► US1 (Phase 3) ─┬─► US2 (Phase 4)
                                                        ├─► US3 (Phase 5)
                                                        └─► US4 (Phase 6)
                                       US1..US4 ─► Phase 7 Polish
```

- **US1** needs Phase 2.
- **US2** needs US1: it extends the same `ChatService` pipeline and `MessageBubble`.
- **US3** needs US1 only for `MessageBubble.tsx` and its test file. T054 to T059 and T062 could
  start after Phase 1.
- **US4** needs US1. T064 builds on the commit step from T038; the filter from US2 does not affect
  it.
- US2, US3, and US4 share `MessageBubble.tsx`, so one executor does them in order.

### Order that must not change

- T007 before everything else in Phase 2.
- T008 to T010 (contracts and PRD) before T012, the first feature code (Constitution V).
- Within US1 backend: T026–T029 → T030 → T031 → T032 → T033–T037 → T038.
- T030 and T038 keep `subscribeOn` directly after `chatResponse()`.

### Parallel opportunities

| Group | Tasks | Note |
|---|---|---|
| Setup | T002 with T003–T006 | frontend and backend |
| Contract documents | T008, T009, T010 | three files |
| Parser and hook tests | T023, T024 | two files |
| Memory test updates | T034, T035, T036, T037 | four files; run Maven one at a time |
| US1 across stacks | T041–T049 (frontend) beside T030–T040 (backend) | no shared files |
| US2 | T052 with T050 | |
| US4 | T069 with T063 | |
| Polish | T077 with T073–T076 | |

### Parallel example: User Story 1

```text
Backend:  T034, T035, T036, T037  (four test files at once, then T038)
Frontend: T041 (hook tests) and T043 (bubble tests) while the backend work runs
```

US3 has no parallel tasks. In US2 and US4 the only parallel pairs are those in the table, because
the other tasks share files.

## Implementation Strategy

1. **MVP**: Phase 1, Phase 2, and US1 (T001–T049). Validate US1's independent test.
2. **First safe release**: add US2 (T050–T053). Before US2 the off switch has no effect, so do not
   ship US1 alone.
3. Add US3 (formatting), then US4 (failures and races). Before US4 a reply with no answer is not
   yet treated as failed, and a failed reply's thinking is not marked "Stopped".
4. Finish with Phase 7. The backend can ship on its own: older UIs ignore `thinking`.

## Notes

- T018 to T022 exist only for the fallback path. plan.md does not build it when mode=native.
- The contract documents come before `ChatEvent.Thinking` because the constitution requires it.
- Known limits to report, not fix: SC-001 latency risk (research R-12) and the 2048-token cut on
  very long requests (R-6).

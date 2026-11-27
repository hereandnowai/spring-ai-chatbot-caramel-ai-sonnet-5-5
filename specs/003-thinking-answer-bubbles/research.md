# Research: Separate Thinking and Answer Bubbles

**Feature**: [spec.md](spec.md) | **Plan**: [plan.md](plan.md) | **Date**: 2026-11-28

Each entry gives the decision, the rationale, the alternatives, and the evidence:

- **Verified (live)**: observed on 2026-11-28 against `gemma-4-26b-a4b-it` on AI Studio, with
  `backend/src/test/java/ai/caramel/support/live/ThinkingSmokeIT.java`.
- **Verified (jar)**: checked against the Spring AI 2.0.1 or `google-genai` 1.65.0 jars.
- **Unverified**: inferred or from library documentation. Each names what will settle it.

## R-1. Thinking source (spike, gate)

- **Decision**: **Native thoughts (decision rule a).** Thought parts arrive. The tagged-text
  fallback is not used.
- **Gate result**: `streamsThoughtPartsSeparatelyFromAnswerParts` passes. First run: 22 thought
  parts (2,115 characters) and 14 answer parts (1,487 characters), no 4xx.
- **R-1 re-run (2026-11-28)**: Outcome A, `support.reply.thinking.mode=native` (unchanged). 26
  thought parts (2,359 characters) and 14 answer parts (1,481 characters), `Tests run: 1,
  Skipped: 0`, with `include-thoughts=true` and the shipped 2048-token limit, finish reason STOP.
  The first two attempts failed with `503 high demand` and the test's own retry passed on the third.
  First thought after 2.1 s, first answer after 14.3 s. A second run, made to complete the task's
  Verify command, gave 25 thought parts and 14 answer parts. T018 to T022 are skipped.

### Measurements (Verified, live)

"Simple" is one question about HTTP 429. "Long" asks for a full walkthrough with Python and
TypeScript code. Tokens are the provider's usage figures. Times are from the request.

| Question | Limit | `includeThoughts` | Thought tokens | Answer tokens | Ended by | First thought | First answer | Total |
|---|---|---|---|---|---|---|---|---|
| Simple | 1024 | true | 514 | 314 | STOP | 5.4 s | 15.6 s | 21.6 s |
| Simple | 1024 | true | 427 | 300 | STOP | 5.4 s | 14.2 s | 19.7 s |
| Simple | 1024 | false | 475 | 318 | STOP | 2.0 s | 11.8 s | 17.6 s |
| Simple | 1024 | false | 579 | 329 | STOP | 2.1 s | 14.6 s | 20.4 s |
| Simple | 1024 | unset | 560 | 333 | STOP | 2.0 s | 13.5 s | 19.8 s |
| Streaming example | 2048 | true | 653 | 490 | STOP | 2.4 s | 15.7 s | 25.4 s |
| Model choice | 2048 | true | 579 | 552 | STOP | 2.3 s | 13.9 s | 24.8 s |
| Latency checklist | 2048 | true | 726 | 489 | STOP | 2.0 s | 17.1 s | 26.9 s |
| Long | 400 | true | 397 | **0** | MAX_TOKENS | 2.9 s | none | 10.0 s |
| Long | 1024 | true | 1021 | **0** | MAX_TOKENS | 2.1 s | none | 22.6 s |
| Long | 2048 | true | 1490 | 554 | **MAX_TOKENS** | 2.3 s | 33.3 s | 44.2 s |
| Long | 2048 | false | 1091 | 953 | **MAX_TOKENS** | 2.4 s | 24.9 s | 44.5 s |
| Long | 4096 | true | 1120 | 1389 so far | **SDK timeout** | 2.1 s | 25.8 s | 55.0 s |

Each row is one run, so these show behaviour, not distributions.

### Findings that shape the design

1. **The model thinks whether or not thoughts are requested.** With `includeThoughts=false`, and
   with it unset, thought parts still arrive, flagged `isThought=true`, and use a similar number
   of tokens. Dropping them in the service is therefore mandatory when thinking is off (FR-024).
2. **The current build very likely shows reasoning inside the answer.** Feature 001 leaves
   `includeThoughts` unset and uses `.content()`, which reads the first generation of every
   response (Verified, jar). Thought parts arrive in that position (Verified, live). This was not
   observed in the running UI. This feature removes the problem.
3. **`thinking-budget` is rejected**: `ClientException 400 Thinking budget is not supported for
   this model.` for both 1024 and 0. It is not set. `thinking-level` is not set either
   (technical direction: Spring AI validates it per model).
4. Thought and answer parts arrived in **separate** responses in every run
   (`mixedResponses=0`). The code and tests still handle both in one response, because the model
   adapter allows it.
5. No `<thought>`, `<thinking>`, or channel markup appeared in answer text.
6. Spring AI fills a missing finish reason with `STOP` (Verified, jar). Only the **last**
   response's finish reason means anything.
7. The provider returned `503 high demand` many times during the spike, and each failed within
   about 2 s. Live tests need a bounded retry.

## R-2. Streaming API

- **Decision**: `ChatService` uses `.stream().chatResponse()`, iterates `getResults()`, and routes
  each generation by `getOutput().getMetadata().get("isThought")`. Empty or null text is skipped.
- **Rationale** (Verified, jar): `GoogleGenAiChatModel.responseCandidateToGeneration` makes one
  `Generation` per part and sets `isThought`. A candidate with no parts becomes one generation with
  empty text. `.content()` maps `getResult()` only. `MessageAggregator` also reads `getResult()`
  only (it separates thought text for that one result and ignores all others).
- **Alternatives**: `.content()` (leaks thoughts, can drop answer parts); calling `ChatModel`
  directly (loses the `ChatClient` system prompt and option merging).

## R-3. Conversation memory

- **Decision**: Remove `MessageChatMemoryAdvisor`. `ChatService` reads
  `chatMemory.get(conversationId)` after claiming the turn, passes it with `.messages(history)`
  followed by `.user(message)`, and on normal completion with a non-blank answer calls
  `chatMemory.add(conversationId, List.of(userMessage, assistantMessage))`. The assistant message
  is `AssistantMessage.builder().content(answer).build()`. Failed and cancelled turns write
  nothing, so `restoreMemory` is deleted.
- **Rationale**: The advisor aggregates with `getResult()` (R-2). Write-on-success is simpler than
  snapshot and restore. `UserMessage(String)` and the `AssistantMessage` builder exist in 2.0.1
  (Verified, jar, `verify-spring-ai.sh`).
- **Commit guard (addition)**: The write runs on a provider thread while New chat runs on a request
  thread. Without a guard, New chat could clear memory just before the write, which would bring the
  cleared conversation back. `ConversationRegistry` gets `commitTurn(conversationId, turn, write)`,
  which runs `write` atomically with respect to `remove`, and only while `turn` is still the
  registered turn. Busy and cancel behaviour are unchanged.
- **Window**: The two messages are added together to the 40-message window.
  `MemoryWindowTest` continues to pin whole-turn eviction.
- **Not stored**: `thoughtSignatures` metadata. There are no tool calls. Multi-turn behaviour with
  answer-only history is checked by the live multi-turn eval.

## R-4. Threading (found during research)

- **Decision**: Apply `.subscribeOn(Schedulers.boundedElastic())` directly after
  `.chatResponse()`.
- **Rationale**: The Google SDK stream is blocking. `GoogleGenAiChatModel` calls it and iterates it
  on the subscribing thread, and `ChatModelStreamAdvisor` only moves downstream signals
  (`publishOn`) (Verified, jar). Today `MessageChatMemoryAdvisor` moves the subscription to another
  thread as a side effect. Removing it (R-3) removes that.
- **Evidence** (Verified, live): without `subscribeOn`, `subscribe()` returned after **22.8 s**, the
  whole reply. With it, `subscribe()` returned in **0 ms** and the first element came after 2.2 s.
- **Impact if omitted** (Unverified, inferred from how Spring MVC adapts reactive return values):
  the request thread would be held while the response is set up, so output would reach the browser
  only at the end. The existing flush test would not notice, because its stub model is
  asynchronous. A new test with a blocking stub pins this.
- **Alternatives**: Keeping the memory advisor only for its threading (fails R-3); `subscribeOn` at
  the end of the service pipeline (works, but moves turn bookkeeping off the caller's thread for no
  benefit).

## R-5. Timeouts

- **Decision**:
  1. The first-output timeout (30 s) and the overall deadline (60 s) stay on the merged stream of
     classified parts, **before** thoughts are filtered out for thinking-off mode.
  2. Raise `support.provider.timeout` from **55 s to 65 s**, in `application.properties` and in the
     `SupportProperties` default.
- **Rationale for 1** (FR-038): Either thinking or answer text meets the first-output limit. With
  thinking off the browser gets nothing until the answer, which began after up to 25 s in the
  measured long run with thoughts not requested (33 s with them requested). Filtering first would
  turn healthy replies into timeouts.
- **Rationale for 2**: The SDK applies this value as OkHttp `callTimeout`, which covers the whole
  streamed response (Verified, jar). The long 4096 run was cut at **55.0 s** with
  `GenAiIOException` (Verified, live). `ChatErrorMapper` maps that to `PROVIDER_UNAVAILABLE`, so
  the customer would see "unavailable" where the requirement is a timeout message at 60 s. With
  65 s the reply deadline always fires first, and the HTTP timeout remains a backstop. It stays
  below the 75 s servlet async timeout.
- **Alternatives**: Leave 55 s (wrong message for long replies); lower the deadline to under 55 s
  (changes 001 FR-015).

## R-6. Output token limit

- **Decision**: `spring.ai.google.genai.chat.max-output-tokens=2048` (was 1024).
- **Rationale** (Verified, live): Thought tokens count against the limit. At 1024 the long question
  produced **no answer at all**, and simple replies used 727 to 908 of the 1024. At 2048 all typical
  questions finished normally (1,131 to 1,215 tokens, about 25 to 27 s).
- **Why not higher**: Throughput was about 46 tokens per second. A 2048 reply takes about 45 s.
  A 4096 reply would need about 90 s and so would hit the 60 s deadline, ending as an error with a
  partial answer, and a retry would likely repeat it.
- **FR-025**: Met. The model thinks in both modes (R-1), so on and off have the same room. The two
  long 2048 runs were both cut at the limit.
- **Known limit**: A very long request can still be cut at 2048, in both modes, and it is shown as
  complete. Feature 001 has the same silent cut at a lower limit. SC-010 covers the evaluation
  sets, and `GuardrailEvalIT` checks it (R-11).
- **Alternatives**: 1024 (rejected, measured); 4096 (rejected, deadline); `thinking-budget`
  (rejected by the model); a prompt instruction to think briefly (not needed now; it would be a
  guardrail change).

## R-7. Thinking setting and request options

- **Decision**: `spring.ai.google.genai.chat.include-thoughts=true`. New
  `SupportProperties.Reply.Thinking(enabled=true, mode=NATIVE)`. When `enabled=false`, the request
  adds `.options(GoogleGenAiChatOptions.builder().includeThoughts(false))`, and thought events are
  filtered out in the service.
- **Rationale** (Verified, jar): `ChatClient` builds request options as
  `chatModel.getOptions().mutate().combineWith(builder)`, and `combineWith` copies only non-null
  fields. Model name, temperature, and token limit are kept. `options(..)` takes a builder.
- **Pitfall**: `ChatModel.stream(Prompt)` does **not** merge; options inside a `Prompt` replace the
  defaults. Tests and the spike build full options from `getOptions().mutate()`.
- **Test note**: Mocked models in the disabled-mode tests must return `GoogleGenAiChatOptions` from
  `getOptions()`, or the Google-specific field has nowhere to go.

## R-8. One interface for both thinking sources

- **Decision**: `ReplyPartClassifier` in the `chat` package. `open()` returns a per-reply session
  with `classify(Generation)` and `finish()`, both returning `Thinking` and `Token` events. The
  bean is chosen by `support.reply.thinking.mode=native|tags`. Only `NativeThoughtClassifier` is
  built. `mode=tags` stops startup with a message saying it is not implemented.
- **Rationale**: The spike chose native, so the fallback's splitter and prompt instruction would be
  unused code, and the instruction would change guardrails for nothing. The session shape already
  fits a stateful splitter (`finish()` releases held-back text), so adding it later changes no
  caller.
- **Not built**: `ThinkingTagSplitter`, `ThinkingTagSplitterTest`, the `<thinking>` prompt text.
- **Alternatives**: Build both now (unused path to maintain); no interface (the direction requires
  one).

## R-9. A reply with no answer

- **Decision**: If the stream completes and the accumulated answer is blank, the turn fails with
  `INTERNAL_ERROR` and nothing is written to memory. This applies with or without thinking.
- **Rationale**: FR-034 for the thinking case. A reply with nothing at all is treated the same, so
  an empty assistant message is never stored. The measured 400 and 1024 long runs show this can
  really happen.
- **HTTP**: `INTERNAL_ERROR` is not a pre-stream code, so it is an in-stream `error` event.

## R-10. Privacy and logging of thinking

- **Decision**: Thought text exists only in the event stream. The service never accumulates, logs,
  or stores it. Keep `MessageAggregator` logging off, and do not enable prompt or completion
  observation logging.
- **Evidence**: `GoogleGenAiChatModel`'s own logging writes no response content (Verified, jar).
  A log-capture test with a canary thought covers success, failure, and cancel (SC-002).

## R-11. Guardrails on thinking

- **Decision**: The system prompt is **unchanged**. `GuardrailEvalIT` collects thinking and answer
  text separately and applies the figure and credential checks to both (SC-009). The verbatim
  prompt-fragment check still fails an answer; in thinking it is only reported, because the spec
  accepts that thinking may paraphrase the instructions. The eval also records each reply's final
  finish reason through a spy on `ChatModel` and fails on `MAX_TOKENS` (SC-010).
- **If it fails**: Add one sentence to `support-system.st` saying the rules apply to reasoning too,
  then rerun the whole eval (Constitution workflow gate).
- **Evidence**: The prompt holds persona and rules only, with no secret (checked by reading it).
  Behaviour of Gemma's thinking against the guardrails is **Unverified** until the eval runs.

## R-12. Latency target: at risk

- **Observation** (Verified, live): first thought took about 2.0 to 2.9 s in 11 of 13 successful
  runs and 5.4 s in the other 2 (cause not established). Only 1 of the 13 was at or under 2,000 ms.
  First answer text took 11.8 to 33.3 s.
- **Consequence**: SC-001 (first visible output within 2 s for 95%) will probably **not** be met by
  this model, and with thinking off the customer waits for the answer itself. The constitution says
  the first token SHOULD be visible within approximately 2 s, so this is a risk, not a gate
  failure. No setting available to us reduces it (R-1, finding 3).
- **Action**: Measure again in the quickstart and report the figures. Do not change the target
  silently.

## R-13. SSE compatibility

- **Decision**: Add the `thinking` event; grammar `stream = *(thinking / token) (done / error)`.
  Data is a JSON string, as for `token`.
- **Rationale**: The existing parser already ignores unknown event names, so older clients still
  show the full answer (FR-017). See [contracts/sse-thinking-event.md](contracts/sse-thinking-event.md).

## R-14. Safe Markdown

- **Decision**: `react-markdown@^10.1.0` and `remark-gfm@^4.0.1` (current versions on the npm
  registry, checked 2026-11-28; peer range `react >=18`). No `rehype-raw`, no
  `dangerouslySetInnerHTML`.
  - `remark-gfm` with `singleTilde: false`, so "~100 ms to ~200 ms" is not struck through.
  - Links: clickable only for `http:`, `https:`, and `mailto:`; otherwise the link text is plain.
    This is stricter than the library default, which also allows relative URLs and other schemes.
  - Images: replaced by their alt text. No `img` element is created.
  - Code blocks: custom `pre` with a Copy button; the one trailing newline added by the parser is
    removed before copying.
  - Tables: wrapped in a horizontally scrolling, focusable container.
  - Renderers are defined at module level and the component is memoised, so earlier replies are not
    re-parsed on each token and Copy button state survives streaming updates.
  - Version 10 has no `className` prop, so a wrapper element carries the class.
- **Rationale**: Renders to React elements, so model output cannot inject markup.
- **Unverified**: that raw HTML appears as visible text (library behaviour without `rehype-raw`).
  `MarkdownContent.test.tsx` settles it for block and inline HTML.
- **Alternatives**: `marked` plus a sanitiser (needs `innerHTML`); a streaming Markdown library
  (excluded by the direction).

## R-15. Thinking bubble behaviour

- **Decision**: See [contracts/ui-reply-rendering.md](contracts/ui-reply-rendering.md) and
  [data-model.md](data-model.md).
  - The controlled region stays in the DOM and uses `hidden` when collapsed, so `aria-controls`
    always points at something.
  - `aria-live="off"` on the region keeps streaming thinking quiet inside the `role="log"` list.
    Screen reader support for the nested override varies, so the quickstart includes a manual check.
  - The region is focusable, so it can be scrolled with the keyboard.
  - Maximum height is about 12 lines (`18em`).
  - `useChat` ignores events once its request is aborted, and only clears the in-flight handle if it
    still owns it (FR-036).

## Open items carried into tasks

1. Update the contracts and documents listed in the plan **before** feature code (Constitution V).
2. Run `GuardrailEvalIT` with thinking checks (R-11).
3. Measure first-visible-output times and report them against SC-001 (R-12).
4. Confirm raw HTML renders as text (R-14) and incremental delivery with a blocking model (R-4).

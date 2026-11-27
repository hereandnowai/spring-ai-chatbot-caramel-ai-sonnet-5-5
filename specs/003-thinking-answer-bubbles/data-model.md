# Data Model: Separate Thinking and Answer Bubbles

**Plan**: [plan.md](plan.md) | **Research**: [research.md](research.md) | **Extends**:
[001 data model](../001-tech-support-chat/data-model.md)

Nothing is persisted. Thinking exists only in flight and on the customer's page.

## Backend

### ChatEvent (sealed)

| Variant | Fields | Rules |
|---|---|---|
| `Thinking` (new) | `text` | Non-empty. May be whitespace only, to keep line breaks. Never emitted when thinking is off. |
| `Token` | `text` | Non-empty answer text only. |
| `Done` | none | Terminal. Emitted only after memory is written. |
| `Failed` | `failure` | Terminal. No `Done` follows. |

A stream is any number of `Thinking` and `Token` events, in provider order, then exactly one
terminal event.

### ReplyPartClassifier

Turns provider generations into `Thinking` and `Token` events (research R-8).

| Operation | Meaning |
|---|---|
| `open()` | Returns a new session for one reply. |
| session `classify(generation)` | Zero or more events for this generation, in order. |
| session `finish()` | Events for any held-back text at the end of a completed stream. |

`NativeThoughtClassifier` (the only implementation built):

| Generation | Result |
|---|---|
| Text null or empty | nothing |
| Metadata `isThought` is `Boolean.TRUE` | `Thinking(text)` |
| Anything else | `Token(text)` |
| `finish()` | nothing |

### Reply turn (state held per request in `ChatService`)

| Field | Meaning |
|---|---|
| `history` | `chatMemory.get(conversationId)` read after the turn is claimed. |
| `answer` | Concatenation of `Token` text only. Thinking is never accumulated. |
| `session` | The classifier session. |
| `handle` | Cancel handle registered with `ConversationRegistry`; identifies this turn. |

```text
claimed ──► streaming ──┬─► completed, answer not blank ──► commit memory ──► Done
                        ├─► completed, answer blank ───────► Failed(INTERNAL_ERROR)
                        ├─► provider error or timeout ─────► Failed(mapped code)
                        └─► cancelled (disconnect, New chat) ─► nothing
```

Only the first path writes memory. Every path ends the turn in the registry (`doOnTerminate` or
`doOnCancel`, as today).

Operator order, outermost last: provider responses → move subscription to `boundedElastic` →
all generations → classify → first-output timeout → overall deadline → accumulate answer → drop
`Thinking` if disabled → commit → `Done` → map errors to `Failed` → turn bookkeeping.

### Conversation memory

Spring AI `ChatMemory`, window of 40 messages (unchanged).

- A successful turn appends exactly `UserMessage(message)` then
  `AssistantMessage(answer)`, in one `add` call.
- A failed, blank, or cancelled turn appends nothing.
- No entry ever contains thinking.

### ConversationRegistry (extended)

| Operation | Change |
|---|---|
| `tryBeginTurn`, `endTurn`, `attachTurn`, `remove`, `idleBefore`, `isTracked` | Unchanged. |
| `commitTurn(conversationId, turn, write)` (new) | Runs `write` atomically with respect to `remove`, only if the conversation is still tracked and `turn` is its registered handle. Returns whether it ran. |

New chat keeps its order: `remove` (cancels the turn), then `chatMemory.clear`. A write that
happened first is cleared; a write attempted later does not run.

### Configuration

| Property | Type | Default | Change |
|---|---|---|---|
| `support.reply.thinking.enabled` | boolean | `true` | New |
| `support.reply.thinking.mode` | `native` \| `tags` | `native` | New; `tags` fails startup |
| `spring.ai.google.genai.chat.include-thoughts` | boolean | `true` | New |
| `spring.ai.google.genai.chat.max-output-tokens` | int | `2048` | Was 1024 |
| `support.provider.timeout` | duration | `65s` | Was 55s |
| `support.reply.first-token-timeout` | duration | `30s` | Unchanged; met by thinking or answer |
| `support.reply.deadline` | duration | `60s` | Unchanged |

In code: `SupportProperties.Reply(firstTokenTimeout, deadline, thinking)` with nested
`Thinking(enabled, mode)`.

| `enabled` | Request to model | Events to browser |
|---|---|---|
| `true` | Default options (`include-thoughts=true`) | `thinking` and `token` |
| `false` | Adds `includeThoughts(false)` | `token` only; any thought parts are dropped |

## Frontend

### ChatEvent

Adds `{ type: 'thinking'; text: string }`.

### ChatMessage (new optional fields, assistant messages only)

| Field | Type | Meaning |
|---|---|---|
| `thinking` | `string` | All thinking received for this reply, in order. |
| `thinkingStatus` | `'streaming' \| 'done' \| 'stopped'` | Present whenever `thinking` is. |
| `thinkingStartedAt` | `number` | Epoch ms of the first thinking event. |
| `thinkingEndedAt` | `number` | Epoch ms when thinking ended. |

### Thinking state transitions

| Current | Event | Next | Timestamps |
|---|---|---|---|
| none | `thinking`, `content` empty | `streaming` | start = now |
| none | `thinking`, `content` not empty (late) | `done` | start = end = now |
| `streaming` | `thinking` | `streaming` (append) | |
| `streaming` | first `token` | `done` | end = now |
| `done` | `thinking` | `done` (append) | |
| `streaming` or `done` | `error`, abort, request failure, or stream ends with no terminal event | `stopped` | end = now if unset |
| `streaming` | `done` event (defensive) | `done` | end = now |
| any | retry | none | all four fields removed, `content` emptied |

Reply `status` keeps the 001 rules: `failed` if no answer text, otherwise `interrupted`. A reply
with thinking and no answer is therefore `failed`.

### Derived display rules

| Value | Rule |
|---|---|
| Thinking bubble shown | `thinking` has a non-blank character |
| Answer bubble shown | **Not** (thinking bubble shown **and** `content` empty **and** `status` is `streaming`) |
| Duration N | `max(1, round((thinkingEndedAt − thinkingStartedAt) / 1000))` |
| Bubble open (component state) | Starts open only if `streaming`; closes once on `streaming` → `done`; otherwise changed only by the customer |

### Code block copy state

Component state per block: `idle` → `copied` or `failed`, returning to `idle` after a short delay.

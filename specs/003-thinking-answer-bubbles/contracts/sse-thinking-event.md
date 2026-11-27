# SSE Contract Delta: the `thinking` event

**Changes**: [001 SSE event contract](../../001-tech-support-chat/contracts/sse-events.md) |
**Plan**: [../plan.md](../plan.md)

This file lists only what changes. It must be merged into the 001 contract, and `001-prd.md`
Section 8 must name the event, before feature code is written (Constitution V).

## Unchanged

- `POST /api/chat` and `DELETE /api/chat/{conversationId}`: paths, request body, status codes,
  headers, error codes, and messages.
- The `token`, `done`, and `error` events: names, data format, and meaning.
- Client rules 1 to 5, including "ignore unknown event names".

## Grammar

```text
stream     = *( thinking / token ) ( done / error )
thinking   = "event: thinking\n" "data: " JSON-string "\n\n"
```

## New event: `thinking`

- `data` is a **JSON string**, encoded exactly like `token`, so newlines cannot break framing.
- It carries a chunk of the model's reasoning for this reply. It is plain text; the client must
  not interpret Markdown, HTML, or links in it.
- Chunks may be any length and may be whitespace only. Empty chunks are not sent.
- `thinking` and `token` events may arrive in any order, including thinking after answer text.

Example:

```text
event: thinking
data: "The customer is asking about HTTP 429.\n"

event: thinking
data: "I should explain backoff."

event: token
data: "A 429 means "

event: token
data: "you hit a rate limit."

event: done
data: {}

```

Failure while thinking:

```text
event: thinking
data: "The customer is asking"

event: error
data: {"code":"TIMEOUT","message":"The reply took too long. Please try again."}

```

## Server rules (changed or added)

| # | Rule |
|---|---|
| S1 | Send each thinking or answer chunk as soon as it arrives. The 2-second latency target applies to the first visible output, thinking or answer. |
| S2 | The 30-second first-output timeout is met by either thinking or answer text. The 60-second deadline covers both together. Either is reported as `TIMEOUT`. |
| S3 | `token` never carries thinking, and `thinking` never carries answer text. |
| S4 | When `support.reply.thinking.enabled=false`, no `thinking` event is sent, even if the model returns thoughts. |
| S5 | A reply that completes with no non-blank answer text ends with `error` (`INTERNAL_ERROR`). |
| S6 | Memory is written only for a turn that ends in `done`: the customer message and the answer text. This replaces "restore on failure". Thinking is never stored or logged. |
| S7 | A provider failure before any event is sent remains an HTTP 503 with an `ApiError` body. Once any event, including `thinking`, has been sent, failures are `error` events. |

With thinking off, S7 applies to the first event the browser would receive: a provider failure
after only dropped thoughts is still an HTTP 503.

## Client rules (added)

| # | Rule |
|---|---|
| C1 | Append `thinking` text to the current reply only, never to its answer. |
| C2 | The first `token` ends the in-progress thinking state. Later `thinking` is appended without changing that state. |
| C3 | An `error`, an abort, or a stream without a terminal event marks the reply's thinking as stopped. |
| C4 | A `thinking` event with data that is not a JSON string is ignored. |

## Compatibility

A client written for the 001 contract ignores `thinking` and shows the complete answer (FR-017).
During the thinking phase it shows its normal waiting state.

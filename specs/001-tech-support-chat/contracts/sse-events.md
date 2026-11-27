# SSE Event Contract: `POST /api/chat`

**Plan**: [../plan.md](../plan.md) | **OpenAPI**: [chat-api.openapi.yaml](chat-api.openapi.yaml)

A successful `POST /api/chat` returns `200` with `Content-Type: text/event-stream`. The body is a
sequence of events. Errors detected before the stream starts use HTTP status codes instead (see the
OpenAPI file). Errors after the first byte arrive as an `error` event, because the status line has
already been sent.

## Event grammar

```text
stream     = *( thinking / token ) ( done / error )
thinking   = "event: thinking\n" "data: " JSON-string "\n\n"
token      = "event: token\n"  "data: " JSON-string "\n\n"
done       = "event: done\n"   "data: {}\n\n"
error      = "event: error\n"  "data: " error-object "\n\n"
error-object = { "code": ChatErrorCode, "message": string }
```

Exactly one terminal event (`done` or `error`) ends every stream. After a terminal event the server
closes the connection. A stream that ends without a terminal event (a dropped connection) MUST be
treated by the client as an interruption.

## Events

### `thinking`

- `data` is a **JSON string**, encoded exactly like `token`, so newlines cannot break framing.
- It carries a chunk of the model's reasoning for this reply. It is plain text; the client must
  not interpret Markdown, HTML, or links in it.
- Chunks may be any length and may be whitespace only. Empty chunks are not sent.
- `thinking` and `token` events may arrive in any order, including thinking after answer text.
- Added by [feature 003](../../003-thinking-answer-bubbles/contracts/sse-thinking-event.md).

### `token`

- `data` is a **JSON string**, for example `"Hello"` or `"line one\nline two"`.
- Parsing the JSON, rather than splitting on newlines, keeps newlines inside model output from
  breaking SSE framing.
- The client appends each decoded string to the assistant message, in arrival order.
- A chunk may be any length. It is not guaranteed to be a whole word.

### `done`

- `data` is `{}`. The reply is complete.

### `error`

- `data` is `{ "code": "...", "message": "..." }`. Codes are listed in
  [chat-api.openapi.yaml](chat-api.openapi.yaml).
- `message` is fixed, user-safe text suitable for direct display.
- Any `token` events already received stay visible and are marked incomplete (see
  [../data-model.md](../data-model.md)).

## Example

```text
event: token
data: "A 429 means "

event: token
data: "you hit a rate limit."

event: done
data: {}

```

Failure after partial output:

```text
event: token
data: "A 429 means "

event: error
data: {"code":"TIMEOUT","message":"The reply took too long. Please try again."}

```

With thinking:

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

## Client rules

1. Read the body with `fetch` and `response.body.getReader()`. `EventSource` cannot send a POST body.
2. Buffer partial chunks and split events on a blank line (`\n\n`). Accept `\r\n` as well.
3. Ignore unknown event names and SSE comment lines (those starting with `:`), so keep-alives and
   later additions are safe.
4. Do not retry automatically. Retry is a user action (FR-017).
5. Abort with `AbortController` on New chat and on unmount.

Added for `thinking`:

| # | Rule |
|---|---|
| C1 | Append `thinking` text to the current reply only, never to its answer. |
| C2 | The first `token` ends the in-progress thinking state. Later `thinking` is appended without changing that state. |
| C3 | An `error`, an abort, or a stream without a terminal event marks the reply's thinking as stopped. |
| C4 | A `thinking` event with data that is not a JSON string is ignored. |

## Server rules

Rules S1 to S7 replace the earlier rules 1, 3, and 4. Rule 2 is unchanged.

| # | Rule |
|---|---|
| 2 | Never include provider error text, stack traces, request payloads, or credentials in any event. |
| S1 | Send each thinking or answer chunk as soon as it arrives. The 2-second latency target applies to the first visible output, thinking or answer. |
| S2 | The 30-second first-output timeout is met by either thinking or answer text. The 60-second deadline covers both together. Either is reported as `TIMEOUT`. |
| S3 | `token` never carries thinking, and `thinking` never carries answer text. |
| S4 | When `support.reply.thinking.enabled=false`, no `thinking` event is sent, even if the model returns thoughts. |
| S5 | A reply that completes with no non-blank answer text ends with `error` (`INTERNAL_ERROR`). |
| S6 | Memory is written only for a turn that ends in `done`: the customer message and the answer text. This replaces "restore on failure". Thinking is never stored or logged. |
| S7 | A provider failure before any event is sent remains an HTTP 503 with an `ApiError` body. Once any event, including `thinking`, has been sent, failures are `error` events. |

With thinking off, S7 applies to the first event the browser would receive: a provider failure
after only dropped thoughts is still an HTTP 503.

## Compatibility

A client written before the `thinking` event ignores it (client rule 3) and shows the complete
answer. During the thinking phase it shows its normal waiting state.

# UI Contract: rendering a reply

**Plan**: [../plan.md](../plan.md) | **State rules**: [../data-model.md](../data-model.md)

What the customer, the keyboard, and assistive technology can rely on.

## Layout of one assistant turn

1. Thinking bubble (only if the thinking text is not blank), visually distinct and muted.
2. Answer bubble below it. While only thinking has arrived it is absent. Before any output it
   shows today's waiting state. After a failure it carries the error banner and Retry.

## Thinking bubble

| Element | Contract |
|---|---|
| Toggle | A real `button` (`type="button"`), so pointer, Enter, and Space all work. |
| `aria-expanded` | `"true"` or `"false"`, matching what is on screen. |
| `aria-controls` | The id of the region; unique per reply; the region is always in the DOM. |
| Region | Hidden with `hidden` when collapsed; `aria-live="off"`; focusable (`tabindex="0"`) with an accessible name; `max-height` about 12 lines with `overflow: auto`. |
| Text | Plain text with line breaks kept. No Markdown, HTML, or links. |

| `thinkingStatus` | Button label |
|---|---|
| `streaming` | `Thinking...` |
| `done` | `Thought for 1 second` or `Thought for N seconds` |
| `stopped` | `Stopped` |

Open and closed:

- Open when it first appears during thinking; closed if it first appears after the answer started.
- Closes once, when the answer starts. Nothing else changes it except the customer.
- On failure it stays as it was.
- While thinking streams and the region is open, the newest text stays in view unless the customer
  has scrolled up.

## Answer content

Applies to assistant answers only, with thinking on or off. Customer messages stay plain text.

| Input | Output |
|---|---|
| Paragraphs, headings, lists, tables, inline code, fenced code | Formatted, while streaming and when complete |
| `http:`, `https:`, `mailto:` link | `a` with `target="_blank"` and `rel="noopener noreferrer"` |
| Any other link (`javascript:`, `data:`, relative, `#anchor`, and so on) | Link text only, not clickable |
| Image | Alt text only; no request and no `img` element |
| Raw HTML | Visible text; no element created from it |
| Fenced code block | A `Copy` button that copies exactly the block's code |
| Wide table or code | Scrolls sideways inside the bubble |

Copy button: label `Copy`; after activation `Copied` or `Copy failed`, announced politely, then
back to `Copy`. If the clipboard is unavailable the code stays selectable.

## Announcements

The conversation list keeps `role="log"` and `aria-live="polite"`. Thinking text is excluded by the
region's `aria-live="off"`. The answer is announced as today.

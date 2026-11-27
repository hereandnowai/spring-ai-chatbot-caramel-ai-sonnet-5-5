import { useId, useLayoutEffect, useRef, useState } from 'react';
import type { ThinkingStatus } from '../types/chat';

/** How close to the bottom, in pixels, still counts as reading the newest thinking. */
const BOTTOM_SLACK_PX = 8;

interface Props {
  text: string;
  status: ThinkingStatus;
  /** Epoch ms of the first thinking event. */
  startedAt?: number;
  /** Epoch ms when thinking ended. */
  endedAt?: number;
}

/**
 * The model's thinking for one reply, in its own collapsible bubble above the answer
 * (contracts/ui-reply-rendering.md). The text is shown as plain text: no Markdown, HTML, or links.
 * The region is silent to screen readers, so thinking is not announced while it streams.
 */
export function ThinkingBubble({ text, status, startedAt, endedAt }: Props) {
  const regionId = useId();
  const [open, setOpen] = useState(status === 'streaming');

  // Close once, when the answer starts. Otherwise only the button changes this. Comparing during
  // render, not in an effect, avoids painting the open bubble first.
  const [previousStatus, setPreviousStatus] = useState(status);
  if (status !== previousStatus) {
    setPreviousStatus(status);
    if (previousStatus === 'streaming' && status === 'done') {
      setOpen(false);
    }
  }

  // While thinking streams, follow the newest text unless the user has scrolled up. A ref, because
  // scrolling must not re-render.
  const regionRef = useRef<HTMLDivElement>(null);
  const stickToBottom = useRef(true);

  useLayoutEffect(() => {
    const region = regionRef.current;
    if (region && open && status === 'streaming' && stickToBottom.current) {
      region.scrollTop = region.scrollHeight;
    }
  }, [text, open, status]);

  return (
    <div className="thinking">
      <button
        type="button"
        className="thinking__toggle"
        aria-expanded={open}
        aria-controls={regionId}
        onClick={() => setOpen((wasOpen) => !wasOpen)}
      >
        {label(status, startedAt, endedAt)}
      </button>
      {/* Always in the page, so aria-controls points at something while collapsed. */}
      <div
        ref={regionRef}
        id={regionId}
        className="thinking__region"
        role="region"
        aria-label="Thinking text"
        aria-live="off"
        tabIndex={0}
        hidden={!open}
        onScroll={(event) => {
          const { scrollHeight, scrollTop, clientHeight } = event.currentTarget;
          stickToBottom.current = scrollHeight - scrollTop - clientHeight < BOTTOM_SLACK_PX;
        }}
      >
        {text}
      </div>
    </div>
  );
}

function label(status: ThinkingStatus, startedAt?: number, endedAt?: number): string {
  switch (status) {
    case 'streaming':
      return 'Thinking...';
    case 'done':
      return thoughtFor(startedAt, endedAt);
    case 'stopped':
      return 'Stopped';
  }
}

/** Whole seconds, never less than 1. */
function thoughtFor(startedAt = 0, endedAt = startedAt): string {
  const seconds = Math.max(1, Math.round((endedAt - startedAt) / 1000));
  return `Thought for ${seconds} ${seconds === 1 ? 'second' : 'seconds'}`;
}

import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { MessageBubble } from '../../src/components/MessageBubble';
import type { ChatMessage } from '../../src/types/chat';

function assistant(fields: Partial<ChatMessage> = {}): ChatMessage {
  return { id: 'reply-1', role: 'assistant', content: '', status: 'complete', ...fields };
}

const answerBubbles = (container: HTMLElement) => container.querySelectorAll('.bubble--assistant');

describe('MessageBubble with thinking', () => {
  it('shows only the thinking bubble while there is no answer yet', () => {
    const { container } = render(
      <MessageBubble
        message={assistant({ status: 'streaming', thinking: 'plan', thinkingStatus: 'streaming' })}
      />,
    );

    expect(screen.getByRole('button', { name: 'Thinking...' })).toBeInTheDocument();
    expect(answerBubbles(container)).toHaveLength(0);
  });

  it('puts the thinking bubble above a separate answer bubble', () => {
    const { container } = render(
      <MessageBubble
        message={assistant({
          content: 'Retry after a short wait.',
          thinking: 'The customer hit a rate limit.',
          thinkingStatus: 'done',
          thinkingStartedAt: 0,
          thinkingEndedAt: 2_000,
        })}
      />,
    );

    const thinking = container.querySelector('.thinking');
    const answer = container.querySelector('.bubble--assistant');
    expect(thinking).not.toBeNull();
    expect(answer).not.toBeNull();
    expect(thinking!.compareDocumentPosition(answer!) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(thinking).toHaveTextContent('The customer hit a rate limit.');
    expect(thinking).not.toHaveTextContent('Retry after a short wait.');
    expect(answer).toHaveTextContent('Retry after a short wait.');
    expect(answer).not.toHaveTextContent('The customer hit a rate limit.');
    expect(answer!.contains(thinking)).toBe(false);
    expect(thinking!.contains(answer)).toBe(false);
  });

  it('gives each reply only its own thinking', () => {
    const { container } = render(
      <>
        <MessageBubble
          message={assistant({ id: 'a', content: 'one', thinking: 'first plan', thinkingStatus: 'done' })}
        />
        <MessageBubble
          message={assistant({ id: 'b', content: 'two', thinking: 'second plan', thinkingStatus: 'done' })}
        />
      </>,
    );

    const bubbles = container.querySelectorAll('.thinking');
    expect(bubbles).toHaveLength(2);
    expect(bubbles[0]).toHaveTextContent('first plan');
    expect(bubbles[0]).not.toHaveTextContent('second plan');
    expect(bubbles[1]).toHaveTextContent('second plan');
    expect(bubbles[1]).not.toHaveTextContent('first plan');
  });

  it('shows a reply without thinking as one answer bubble', () => {
    const { container } = render(<MessageBubble message={assistant({ content: 'Hello.' })} />);

    expect(answerBubbles(container)).toHaveLength(1);
    expect(screen.queryByRole('button')).toBeNull();
    expect(container.querySelector('.thinking')).toBeNull();
  });
});

describe('MessageBubble with no thinking to show', () => {
  const cases = [
    { name: 'absent', thinking: undefined },
    { name: 'empty', thinking: '' },
    { name: 'blank', thinking: ' \n\t ' },
  ];

  /** A reply as `useChat` builds it: a thinking status only when thinking arrived. */
  function reply(thinking: string | undefined, status: 'streaming' | 'complete', content: string) {
    const thinkingStatus = status === 'streaming' ? 'streaming' : 'done';
    return assistant({
      status,
      content,
      ...(thinking === undefined ? {} : { thinking, thinkingStatus }),
    });
  }

  describe.each(cases)('thinking $name', ({ thinking }) => {
    it('shows no thinking bubble while the reply is streaming', () => {
      const { container } = render(<MessageBubble message={reply(thinking, 'streaming', '')} />);

      expect(container.querySelector('.thinking')).toBeNull();
      expect(screen.queryByRole('button')).toBeNull();
      // The waiting state is the answer bubble with its cursor, as without thinking.
      expect(answerBubbles(container)).toHaveLength(1);
      expect(answerBubbles(container)[0].querySelector('.bubble__cursor')).not.toBeNull();
    });

    it('shows no thinking bubble on a complete reply', () => {
      const { container } = render(
        <MessageBubble message={reply(thinking, 'complete', 'Hello.')} />,
      );

      expect(container.querySelector('.thinking')).toBeNull();
      expect(screen.queryByRole('button')).toBeNull();
      expect(answerBubbles(container)).toHaveLength(1);
      expect(answerBubbles(container)[0]).toHaveTextContent('Hello.');
    });
  });
});

describe('MessageBubble text formatting', () => {
  it.each([
    { name: 'without thinking', fields: {} },
    { name: 'with thinking', fields: { thinking: 'plan', thinkingStatus: 'done' as const } },
  ])('renders an assistant answer as Markdown $name', ({ fields }) => {
    const { container } = render(
      <MessageBubble message={assistant({ content: '**bold**', ...fields })} />,
    );

    expect(container.querySelector('.bubble--assistant strong')).toHaveTextContent('bold');
  });

  it('shows a customer message exactly as typed', () => {
    const typed = '**bold** <b>x</b>';
    const { container } = render(
      <MessageBubble message={{ id: 'q', role: 'user', content: typed, status: 'complete' }} />,
    );

    expect(container.querySelector('.bubble--user p.bubble__text')?.textContent).toBe(typed);
    expect(container.querySelector('strong, b')).toBeNull();
  });

  it('puts the streaming cursor after the formatted answer, not inside it', () => {
    const { container } = render(
      <MessageBubble message={assistant({ status: 'streaming', content: '- one' })} />,
    );

    const markdown = container.querySelector('.markdown');
    const cursor = container.querySelector('.bubble__cursor');
    expect(markdown).not.toBeNull();
    expect(cursor).not.toBeNull();
    expect(markdown!.contains(cursor)).toBe(false);
    expect(
      markdown!.compareDocumentPosition(cursor!) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
  });
});

describe('MessageBubble for a reply that stopped', () => {
  const error = { code: 'TIMEOUT' as const, message: 'The reply took too long. Please try again.' };
  const stoppedThinking = {
    thinking: 'plan',
    thinkingStatus: 'stopped' as const,
    thinkingStartedAt: 0,
    thinkingEndedAt: 2_000,
  };
  const answerBubble = (container: HTMLElement) => {
    expect(answerBubbles(container)).toHaveLength(1);
    return answerBubbles(container)[0] as HTMLElement;
  };

  it('puts the error and Retry in the answer bubble when only thinking arrived', async () => {
    const onRetry = vi.fn();
    const { container } = render(
      <MessageBubble
        message={assistant({ status: 'failed', error, ...stoppedThinking })}
        onRetry={onRetry}
      />,
    );

    expect(screen.getByRole('button', { name: 'Stopped' })).toBeInTheDocument();
    const alert = within(answerBubble(container)).getByRole('alert');
    expect(alert).toHaveTextContent(error.message);
    await userEvent.click(within(alert).getByRole('button', { name: 'Retry' }));
    expect(onRetry).toHaveBeenCalledWith('reply-1');
  });

  it('keeps a partial answer, marked as incomplete, with the error and Retry', async () => {
    const onRetry = vi.fn();
    const { container } = render(
      <MessageBubble
        message={assistant({
          status: 'interrupted',
          content: 'Wait a moment',
          error,
          ...stoppedThinking,
        })}
        onRetry={onRetry}
      />,
    );

    const answer = answerBubble(container);
    expect(answer).toHaveAttribute('data-status', 'interrupted');
    expect(answer).toHaveTextContent('Wait a moment');
    const alert = within(answer).getByRole('alert');
    await userEvent.click(within(alert).getByRole('button', { name: 'Retry' }));
    expect(onRetry).toHaveBeenCalledWith('reply-1');
    expect(screen.getByRole('button', { name: 'Stopped' })).toBeInTheDocument();
  });

  it('shows no thinking bubble for a failure with no thinking', () => {
    const { container } = render(
      <MessageBubble message={assistant({ status: 'failed', error })} onRetry={vi.fn()} />,
    );

    expect(container.querySelector('.thinking')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Stopped' })).toBeNull();
    expect(screen.getAllByRole('button')).toHaveLength(1);
    expect(within(answerBubble(container)).getByRole('alert')).toHaveTextContent(error.message);
  });
});

import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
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

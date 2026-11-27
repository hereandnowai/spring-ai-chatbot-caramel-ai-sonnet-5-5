import type { ChatMessage } from '../types/chat';
import { ErrorBanner } from './ErrorBanner';
import { MarkdownContent } from './MarkdownContent';
import { ThinkingBubble } from './ThinkingBubble';

interface Props {
  message: ChatMessage;
  /** Present only when a retry is allowed now (no reply is in progress). */
  onRetry?: (messageId: string) => void;
}

const LABELS: Record<ChatMessage['role'], string> = {
  user: 'You',
  assistant: 'Caramel AI support',
};

/** One message: for a reply with thinking, the thinking bubble and then the answer bubble. */
export function MessageBubble({ message, onRetry }: Props) {
  const isStopped = message.status === 'failed' || message.status === 'interrupted';
  const { thinking, thinkingStatus } = message;
  // Blank thinking (only spaces or line breaks) gets no bubble.
  const showThinking =
    message.role === 'assistant' &&
    thinking !== undefined &&
    thinking.trim() !== '' &&
    thinkingStatus !== undefined;
  // While only thinking has arrived, there is no empty answer bubble below it.
  const showAnswer = !(showThinking && message.content === '' && message.status === 'streaming');
  const cursor = message.status === 'streaming' && (
    <span className="bubble__cursor" aria-hidden="true"> ▍</span>
  );

  return (
    <>
      {showThinking && (
        <ThinkingBubble
          text={thinking}
          status={thinkingStatus}
          startedAt={message.thinkingStartedAt}
          endedAt={message.thinkingEndedAt}
        />
      )}
      {showAnswer && (
        <article className={`bubble bubble--${message.role}`} data-status={message.status}>
          <header className="bubble__label">{LABELS[message.role]}</header>
          {(message.content !== '' || message.status === 'streaming') &&
            // Only answers are formatted. A customer's message is shown exactly as typed.
            (message.role === 'assistant' ? (
              <div className="bubble__text">
                <MarkdownContent text={message.content} />
                {cursor}
              </div>
            ) : (
              <p className="bubble__text">
                {message.content}
                {cursor}
              </p>
            ))}
          {message.status === 'interrupted' && !message.error && (
            <p className="bubble__note">This reply was interrupted.</p>
          )}
          {message.error && (
            <ErrorBanner
              failure={message.error}
              onRetry={isStopped && onRetry ? () => onRetry(message.id) : undefined}
            />
          )}
          {!message.error && isStopped && onRetry && (
            <button type="button" onClick={() => onRetry(message.id)}>
              Retry
            </button>
          )}
        </article>
      )}
    </>
  );
}

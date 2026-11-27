import { useCallback, useRef, useState } from 'react';
import { ChatApiError, clearConversation, streamChat } from '../api/chatClient';
import { FALLBACK_MESSAGES } from '../api/errorMessages';
import type { ChatFailure, ChatMessage } from '../types/chat';

/** Spec FR-020. The composer enforces the same limit; this guards the hook too. */
export const MAX_MESSAGE_CHARS = 4000;

export type ChatPhase = 'idle' | 'sending' | 'streaming';

/**
 * Owns one chat session: the transcript, the phase, and the conversation id.
 *
 * The conversation id is kept only in memory, so a page reload starts a new conversation
 * (data-model.md; no persistence, Constitution I). New chat replaces it.
 */
export function useChat() {
  // crypto.randomUUID needs a secure context (https or localhost).
  const [conversationId, setConversationId] = useState<string>(() => crypto.randomUUID());
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [phase, setPhase] = useState<ChatPhase>('idle');
  // Holds the in-flight request. Its presence also blocks a second send or retry synchronously.
  const inFlight = useRef<AbortController | null>(null);

  const patch = useCallback((id: string, change: (m: ChatMessage) => ChatMessage) => {
    setMessages((prev) => prev.map((m) => (m.id === id ? change(m) : m)));
  }, []);

  /**
   * Streams the reply for `text` into the assistant message `assistantId`. Every outcome ends
   * with the reply marked complete, interrupted, or failed. The user's text is never discarded
   * (spec FR-017).
   */
  const runReply = useCallback(
    async (text: string, assistantId: string) => {
      const controller = new AbortController();
      inFlight.current = controller;
      setPhase('sending');
      let terminated = false;

      const fail = (failure: ChatFailure | undefined, aborted: boolean) => {
        const now = Date.now();
        patch(assistantId, (m) => ({
          ...stopThinking(m, now),
          // A reply that already has text is interrupted; one with no text has failed.
          status: aborted || m.content !== '' ? 'interrupted' : 'failed',
          error: aborted ? undefined : failure,
        }));
      };

      try {
        await streamChat({
          conversationId,
          message: text,
          signal: controller.signal,
          onEvent: (event) => {
            // New chat aborted this request. Anything still arriving belongs to the old
            // conversation and must not touch the new one (spec FR-036).
            if (controller.signal.aborted) {
              return;
            }
            // Read the clock here, not in a state updater, which React may run later or twice.
            const now = Date.now();
            if (event.type === 'thinking') {
              setPhase('streaming');
              patch(assistantId, (m) => appendThinking(m, event.text, now));
            } else if (event.type === 'token') {
              setPhase('streaming');
              patch(assistantId, (m) => ({ ...endThinking(m, now), content: m.content + event.text }));
            } else if (event.type === 'done') {
              terminated = true;
              patch(assistantId, (m) => ({ ...endThinking(m, now), status: 'complete' }));
            } else if (event.type === 'error') {
              terminated = true;
              fail({ code: event.code, message: event.message }, false);
            }
          },
        });
        // The body ended without a terminal event: treat it as an interruption (sse-events.md).
        if (!terminated) {
          fail({ code: 'INTERNAL_ERROR', message: FALLBACK_MESSAGES.INTERNAL_ERROR }, false);
        }
      } catch (err) {
        fail(controller.signal.aborted ? undefined : failureFrom(err), controller.signal.aborted);
      } finally {
        // A request that New chat replaced may end after a newer one started. Only the request
        // still in charge releases the handle.
        if (inFlight.current === controller) {
          inFlight.current = null;
          setPhase('idle');
        }
      }
    },
    [conversationId, patch],
  );

  const send = useCallback(
    async (raw: string) => {
      const text = raw.trim();
      if (text === '' || text.length > MAX_MESSAGE_CHARS || inFlight.current !== null) {
        return;
      }

      const assistantId = crypto.randomUUID();
      setMessages((prev) => [
        ...prev,
        { id: crypto.randomUUID(), role: 'user', content: text, status: 'complete' },
        { id: assistantId, role: 'assistant', content: '', status: 'streaming' },
      ]);
      await runReply(text, assistantId);
    },
    [runReply],
  );

  /**
   * Retries a failed or interrupted reply by resending the question above it. The question is not
   * added again, and the reply starts empty, with no thinking. The server remembers only turns
   * that succeed, so the retry does not duplicate the turn (feature 003, research R-3).
   */
  const retry = useCallback(
    async (assistantId: string) => {
      if (inFlight.current !== null) {
        return;
      }
      const index = messages.findIndex((m) => m.id === assistantId);
      const reply = messages[index];
      const question = index > 0 ? messages[index - 1] : undefined;
      const retryable = reply?.role === 'assistant' && (reply.status === 'failed' || reply.status === 'interrupted');
      if (!retryable || !question || question.role !== 'user') {
        return;
      }

      patch(assistantId, (m) => ({
        ...m,
        content: '',
        status: 'streaming',
        error: undefined,
        thinking: undefined,
        thinkingStatus: undefined,
        thinkingStartedAt: undefined,
        thinkingEndedAt: undefined,
      }));
      await runReply(question.content, assistantId);
    },
    [messages, patch, runReply],
  );

  /**
   * New chat (spec FR-013): stops any reply in progress, clears the server memory for the old
   * conversation (failures are ignored; the server also expires idle conversations), and starts a
   * fresh conversation with an empty transcript.
   */
  const reset = useCallback(() => {
    inFlight.current?.abort();
    // Free at once, so the new conversation can send before the old request has wound down.
    inFlight.current = null;
    void clearConversation(conversationId).catch(() => undefined);
    setConversationId(crypto.randomUUID());
    setMessages([]);
    setPhase('idle');
  }, [conversationId]);

  return { conversationId, messages, phase, send, retry, reset };
}

/**
 * Adds a chunk of thinking to a reply. The first chunk sets the status: still streaming if there
 * is no answer yet, already done if it arrived after the answer started. Later chunks only append.
 */
function appendThinking(m: ChatMessage, text: string, now: number): ChatMessage {
  const thinking = (m.thinking ?? '') + text;
  if (m.thinkingStatus !== undefined) {
    return { ...m, thinking };
  }
  return m.content === ''
    ? { ...m, thinking, thinkingStatus: 'streaming', thinkingStartedAt: now }
    : { ...m, thinking, thinkingStatus: 'done', thinkingStartedAt: now, thinkingEndedAt: now };
}

/** The answer has started, or the reply is complete: thinking that was still streaming is over. */
function endThinking(m: ChatMessage, now: number): ChatMessage {
  return m.thinkingStatus === 'streaming' ? { ...m, thinkingStatus: 'done', thinkingEndedAt: now } : m;
}

/** The reply was cut off. Thinking that had already ended keeps its end time. */
function stopThinking(m: ChatMessage, now: number): ChatMessage {
  return m.thinkingStatus === undefined
    ? m
    : { ...m, thinkingStatus: 'stopped', thinkingEndedAt: m.thinkingEndedAt ?? now };
}

function failureFrom(err: unknown): ChatFailure {
  if (err instanceof ChatApiError) {
    return { code: err.code, message: err.message, retryAfterSeconds: err.retryAfterSeconds };
  }
  return { code: 'PROVIDER_UNAVAILABLE', message: FALLBACK_MESSAGES.PROVIDER_UNAVAILABLE };
}

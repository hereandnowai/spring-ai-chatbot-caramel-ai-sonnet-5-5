import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi, type MockInstance } from 'vitest';
import { clearConversation, streamChat } from '../../src/api/chatClient';
import { useChat } from '../../src/hooks/useChat';
import type { ChatEvent } from '../../src/types/chat';

vi.mock('../../src/api/chatClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../src/api/chatClient')>();
  return { ...actual, streamChat: vi.fn(), clearConversation: vi.fn() };
});

/** The time the hook sees. Tests move it to check when thinking started and ended. */
let now = 0;
let clock: MockInstance<typeof Date.now>;

/** Sends one message and holds the stream open, so the test decides what arrives and when. */
function startReply() {
  let onEvent!: (event: ChatEvent) => void;
  let close!: () => void;
  let drop!: (reason: unknown) => void;
  vi.mocked(streamChat).mockImplementation((request) => {
    onEvent = request.onEvent;
    return new Promise<void>((resolve, reject) => {
      close = resolve;
      drop = reject;
    });
  });

  const { result } = renderHook(() => useChat());
  act(() => {
    void result.current.send('why 429?');
  });

  return {
    result,
    reply: () => result.current.messages[1],
    emitAt(time: number, event: ChatEvent) {
      now = time;
      act(() => onEvent(event));
    },
    finish: () => act(async () => close()),
    finishAt(time: number) {
      now = time;
      return act(async () => close());
    },
    rejectAt(time: number, reason: unknown) {
      now = time;
      return act(async () => drop(reason));
    },
  };
}

describe('useChat thinking', () => {
  beforeEach(() => {
    vi.mocked(streamChat).mockReset();
    now = 500;
    clock = vi.spyOn(Date, 'now').mockImplementation(() => now);
  });

  afterEach(() => {
    clock.mockRestore();
  });

  it('does not treat a thinking event as a failure', async () => {
    vi.mocked(streamChat).mockImplementation(async ({ onEvent }) => {
      onEvent({ type: 'thinking', text: 'plan' });
      onEvent({ type: 'token', text: 'ok' });
      onEvent({ type: 'done' });
    });

    const { result } = renderHook(() => useChat());
    await act(async () => {
      await result.current.send('why 429?');
    });

    const reply = result.current.messages[1];
    expect(reply?.content).toBe('ok');
    expect(reply?.status).toBe('complete');
    expect(reply?.error).toBeUndefined();
  });

  it('collects thinking while there is no answer yet', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'Check the ' });
    stream.emitAt(2_500, { type: 'thinking', text: 'limits.' });

    expect(stream.reply()).toMatchObject({
      thinking: 'Check the limits.',
      thinkingStatus: 'streaming',
      thinkingStartedAt: 1_000,
      content: '',
      status: 'streaming',
    });
    expect(stream.reply()?.thinkingEndedAt).toBeUndefined();
    expect(stream.result.current.phase).toBe('streaming');
    await stream.finish();
  });

  it('ends the thinking when the first token arrives', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(4_000, { type: 'token', text: 'Wait ' });
    stream.emitAt(6_000, { type: 'token', text: 'and retry.' });

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'done',
      thinkingStartedAt: 1_000,
      thinkingEndedAt: 4_000,
      content: 'Wait and retry.',
      status: 'streaming',
    });
    await stream.finish();
  });

  it('appends later thinking without reopening it or moving its end', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(4_000, { type: 'token', text: 'ok' });
    stream.emitAt(5_000, { type: 'thinking', text: ' more' });

    expect(stream.reply()).toMatchObject({
      thinking: 'plan more',
      thinkingStatus: 'done',
      thinkingStartedAt: 1_000,
      thinkingEndedAt: 4_000,
      content: 'ok',
    });
    await stream.finish();
  });

  it('treats thinking that first arrives after the answer as already done', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'token', text: 'ok' });
    stream.emitAt(3_000, { type: 'thinking', text: 'late' });

    expect(stream.reply()).toMatchObject({
      thinking: 'late',
      thinkingStatus: 'done',
      thinkingStartedAt: 3_000,
      thinkingEndedAt: 3_000,
      content: 'ok',
    });
    await stream.finish();
  });

  it('ends thinking that is still streaming when the reply is done', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(7_000, { type: 'done' });

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'done',
      thinkingStartedAt: 1_000,
      thinkingEndedAt: 7_000,
      status: 'complete',
    });
    await stream.finish();
  });
});

describe('useChat thinking when a reply fails', () => {
  beforeEach(() => {
    vi.mocked(streamChat).mockReset();
    now = 500;
    clock = vi.spyOn(Date, 'now').mockImplementation(() => now);
  });

  afterEach(() => {
    clock.mockRestore();
  });

  const timeout: ChatEvent = {
    type: 'error',
    code: 'TIMEOUT',
    message: 'The reply took too long. Please try again.',
  };

  it('marks thinking stopped when an error arrives during it', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(5_000, timeout);

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'stopped',
      thinkingStartedAt: 1_000,
      thinkingEndedAt: 5_000,
      status: 'failed',
      error: { code: 'TIMEOUT' },
    });
    await stream.finish();
  });

  it('marks thinking stopped when an error follows the answer, keeping when it ended', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(3_000, { type: 'token', text: 'partial' });
    stream.emitAt(8_000, timeout);

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'stopped',
      thinkingStartedAt: 1_000,
      thinkingEndedAt: 3_000,
      content: 'partial',
      status: 'interrupted',
      error: { code: 'TIMEOUT' },
    });
    await stream.finish();
  });

  it('marks thinking stopped when the request fails', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    await stream.rejectAt(2_000, new TypeError('network down'));

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'stopped',
      thinkingEndedAt: 2_000,
      status: 'failed',
      error: { code: 'PROVIDER_UNAVAILABLE' },
    });
  });

  it('marks thinking stopped when the stream ends with no terminal event', async () => {
    const stream = startReply();

    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    await stream.finishAt(2_000);

    expect(stream.reply()).toMatchObject({
      thinking: 'plan',
      thinkingStatus: 'stopped',
      thinkingEndedAt: 2_000,
      status: 'failed',
      error: { code: 'INTERNAL_ERROR' },
    });
  });

  it('starts a retried reply with no thinking and no answer', async () => {
    const stream = startReply();
    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });
    stream.emitAt(3_000, { type: 'token', text: 'partial' });
    stream.emitAt(5_000, timeout);
    await stream.finish();

    // The same mock holds the new request open.
    act(() => {
      void stream.result.current.retry(stream.reply()!.id);
    });

    expect(streamChat).toHaveBeenCalledTimes(2);
    expect(stream.result.current.messages).toHaveLength(2);
    expect(stream.reply()).toMatchObject({ content: '', status: 'streaming' });
    expect(stream.reply()?.thinking).toBeUndefined();
    expect(stream.reply()?.thinkingStatus).toBeUndefined();
    expect(stream.reply()?.thinkingStartedAt).toBeUndefined();
    expect(stream.reply()?.thinkingEndedAt).toBeUndefined();
    expect(stream.reply()?.error).toBeUndefined();
    await stream.finish();
  });
});

describe('useChat thinking and New chat', () => {
  beforeEach(() => {
    vi.mocked(streamChat).mockReset();
    vi.mocked(clearConversation).mockReset();
    vi.mocked(clearConversation).mockResolvedValue(undefined);
  });

  it('ignores events that still arrive from the conversation that was cleared', async () => {
    const stream = startReply();
    stream.emitAt(1_000, { type: 'thinking', text: 'plan' });

    act(() => {
      stream.result.current.reset();
    });
    stream.emitAt(2_000, { type: 'thinking', text: ' stale' });
    stream.emitAt(3_000, { type: 'token', text: 'stale answer' });

    expect(stream.result.current.messages).toEqual([]);
    expect(stream.result.current.phase).toBe('idle');
    await stream.finish();
  });

  it('keeps the new request in charge when the cleared one ends late', async () => {
    let endFirst!: () => void;
    vi.mocked(streamChat)
      .mockImplementationOnce(
        () =>
          new Promise<void>((resolve) => {
            endFirst = resolve;
          }),
      )
      .mockImplementation(() => new Promise<void>(() => undefined));

    const { result } = renderHook(() => useChat());
    act(() => {
      void result.current.send('a');
    });
    act(() => {
      result.current.reset();
    });
    act(() => {
      void result.current.send('b');
    });
    expect(streamChat).toHaveBeenCalledTimes(2);

    await act(async () => endFirst());

    // The second reply is still pending, so another send must be refused.
    expect(result.current.phase).not.toBe('idle');
    act(() => {
      void result.current.send('c');
    });
    expect(streamChat).toHaveBeenCalledTimes(2);
    expect(result.current.messages.map((m) => m.content)).toEqual(['b', '']);
  });
});

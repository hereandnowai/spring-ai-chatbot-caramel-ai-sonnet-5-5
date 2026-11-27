import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi, type MockInstance } from 'vitest';
import { streamChat } from '../../src/api/chatClient';
import { useChat } from '../../src/hooks/useChat';
import type { ChatEvent } from '../../src/types/chat';

vi.mock('../../src/api/chatClient', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../src/api/chatClient')>();
  return { ...actual, streamChat: vi.fn() };
});

/** The time the hook sees. Tests move it to check when thinking started and ended. */
let now = 0;
let clock: MockInstance<typeof Date.now>;

/** Sends one message and holds the stream open, so the test decides what arrives and when. */
function startReply() {
  let onEvent!: (event: ChatEvent) => void;
  let close!: () => void;
  vi.mocked(streamChat).mockImplementation((request) => {
    onEvent = request.onEvent;
    return new Promise<void>((resolve) => {
      close = resolve;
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

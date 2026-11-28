import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ChatApiError, clearConversation, streamChat } from '../../src/api/chatClient';
import type { ChatEvent } from '../../src/types/chat';

const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>();

function setCsrfCookie(value: string) {
  document.cookie = `XSRF-TOKEN=${value}; path=/`;
}

function clearCsrfCookie() {
  document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
}

function csrfRefusal(): Response {
  return new Response(JSON.stringify({ code: 'CSRF_INVALID', message: 'Something went wrong with your request.' }), {
    status: 403,
    headers: { 'Content-Type': 'application/json' },
  });
}

function reply(): Response {
  return new Response('event:token\ndata:"hi"\n\nevent:done\ndata:{}\n\n', {
    status: 200,
    headers: { 'Content-Type': 'text/event-stream' },
  });
}

/** The URL, options, and headers of the nth call to fetch. */
function call(n: number) {
  const [url, init] = fetchMock.mock.calls[n]!;
  return { url, init: init ?? {}, headers: new Headers(init?.headers) };
}

const urls = () => fetchMock.mock.calls.map(([url]) => url);

beforeEach(() => {
  fetchMock.mockReset();
  vi.stubGlobal('fetch', fetchMock);
  setCsrfCookie('token');
});

afterEach(() => {
  vi.unstubAllGlobals();
  clearCsrfCookie();
});

describe('streamChat and the CSRF token', () => {
  it('sends the token header and the session cookie with the message', async () => {
    fetchMock.mockResolvedValue(reply());
    const signal = new AbortController().signal;

    await streamChat({ conversationId: 'abc', message: 'hello', signal, onEvent: () => undefined });

    expect(call(0).url).toBe('/api/chat');
    expect(call(0).headers.get('X-XSRF-TOKEN')).toBe('token');
    expect(call(0).headers.get('Accept')).toBe('text/event-stream');
    expect(call(0).headers.get('Content-Type')).toBe('application/json');
    expect(call(0).init).toMatchObject({ method: 'POST', credentials: 'same-origin' });
    expect(call(0).init.signal).toBe(signal);
  });

  it('retries once after a refused token, before any event is delivered', async () => {
    const events: ChatEvent[] = [];
    let eventsSeenAtRetry = -1;
    fetchMock
      .mockResolvedValueOnce(csrfRefusal())
      .mockImplementationOnce(async () => {
        setCsrfCookie('fresh-token');
        return new Response(null, { status: 401 });
      })
      .mockImplementationOnce(async () => {
        eventsSeenAtRetry = events.length;
        return reply();
      });

    await streamChat({ conversationId: 'abc', message: 'hello', onEvent: (event) => events.push(event) });

    expect(urls()).toEqual(['/api/chat', '/api/auth/me', '/api/chat']);
    expect(call(2).headers.get('X-XSRF-TOKEN')).toBe('fresh-token');
    expect(call(2).init.body).toBe(call(0).init.body);
    expect(eventsSeenAtRetry).toBe(0);
    // Delivered once: the refused request added nothing.
    expect(events).toEqual([{ type: 'token', text: 'hi' }, { type: 'done' }]);
  });

  it('gives up after one retry and reports the refusal', async () => {
    fetchMock.mockImplementation(async () => csrfRefusal());
    const onEvent = vi.fn();

    const failure = await streamChat({ conversationId: 'abc', message: 'hello', onEvent }).catch(
      (error: unknown) => error,
    );

    expect(failure).toBeInstanceOf(ChatApiError);
    expect((failure as ChatApiError).code).toBe('CSRF_INVALID');
    expect(urls()).toEqual(['/api/chat', '/api/auth/me', '/api/chat']);
    expect(onEvent).not.toHaveBeenCalled();
  });
});

describe('clearConversation and the CSRF token', () => {
  it('sends the token header and the session cookie', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

    await clearConversation('abc');

    expect(call(0).url).toBe('/api/chat/abc');
    expect(call(0).headers.get('X-XSRF-TOKEN')).toBe('token');
    expect(call(0).init).toMatchObject({ method: 'DELETE', credentials: 'same-origin' });
  });

  it('retries once after a refused token', async () => {
    fetchMock
      .mockResolvedValueOnce(csrfRefusal())
      .mockImplementationOnce(async () => {
        setCsrfCookie('fresh-token');
        return new Response(null, { status: 401 });
      })
      .mockResolvedValueOnce(new Response(null, { status: 204 }));

    await clearConversation('abc');

    expect(urls()).toEqual(['/api/chat/abc', '/api/auth/me', '/api/chat/abc']);
    expect(call(2).headers.get('X-XSRF-TOKEN')).toBe('fresh-token');
  });
});

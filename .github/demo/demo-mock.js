/*
 * Demo mode for the GitHub Pages build only. It is injected by .github/workflows/pages-demo.yml and is
 * NOT part of the application source. It answers the app's /api/* calls in the browser with canned data
 * taken from the Caramel AI knowledge base, so the UI can be explored without a backend or an API key.
 */
(function () {
  'use strict';
  var realFetch = window.fetch.bind(window);
  var enc = new TextEncoder();
  var user = null;
  var store = { conversations: [] };
  try { document.cookie = 'XSRF-TOKEN=demo-token; path=/'; } catch (e) { /* ignore */ }

  var replies = [
    {
      match: /429|rate.?limit|too many|retry/i,
      thinking: 'The customer is hitting HTTP 429. I should explain the three 429 codes, the Retry-After header and the recommended backoff from the docs.',
      answer: 'A **429** means you exceeded a limit for your project. Check `error.code`:\n\n| Code | Meaning | What to do |\n|---|---|---|\n| `rate_limit_exceeded` | RPM or TPM exceeded | wait `Retry-After` seconds |\n| `concurrency_limit_exceeded` | too many streams at once | lower parallel streams |\n| `daily_limit_exceeded` | Free tier 200 requests/day | resets 00:00 UTC |\n\nRetry with exponential backoff and full jitter: base 1 s, factor 2, cap 32 s, at most 6 retries, and always honor `Retry-After`.\n\n```python\nimport random, time\nfor attempt in range(6):\n    resp = send()\n    if resp.status_code != 429:\n        break\n    wait = float(resp.headers.get("Retry-After", min(32, 2 ** attempt)))\n    time.sleep(wait + random.random())\n```',
      sources: [['caramel-ai-knowledge-base.md', '30. Handling 429 errors and retries'], ['caramel-ai-knowledge-base.md', '29. Rate limits and usage tiers']]
    },
    {
      match: /price|pricing|cost|how much|\$/i,
      thinking: 'Pricing question. Only three models have prices in the documentation; for any other model I must point to the pricing page instead of guessing.',
      answer: 'Prices in the documentation, in USD per 1 million tokens:\n\n| Model | Input | Output | Cached input |\n|---|---|---|---|\n| caramel-swift-8b | $0.10 | $0.30 | $0.025 |\n| caramel-core-70b | $0.60 | $1.80 | $0.15 |\n| caramel-reason-120b | $2.50 | $10.00 | $0.625 |\n\nThe Batch API is 50% cheaper. Prices for caramel-coder-34b, caramel-vision-34b and caramel-embed-v2 are only on https://caramel.example/pricing.',
      sources: [['caramel-ai-knowledge-base.md', '36. Pricing']]
    },
    {
      match: /stream|sse|server.?sent/i,
      thinking: 'Streaming question: set stream to true, explain the SSE format, the [DONE] marker, keep-alive comments and the 60-second idle timeout.',
      answer: 'Set `"stream": true` in `POST /v1/chat/completions`. The API answers with server-sent events:\n\n```text\ndata: {"choices":[{"delta":{"content":"Hello"}}]}\n\n: keep-alive\n\ndata: [DONE]\n```\n\n- Each `data:` line is one chunk; append `choices[0].delta.content`.\n- A `: keep-alive` comment arrives every 15 seconds.\n- The stream closes if no token is produced for **60 seconds**.\n- Add `"stream_options": {"include_usage": true}` to get token usage in the final chunk.',
      sources: [['caramel-ai-knowledge-base.md', '17. Streaming responses with server-sent events'], ['caramel-ai-knowledge-base.md', '32. Timeouts']]
    },
    {
      match: /key|auth|401|token/i,
      thinking: 'Authentication question. Explain the Bearer header, where keys are created, scopes and the 401 codes.',
      answer: 'Send your key in the `Authorization` header:\n\n```bash\ncurl https://api.caramel.example/v1/chat/completions \\\n  -H "Authorization: Bearer $CARAMEL_API_KEY" \\\n  -H "Content-Type: application/json" \\\n  -d \'{"model":"caramel-core-70b","messages":[{"role":"user","content":"Hi"}]}\'\n```\n\nCreate keys in Console, under Project, Settings, API keys. A key is shown only once. A `401 invalid_api_key` usually means a typo, a revoked key (revocation takes effect within 60 seconds) or a key from another project.',
      sources: [['caramel-ai-knowledge-base.md', '4. API keys: create, scope, rotate and revoke'], ['caramel-ai-knowledge-base.md', '5. Authentication errors and API key security']]
    }
  ];
  var fallback = {
    thinking: 'This demo has no live model. I will explain what the real assistant would do and suggest questions the demo can answer.',
    answer: 'This is a **demo build** with canned replies and no live AI. Try asking about:\n\n1. "Why do I get 429 errors?"\n2. "How much does caramel-core-70b cost?"\n3. "How do I stream responses?"\n4. "How do I authenticate with an API key?"',
    sources: []
  };

  function json(body, status) {
    return Promise.resolve(new Response(JSON.stringify(body), {
      status: status || 200, headers: { 'Content-Type': 'application/json' }
    }));
  }
  function empty(status) { return Promise.resolve(new Response(null, { status: status || 204 })); }
  function uuid() { return (crypto.randomUUID && crypto.randomUUID()) || String(Date.now()) + Math.random(); }
  function sse(name, data) { return 'event: ' + name + '\ndata: ' + data + '\n\n'; }
  function pieces(text, size) { var out = []; for (var i = 0; i < text.length; i += size) out.push(text.slice(i, i + size)); return out; }
  function pick(message) {
    for (var i = 0; i < replies.length; i++) if (replies[i].match.test(message)) return replies[i];
    return fallback;
  }
  function userBody() {
    return { id: user.id, email: user.email, user: { id: user.id, email: user.email }, authenticated: true };
  }

  function chatStream(body) {
    var r = pick(body.message || '');
    var events = [];
    pieces(r.thinking, 12).forEach(function (p) { events.push(sse('thinking', JSON.stringify(p))); });
    var srcs = r.sources.map(function (s) { return { source: s[0], title: 'Caramel AI Platform Documentation', section: s[1], url: 'https://docs.caramel.example' }; });
    if (srcs.length) events.push(sse('sources', JSON.stringify(srcs)));
    pieces(r.answer, 8).forEach(function (p) { events.push(sse('token', JSON.stringify(p))); });
    events.push(sse('done', '{}'));
    var conv = store.conversations.find(function (c) { return c.id === body.conversationId; });
    if (!conv) {
      conv = { id: body.conversationId, title: (body.message || 'New chat').slice(0, 60), messages: [] };
      store.conversations.unshift(conv);
    }
    var now = new Date().toISOString();
    conv.updatedAt = now;
    conv.messages.push({ id: uuid(), role: 'USER', content: body.message, createdAt: now });
    conv.messages.push({ id: uuid(), role: 'ASSISTANT', content: r.answer, thinking: r.thinking, sources: srcs, createdAt: now });
    var i = 0;
    var stream = new ReadableStream({
      pull: function (controller) {
        if (i >= events.length) { controller.close(); return; }
        return new Promise(function (res) { setTimeout(res, i < 3 ? 250 : 35); }).then(function () {
          controller.enqueue(enc.encode(events[i++]));
        });
      }
    });
    return Promise.resolve(new Response(stream, { status: 200, headers: { 'Content-Type': 'text/event-stream' } }));
  }

  function route(method, path, body) {
    if (path.indexOf('/api/auth/me') === 0) return user ? json(userBody()) : json({ code: 'UNAUTHENTICATED', message: 'Please sign in.' }, 401);
    if (path.indexOf('/api/auth/csrf') === 0) return json({ token: 'demo-token' });
    if (method === 'POST' && (path.indexOf('/api/auth/login') === 0 || path.indexOf('/api/auth/register') === 0 || path.indexOf('/api/auth/signup') === 0)) {
      user = { id: uuid(), email: (body && body.email) || 'demo@caramel.example' };
      return json(userBody(), path.indexOf('/login') > 0 ? 200 : 201);
    }
    if (path.indexOf('/api/auth/logout') === 0) { user = null; return empty(204); }
    // Chat and history work without a sign-in too, so builds that have no auth yet still demo.
    if (method === 'POST' && path === '/api/chat') return chatStream(body || {});
    var m = path.match(/^\/api\/conversations\/([^/]+)\/messages\/([^/]+)\/feedback$/);
    if (m) return empty(204);
    m = path.match(/^\/api\/conversations\/([^/?]+)\/messages/);
    if (m) {
      var c = store.conversations.find(function (x) { return x.id === m[1]; });
      return c ? json({ id: c.id, title: c.title, messages: c.messages }) : json({ code: 'NOT_FOUND', message: 'This conversation no longer exists.' }, 404);
    }
    m = path.match(/^\/api\/conversations\/([^/?]+)$/);
    if (m && method === 'PATCH') {
      var cp = store.conversations.find(function (x) { return x.id === m[1]; });
      if (cp && body && body.title) cp.title = body.title;
      return cp ? json({ id: cp.id, title: cp.title, updatedAt: cp.updatedAt }) : json({}, 404);
    }
    if (m && method === 'DELETE') { store.conversations = store.conversations.filter(function (x) { return x.id !== m[1]; }); return empty(204); }
    if (path.indexOf('/api/conversations') === 0) {
      return json(store.conversations.map(function (c) { return { id: c.id, title: c.title, updatedAt: c.updatedAt, messageCount: c.messages.length }; }));
    }
    if (method === 'DELETE' && path.indexOf('/api/chat/') === 0) return empty(204);
    return json({ code: 'INTERNAL_ERROR', message: 'Not available in the demo.' }, 404);
  }

  window.fetch = function (input, init) {
    var url = typeof input === 'string' ? input : (input && input.url) || '';
    var idx = url.indexOf('/api/');
    if (idx === -1) return realFetch(input, init);
    var path = url.slice(idx).split('#')[0];
    var pathNoQuery = path.split('?')[0];
    var method = ((init && init.method) || (input && input.method) || 'GET').toUpperCase();
    var body = null;
    try { body = init && init.body ? JSON.parse(init.body) : null; } catch (e) { body = null; }
    return route(method, pathNoQuery.indexOf('/api/conversations') === 0 && method === 'GET' ? pathNoQuery : pathNoQuery, body);
  };

  function banner() {
    if (document.getElementById('demo-banner')) return;
    var b = document.createElement('div');
    b.id = 'demo-banner';
    b.setAttribute('role', 'status');
    b.textContent = 'Demo build: canned replies, no live AI. Sign up with any email and a 12+ character password.';
    b.style.cssText = 'position:fixed;left:0;right:0;bottom:0;z-index:99999;background:#004040;color:#fff;' +
      'font:600 13px/1.4 system-ui,sans-serif;padding:6px 12px;text-align:center;border-top:3px solid #FFDF00';
    document.body.appendChild(b);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', banner); else banner();
})();

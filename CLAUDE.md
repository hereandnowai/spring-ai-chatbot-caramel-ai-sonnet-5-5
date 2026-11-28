# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project status and commands

The backend (`backend/`, Spring Boot 4.1.1 and Spring AI 2.0.1) and the frontend (`frontend/`, React 19, TypeScript, and Vite) are implemented. `001-prd.md` is the source of truth for scope. The specs, plans, and tasks are under `specs/001-tech-support-chat/` (the chat) and `specs/003-thinking-answer-bubbles/` (thinking and answer bubbles, Markdown answers).

Setup: copy `.env.example` to `.env` at the repository root and set `GOOGLE_API_KEY`. The backend refuses to start if the key is missing.

Backend, run from `backend/`:

- Build: `mvn -q -B -DskipTests package`
- Run (port 8082): `mvn spring-boot:run`
- All tests: `mvn -q -B test` (does not include the live `*IT` classes; run those by name, below, with `GOOGLE_API_KEY` exported in the shell, because they are skipped when it is only in `.env`)
- One test class: `mvn -B test -Dtest=ChatServiceStreamTest`
- Live provider smoke test (needs a key): `mvn -B test -Dtest=ProviderSmokeIT`
- Live thinking smoke test (needs a key; counts and timings are written to `backend/target/eval-report/thinking-spike.txt`): `mvn -B test -Dtest=ThinkingSmokeIT`
- Live guardrail evals (needs a key; takes well over 10 minutes; thinking and answers are written to `backend/target/eval-report/` for review): `mvn -B test -Dtest=GuardrailEvalIT`

Frontend, run from `frontend/`:

- Dev server (port 5173, proxies `/api` to 8082): `npm run dev`
- All tests: `npm test`
- One test file: `npx vitest run tests/api/sseParser.test.ts`
- Type-check and production build: `npm run build`
- Secret scan of the build (run after `npm run build`): `npm run verify:no-secrets`

There is no linter configured. `npx tsc --noEmit` is the only static check on the frontend.

## What we're building

Caramel AI tech-support chat assistant: a customer-facing chat UI for an LLM inferencing platform, answering questions about API usage, model selection, errors, rate limits, latency, billing, and integration. Full requirements are in `001-prd.md`.

## Planned architecture

Request path:

React + TypeScript SPA → HTTP/SSE → Spring Boot backend (Spring AI) → Google AI Studio → `gemma-4-26b-a4b-it`

- Keep the backend layers separate: controller (HTTP/SSE), service (ChatClient orchestration, system prompt, conversation handling), and Spring AI configuration (model, API key, chat memory).
- Conversation memory is Spring AI chat memory, held in memory and keyed by a `conversationId` the client supplies. Nothing survives a server restart, and chat history is not persisted across sessions.
- `ChatService` writes memory itself; there is no memory advisor, so don't add one. It sends the stored history with each message and, only after a turn succeeds, stores the question and the answer text. Failed, blank, and cancelled turns write nothing. Thinking is never stored, sent back to the model, or logged.
- `ChatService` reads every generation from `.stream().chatResponse()` and routes thought parts (`isThought`) to thinking and the rest to the answer. Don't switch to `.content()`, which would mix reasoning into the answer. Keep `subscribeOn(boundedElastic)` directly after `chatResponse()`, because the provider SDK stream blocks its subscribing thread.
- The frontend shows thinking as plain text in its own collapsible bubble, above the answer. Assistant answers render as Markdown (`react-markdown` and `remark-gfm`) without raw HTML; don't add `rehype-raw` or `dangerouslySetInnerHTML`. Customer messages stay plain text.
- The system prompt defines the Caramel AI support persona and scope limits. Persona and guardrail changes belong there, not in the UI.

API (draft):

- `POST /api/chat`: body `{ conversationId, message }`, reply streamed over SSE as `thinking` (reasoning text) and `token` (answer text) events, then `done` or `error`. The contract is `specs/001-tech-support-chat/contracts/sse-events.md`.
- `DELETE /api/chat/{conversationId}`: clears that conversation's memory. This backs the "New chat" action.

## Constraints that shape the code

- The Google AI Studio API key lives only in the backend. It is read from `.env` at the project root as `GOOGLE_API_KEY`, and it must never reach the frontend, API responses, or logs.
- `.env` is git-ignored (see `.gitignore`). Commit `.env.example` with placeholder values instead.
- `.env` is loaded with `spring.config.import` (see `backend/src/main/resources/application.properties`). The Spring AI path is the Google GenAI starter, with the OpenAI-compatible endpoint as fallback. Both decisions are recorded in `001-prd.md` sections 7 and 10. `ProviderSmokeIT` and `ThinkingSmokeIT` check live that Gemma is accepted through the starter and returns thought parts.
- The model name (`gemma-4-26b-a4b-it`) is set in application properties, not hardcoded.
- Set timeouts on provider calls. Map provider failures (unavailable, timeout, rate limit) to friendly messages that the UI can show with a retry option.
- Time limits: 30 s to the first output (thinking or answer) and 60 s for the whole reply. `support.provider.timeout=65s` is only a backstop and must stay longer than the 60 s deadline.
- `support.reply.thinking.enabled` (default `true`) turns thinking on or off. Off, the model still thinks, so the service drops the thought parts. `support.reply.thinking.mode` is `native`; `tags` is not implemented and stops startup.
- `spring.ai.google.genai.chat.include-thoughts=true` asks for thought parts. `spring.ai.google.genai.chat.max-output-tokens=2048` covers thought and answer tokens together, so don't lower it: at 1024 a long question got no answer.
- Latency target: first visible output (thinking or answer) within about 2 seconds under normal conditions.

## Scope

- In scope (MVP): streamed multi-turn chat, persona and guardrails, new chat, error states, and user auth (email and password sign-up, sign-in, sign-out, session persistence, per-user conversation ownership and rate limits). Auth details are in `002-prd-user-auth.md`.
- Out of scope for now: social login, SSO, MFA, roles or teams, admin UI, live account or billing lookups, human handoff or ticketing, RAG over docs, persistent chat history. Don't build these unless asked.
- The assistant must not invent account-specific data, pricing, or policies.

## Config notes

- `.mcp.json` reads the GitHub bearer token from `${GITHUB_TOKEN}`. Keep the token in the environment, and don't copy it into any other file.

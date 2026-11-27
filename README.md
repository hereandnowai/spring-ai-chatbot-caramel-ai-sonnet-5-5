<div align="center">
  <img src="https://raw.githubusercontent.com/hereandnowai/images/refs/heads/main/logos/logo-of-here-and-now-ai.png" alt="HERE AND NOW AI Logo" width="400"/>

  <h1>Spring AI Chatbot: Caramel AI, built with Sonnet 5.5</h1>

  <p><em>"AI is Good"</em></p>

  <p>
    <img src="https://img.shields.io/badge/Built_with-Sonnet_5.5-004040?style=for-the-badge" alt="Built with Sonnet 5.5"/>
    <img src="https://img.shields.io/badge/Spring_AI-2.0-6DB33F?style=for-the-badge&logo=spring&logoColor=white" alt="Spring AI 2.0"/>
    <img src="https://img.shields.io/badge/Spring_Boot-4.1-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.1"/>
    <img src="https://img.shields.io/badge/React-19-FFDF00?style=for-the-badge&logo=react&logoColor=004040" alt="React 19"/>
    <img src="https://img.shields.io/badge/GitHub_Spec_Kit-SDD-004040?style=for-the-badge" alt="GitHub Spec Kit"/>
  </p>
</div>

---

## What this repository is

A customer-support chatbot for **Caramel AI**, a fictional LLM inference platform, built with Java 21, Spring Boot 4, Spring AI 2.0, Gemma on Google AI Studio, React 19 and PostgreSQL with pgvector.

This copy was built by **Sonnet 5.5** in Claude Code. It is one of three identical experiments: each model ran the same Spec Kit prompt pack, in the same order, from the same starting commit.

| Built with | Repository |
|---|---|
| Haiku 5.5 | [spring-ai-chatbot-caramel-ai-haiku-5-5](https://github.com/hereandnowai/spring-ai-chatbot-caramel-ai-haiku-5-5) |
| Sonnet 5.5 | [spring-ai-chatbot-caramel-ai-sonnet-5-5](https://github.com/hereandnowai/spring-ai-chatbot-caramel-ai-sonnet-5-5) |
| Opus 5.5 | [spring-ai-chatbot-caramel-ai-opus-5-5](https://github.com/hereandnowai/spring-ai-chatbot-caramel-ai-opus-5-5) |

**Model budget:** Sonnet 5.5 for every step.

## How it was built

- **Method:** [GitHub Spec Kit](https://github.com/github/spec-kit). For each feature: `/speckit-constitution`, then `/speckit-specify`, `/speckit-plan` and `/speckit-tasks`, then `/speckit-implement` one phase at a time. Every step ran in a fresh session.
- **Prompts:** the exact prompts are in [`prompts/`](prompts/). The specs, plans and task lists the model produced are in [`specs/`](specs/), and the commit history shows every step.
- **Skills:** [`spring-ai` and `spring-ai-rag`](https://github.com/hereandnowai/agent-skills), installed with `npx skills add hereandnowai/agent-skills`.
- **Knowledge base for RAG:** [hereandnowai/caramel-ai-knowledge-base](https://github.com/hereandnowai/caramel-ai-knowledge-base).

Features, in build order:

1. Thinking in its own bubble, the answer in another (streamed over SSE)
2. Sign-up and sign-in (Spring Security, PostgreSQL)
3. Conversation history stored in the database
4. RAG over the Caramel AI knowledge base (chunking, embeddings, pgvector, sources)
5. Answer quality and reliability (evaluation gates, latency targets, CI)

## Build status

The automated build is in progress. This section will be replaced with the results: tasks completed, test results, evaluation gates, time and cost.

## Run it locally

1. Install JDK 21, Maven, Node 22 and Docker.
2. `cp .env.example .env` and set `GOOGLE_API_KEY`.
3. Follow [`CLAUDE.md`](CLAUDE.md) for the build, run and test commands of this copy.

## License

[MIT](LICENSE)

## Connect with Us

<div align="center">

Built by **[HERE AND NOW AI](https://hereandnowai.com)**

| Channel | Link |
|---|---|
| Website | [hereandnowai.com](https://hereandnowai.com) |
| LinkedIn | [linkedin.com/company/hereandnowai](https://www.linkedin.com/company/hereandnowai/) |
| X | [@hereandnow_ai](https://x.com/hereandnow_ai) |
| Instagram | [@hereandnow_ai](https://instagram.com/hereandnow_ai) |
| YouTube | [@hereandnow_ai](https://youtube.com/@hereandnow_ai) |
| GitHub | [github.com/hereandnowai](https://github.com/hereandnowai) |
| Email | [info@hereandnowai.com](mailto:info@hereandnowai.com) |
| Phone | +91 996 296 1000 |

*"AI is Good"*

</div>

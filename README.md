# Enterprise AI Playground

An educational, production-shaped reference application demonstrating modern AI engineering
patterns with **Spring AI** and **LangChain4j** — chat, RAG, agents, multi-agent workflows,
guardrails, observability, and more. Built one module at a time; each module is independently
explained, diagrammed, implemented, and tested before the next one starts.

## Stack

Java 25 · Spring Boot 4.1 · Spring AI 2.0 · LangChain4j · Anthropic Claude · Ollama ·
PostgreSQL/pgvector · Redis · Maven · Docker Compose · JUnit 5 · Mockito · Testcontainers ·
Spring Boot Actuator · Micrometer

## Getting started

```bash
export ANTHROPIC_API_KEY=sk-ant-...   # or run with -Dspring-boot.run.profiles=ollama
./mvnw spring-boot:run
```

Swagger UI: `http://localhost:8080/swagger-ui.html`
Health: `http://localhost:8080/actuator/health`

Infra (only what the module you're using actually needs):

```bash
docker compose up -d postgres redis ollama
```

Or the whole stack, app included, containerized (Module 20):

```bash
cp .env.example .env   # fill in ANTHROPIC_API_KEY at minimum
docker compose up -d
```

## Modules

| # | Module | Status |
|---|---|---|
| 1 | [Basic Chat](docs/module-01-basic-chat/README.md) | ✅ implemented |
| 2 | [Prompt Engineering](docs/module-02-prompt-engineering/README.md) | ✅ implemented |
| 3 | [Chat Memory](docs/module-03-chat-memory/README.md) | ✅ implemented |
| 4 | [Embeddings](docs/module-04-embeddings/README.md) | ✅ implemented |
| 5 | [Vector Store](docs/module-05-vector-store/README.md) | ✅ implemented |
| 6 | [Complete RAG](docs/module-06-complete-rag/README.md) | ✅ implemented |
| 7 | [Document Processing](docs/module-07-document-processing/README.md) | ✅ implemented |
| 8 | [Spring AI Features](docs/module-08-spring-ai-features/README.md) | ✅ implemented |
| 9 | [LangChain4j Features](docs/module-09-langchain4j-features/README.md) | ✅ implemented |
| 10 | [AI Tools](docs/module-10-ai-tools/README.md) | ✅ implemented |
| 11 | [Function Calling](docs/module-11-function-calling/README.md) | ✅ implemented |
| 12 | [AI Agents](docs/module-12-ai-agents/README.md) | ✅ implemented |
| 13 | [Multi-Agent Workflow](docs/module-13-multi-agent-workflow/README.md) | ✅ implemented |
| 14 | [Observability](docs/module-14-observability/README.md) | ✅ implemented |
| 15 | [Guardrails](docs/module-15-guardrails/README.md) | ✅ implemented |
| 16 | [Structured Output](docs/module-16-structured-output/README.md) | ✅ implemented |
| 17 | [Streaming](docs/module-17-streaming/README.md) | ✅ implemented |
| 18 | [Security](docs/module-18-security/README.md) | ✅ implemented |
| 19 | [Caching](docs/module-19-caching/README.md) | ✅ implemented |
| 20 | [Production](docs/module-20-production/README.md) | ✅ implemented |

Each module's doc under `docs/module-NN-*/README.md` follows the same structure:
explanation → architecture diagram → sequence diagram → REST API → implementation → tests.

## Package structure

```
com.rajeshkawali
├── config       - beans, CORS, OpenAPI, virtual threads
├── common       - shared API error/response shapes
├── controller   - REST controllers
├── dto          - request/response records, per module
├── entity       - JPA entities
├── repository   - Spring Data repositories
├── service      - non-AI application services
├── ai
│   ├── chat         - Module 1
│   ├── prompt       - Module 2
│   ├── memory       - Module 3
│   ├── embeddings   - Module 4
│   ├── vectorstore  - Module 5
│   ├── rag          - Module 6
│   ├── document     - Module 7
│   ├── springai     - Module 8
│   ├── langchain4j  - Module 9
│   ├── tools        - Module 10/11
│   ├── agents       - Module 12
│   ├── workflows    - Module 13
│   ├── observability - Module 14
│   ├── structuredoutput - Module 16
│   ├── streaming    - Module 17
│   └── caching      - Module 19
├── guardrails   - rate limiting, input/output guardrails (Module 15)
├── security     - Spring Security / JWT / API keys / secrets (Module 18)
├── exception    - exception types + global handler
└── util         - stateless helpers
```

## Notable configuration decisions

- **Model switching is a single property**: `spring.ai.model.chat: anthropic|ollama`
  (see [`application.yml`](src/main/resources/application.yml)). Spring AI 2.0 only ever
  autoconfigures one `ChatModel` bean based on this value, so the rest of the app depends on
  `ChatClient`/`ChatModel` directly with no custom provider-selection code.
- **pgvector/Redis vector-store autoconfiguration is excluded** until Module 5 configures a
  real Postgres connection — with both starters present and no datastore, they collide on a
  bean named `vectorStore`, and the JDBC `DataSourceAutoConfiguration` they drag in fails
  fast with no driver/URL configured. See [Module 1's README](docs/module-01-basic-chat/README.md#1-explanation)
  for how this was diagnosed directly from the Spring AI 2.0/Boot 4.1 autoconfiguration jars.

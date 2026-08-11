# Module 1 — Basic Chat

Status: **implemented and verified runnable.**

## 1. Explanation

This module is the foundation every later module builds on: a single, provider-agnostic
`ChatClient` that can talk to either **Anthropic Claude** or a **local Ollama model**,
selected entirely by configuration — no `if/else` on a provider enum anywhere in the code.

Spring AI 2.0 ships exactly one autoconfigured `ChatModel` bean at a time, chosen by the
property `spring.ai.model.chat` (`anthropic` by default here, `ollama` under the `ollama`
Spring profile — see [`application.yml`](../../src/main/resources/application.yml)). Because
only one `ChatModel` implementation is ever on the context, `ChatClient.Builder` — Spring
AI's fluent, high-level API — can be injected without ambiguity, and the rest of the app
never needs to know which provider is behind it.

Three interaction modes are demonstrated, matching the spec's "Chat / Streaming / Conversation"
split:

| Mode | Memory? | Method |
|---|---|---|
| **Chat** | none — every call is independent | `ChatClient.prompt().user(...).call()` |
| **Conversation** | yes — prior turns replayed via `ChatMemory` | same, plus `MessageChatMemoryAdvisor` |
| **Streaming** | yes — same memory, different transport | `.stream().content()` → `Flux<String>` over SSE |

Memory itself is deliberately minimal here: the default in-memory, window-bounded
`ChatMemory` that Spring AI autoconfigures out of the box. Redis-backed, summarizing, and
persistent memory strategies are the entire subject of **Module 3** — introducing them here
would blur what this module is trying to teach.

### Design decisions

- **No manual provider factory.** Early drafts of this module considered a
  `ChatModelFactory` selecting between two injected `ChatModel` beans at runtime. Once we
  confirmed (by inspecting the actual `spring-ai-autoconfigure-model-{anthropic,ollama}`
  jars) that `spring.ai.model.chat` already gates which single `ChatModel` bean exists,
  that factory became unnecessary indirection — deleted in favor of straight constructor
  injection of `ChatClient`.
- **`pgvector`/`redis` vector-store starters are excluded, not removed.** They're declared
  in `pom.xml` from project setup because later modules need them, but with no datastore
  configured yet they collide with each other (`PgVectorStoreAutoConfiguration` and
  `RedisVectorStoreAutoConfiguration` both register a bean named `vectorStore`) and pull in
  a `DataSource` autoconfiguration that fails fast with no driver/URL. Both are excluded via
  `spring.autoconfigure.exclude` until Module 5 wires up a real Postgres connection. The
  Redis health indicator is switched off the same way, so an unstarted Redis container
  doesn't report the whole app `DOWN` for a dependency Module 1 never touches.
- **Structured concurrency is intentionally absent here.** The spec asks for it "where
  appropriate" — a single outbound LLM call has nothing to fan out or race, so forcing it in
  would be complexity with no payoff. It earns its place in Module 12/13, where multiple
  agents genuinely run concurrently.
- **Virtual threads are enabled application-wide** (`spring.threads.virtual.enabled: true`),
  not module-scoped — Tomcat's request-handling pool runs on virtual threads for every
  module from here on.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])

    subgraph Spring[" "]
        direction TB
        Controller["ChatController<br/>/api/v1/chat/*"]
        Service["ChatServiceImpl"]
        ClientCfg["ChatClientConfig<br/>(builds ChatClient +<br/>MessageChatMemoryAdvisor)"]
        ChatClientBean["ChatClient"]
        Memory["ChatMemory<br/>(in-memory, window-bounded)"]
    end

    subgraph Provider["one active ChatModel"]
        direction TB
        Switch{{"spring.ai.model.chat"}}
        Anthropic["AnthropicChatModel"]
        Ollama["OllamaChatModel"]
    end

    ClaudeAPI[("Anthropic API")]
    OllamaSrv[("Local Ollama server")]

    Client -- "HTTP" --> Controller
    Controller --> Service
    Service --> ChatClientBean
    ClientCfg -.builds.-> ChatClientBean
    ChatClientBean <-- "read / append turns" --> Memory
    ChatClientBean --> Switch
    Switch -- "anthropic (default)" --> Anthropic
    Switch -- "ollama (profile)" --> Ollama
    Anthropic --> ClaudeAPI
    Ollama --> OllamaSrv
```

## 3. Sequence diagrams

### 3.1 Multi-turn conversation (`POST /api/v1/chat/conversation`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as ChatController
    participant S as ChatServiceImpl
    participant CC as ChatClient
    participant A as MessageChatMemoryAdvisor
    participant M as ChatMemory
    participant CM as ChatModel (Anthropic/Ollama)

    U->>C: POST /chat/conversation {message, conversationId?}
    C->>S: converse(conversationId, message)
    S->>S: resolve conversationId (generate UUID if absent)
    S->>CC: prompt().user(message).advisors(param conversationId).call()
    CC->>A: before(request)
    A->>M: get(conversationId)
    M-->>A: prior messages
    A-->>CC: request with history prepended
    CC->>CM: call(prompt)
    CM-->>CC: ChatResponse (content + metadata.model)
    CC->>A: after(response)
    A->>M: add(conversationId, [user msg, assistant msg])
    CC-->>S: ChatResponse
    S-->>C: ChatResponse DTO {conversationId, provider, model, content}
    C-->>U: 200 OK
```

### 3.2 Streaming conversation (`GET /api/v1/chat/stream`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as ChatController
    participant S as ChatServiceImpl
    participant CC as ChatClient
    participant CM as ChatModel (Anthropic/Ollama)

    U->>C: GET /chat/stream?message=...&conversationId=...
    C->>S: streamConverse(conversationId, message)
    S->>CC: prompt().user(message).advisors(...).stream().content()
    CC->>CM: stream(prompt)
    loop token-by-token
        CM-->>CC: partial ChatResponse
        CC-->>S: Flux<String> onNext(token)
        S-->>C: onNext(token)
        C-->>U: text/event-stream: data: token
    end
    CM-->>CC: completion
    CC-->>C: Flux completes
    C-->>U: SSE stream closed
```

## 4. REST API

Base path: `/api/v1/chat`. Full OpenAPI/Swagger UI at `/swagger-ui.html` once running.

| Method | Path | Body / Params | Response | Notes |
|---|---|---|---|---|
| `POST` | `/api/v1/chat` | `{ "message": string }` | `200 ChatResponse` | Stateless, single turn |
| `POST` | `/api/v1/chat/conversation` | `{ "message": string, "conversationId"?: string }` | `200 ChatResponse` | Multi-turn; id auto-generated if omitted |
| `GET` | `/api/v1/chat/stream` | query `message`, `conversationId?` | `200 text/event-stream` | Same memory semantics as above, streamed |
| `GET` | `/api/v1/chat/memory/{conversationId}` | — | `200 ConversationHistoryResponse` | Inspect stored turns |
| `DELETE` | `/api/v1/chat/memory/{conversationId}` | — | `204 No Content` | Clear a conversation |

`ChatResponse`: `{ conversationId, provider, model, content, timestamp }`
`ConversationHistoryResponse`: `{ conversationId, messages: [{ role, content }] }`

Errors follow a uniform `ApiError` shape (`timestamp, status, error, message, path`):
`400` on validation failure, `502` if the upstream provider call fails, `500` otherwise.

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/chat/ChatClientConfig.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatClientConfig.java) | Builds the app-wide `ChatClient` from the autoconfigured `Builder`, attaches the default system prompt and `MessageChatMemoryAdvisor` |
| [`ai/chat/ChatService.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatService.java) | Port: `chat`, `converse`, `streamConverse`, `history`, `clearHistory` |
| [`ai/chat/ChatServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatServiceImpl.java) | Adapter over `ChatClient` + `ChatMemory`; wraps provider failures as `AiServiceException` |
| [`controller/ChatController.java`](../../src/main/java/com/rajeshkawali/controller/ChatController.java) | Thin REST layer, OpenAPI-annotated |
| [`dto/chat/*.java`](../../src/main/java/com/rajeshkawali/dto/chat) | `ChatRequest`, `ChatResponse`, `ChatMessageDto`, `ConversationHistoryResponse` — all records |
| [`exception/AiServiceException.java`](../../src/main/java/com/rajeshkawali/exception/AiServiceException.java), [`exception/GlobalExceptionHandler.java`](../../src/main/java/com/rajeshkawali/exception/GlobalExceptionHandler.java) | Provider-agnostic error translation to `ApiError` |
| [`config/OpenApiConfig.java`](../../src/main/java/com/rajeshkawali/config/OpenApiConfig.java) | Swagger/OpenAPI metadata |
| [`application.yml`](../../src/main/resources/application.yml) | The provider switch, memory defaults, autoconfigure exclusions |

## 6. Tests

- [`ai/chat/ChatServiceImplTest.java`](../../src/test/java/com/rajeshkawali/ai/chat/ChatServiceImplTest.java) —
  Mockito unit tests against a mocked `ChatClient` fluent chain: content/metadata mapping,
  conversation id generation vs. reuse, streaming token emission (via `StepVerifier`),
  history mapping, clear delegation, and provider-failure wrapping.
- [`controller/ChatControllerTest.java`](../../src/test/java/com/rajeshkawali/controller/ChatControllerTest.java) —
  `@WebMvcTest` slice with `MockMvc`: request validation, JSON response shape, SSE streaming
  via `asyncDispatch`, memory endpoints.
- [`SpringbootLangchain4jApplicationTests.java`](../../src/test/java/com/rajeshkawali/SpringbootLangchain4jApplicationTests.java) —
  full context load, catching autoconfiguration conflicts (this is exactly what caught the
  pgvector/Redis/DataSource collisions described above).

14/14 tests pass: `./mvnw test`.

## 7. Running it

```bash
# Claude (default) - requires a real key
export ANTHROPIC_API_KEY=sk-ant-...
./mvnw spring-boot:run
```

```bash
# Local model instead - no API key needed
docker compose up -d ollama
docker exec ai-playground-ollama ollama pull llama3.1
./mvnw spring-boot:run -Dspring-boot.run.profiles=ollama
```

Verified in this environment (no live API key/Ollama available in-sandbox at the time):
context startup, `/actuator/health` → `UP`, OpenAPI paths registered correctly,
request validation (`400`), memory read/clear (`200`/`204`), and clean `502` translation
when the provider call itself fails — i.e. every code path except the live network call to
an actual model was exercised end-to-end.

**Update (during Module 8):** Ollama turned out to be available after all, and a live call
to the stateless `chat()` path (`POST /api/v1/chat`) surfaced a real bug this sandbox
verification couldn't catch: `ChatClientConfig` originally attached `MessageChatMemoryAdvisor`
as a *default* advisor on the shared `ChatClient` bean, so a completely stateless call still
ran through memory logic that required a conversation id and never got one, crashing with
`IllegalArgumentException: conversationId cannot be null`. Fixed by removing the default
advisor and having `converse()`/`streamConverse()` attach it per-call instead (the same
pattern `MemoryServiceImpl` in Module 3 already used correctly). Full details and the fix in
[Module 8's README](../module-08-spring-ai-features/README.md#a-real-bug-found-live). Live-verified
after the fix: `POST /api/v1/chat` against a real Ollama model now returns a real answer.

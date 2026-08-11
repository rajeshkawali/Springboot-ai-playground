# Module 9 — LangChain4j Features

Status: **implemented and fully live-verified against a real model.**

## 1. Explanation

Every other module in this project uses Spring AI, per the project's stated preference.
This module is the deliberate exception: it uses **LangChain4j** (v1.18.1 - a completely
different, independently-versioned library from Spring AI, sharing nothing but the
underlying provider HTTP APIs) specifically to demonstrate the one concept Spring AI has no
equivalent for - **AI Services** - plus enough of the surrounding ecosystem (memory, tools,
streaming, embedding store, RAG) to show how differently LangChain4j approaches problems
Modules 1-6 already solved with Spring AI.

| Concept | LangChain4j mechanism | Contrast with Spring AI |
|---|---|---|
| **AI Services** | `AiServices.builder(Assistant.class)...build()` returns a dynamic proxy implementing a plain interface | No equivalent - Spring AI's `ChatClient` is a fluent builder you call directly, not an interface you declare and let the framework implement |
| **Chat Memory** | `ChatMemoryProvider` + `MessageWindowChatMemory`, LangChain4j's own class hierarchy | Conceptually identical to Module 3, but a separate `dev.langchain4j.memory.ChatMemory` type - not interchangeable with Spring AI's |
| **Tool Support** | `@Tool`/`@P` (`dev.langchain4j.agent.tool`) auto-detected by `AiServices.tools(...)` | Same idea as Module 8's `@Tool`/`@ToolParam`, different annotations, different package, wired into the service builder instead of the request spec |
| **Document Parser / Splitter** | `Document.from(text)` + `DocumentSplitters.recursive(chunkSize, chunkOverlap)` | LangChain4j's splitter has **native overlap support** - Module 6 had to hand-write `RecursiveCharacterChunker` because Spring AI's `TokenTextSplitter` doesn't |
| **Embedding Store** | `InMemoryEmbeddingStore<TextSegment>` | Deliberately not pgvector here - Module 5 already built the real persistent store; this module's point is the *API shape*, not another production store |
| **Retriever + RAG** | `EmbeddingStoreContentRetriever` wired into `AiServices.contentRetriever(...)` | Contrasts with Module 6's `QuestionAnswerAdvisor` - conceptually the same "retrieve then inject context" idea, different integration point |
| **Streaming** | `TokenStream` - callback-based (`.onPartialResponse()`, `.onCompleteResponse()`, `.onError()`, `.start()`) | Contrasts with Module 1's `Flux<String>`; bridged into a `Flux` here via `Flux.create()` so the REST layer stays consistent with every other module |

### Design decisions

- **The provider switch mirrors Module 1's `spring.ai.model.chat` property**, even though
  LangChain4j has no autoconfiguration of its own to hook into - `LangChain4jConfig` just
  reads the same property with `@Value` and picks `AnthropicChatModel` or `OllamaChatModel`
  manually. One consistent "how do I switch models" story across the whole app, Spring AI or not.
- **The embedding store is in-memory, not pgvector**, unlike Module 5/6. Wiring LangChain4j to
  the *same* Postgres table Spring AI's `PgVectorStore` uses would mean reconciling two
  different libraries' row/column/index conventions for no pedagogical benefit - the point
  here is LangChain4j's ingestor/retriever *API shape*, which is fully visible against an
  in-memory store.
- **Two real bugs surfaced by trying to start the app** - see §5. Both were caught because
  this module was live-tested immediately, continuing the practice Module 8 established.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["LangChain4jController<br/>/api/v1/langchain4j/*"]
    Service["LangChain4jServiceImpl"]

    subgraph Services["AI Services (dynamic proxies)"]
        direction LR
        A["Assistant<br/>+ ChatMemoryProvider<br/>+ TextStatsTool"]
        SA["StreamingAssistant"]
        DA["DocumentAssistant<br/>+ ContentRetriever"]
    end

    CM["ChatModel<br/>(Anthropic or Ollama)"]
    SCM["StreamingChatModel"]
    Store["InMemoryEmbeddingStore&lt;TextSegment&gt;"]
    Ingestor["EmbeddingStoreIngestor<br/>(DocumentSplitters.recursive)"]
    EM["EmbeddingModel<br/>(Ollama, nomic-embed-text)"]

    Client --> Controller --> Service
    Service --> A --> CM
    Service --> SA --> SCM
    Service -- "ingest" --> Ingestor --> EM
    Ingestor --> Store
    Service --> DA --> CM
    DA -- "retrieve" --> Store
```

## 3. Sequence diagrams

### 3.1 AI Service chat with memory + tool calling (`POST /api/v1/langchain4j/chat`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as LangChain4jController
    participant S as LangChain4jServiceImpl
    participant A as Assistant (dynamic proxy)
    participant Mem as MessageWindowChatMemory
    participant CM as ChatModel
    participant T as TextStatsTool

    U->>C: POST /chat {message, conversationId?}
    C->>S: chat(conversationId, message)
    S->>S: resolve/generate conversationId
    S->>A: chat(conversationId, message)
    A->>Mem: get(conversationId) via ChatMemoryProvider
    Mem-->>A: prior turns
    A->>CM: call (system + history + message + tool schema)
    CM-->>A: tool_call: countStats(text)
    A->>T: countStats(text)
    T-->>A: "words=5, characters=26"
    A->>CM: call (tool result appended)
    CM-->>A: final answer
    A->>Mem: add(conversationId, [user, assistant])
    A-->>S: content
    S-->>C: ChatResponse{conversationId, content}
    C-->>U: 200 OK
```

### 3.2 Streaming, bridged to Flux (`GET /api/v1/langchain4j/chat/stream`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as LangChain4jController
    participant S as LangChain4jServiceImpl
    participant SA as StreamingAssistant
    participant SCM as StreamingChatModel

    U->>C: GET /chat/stream?message=...
    C->>S: streamChat(message)
    S->>S: Flux.create(sink -> ...)
    S->>SA: chat(message)
    SA->>SCM: stream(prompt)
    loop token-by-token
        SCM-->>SA: onPartialResponse(token)
        SA-->>S: sink.next(token)
        S-->>C: onNext(token)
        C-->>U: text/event-stream: data: token
    end
    SCM-->>SA: onCompleteResponse
    SA-->>S: sink.complete()
    C-->>U: SSE stream closed
```

## 4. REST API

Base path: `/api/v1/langchain4j`.

| Method | Path | Body / Params | Response |
|---|---|---|---|
| `POST` | `/langchain4j/chat` | `{ message, conversationId? }` | `200 ChatResponse {conversationId, content}` |
| `GET` | `/langchain4j/chat/stream` | query `message` | `200 text/event-stream` |
| `POST` | `/langchain4j/documents` | `{ text, source? }` | `201 IngestResponse {source, inputTokensUsed}` |
| `POST` | `/langchain4j/documents/query` | `{ question }` | `200 RagQueryResponse {answer}` |

Same `ApiError`/status conventions as every other module.

## 5. Two real bugs found live

Both surfaced from simply trying to start the app - neither would have been caught by
structural checks alone:

**1. LangChain4j's `AnthropicChatModel.builder().build()` validates the API key eagerly**,
unlike Spring AI's Anthropic client (relied on everywhere else in this app, including with no
key set at all). With no `ANTHROPIC_API_KEY`, bean construction threw
`IllegalArgumentException: apiKey cannot be null or blank` and crashed startup outright.

**2. The first fix attempt - `@Value("${spring.ai.anthropic.api-key:unconfigured}")` - didn't
work.** `application.yml` already resolves that property to `${ANTHROPIC_API_KEY:}`, an empty
string, not an absent key - so Spring considers the property "present" and `@Value`'s
`:default` syntax never triggers. **Fix:** read the raw value with no default, and check for
blank explicitly in code (`resolveAnthropicApiKey(...)` in
[`LangChain4jConfig`](../../src/main/java/com/rajeshkawali/ai/langchain4j/LangChain4jConfig.java)),
falling back to a placeholder string. Construction now always succeeds; with no real key, the
failure just moves to where every other module's failures live - a clean `502` on first real
call, not a startup crash.

## 6. Implementation

| File | Responsibility |
|---|---|
| [`ai/langchain4j/Assistant.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/Assistant.java), [`StreamingAssistant.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/StreamingAssistant.java), [`DocumentAssistant.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/DocumentAssistant.java) | The three AI Service interfaces |
| [`ai/langchain4j/TextStatsTool.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/TextStatsTool.java) | LangChain4j's own `@Tool`/`@P` demo |
| [`ai/langchain4j/LangChain4jConfig.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/LangChain4jConfig.java) | Model/memory/embedding-store/ingestor/retriever wiring, provider switch, the API-key fix from §5 |
| [`ai/langchain4j/LangChain4jService.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/LangChain4jService.java), [`LangChain4jServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/langchain4j/LangChain4jServiceImpl.java) | Adapts the AI Service proxies to this app's usual DTO shape; bridges `TokenStream` to `Flux` |
| [`controller/LangChain4jController.java`](../../src/main/java/com/rajeshkawali/controller/LangChain4jController.java) | Thin REST layer |
| [`dto/langchain4j/*.java`](../../src/main/java/com/rajeshkawali/dto/langchain4j) | `ChatRequest/Response`, `IngestRequest/Response`, `RagQueryRequest/Response` |
| `pom.xml` | Adds `langchain4j-bom`, `langchain4j-core`, `langchain4j` (the aggregator - `AiServices`/`InMemoryEmbeddingStore`/`DocumentSplitters` live there, not in `-core`), `langchain4j-anthropic`, `langchain4j-ollama` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 7. Verification

Fully live-verified against a real local model (Ollama `gemma4:12b`), all in one session:

- **AI Services + Chat Memory + Tool Support**: asked to count words/characters in "The quick
  brown fox jumps.", the model correctly invoked `countStats` and returned
  `"5 words and 26 characters"` - verified correct by hand (22 letters + 4 spaces = 26).
- **Streaming**: `GET /chat/stream?message=Count from 1 to 5.` produced real token-by-token
  SSE frames (`data:1`, `data:,`, `data: `, `data:2`, ...), confirming the `TokenStream` →
  `Flux` bridge works.
- **Document Parser/Splitter/Embedding Store/Retriever/RAG**: ingested a short passage
  containing an invented fact ("The project was created by Dmytro Liubarskyi" - not real,
  verifiable public knowledge the model could otherwise know), then asked "Who created
  LangChain4j?" and got back exactly that name. Since the model couldn't have known this any
  other way, this confirms genuine retrieval-and-injection, not a coincidence or hallucination.
- `/actuator/health` stayed `UP` throughout; no Postgres/Redis involved in this module at all.

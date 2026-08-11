# Module 3 — Chat Memory

Status: **implemented and verified runnable.**

## 1. Explanation

Module 1 already used chat memory implicitly (the default in-memory, 20-message window
backing `/api/v1/chat/conversation`). This module makes memory itself the subject: five
storage/policy strategies, all implementing Spring AI's `ChatMemory` extension point,
selectable per-request through one API shape.

| Strategy | `ChatMemoryRepository` | Policy | What it demonstrates |
|---|---|---|---|
| `in-memory` | `InMemoryChatMemoryRepository` (built-in) | `MessageWindowChatMemory`, window=20 | The default - same bean that backs Module 1's chat, now explicit |
| `window` | `InMemoryChatMemoryRepository` | `MessageWindowChatMemory`, window=6 | A small window so trimming is visible within a handful of turns |
| `redis` | `RedisChatMemoryRepository` (**hand-written**) | `MessageWindowChatMemory`, window=20 | Writing a `ChatMemoryRepository` for a store Spring AI doesn't ship one for |
| `jdbc` | `JdbcChatMemoryRepository` (Spring AI built-in, Postgres dialect) | `MessageWindowChatMemory`, window=20 | Real persistent memory - survives an app restart |
| `summary` | `InMemoryChatMemoryRepository` | **`SummaryChatMemory`** (hand-written `ChatMemory`) | Folding old turns into a running LLM-generated summary instead of dropping them |

`ChatMemoryRepository` is Spring AI's storage extension point (`findByConversationId`,
`saveAll`, `deleteByConversationId`, `findConversationIds`); `ChatMemory` is the policy on
top of it (what to keep, what to drop, how to shape what `get()` returns). Five strategies
means exercising both extension points, not just swapping configuration.

### Design decisions

- **One generic API, not five parallel endpoint sets.** Unlike Module 2 (five genuinely
  different *techniques*), these five strategies are the same *operations* - converse,
  read history, clear - against a different backing bean. `POST /api/v1/memory/{strategy}`
  beats five near-identical controllers.
- **Strategy beans are looked up by name at request time** (`ApplicationContext.getBean(strategy.value(), ChatMemory.class)`),
  not injected as a `Map<String, ChatMemory>`. A `Map` injection point would force Spring to
  resolve every entry - including the `@Lazy` JDBC bean - as soon as `MemoryServiceImpl` is
  constructed, defeating the laziness described below.
- **This module's endpoints use a bare `ChatClient`, not Module 1's.** Module 1's
  `ChatClient` bean carries a *default* `MessageChatMemoryAdvisor` bound to the `in-memory`
  bean. If this module reused it and *also* attached a per-request advisor for, say, `redis`,
  every turn would be written into both memories at once. `MemoryServiceImpl` builds its own
  client from the shared `ChatClient.Builder` and attaches exactly one memory advisor per call.
- **Defining any `ChatMemory` bean here is enough to disable Spring AI's autoconfigured
  default** (`@ConditionalOnMissingBean`) - `in-memory`, marked `@Primary`, transparently
  becomes what Module 1's `ChatClientConfig` already injects by type. Nothing in Module 1
  changed behaviourally; it's just explicit now.
- **The JDBC repository is hand-assembled and `@Lazy`, not the framework's autoconfigured
  bean.** This was forced by a real problem hit while building this module - see below.
- **Summaries live as a marked leading `SystemMessage` in the same repository**, not a
  second data store. `SummaryChatMemory` doesn't need its own persistence concern; it reuses
  whatever `ChatMemoryRepository` it's given.

### A real bug found while building this: JDBC memory couldn't start safely

Wiring up `spring-ai-starter-model-chat-memory-repository-jdbc` and re-enabling
`DataSourceAutoConfiguration` (needed for `jdbc` and later Module 5) broke app startup twice
in a row, with no Postgres running:

1. **`HikariDataSource` fails fast by default.** Its `initializationFailTimeout` defaults to
   validating a connection *during pool construction* - with no Postgres reachable, the
   `DataSource` bean itself threw and crashed context refresh. Fixed with
   `spring.datasource.hikari.initialization-fail-timeout: -1` (build the pool even if no
   connection is available yet; connections are attempted lazily per checkout instead).
2. **The framework's own `JdbcChatMemoryRepository` bean resolves its SQL dialect against a
   *live connection* at construction time** (`JdbcChatMemoryRepositoryAutoConfiguration`
   creates it as a normal eager singleton). Fixing (1) wasn't enough - that bean would still
   be constructed during Spring's singleton pre-instantiation phase and still fail. Fixed by
   excluding `JdbcChatMemoryRepositoryAutoConfiguration` entirely and defining the equivalent
   bean myself in [`ChatMemoryConfig`](../../src/main/java/com/rajeshkawali/ai/memory/ChatMemoryConfig.java),
   marked `@Lazy` - Spring's eager-singleton pass skips lazy beans, so the dialect-resolving
   connection attempt only happens the first time `/api/v1/memory/jdbc/*` is actually called.

Verified end-to-end (see §7): with `@Lazy` in place, the app starts and serves every other
strategy normally with no Postgres running; only a call to the `jdbc` strategy pays the
connection-timeout cost, and it fails cleanly (`502`) rather than taking the whole app down.

### Another real finding: Spring Boot 4.1 has no `com.fasterxml.jackson.databind.ObjectMapper` bean

`RedisChatMemoryRepository` initially took a Spring-injected `ObjectMapper` and failed
context startup with `NoSuchBeanDefinitionException`. Boot 4.1 defaults to **Jackson 3**
(`tools.jackson.*`) and only autoconfigures a `tools.jackson.databind.json.JsonMapper` bean -
no classic Jackson 2 `ObjectMapper` bean exists anymore, even though `jackson-databind` 2.x
is still on the classpath transitively (pulled in by Spring AI's JSON-schema generation for
structured output). Since this serialization is a private Redis storage format, not an HTTP
payload, the fix was simply to own a private `new ObjectMapper()` instead of fighting the
framework's Jackson 3 migration for an internal concern that doesn't need it.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["MemoryController<br/>/api/v1/memory/{strategy}"]
    Service["MemoryServiceImpl<br/>(bare ChatClient, per-call advisor)"]

    subgraph Strategies["Named ChatMemory beans (ChatMemoryConfig)"]
        direction LR
        InMem["in-memory<br/>@Primary"]
        Window["window<br/>(small)"]
        Redis["redis"]
        Jdbc["jdbc<br/>@Lazy"]
        Summary["summary"]
    end

    subgraph Repos["ChatMemoryRepository implementations"]
        direction LR
        InMemRepo["InMemoryChatMemoryRepository<br/>(Spring AI built-in)"]
        RedisRepo["RedisChatMemoryRepository<br/>(hand-written)"]
        JdbcRepo["JdbcChatMemoryRepository<br/>(Spring AI built-in, @Lazy)"]
    end

    RedisStore[("Redis")]
    PostgresStore[("Postgres")]
    LLM[("ChatModel")]

    Client --> Controller --> Service
    Service -- "resolve by name" --> Strategies
    Service --> LLM

    InMem --> InMemRepo
    Window --> InMemRepo
    Summary -- "raw storage" --> InMemRepo
    Summary -- "summarize call" --> LLM
    Redis --> RedisRepo --> RedisStore
    Jdbc --> JdbcRepo --> PostgresStore
```

## 3. Sequence diagrams

### 3.1 Conversing under a chosen strategy (`POST /api/v1/memory/{strategy}`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as MemoryController
    participant S as MemoryServiceImpl
    participant Ctx as ApplicationContext
    participant M as ChatMemory (resolved by name)
    participant CC as bare ChatClient
    participant LLM as ChatModel

    U->>C: POST /memory/redis {message, conversationId?}
    C->>S: converse(REDIS, conversationId, message)
    S->>S: resolve/generate conversationId
    S->>Ctx: getBean("redis", ChatMemory.class)
    Ctx-->>S: redis ChatMemory (constructed here if @Lazy, e.g. jdbc)
    S->>CC: prompt().system(...).user(...).advisors(MessageChatMemoryAdvisor(memory))
    CC->>M: before() - get(conversationId)
    M-->>CC: prior turns
    CC->>LLM: call(prompt with history)
    LLM-->>CC: response
    CC->>M: after() - add(conversationId, [user, assistant])
    CC-->>S: content
    S-->>C: MemoryChatResponse {conversationId, strategy, content}
    C-->>U: 200 OK
```

### 3.2 Summary memory folding old turns (inside `SummaryChatMemory.add`)

```mermaid
sequenceDiagram
    participant Advisor as MessageChatMemoryAdvisor
    participant SM as SummaryChatMemory
    participant Repo as ChatMemoryRepository (raw storage)
    participant LLM as ChatModel

    Advisor->>SM: add(conversationId, [newUser, newAssistant])
    SM->>Repo: findByConversationId(conversationId)
    Repo-->>SM: existing messages (maybe incl. leading summary SystemMessage)
    SM->>SM: combined = existing + new
    alt combined raw count > rawWindowSize
        SM->>SM: split: toSummarize (oldest overflow) / keep (newest rawWindowSize)
        SM->>LLM: prompt(existingSummary + toSummarize transcript)
        LLM-->>SM: updated summary text
        SM->>Repo: saveAll(conversationId, [SystemMessage(marker+summary), ...keep])
    else under threshold
        SM->>Repo: saveAll(conversationId, combined)
    end
```

## 4. REST API

Base path: `/api/v1/memory`. `{strategy}` is one of `in-memory`, `window`, `redis`, `jdbc`, `summary`.

| Method | Path | Body / Params | Response |
|---|---|---|---|
| `POST` | `/memory/{strategy}` | `{ message, conversationId? }` | `200 MemoryChatResponse` |
| `GET` | `/memory/{strategy}/{conversationId}` | — | `200 ConversationHistoryResponse` |
| `DELETE` | `/memory/{strategy}/{conversationId}` | — | `204 No Content` |

`MemoryChatResponse`: `{ conversationId, strategy, content }` (reuses Module 1's
`ConversationHistoryResponse`/`ChatMessageDto` for history - identical shape, no need for a
second DTO). An unknown `{strategy}` returns `400` via the same `IllegalArgumentException` →
`GlobalExceptionHandler` path used elsewhere; a failing backing store (LLM, Redis, or
Postgres) returns `502`.

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/memory/MemoryStrategy.java`](../../src/main/java/com/rajeshkawali/ai/memory/MemoryStrategy.java) | Enum of the five strategies; doubles as bean name and URL segment |
| [`ai/memory/ChatMemoryConfig.java`](../../src/main/java/com/rajeshkawali/ai/memory/ChatMemoryConfig.java) | All five named `ChatMemory` beans, including the `@Lazy` JDBC pair |
| [`ai/memory/RedisChatMemoryRepository.java`](../../src/main/java/com/rajeshkawali/ai/memory/RedisChatMemoryRepository.java) | Hand-written `ChatMemoryRepository` over `StringRedisTemplate` |
| [`ai/memory/SummaryChatMemory.java`](../../src/main/java/com/rajeshkawali/ai/memory/SummaryChatMemory.java) | Hand-written `ChatMemory` that summarizes overflow instead of dropping it |
| [`ai/memory/MemoryService.java`](../../src/main/java/com/rajeshkawali/ai/memory/MemoryService.java), [`MemoryServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/memory/MemoryServiceImpl.java) | Strategy resolution + conversation operations over a bare `ChatClient` |
| [`controller/MemoryController.java`](../../src/main/java/com/rajeshkawali/controller/MemoryController.java) | Thin REST layer |
| [`dto/memory/*.java`](../../src/main/java/com/rajeshkawali/dto/memory) | `MemoryChatRequest`, `MemoryChatResponse` |
| [`application.yml`](../../src/main/resources/application.yml) | Datasource config, Hikari fail-fast/timeout tuning, JDBC autoconfiguration exclusion |

## 6. Tests

- [`RedisChatMemoryRepositoryTest.java`](../../src/test/java/com/rajeshkawali/ai/memory/RedisChatMemoryRepositoryTest.java) -
  Mockito against a faked `StringRedisTemplate`: JSON shape written, round-trip by message
  role, empty-when-missing, index membership, delete.
- [`RedisChatMemoryRepositoryIntegrationTest.java`](../../src/test/java/com/rajeshkawali/ai/memory/RedisChatMemoryRepositoryIntegrationTest.java) -
  **Testcontainers**, a real `redis:7-alpine` container (matching `docker-compose.yml`),
  `@Testcontainers(disabledWithoutDocker = true)`. Skipped (not failed) in this sandbox - no
  Docker daemon was reachable here - runs for real wherever Docker is available.
- [`SummaryChatMemoryTest.java`](../../src/test/java/com/rajeshkawali/ai/memory/SummaryChatMemoryTest.java) -
  below-threshold no-op, overflow triggers exactly one summarize call and keeps the right
  raw tail, an existing summary is forwarded into the next summarize prompt, `get`/`clear`
  delegation.
- [`MemoryServiceImplTest.java`](../../src/test/java/com/rajeshkawali/ai/memory/MemoryServiceImplTest.java) -
  strategy → bean-name resolution, conversation id generation, history mapping, clear
  delegation, failure wrapping.
- [`MemoryStrategyTest.java`](../../src/test/java/com/rajeshkawali/ai/memory/MemoryStrategyTest.java) -
  case-insensitive parsing, unknown-value error.
- [`MemoryControllerTest.java`](../../src/test/java/com/rajeshkawali/controller/MemoryControllerTest.java) -
  `@WebMvcTest` slice: response shape, unknown-strategy `400`, blank-message `400`, history,
  clear.

53/53 tests pass across the whole app on a clean build (50 executed + 3 Testcontainers tests
gracefully skipped without Docker).

## 7. Running it

Same base command as Module 1/2. Infra is opt-in per strategy:

```bash
./mvnw spring-boot:run                                    # in-memory, window, summary work immediately
docker compose up -d redis && ./mvnw spring-boot:run       # + redis strategy
docker compose up -d postgres && ./mvnw spring-boot:run    # + jdbc strategy (run schema-postgresql.sql, or set
                                                             #   spring.ai.chat.memory.repository.jdbc.initialize-schema=always)
```

Verified in this sandbox (no Docker daemon available - see the Testcontainers note above):
app starts cleanly with **no** Postgres or Redis running; all five strategies are reachable
and return the correct clean `502` (not a crash) when their backing store is absent; the
`jdbc` strategy's first call takes ~10s (down from ~60s after tuning
`hikari.connection-timeout`) before failing, since that's when its `@Lazy` bean is actually
constructed and attempts a real connection; unknown-strategy validation (`400`) and history
read/clear for every strategy all confirmed via `curl`.

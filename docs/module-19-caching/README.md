# Module 19 — Caching

Status: **implemented; structurally verified (Redis and a real Anthropic key were both
unavailable in this environment - see §6 for exactly what that means and doesn't mean).**

## 1. Explanation

Three genuinely different kinds of caching, matching the spec's three bullets one-to-one -
deliberately not just "put `@Cacheable` on everything":

| Spec concept | Implementation | Why it's cached this way |
|---|---|---|
| Embedding Cache | `CachingDemoService.embed()`, `@Cacheable("embeddingCache")`, Redis, 24h TTL | An embedding is a pure function of (model, text) - it never goes stale, so a long TTL is free correctness |
| Response Cache | `CachingDemoService.chat()`, `@Cacheable("responseCache")`, Redis, 10min TTL | A short TTL, because caching non-deterministic LLM output is a request-dedup optimization, not a correctness guarantee - see design decisions |
| Prompt Cache | `CachingDemoService.promptCacheChat()`, Anthropic's *native* `cache_control` via `AnthropicCacheOptions` | Not a Spring/Redis cache at all - the model provider itself caches a large, reused system prompt, saving reprocessing cost/latency on every call that reuses it |

### Design decisions

- **"Prompt Cache" means Anthropic's actual prompt-caching API, not another Redis cache.**
  Spring AI 2.0 exposes it directly: `AnthropicCacheOptions.builder().strategy(SYSTEM_ONLY).build()`
  passed via `AnthropicChatOptions.builder().cacheOptions(...)`, attached per-call with
  `.options(...)`. Verified by decompiling `spring-ai-anthropic-2.0.0.jar`: `AnthropicChatOptions`
  has a `cacheOptions` field, `AnthropicCacheStrategy` has `SYSTEM_ONLY`/`TOOLS_ONLY`/
  `SYSTEM_AND_TOOLS`/`CONVERSATION_HISTORY`, and the provider-agnostic `Usage` interface
  (`spring-ai-model`) has `getCacheReadInputTokens()`/`getCacheWriteInputTokens()` as default
  methods - meaning cache effectiveness is observable through the same `ChatResponse.getMetadata().getUsage()`
  every other module already uses, no Anthropic-specific parsing needed. A second, generic Redis
  cache keyed on "the system prompt text" would have been a strictly weaker demonstration of a
  concept the AI provider already solves better, at the network layer, with cost savings that
  only exist because Anthropic (not this app) is the one skipping reprocessing.
- **The system prompt used for the prompt-cache demo is deliberately long** (`buildKnowledgeBase()`,
  ~40 generated reference entries). Anthropic only caches system-prompt blocks past a
  model-specific minimum length (roughly 1024 tokens for Sonnet-class models) - a short "you are
  a helpful assistant" system prompt would silently never get cached, making the demo look
  broken for the wrong reason.
- **Response-cache TTL is short (10 minutes) and this is called out as a real tradeoff, not
  swept under the rug.** Caching full LLM completions is a legitimate technique (exact-duplicate
  request dedup: retries, repeated demo queries, popular FAQ-style prompts), but it means two
  identical prompts can return a stale, no-longer-representative answer if the underlying model
  or its behavior changes - unlike an embedding, a chat response isn't a stable pure function
  worth caching for a day.
- **Timing is measured in the controller, not inside the `@Cacheable` methods.** Spring's
  caching proxy short-circuits the method body entirely on a cache hit, so timing captured
  *inside* `embed()`/`chat()` would only ever reflect cache misses. `CachingController` times
  around the call instead (hit or miss), so `elapsedMillis` in the response is what actually
  demonstrates the cache working when the same request is sent twice.
- **Cache values are serialized as JSON (`GenericJackson2JsonRedisSerializer`), not JDK
  serialization.** Spring Data Redis's default cache serializer requires `Serializable` values;
  this app's DTOs and Spring AI's `float[]` embeddings aren't guaranteed to satisfy that, and
  JSON is human-inspectable in Redis besides.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["CachingController<br/>/api/v1/caching/*"]
    Service["CachingDemoServiceImpl"]
    subgraph redis["Redis (Spring Cache abstraction)"]
        EC["embeddingCache (24h TTL)"]
        RC["responseCache (10min TTL)"]
    end
    EM["EmbeddingModel"]
    CC["ChatClient"]
    Anthropic[("Anthropic API<br/>server-side prompt cache")]

    Client -- "POST /embedding" --> Controller --> Service
    Service -- "@Cacheable" --> EC
    EC -- "miss" --> EM

    Client -- "POST /response" --> Controller
    Service -- "@Cacheable" --> RC
    RC -- "miss" --> CC

    Client -- "POST /prompt" --> Controller
    Service -- "AnthropicChatOptions.cacheOptions(SYSTEM_ONLY)" --> CC --> Anthropic
```

## 3. Sequence diagram

### `POST /api/v1/caching/prompt` (called twice)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as CachingController
    participant S as CachingDemoServiceImpl
    participant CC as ChatClient
    participant A as Anthropic API

    U->>C: POST /prompt {question} (1st call)
    C->>S: promptCacheChat(question)
    S->>CC: system(largeKnowledgeBase), options(cacheOptions=SYSTEM_ONLY)
    CC->>A: request with cache_control breakpoint on system block
    A-->>CC: response, usage.cacheWriteInputTokens > 0 (cache written)
    CC-->>S: ChatResponse
    S-->>C: ChatResponse
    C-->>U: 200 {..., cacheWriteInputTokens: N, cacheReadInputTokens: 0}

    U->>C: POST /prompt {different question} (2nd call, same system prompt)
    C->>S: promptCacheChat(question)
    S->>CC: same system block, same cache_control
    CC->>A: request
    A-->>CC: response, usage.cacheReadInputTokens > 0 (served from cache)
    CC-->>S: ChatResponse
    S-->>C: ChatResponse
    C-->>U: 200 {..., cacheWriteInputTokens: 0, cacheReadInputTokens: N}
```

## 4. REST API

Base path: `/api/v1/caching`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/caching/embedding` | `{ text }` | `200 CachedEmbeddingResponse {embedding, elapsedMillis}` |
| `POST` | `/caching/response` | `{ prompt }` | `200 CachedChatResponse {content, elapsedMillis}` |
| `POST` | `/caching/prompt` | `{ question }` | `200 PromptCacheResponse {content, promptTokens, cacheReadInputTokens, cacheWriteInputTokens, elapsedMillis}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/caching/CachingConfig.java`](../../src/main/java/com/rajeshkawali/ai/caching/CachingConfig.java) | `@EnableCaching` + `RedisCacheManager` with per-cache TTLs and JSON serialization |
| [`ai/caching/CachingDemoService.java`](../../src/main/java/com/rajeshkawali/ai/caching/CachingDemoService.java), [`CachingDemoServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/caching/CachingDemoServiceImpl.java) | The three caching strategies |
| [`controller/CachingController.java`](../../src/main/java/com/rajeshkawali/controller/CachingController.java) | Thin REST layer; measures elapsed time around each cached call |
| [`dto/caching/*.java`](../../src/main/java/com/rajeshkawali/dto/caching/) | Request/response records |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Compiled cleanly - including confirming `.options(AnthropicChatOptions.builder()...)` actually
type-checks against `ChatClientRequestSpec.options(B extends ChatOptions.Builder<?>)` (verified
via `javap` before writing the code, since it takes a *builder*, not a built `ChatOptions`, which
isn't the more common Spring AI pattern seen elsewhere in this app). Full test suite re-run: no
regressions.

Neither Redis nor a real `ANTHROPIC_API_KEY` were available in this environment (Docker itself
wasn't running here, so Redis couldn't be started either), so the cache-hit/cache-miss behavior
itself wasn't observed end-to-end. What *was* live-verified:

- The app starts cleanly with `RedisCacheManager` configured even though Redis isn't reachable -
  Spring Data Redis's connection factory connects lazily, so a missing cache backend doesn't
  block startup (the same reasoning `management.health.redis.enabled: false` already documents
  for Module 3).
- Calling `POST /caching/embedding` with Redis down fails cleanly with a `500` rather than
  hanging or corrupting state - the correct, expected failure mode for a cache-dependent
  endpoint whose backend isn't running, consistent with how this app already treats Postgres/
  pgvector being unavailable elsewhere.

The `@Cacheable` wiring, TTL configuration, and Anthropic `cacheOptions` construction were
verified by direct code review and by confirming the exact API shapes against the decompiled
2.0.0 jars rather than by an end-to-end run - noted honestly rather than claimed as fully
live-tested.

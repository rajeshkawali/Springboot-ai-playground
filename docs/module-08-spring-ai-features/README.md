# Module 8 — Spring AI Features

Status: **implemented and live-verified against a real model.**

## 1. Explanation

This module's list of 11 Spring AI features overlaps almost entirely with what Modules 1-6
already built and exercised in running code. Reimplementing all eleven from scratch here
would just be duplication with extra steps. Instead, this module:

1. Adds the **one** feature nothing built so far demonstrates: **tool calling**.
2. Surfaces and documents **observability**, which - it turns out - has been silently
   active since Module 1, with zero configuration, because `spring-boot-starter-actuator`
   supplies the `MeterRegistry` bean Spring AI's observation instrumentation looks for.
3. Maps the other nine features to exactly where they already live.

| # | Feature | Where it's already real, running code |
|---|---|---|
| 1 | `ChatClient` | [`ai/chat/ChatClientConfig.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatClientConfig.java) (Module 1) |
| 2 | `ChatModel` | Injected throughout; provider selected via `spring.ai.model.chat` (Module 1) |
| 3 | `EmbeddingModel` | [`ai/embeddings/EmbeddingServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/embeddings/EmbeddingServiceImpl.java) (Module 4) |
| 4 | `VectorStore` | [`ai/vectorstore/VectorStoreServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/vectorstore/VectorStoreServiceImpl.java) (Module 5) |
| 5 | `PromptTemplate` | [`ai/prompt/PromptServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/prompt/PromptServiceImpl.java) (Module 2), [`ai/rag/RagServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/rag/RagServiceImpl.java) (Module 6) |
| 6 | `ChatMemory` | Five strategies in [`ai/memory/ChatMemoryConfig.java`](../../src/main/java/com/rajeshkawali/ai/memory/ChatMemoryConfig.java) (Module 3) |
| 7 | Advisors | `MessageChatMemoryAdvisor` (Modules 1, 3), `QuestionAnswerAdvisor` (Module 6) |
| 8 | **Tool Calling** | **New in this module** - [`ai/springai/CurrentTimeTool.java`](../../src/main/java/com/rajeshkawali/ai/springai/CurrentTimeTool.java) |
| 9 | **Observability** | **Surfaced in this module** - already active since Module 1; see §3 |
| 10 | Structured Output | `ChatClient...call().entity(ProductReview.class)` (Module 2) |
| 11 | Streaming | `POST /chat/stream` via `Flux<String>` + SSE (Module 1) |

### Design decisions

- **Tool calling gets one trivial tool (`getCurrentTime`), not a library.** The point here is
  proving the *mechanism* - schema derivation from a Java method, model-initiated invocation,
  result injection, final answer - end to end. Building an actual library of useful tools
  (calculator, weather, database, filesystem, ...) is explicitly Module 10/11's job; doing it
  here too would just be the same work twice under two different module numbers.
- **No code was needed to "enable" observability.** `ChatObservationAutoConfiguration` only
  requires `@ConditionalOnBean(MeterRegistry.class)`, and `spring-boot-starter-actuator`
  (already a Module 1 dependency) provides that bean. Every `ChatModel` call, in every module,
  has been timed, counted, and tagged with model/provider/error status since Module 1 -
  nobody looked at `/actuator/metrics` until now.
- **`log-prompt`/`log-completion` stay `false`.** Spring AI can optionally log full prompt and
  completion text as part of each observation span - useful for debugging, but it means every
  logged request/response body (potentially containing user PII) ends up in application logs.
  Explicit opt-in only, with a comment explaining why, in `application.yml`.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["SpringAiFeaturesController<br/>/api/v1/spring-ai/tool-demo"]
    Service["SpringAiFeaturesServiceImpl"]
    Tool["CurrentTimeTool<br/>@Tool-annotated method"]
    CC["bare ChatClient"]
    LLM[("ChatModel")]

    subgraph Obs["Observability (zero config, active since Module 1)"]
        direction LR
        MR["MeterRegistry<br/>(from actuator)"]
        ChatObs["ChatObservationAutoConfiguration"]
        Metrics["/actuator/metrics/gen_ai.client.operation<br/>/actuator/metrics/gen_ai.client.token.usage<br/>/actuator/metrics/spring.ai.tool"]
    end

    Client --> Controller --> Service
    Service --> CC
    CC -- "tools(currentTimeTool)" --> Tool
    CC --> LLM
    LLM -. "tool_call: getCurrentTime" .-> Tool
    Tool -. result .-> LLM

    LLM -. observed .-> ChatObs
    Tool -. observed .-> ChatObs
    ChatObs --> MR --> Metrics
```

## 3. Sequence diagram

### Tool calling (`POST /api/v1/spring-ai/tool-demo`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as SpringAiFeaturesController
    participant S as SpringAiFeaturesServiceImpl
    participant CC as bare ChatClient
    participant LLM as ChatModel
    participant T as CurrentTimeTool

    U->>C: POST /tool-demo {message: "What time is it in Tokyo?"}
    C->>S: toolCallingDemo(message)
    S->>CC: prompt().user(message).tools(currentTimeTool).call()
    CC->>LLM: call (prompt + getCurrentTime JSON schema)
    LLM-->>CC: tool_call: getCurrentTime(timezone="Asia/Tokyo")
    CC->>T: getCurrentTime("Asia/Tokyo")
    T-->>CC: "2026-08-05T18:53:xx+09:00"
    CC->>LLM: call (tool result appended to conversation)
    LLM-->>CC: "It is 6:53 PM in Tokyo."
    CC-->>S: content
    S-->>C: content
    C-->>U: 200 OK {content}
```

## 4. REST API

Base path: `/api/v1/spring-ai`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/spring-ai/tool-demo` | `{ message }` | `200 ToolDemoResponse {content}` |

## 5. A real bug found live

The very first live test in this project (Modules 1-7 had only been verified without a
working chat model available) turned up a real, cross-cutting bug: **Module 1's shared
`ChatClient` bean attached `MessageChatMemoryAdvisor` as a *default* advisor.** That advisor
requires a conversation id to run. `ChatServiceImpl.chat()` (Module 1's explicitly stateless
endpoint) never supplied one - nor did any of Module 2's five prompt-engineering endpoints,
which also happened to share that same bean. Every one of those six endpoints would have
crashed with `IllegalArgumentException: conversationId cannot be null` the moment they hit a
real model; the crash was invisible until now purely because earlier sessions had no live
model to call.

**Fix:** [`ChatClientConfig`](../../src/main/java/com/rajeshkawali/ai/chat/ChatClientConfig.java)
no longer attaches any default advisor - only the default system prompt.
[`ChatServiceImpl.converse()`/`.streamConverse()`](../../src/main/java/com/rajeshkawali/ai/chat/ChatServiceImpl.java)
now attach `MessageChatMemoryAdvisor` explicitly, per call, with the resolved conversation id
- exactly the pattern Module 3's `MemoryServiceImpl` already used correctly (it built its own
bare `ChatClient` from the start, for this exact reason). `chat()` and all of
`PromptServiceImpl` are now correctly, genuinely stateless. Three existing Mockito tests in
`ChatServiceImplTest` needed their `.advisors(...)` stubs updated to match; fixed and verified
green.

**Lesson:** structural verification (context loads, correct beans exist, clean error
translation without a live model) catches configuration mistakes and startup crashes, but it
cannot catch behavioral mistakes in advisor wiring - those only surface when a full
`ChatClient` call chain actually executes against a real model.

## 6. Implementation

| File | Responsibility |
|---|---|
| [`ai/springai/CurrentTimeTool.java`](../../src/main/java/com/rajeshkawali/ai/springai/CurrentTimeTool.java) | The one new `@Tool`-annotated method |
| [`ai/springai/SpringAiFeaturesService.java`](../../src/main/java/com/rajeshkawali/ai/springai/SpringAiFeaturesService.java), [`SpringAiFeaturesServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/springai/SpringAiFeaturesServiceImpl.java) | Registers the tool on a bare `ChatClient` per call |
| [`controller/SpringAiFeaturesController.java`](../../src/main/java/com/rajeshkawali/controller/SpringAiFeaturesController.java) | Thin REST layer |
| [`dto/springai/*.java`](../../src/main/java/com/rajeshkawali/dto/springai) | `ToolDemoRequest`, `ToolDemoResponse` |
| [`ai/chat/ChatClientConfig.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatClientConfig.java), [`ai/chat/ChatServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/chat/ChatServiceImpl.java) | The Module 1 bug fix described in §5 |
| [`application.yml`](../../src/main/resources/application.yml) | `spring.ai.chat.observations.*` (documented, safe defaults) |

No dedicated unit tests were written for the new tool-demo code (implementation-only pass,
per updated project direction after Module 3); `ChatServiceImplTest` was updated, not
skipped, since it broke as a direct result of the bug fix.

## 7. Verification

Fully live-verified against a real local model (Ollama, `gemma4:12b` - `llama3.1` isn't
pulled in this environment, so the model was overridden for this session only via
`--spring.ai.ollama.chat.options.model`):

- `POST /api/v1/chat` (Module 1, previously broken): now returns `"Hello to you."` for a
  real prompt - `200`, not `502`.
- `POST /api/v1/prompts/roles` (Module 2, previously broken): now returns `"Blue"` for
  "what color is the sky" under a one-word system instruction.
- `POST /api/v1/spring-ai/tool-demo`: asked "what time is it in Tokyo," the model correctly
  called `getCurrentTime("Asia/Tokyo")` and answered `"It is 6:53 PM in Tokyo"` - verified
  against the actual UTC+9 offset at call time, not just "a plausible-looking answer."
- `/actuator/metrics` confirms observability was active the entire time, unprompted:
  - `gen_ai.client.operation`: 4 recorded chat operations, tagged with
    `gen_ai.system=ollama`, `gen_ai.request.model=gemma4:12b`, `error=none`
  - `gen_ai.client.token.usage`: real input/output/total token counts recorded per call
  - `spring.ai.tool`: exactly 1 execution of `getCurrentTime`, `spring.ai.kind=tool_call`,
    timed at ~20ms

This is the first module in this project verified against genuine model output rather than
structural checks and clean-failure-without-infra behavior - and it's what caught the bug in
§5.

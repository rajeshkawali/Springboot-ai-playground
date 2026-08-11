# Module 2 — Prompt Engineering

Status: **implemented and verified runnable.**

## 1. Explanation

Module 1 answered "how do we talk to a model at all?" This module answers "how do we
control what it says?" — five prompt-construction techniques, each isolated behind its
own endpoint so the effect of each one is easy to see in isolation, all built on the
same `ChatClient` bean wired in [Module 1](../module-01-basic-chat/README.md).

| Concept | Endpoint | How it works |
|---|---|---|
| **System / User / Assistant prompts** | `POST /prompts/roles` | Three explicit `Message` types in one request: a `SystemMessage` sets behaviour, a `UserMessage` is the ask, and an optional trailing `AssistantMessage` *primes* the reply — the model continues from it instead of starting fresh. |
| **Prompt templates + variables** | `POST /prompts/template` | `PromptTemplate.builder().template(...).variables(...).render()` substitutes `{placeholder}` tokens before the text is ever sent as a user message. |
| **Few-shot prompting** | `POST /prompts/few-shot` | Alternating `UserMessage`/`AssistantMessage` example pairs are prepended before the real question — the model infers the desired answer *style* from examples, not instructions. |
| **Structured prompting + output formatting** | `POST /prompts/structured` | `ChatClient...call().entity(ProductReview.class)` derives a JSON schema from the record, appends format instructions to the prompt automatically, and parses the reply back into that record. No manual JSON handling in application code. |
| **Prompt chaining** | `POST /prompts/chain` | Two sequential calls: the first extracts key points from input text, and its raw text output is substituted into a second template as the input to a summarization call. The response returns every stage, not just the final answer, so the chaining is visible. |

### Design decisions

- **New package, not nested under `ai.chat`.** Prompt engineering isn't chat-memory or
  streaming machinery — it's a separate concern that happens to use the same `ChatClient`.
  It gets its own peer package, `ai.prompt`, matching how `ai.tools`, `ai.agents`, etc. sit
  alongside `ai.chat` rather than inside it.
- **Every response echoes the constructed prompt back** (`PromptResponse.renderedPrompt`).
  A real API wouldn't do this, but the entire point of this module is to make prompt
  construction visible — hiding it would defeat the purpose.
- **Enums and nested objects are deliberately absent from `ProductReview`.** Module 16
  ("Structured Output") is where those get their own dedicated treatment; keeping this
  module's structured example to primitives + a `List<String>` avoids blurring the two.
- **Few-shot examples are validated with cascading `@Valid`** (`List<@Valid FewShotExample>`)
  so a malformed example object fails with a clear 400, not a downstream NPE.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])

    subgraph Spring[" "]
        direction TB
        Controller["PromptController<br/>/api/v1/prompts/*"]
        Service["PromptServiceImpl"]
        Template["PromptTemplate<br/>(ST4-based rendering)"]
        ChatClientBean["ChatClient<br/>(from Module 1)"]
    end

    Provider[("Active ChatModel<br/>(Anthropic or Ollama)")]

    Client -- "HTTP" --> Controller
    Controller --> Service
    Service -- "template + few-shot" --> Template
    Template -- "rendered text" --> Service
    Service -- "user()/system()/messages()/entity()" --> ChatClientBean
    ChatClientBean --> Provider
```

## 3. Sequence diagrams

### 3.1 Structured prompting (`POST /api/v1/prompts/structured`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as PromptController
    participant S as PromptServiceImpl
    participant CC as ChatClient
    participant Conv as BeanOutputConverter&lt;ProductReview&gt;
    participant CM as ChatModel

    U->>C: POST /prompts/structured {text}
    C->>S: structuredPrompt(text)
    S->>CC: prompt().system(...).user(text).call()
    CC->>Conv: getFormat() - derive JSON schema from ProductReview
    Conv-->>CC: format instructions
    CC->>CM: call(prompt + format instructions appended)
    CM-->>CC: raw text reply (JSON)
    CC->>Conv: convert(rawText)
    Conv-->>CC: ProductReview
    CC-->>S: ProductReview
    S-->>C: ProductReview
    C-->>U: 200 OK (application/json)
```

### 3.2 Prompt chaining (`POST /api/v1/prompts/chain`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as PromptController
    participant S as PromptServiceImpl
    participant CC as ChatClient
    participant CM as ChatModel

    U->>C: POST /prompts/chain {text}
    C->>S: chainPrompt(text)
    S->>CC: prompt().system(extractSystem).user(text).call()
    CC->>CM: call (stage 1: extract key points)
    CM-->>CC: keyPoints
    CC-->>S: keyPoints
    S->>S: render summarize-template with {keyPoints}
    S->>CC: prompt().user(renderedSummaryPrompt).call()
    CC->>CM: call (stage 2: summarize)
    CM-->>CC: finalSummary
    CC-->>S: finalSummary
    S-->>C: ChainPromptResponse {text, keyPoints, finalSummary}
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/prompts`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/prompts/roles` | `{ system?, user, assistantPrefill? }` | `PromptResponse` |
| `POST` | `/prompts/template` | `{ template, variables? }` | `PromptResponse` |
| `POST` | `/prompts/few-shot` | `{ instruction?, examples: [{input, output}], question }` | `PromptResponse` |
| `POST` | `/prompts/structured` | `{ text }` | `ProductReview` |
| `POST` | `/prompts/chain` | `{ text }` | `ChainPromptResponse` |

`PromptResponse`: `{ renderedPrompt, content }`
`ProductReview`: `{ productName, rating, sentiment, pros: [], cons: [] }`
`ChainPromptResponse`: `{ originalText, keyPoints, finalSummary }`

Same `ApiError` shape and status codes as Module 1 (`400` validation, `502` upstream failure).

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/prompt/PromptService.java`](../../src/main/java/com/rajeshkawali/ai/prompt/PromptService.java) | Port: one method per prompting technique |
| [`ai/prompt/PromptServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/prompt/PromptServiceImpl.java) | All five techniques over the shared `ChatClient` |
| [`controller/PromptController.java`](../../src/main/java/com/rajeshkawali/controller/PromptController.java) | Thin REST layer, OpenAPI-annotated |
| [`dto/prompt/*.java`](../../src/main/java/com/rajeshkawali/dto/prompt) | `RolePromptRequest`, `TemplatePromptRequest`, `FewShotExample`, `FewShotPromptRequest`, `StructuredPromptRequest`, `ProductReview`, `ChainPromptRequest`, `ChainPromptResponse`, `PromptResponse` — all records |

## 6. Tests

- [`ai/prompt/PromptServiceImplTest.java`](../../src/test/java/com/rajeshkawali/ai/prompt/PromptServiceImplTest.java) —
  Mockito tests against a mocked `ChatClient` chain: verifies which `system()`/`messages()`
  calls fire only when optional fields are present, template rendering, few-shot message
  ordering (`ArgumentCaptor`), `entity()` delegation, and that stage 2 of the chain receives
  stage 1's literal output.
- [`controller/PromptControllerTest.java`](../../src/test/java/com/rajeshkawali/controller/PromptControllerTest.java) —
  `@WebMvcTest` slice: response shapes for all five endpoints plus validation failures
  (blank `user`, empty `examples`).

14/14 new tests pass; **28/28 across the whole app** on a clean build (`./mvnw clean test`).

One real bug caught by the tests: the prompt-chaining test initially asserted a raw
`"- point one\n- point two"` substring against the rendered stage-2 prompt and failed —
not because the logic was wrong, but because Spring AI's ST4-based `PromptTemplate`
normalizes embedded newlines in substituted values to the platform line separator
(`\r\n` on Windows). Fixed by asserting on individual lines instead of a `\n`-joined block;
worth knowing if you assert on rendered-template output elsewhere.

## 7. Running it

Same as Module 1 — `./mvnw spring-boot:run` (Claude) or add
`-Dspring-boot.run.profiles=ollama` for a local model. Verified in this environment: all
five endpoints registered correctly in OpenAPI (`/v3/api-docs`), request validation (`400`
on blank `user` / empty `examples`), and clean `502` translation for every endpoint without
a live provider — the full request path up to the outbound model call was exercised for
each of the five techniques.

**Update (during Module 8):** every endpoint here shared Module 1's `ChatClient` bean, which
at the time attached a default memory advisor requiring a conversation id — none of these
prompt-engineering endpoints ever set one, so all five would have crashed with
`IllegalArgumentException: conversationId cannot be null` the first time any of them ran
against a live model. Never caught here since no live model was available in this sandbox at
the time. Fixed in Module 8 (default advisor removed); live-verified afterward:
`POST /api/v1/prompts/roles` against a real Ollama model now returns a real answer. See
[Module 8's README](../module-08-spring-ai-features/README.md#a-real-bug-found-live).

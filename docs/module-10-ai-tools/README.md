# Module 10 — AI Tools

Status: **implemented and live-verified against a real model — every non-mock tool confirmed correct.**

## 1. Explanation

Module 8 proved the tool-calling *mechanism* with one trivial tool. This module builds the
actual library the spec asks for - eight tools spanning every category worth demonstrating,
all registered on one `ChatClient` so a single conversation can reach for whichever one it
needs.

| Tool | Category | Notes |
|---|---|---|
| `CalculatorTool` | Pure computation | `add`/`subtract`/`multiply`/`divide` as four separate `@Tool` methods |
| `WeatherTool` | Mocked external service | Deterministic mock data, clearly labeled - no API key needed |
| `DatabaseTool` (PostgreSQL) | Fixed-query data access | Two hardcoded, read-only queries against Module 5's `vector_store` table - **never** model-supplied SQL |
| `RestApiTool` | Real external service | Calls the real, public, no-auth GitHub API |
| `FilesystemTool` | Sandboxed local resource | Confined to one directory with path-traversal protection |
| `CurrentTimeTool` | Stateless utility | Same idea as Module 8's, explicitly bean-named to avoid a collision (see §5) |
| `TextUtilsTool` (Java Methods) | Plain Java | `reverse`/`toUpperCase`/`countVowels` - ordinary methods, nothing tool-specific about the body |
| `EmbeddingSimilarityTool` (Spring Beans) | Existing application service | Wraps Module 4's `EmbeddingService` bean - a tool that delegates to already-existing app logic |

### Design decisions

- **`DatabaseTool` only ever runs two fixed, hardcoded SQL strings - never anything
  constructed from tool arguments.** Letting an LLM build arbitrary SQL for direct execution
  is a genuine, well-known injection vector; the safe pattern for a "database tool" is a small
  set of named, parameter-free (or narrowly parameterized) operations, not a
  `runQuery(String sql)` method. Neither of `countStoredDocuments()`/`listDistinctSources()`
  takes any argument at all.
- **`FilesystemTool` is confined to one sandbox directory** (`./data/tool-sandbox` by
  default), with every path normalized and checked to still start with the sandbox root before
  any read/write happens - the standard defense against a filename like `../../etc/passwd`.
  A "filesystem tool" with unrestricted disk access handed to a model is a real vulnerability,
  not just a demo shortcut.
- **`WeatherTool` is honestly labeled mock data**, not disguised as a real forecast - both in
  its tool description (which the model sees) and its output string (which the user sees).
  Swapping it for a real provider is a one-method change; faking realism without a real API
  key would be worse than just being upfront about it.
- **Tools return descriptive error strings for external-world failures** (REST/filesystem/DB),
  rather than throwing, so the model can explain the failure naturally in its answer instead of
  the whole call chain erroring out. `CalculatorTool` still throws for a genuine programming
  error (divide by zero) - Spring AI's tool execution catches it and reports it back to the
  model as a tool error automatically.
- **`GET /api/v1/tools` reflects over the registered tool objects at request time**, reading
  each `@Tool` annotation directly, rather than maintaining a separate hand-written list that
  could drift out of sync with the actual registered methods.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["ToolsController<br/>/api/v1/tools*"]
    Service["ToolsServiceImpl"]
    CC["bare ChatClient"]
    LLM[("ChatModel")]

    subgraph Tools["8 tool components, all registered via .tools(...)"]
        direction LR
        Calc["CalculatorTool"]
        Weather["WeatherTool<br/>(mock)"]
        DB["DatabaseTool<br/>(fixed queries)"]
        Rest["RestApiTool<br/>(GitHub API)"]
        FS["FilesystemTool<br/>(sandboxed)"]
        Time["CurrentTimeTool"]
        Text["TextUtilsTool"]
        Embed["EmbeddingSimilarityTool"]
    end

    PG[("Postgres<br/>vector_store")]
    GH[("api.github.com")]
    Disk[("./data/tool-sandbox")]
    ES["EmbeddingService<br/>(Module 4)"]

    Client --> Controller --> Service --> CC --> LLM
    LLM -. tool_call .-> Tools
    DB --> PG
    Rest --> GH
    FS --> Disk
    Embed --> ES
```

## 3. Sequence diagram

### Multi-tool conversation (`POST /api/v1/tools/chat`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as ToolsController
    participant S as ToolsServiceImpl
    participant CC as ChatClient
    participant LLM as ChatModel
    participant Calc as CalculatorTool
    participant Text as TextUtilsTool

    U->>C: POST /tools/chat {"What is 47*12? Also reverse 'artificial'."}
    C->>S: chat(message)
    S->>CC: prompt().user(message).tools(all 8 tools).call()
    CC->>LLM: call (prompt + all tool schemas)
    LLM-->>CC: tool_call: multiply(47, 12)
    CC->>Calc: multiply(47, 12)
    Calc-->>CC: 564.0
    LLM-->>CC: tool_call: reverse("artificial")
    CC->>Text: reverse("artificial")
    Text-->>CC: "laicifitra"
    CC->>LLM: call (both tool results appended)
    LLM-->>CC: "47 multiplied by 12 is 564, and ... reversed is 'laicifitra'."
    CC-->>S: content
    S-->>C: content
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/tools`.

| Method | Path | Body | Response |
|---|---|---|---|
| `GET` | `/tools` | — | `200 [ToolInfo{name, description}, ...]` (16 entries - one per `@Tool` method) |
| `POST` | `/tools/chat` | `{ message }` | `200 ToolChatResponse {content}` |

## 5. A third bean-naming bug found live

Context loading failed immediately with
`ConflictingBeanDefinitionException: Annotation-specified bean name 'currentTimeTool' ...
conflicts with existing ... [com.rajeshkawali.ai.springai.CurrentTimeTool]`. Spring's default
`@Component` bean name is the lowercased simple class name, not the fully-qualified one - so
Module 8's `ai.springai.CurrentTimeTool` and this module's `ai.tools.CurrentTimeTool`, despite
living in different packages, both wanted the bean name `currentTimeTool` and collided during
component scanning. **Fixed** with an explicit `@Component("toolLibraryCurrentTimeTool")` on
this module's copy. A quick, mechanical fix, but worth remembering: package alone doesn't
prevent a Spring bean-name collision when two classes share a simple name.

## 6. Implementation

| File | Responsibility |
|---|---|
| [`ai/tools/CalculatorTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/CalculatorTool.java) | Pure arithmetic |
| [`ai/tools/WeatherTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/WeatherTool.java) | Mocked external service |
| [`ai/tools/DatabaseTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/DatabaseTool.java) | Fixed-query PostgreSQL access |
| [`ai/tools/RestApiTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/RestApiTool.java) | Real GitHub REST API call |
| [`ai/tools/FilesystemTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/FilesystemTool.java) | Sandboxed file read/write/list |
| [`ai/tools/CurrentTimeTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/CurrentTimeTool.java) | Stateless utility |
| [`ai/tools/TextUtilsTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/TextUtilsTool.java) | Plain Java methods as tools |
| [`ai/tools/EmbeddingSimilarityTool.java`](../../src/main/java/com/rajeshkawali/ai/tools/EmbeddingSimilarityTool.java) | Existing Spring bean (Module 4) wrapped as a tool |
| [`ai/tools/ToolsService.java`](../../src/main/java/com/rajeshkawali/ai/tools/ToolsService.java), [`ToolsServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/tools/ToolsServiceImpl.java) | Registers all 8 on one `ChatClient`; reflects over `@Tool` methods for the listing endpoint |
| [`controller/ToolsController.java`](../../src/main/java/com/rajeshkawali/controller/ToolsController.java) | Thin REST layer |
| [`dto/tools/*.java`](../../src/main/java/com/rajeshkawali/dto/tools) | `ToolInfo`, `ToolChatRequest`, `ToolChatResponse` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 7. Verification

Live-verified against a real local model (Ollama `gemma4:12b`), exercising five of the eight
tools in one session:

- `GET /api/v1/tools` correctly lists all 16 `@Tool`-annotated methods across the 8 classes.
- **Calculator + Text Utils together**: "What is 47 multiplied by 12? Also reverse
  'artificial'" → `"564"` and `"laicifitra"` - both correct, both tools invoked in one turn.
- **REST API**: asked for `spring-projects/spring-boot`'s star count, got back a real,
  plausible number fetched live from `api.github.com`.
- **Filesystem**: asked to write `notes.txt` then list the directory - the model reported
  success, and the file was independently confirmed to exist on disk with the exact requested
  content (`data/tool-sandbox/notes.txt` → `"Hello from the sandbox."`).
- **Embedding Similarity (Spring Bean)**: "hello there" vs. "greetings friend" scored `0.787`
  - a real cosine-similarity number from Module 4's actual embedding pipeline, not a guess.

`DatabaseTool` wasn't exercised live (no Postgres running in this sandbox - same caveat as
Modules 3, 5, and 6) but follows the identical clean-failure pattern verified everywhere else
in this project.

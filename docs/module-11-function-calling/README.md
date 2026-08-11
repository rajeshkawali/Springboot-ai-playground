# Module 11 — Function Calling

Status: **implemented and live-verified against a real model.**

## 1. Explanation

Module 10 built a real tool library and proved tools work. This module doesn't build more
tools - it reuses the exact same 8 - and instead makes the four mechanics the spec calls out
**observable** rather than implicit:

| Concept | How it's made visible |
|---|---|
| **Tool Calling** | Same as Module 10, still there |
| **JSON Schema** | `GET /function-calling/schemas` returns the literal JSON schema string Spring AI derived from each Java method - what's actually sent to the model, not a description of it |
| **Automatic Tool Selection** | `POST /function-calling/chat` returns exactly which tool(s) the model chose to call, with what arguments and what result - proof, not a claim |
| **Java Method Mapping** | `ToolCallbacks.from(tools)` performed explicitly, rather than letting `.tools(...)` do it invisibly |

### How tool-invocation recording works

Spring AI's `ChatClient` doesn't expose which tools fired during a call as part of its normal
response - the tool-calling round trip happens internally. To surface it,
[`RecordingToolCallback`](../../src/main/java/com/rajeshkawali/ai/tools/RecordingToolCallback.java)
wraps each real `ToolCallback` (obtained via `ToolCallbacks.from(tools)`) and records
`(toolName, rawJsonArguments, rawJsonResult)` into a request-scoped list before delegating to
the real call. The wrapped callbacks are passed via `.toolCallbacks(...)` instead of
`.tools(...)`, and the recorded list is returned alongside the answer.

### Design decisions

- **No new tools.** The eight from Module 10 are reused unchanged (`CalculatorTool`,
  `WeatherTool`, etc., injected the same way) - this module is entirely about instrumentation
  around the existing tools, not more of them.
- **The recording wrapper is a real `ToolCallback` implementation**, not a mock or a
  post-hoc log scrape - it sits directly in the call path, so what it records is exactly what
  happened, not an inference about what probably happened.
- **`describeSchemas()` calls `ToolCallbacks.from(tools)` directly**, the same lower-level API
  `AiServices`/`ChatClient.tools(...)` use internally to convert annotated objects into
  callbacks - this is the literal Java-method-to-schema mapping step, exposed rather than
  hidden inside the framework.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["FunctionCallingController<br/>/api/v1/function-calling/*"]
    Service["FunctionCallingServiceImpl"]
    TC["ToolCallbacks.from(tools)"]
    Rec["RecordingToolCallback<br/>(wraps each real callback)"]
    CC["ChatClient"]
    LLM[("ChatModel")]

    subgraph Tools["Same 8 tools as Module 10"]
        T["CalculatorTool, WeatherTool, ..."]
    end

    Client --> Controller --> Service
    Service -- "schemas" --> TC -- "ToolDefinition.inputSchema()" --> Service
    Service -- "chat" --> TC --> Rec
    Rec -- "delegates to" --> T
    Service --> CC -- ".toolCallbacks(recording wrappers)" --> LLM
    LLM -. "tool_call" .-> Rec
    Rec -. "records invocation" .-> Service
```

## 3. Sequence diagram

### `POST /api/v1/function-calling/chat`

```mermaid
sequenceDiagram
    actor U as Client
    participant C as FunctionCallingController
    participant S as FunctionCallingServiceImpl
    participant R as RecordingToolCallback (wraps CalculatorTool.add)
    participant CC as ChatClient
    participant LLM as ChatModel

    U->>C: POST /chat {"What is 15 plus 27?"}
    C->>S: chat(message)
    S->>S: wrap all 8 tools' callbacks in RecordingToolCallback
    S->>CC: prompt().user(message).toolCallbacks(wrapped).call()
    CC->>LLM: call (prompt + all tool schemas)
    LLM-->>CC: tool_call: add({"a":15,"b":27})
    CC->>R: call("{\"a\":15,\"b\":27}")
    R->>R: delegate.call(...) -> "42.0"
    R->>R: record ToolInvocation("add", "{\"a\":15,\"b\":27}", "42.0")
    R-->>CC: "42.0"
    CC->>LLM: call (tool result appended)
    LLM-->>CC: "The sum of 15 and 27 is 42."
    CC-->>S: content
    S-->>C: FunctionCallResult{content, [ToolInvocation("add", ...)]}
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/function-calling`.

| Method | Path | Body | Response |
|---|---|---|---|
| `GET` | `/function-calling/schemas` | — | `200 [ToolSchemaInfo{name, description, inputSchema}, ...]` |
| `POST` | `/function-calling/chat` | `{ message }` | `200 FunctionCallResult {content, toolInvocations: [{toolName, arguments, result}]}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/tools/RecordingToolCallback.java`](../../src/main/java/com/rajeshkawali/ai/tools/RecordingToolCallback.java) | Wraps a real `ToolCallback`, recording every invocation |
| [`ai/tools/FunctionCallingService.java`](../../src/main/java/com/rajeshkawali/ai/tools/FunctionCallingService.java), [`FunctionCallingServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/tools/FunctionCallingServiceImpl.java) | Schema introspection + recorded tool-calling chat, reusing Module 10's 8 tool beans |
| [`controller/FunctionCallingController.java`](../../src/main/java/com/rajeshkawali/controller/FunctionCallingController.java) | Thin REST layer |
| [`dto/functioncalling/*.java`](../../src/main/java/com/rajeshkawali/dto/functioncalling) | `ToolSchemaInfo`, `ToolInvocation`, `FunctionCallRequest`, `FunctionCallResult` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Live-verified against a real local model (Ollama `gemma4:12b`):

- `GET /function-calling/schemas` for the `add` tool returned the real derived JSON schema:
  `{"type":"object","properties":{"a":{"type":"number","description":"first addend"},
  "b":{"type":"number","description":"second addend"}},"required":["a","b"],
  "additionalProperties":false}` - parameter names and `@ToolParam` descriptions correctly
  captured, not placeholder text.
- `POST /function-calling/chat` with `"What is 15 plus 27?"` and **all 16 tool methods
  available, none hinted at**: the model automatically selected `add`, called it with
  `{"a":15,"b":27}`, got back `"42.0"`, and answered `"The sum of 15 and 27 is 42."` - the
  full round trip captured and returned in `toolInvocations`, matching exactly what happened.

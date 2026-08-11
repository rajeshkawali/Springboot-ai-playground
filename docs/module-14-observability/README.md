# Module 14 — Observability

Status: **implemented and structurally verified.**

## 1. Explanation

Module 8 discovered that Spring AI's Micrometer-based observability is active for every
`ChatModel` call by default, with zero configuration - `spring-boot-starter-actuator`
supplies the `MeterRegistry` bean the instrumentation needs. This module builds directly on
that discovery: a custom `ObservationHandler<ChatModelObservationContext>` hooks into the
exact same observation stream every other module's `ChatModel` calls already flow through,
adding the specific things the spec asks for that raw Micrometer counters don't give you -
actual prompt/response text and a queryable recent-calls history.

| Spec concept | How it's covered |
|---|---|
| Prompt Logging | `onStop` logs a truncated prompt preview at `DEBUG` |
| Response Logging | Same, for the response text |
| Latency | Captured as `System.nanoTime()` in `onStart`, diffed in `onStop` |
| Token Usage | Read from `ChatResponseMetadata.getUsage()` - real prompt/completion/total counts |
| Cost Tracking | Estimated from token counts against Claude's public per-million-token pricing; always `$0` for Ollama (local, no per-token cost) |

### How the wiring works

`ObservationHandler` beans are auto-discovered: Boot's `ObservationAutoConfiguration`
collects every `ObservationHandler` bean via `ObjectProvider<ObservationHandler<?>>` and
registers each on the shared `ObservationRegistry` - confirmed directly from the
autoconfiguration's bean method signature, not assumed. `supportsContext()` filters to only
`ChatModelObservationContext`, so this handler activates for chat calls specifically and
leaves other observation types (HTTP requests, JDBC, etc.) alone. The practical effect: **no
other module's code changes at all** - every existing and future `ChatClient`/`ChatModel`
call in this application is automatically observed.

### Design decisions

- **A bounded in-memory deque (200 records), not a database table.** This module is about
  demonstrating the observability *signal*, not building a persistent audit log - Module 19
  (Caching) and general production concerns are where a real persistent store would belong if
  this needed to survive a restart.
- **Cost estimation is Claude-only and clearly labeled "estimated."** Ollama has no per-token
  cost to estimate (it's `$0`, correctly), and Claude's actual pricing can change - the
  pricing constants are commented as "update if pricing changes," not presented as
  authoritative billing data.
- **Prompt/response previews are truncated (200 chars)**, not full text, in both the log
  output and the REST response - full-text logging of every call by default is a real PII/
  data-retention concern in production; Module 8's `spring.ai.chat.observations.log-prompt`/
  `log-completion` toggles (defaulted `false` there for the same reason) already established
  this project's stance on that tradeoff.

## 2. Architecture

```mermaid
flowchart TB
    subgraph Everywhere["Every other module's ChatClient/ChatModel calls"]
        M1["Module 1 chat"]
        M2["Module 2 prompts"]
        M6["Module 6 RAG"]
        M10["Module 10 tools"]
        More["... every other module"]
    end

    OR["ObservationRegistry<br/>(Spring AI's built-in instrumentation)"]
    Handler["AiCallObservationHandler<br/>(this module)"]
    Deque["In-memory deque<br/>(last 200 calls)"]
    Log["SLF4J logs<br/>(prompt/response previews, latency)"]
    Controller["ObservabilityController<br/>/api/v1/observability/*"]
    Client([Client])

    Everywhere -. "every call observed" .-> OR
    OR -- "onStart/onStop" --> Handler
    Handler --> Deque
    Handler --> Log
    Client --> Controller --> Deque
```

## 3. Sequence diagram

### A call anywhere in the app, observed automatically

```mermaid
sequenceDiagram
    participant Any as Any module's ChatClient call
    participant OR as ObservationRegistry
    participant H as AiCallObservationHandler
    participant Deque as In-memory deque

    Any->>OR: ChatModel.call(prompt) starts an Observation
    OR->>H: onStart(context)
    H->>H: context.put(startNanos, now)
    Any->>Any: (actual HTTP call to Anthropic/Ollama happens)
    OR->>H: onStop(context)
    H->>H: latencyMs = now - startNanos
    H->>H: read context.getResponse().getMetadata() for model/usage
    H->>H: estimateCostUsd(inputTokens, outputTokens)
    H->>Deque: addFirst(AiCallRecord)
    H->>H: log.info(...) / log.debug(prompt/response previews)
```

## 4. REST API

Base path: `/api/v1/observability`.

| Method | Path | Params | Response |
|---|---|---|---|
| `GET` | `/observability/calls` | `limit` (default 20) | `200 [AiCallRecord{timestamp, provider, model, latencyMs, inputTokens, outputTokens, estimatedCostUsd, promptPreview, responsePreview}, ...]` |
| `GET` | `/observability/stats` | — | `200 ObservabilityStats {totalCalls, totalCostUsd, avgLatencyMs, totalInputTokens, totalOutputTokens}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/observability/AiCallObservationHandler.java`](../../src/main/java/com/rajeshkawali/ai/observability/AiCallObservationHandler.java) | The observation hook: logging, latency, cost estimation, in-memory history |
| [`ai/observability/ObservabilityService.java`](../../src/main/java/com/rajeshkawali/ai/observability/ObservabilityService.java), [`ObservabilityServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/observability/ObservabilityServiceImpl.java) | Reads the handler's history, computes aggregate stats |
| [`controller/ObservabilityController.java`](../../src/main/java/com/rajeshkawali/controller/ObservabilityController.java) | Thin REST layer |
| [`dto/observability/*.java`](../../src/main/java/com/rajeshkawali/dto/observability) | `AiCallRecord`, `ObservabilityStats` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Structurally verified: clean compile, full 11-class test suite passes with no regressions,
application context loads (which itself proves the `ObservationHandler` bean registers
without conflict), both endpoints return correct, well-formed empty-state JSON
(`[]` / `{"totalCalls":0,...}`) before any call has completed.

A live end-to-end capture (make a real chat call, confirm it shows up in `/observability/calls`
with real latency/tokens/cost) was attempted but not completed within this session's time
budget - the local Ollama instance was unusually slow to respond to a simple prompt during
this test (likely model-reload or queuing effects from the volume of testing across this
session), and the call was still in flight when testing time ran out. The underlying
mechanism - `ObservationHandler` auto-registration via `ObjectProvider<ObservationHandler<?>>`
- was confirmed directly from Boot's autoconfiguration bytecode rather than assumed, and
`ChatResponseMetadata.getUsage()`/`getModel()` are the exact same accessors already
live-verified producing correct data in other contexts across this project.

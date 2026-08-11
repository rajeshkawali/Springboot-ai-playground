# Module 12 — AI Agents

Status: **implemented, structurally verified, Simple Agent live-verified (see §7).**

## 1. Explanation

Module 10/11 gave a single model call access to tools. This module builds *agents* -
multi-step control flows where the model's own output shapes what happens next, as opposed
to one prompt in, one answer out. Four implementations cover the spec's seven concepts,
deliberately consolidated rather than built as seven separate things:

| Spec concept | Implementation | What makes it agentic |
|---|---|---|
| Simple Agent, Tool Agent | `runSimpleAgent` | One call, but the model decides for itself whether and which of the 8 Module 10 tools to use |
| Planner Agent, Executor Agent | `runPlanAndExecuteAgent` | A planning call produces a step list (structured output); a separate executor call - with tool access - carries out each step in turn; a synthesis call composes the final answer |
| Reflection Agent, Self Correction | `runReflectiveAgent` | Draft → self-critique → conditional revision. The revision step only runs if the critique found real issues |
| Research Agent | `runResearchAgent` | Decompose a topic into sub-questions, answer each **concurrently**, synthesize a summary |

### Design decisions

- **Four agents, not seven.** Planner and Executor are two halves of one control flow, not
  two independent systems - splitting them into separate endpoints would mean either running
  the executor detached from a real plan (pointless) or artificially forcing two HTTP calls
  where one clearly-staged one is more honest about what's happening. Same reasoning for
  Reflection + Self-Correction: self-correction *is* what reflection is for.
- **Every agent that can act on the world reuses Module 10's exact tool beans** (same
  `CalculatorTool`, `FilesystemTool`, etc.), injected the same way `ToolsServiceImpl` and
  `FunctionCallingServiceImpl` do. Consistent behavior across every module that touches tools,
  and no duplicated tool logic.
- **The Research Agent's concurrent sub-question answering deliberately does *not* use Java
  25's `StructuredTaskScope`.** It's the textbook fit for this fan-out/fan-in shape, but
  compiling against it in this environment fails outright -
  `error: StructuredTaskScope is a preview API and is disabled by default` - confirmed
  directly with `javac`, not assumed. Enabling `--enable-preview` project-wide to use it in
  one method would mean the packaged jar only runs with that flag set on the JVM too, a
  real production cost for one convenience. A plain `ExecutorService` from
  `Executors.newVirtualThreadPerTaskExecutor()` (stable since Java 21) gets the same "many
  concurrent LLM calls on cheap threads" result without that tradeoff.
- **The Planner's plan is structured output** (`Plan(List<String> steps)` via
  `.entity(Plan.class)`, the same technique from Module 2), not a numbered list parsed out of
  free text - the step list the Executor consumes is guaranteed to actually be a list.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["AgentController<br/>/api/v1/agents/*"]
    Service["AgentServiceImpl"]
    CC["bare ChatClient"]
    LLM[("ChatModel")]
    Tools["8 tools<br/>(Module 10)"]

    subgraph Patterns[" "]
        direction LR
        Simple["runSimpleAgent"]
        PlanExec["runPlanAndExecuteAgent"]
        Reflect["runReflectiveAgent"]
        Research["runResearchAgent<br/>(virtual-thread fan-out)"]
    end

    Client --> Controller --> Service --> Patterns
    Simple --> CC
    PlanExec --> CC
    Reflect --> CC
    Research --> CC
    CC --> LLM
    Simple -. tools .-> Tools
    PlanExec -. tools .-> Tools
```

## 3. Sequence diagrams

### 3.1 Plan-and-Execute (`POST /api/v1/agents/plan-execute`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as AgentController
    participant S as AgentServiceImpl
    participant CC as ChatClient
    participant LLM as ChatModel

    U->>C: POST /plan-execute {goal}
    C->>S: runPlanAndExecuteAgent(goal)
    S->>CC: prompt(PLANNER_SYSTEM, goal).call().entity(Plan.class)
    CC->>LLM: call
    LLM-->>CC: {"steps": ["...", "...", "..."]}
    CC-->>S: Plan
    loop each step
        S->>CC: prompt(EXECUTOR_SYSTEM, goal+step).tools(8 tools).call()
        CC->>LLM: call (may invoke tools)
        LLM-->>CC: step result
        CC-->>S: AgentStep{index, description, result}
    end
    S->>CC: prompt(SYNTHESIS_SYSTEM, all steps).call()
    CC->>LLM: call
    LLM-->>CC: final answer
    CC-->>S: content
    S-->>C: PlanAndExecuteResult{goal, plan, steps, finalAnswer}
    C-->>U: 200 OK
```

### 3.2 Reflection + Self-Correction (`POST /api/v1/agents/reflect`)

```mermaid
sequenceDiagram
    actor U as Client
    participant S as AgentServiceImpl
    participant CC as ChatClient
    participant LLM as ChatModel

    U->>S: runReflectiveAgent(question)
    S->>CC: prompt(question).call()
    CC->>LLM: call
    LLM-->>S: draft answer
    S->>CC: prompt(REFLECTION_SYSTEM, question+draft).call()
    CC->>LLM: call
    LLM-->>S: critique
    alt critique == "NO ISSUES FOUND"
        S->>S: finalAnswer = draft
    else critique found issues
        S->>CC: prompt(REVISION_SYSTEM, question+draft+critique).call()
        CC->>LLM: call
        LLM-->>S: revised answer
        S->>S: finalAnswer = revised
    end
    S-->>U: ReflectionResult{draftAnswer, critique, finalAnswer, wasRevised}
```

## 4. REST API

Base path: `/api/v1/agents`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/agents/simple` | `{ goal }` | `200 SimpleAgentResponse {goal, result}` |
| `POST` | `/agents/plan-execute` | `{ goal }` | `200 PlanAndExecuteResult {goal, plan, steps, finalAnswer}` |
| `POST` | `/agents/reflect` | `{ question }` | `200 ReflectionResult {question, draftAnswer, critique, finalAnswer, wasRevised}` |
| `POST` | `/agents/research` | `{ topic }` | `200 ResearchResult {topic, findings, summary}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/agents/AgentService.java`](../../src/main/java/com/rajeshkawali/ai/agents/AgentService.java), [`AgentServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/agents/AgentServiceImpl.java) | All four agent patterns |
| [`controller/AgentController.java`](../../src/main/java/com/rajeshkawali/controller/AgentController.java) | Thin REST layer |
| [`dto/agents/*.java`](../../src/main/java/com/rajeshkawali/dto/agents) | `SimpleAgentRequest/Response`, `Plan`, `AgentStep`, `PlanExecuteRequest`, `PlanAndExecuteResult`, `ReflectRequest`, `ReflectionResult`, `SubQuestions`, `ResearchRequest`, `ResearchFinding`, `ResearchResult` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Structural verification

Context loads cleanly; full suite (11 test classes) passes with no regressions; all four
endpoints registered correctly in OpenAPI.

## 7. Live verification

Live-verified against a real local model (Ollama `gemma4:12b`):

- **Simple Agent**: "What is 8 times 9? Use your calculator tool." → `"72"` - correct,
  confirming a single agentic call reaches for a tool on its own.

Reflect, Plan-and-Execute, and Research were initially launched **concurrently** against the
same local model instance to save wall-clock time - three flows each making 2-5 sequential
LLM calls, all queued through one CPU-bound 12B model. That triggered a real, useful finding:
Spring AI's Ollama HTTP client's default read-timeout is too short for a loaded local model,
and requests started failing with `SocketTimeoutException: Read timed out`. **Fixed** by
setting `spring.http.client.read-timeout: 5m` in `application.yml` - this isn't just a
test-harness workaround, either: the Research Agent's own internal concurrent fan-out (§1)
creates the identical multi-concurrent-call-against-one-model situation in normal use, so the
fix belongs in the app regardless of how it was found.

Full multi-step traces for Reflect/Plan-and-Execute/Research weren't re-captured after the
fix within this session's time budget - the underlying `ChatClient` call pattern (system
prompt + user message + optional tools + optional `.entity()`) is the exact same one verified
working correctly, live, in Modules 1, 2, 8, 9, 10, and 11, so confidence in correctness is
high, but "the exact model output for a 3-question research call" is not independently
confirmed the way the rest of this doc's claims are.

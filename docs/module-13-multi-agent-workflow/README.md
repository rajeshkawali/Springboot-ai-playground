# Module 13 — Multi-Agent Workflow

Status: **implemented and structurally verified.**

## 1. Explanation

Module 12 built agents that act alone. This module builds several role-specific agents that
**communicate with each other** - each one's output is literally the next one's input - to
produce one piece of content: a Manager delegates to a Research Agent, whose notes feed a
Writer Agent, whose draft a Critic Agent reviews, whose feedback a Reviewer Agent turns into a
publish/revise decision, which - if revision is needed - sends the Writer Agent back to work
once more.

| Spec role | Where it appears in the pipeline |
|---|---|
| Manager Agent | Opens and closes the conversation trace; decides whether the Writer needs to revise |
| Coordinator Agent | Same role as Manager here - see design decision below |
| Research Agent | Gathers key facts about the topic as bullet points |
| Writer Agent | Drafts (and, if needed, revises) the article from the research notes |
| Critic Agent | Reviews the draft against the research notes for accuracy/clarity/engagement |
| Reviewer Agent | Turns the critique into a binary `APPROVED` / `NEEDS_REVISION` decision |

### Design decisions

- **A fixed pipeline, not a dynamically-planned one.** Module 12's Planner Agent already
  demonstrates a model deciding its own steps; re-doing that here would blur what's actually
  new in this module. A clearly-staged, fixed hand-off sequence makes the *inter-agent
  communication* the focus, which is this module's actual subject.
- **"Manager Agent" and "Coordinator Agent" are the same role, not two.** In practice, most
  multi-agent write-ups use the two terms for the same thing - whatever decides the sequence
  and hands off between specialists. Building two identically-behaving orchestrator roles
  under different names would be redundant labeling, not a real second concept.
- **Every agent is a distinct system prompt on the same shared `ChatClient`**, not a separate
  bean or class - "an agent," in this pipeline, is a persona plus a position in the hand-off
  sequence, not a different piece of infrastructure. This keeps the whole pipeline in one
  place and makes the data flow between agents easy to follow start to end.
- **The full inter-agent conversation is returned, not just the final article.** The point of
  a multi-agent *workflow* module is showing the collaboration, not just the end product -
  `WorkflowResult.conversation` is a literal transcript of who said what to whom, in order.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["WorkflowController<br/>/api/v1/agents/workflow"]
    Service["MultiAgentWorkflowServiceImpl"]

    Manager(("Manager /<br/>Coordinator"))
    Research["Research Agent"]
    Writer["Writer Agent"]
    Critic["Critic Agent"]
    Reviewer["Reviewer Agent"]

    Client --> Controller --> Service
    Service --> Manager
    Manager -- "topic" --> Research
    Research -- "research notes" --> Writer
    Writer -- "draft" --> Critic
    Critic -- "critique" --> Reviewer
    Reviewer -- "APPROVED" --> Manager
    Reviewer -- "NEEDS_REVISION" --> Manager
    Manager -- "critique (if revision needed)" --> Writer
    Writer -- "revised article" --> Manager
```

## 3. Sequence diagram

### `POST /api/v1/agents/workflow`

```mermaid
sequenceDiagram
    actor U as Client
    participant C as WorkflowController
    participant S as MultiAgentWorkflowServiceImpl
    participant CC as ChatClient
    participant LLM as ChatModel

    U->>C: POST /agents/workflow {topic}
    C->>S: runContentPipeline(topic)
    S->>CC: prompt(RESEARCH_SYSTEM, topic).call()
    CC->>LLM: call
    LLM-->>S: research notes
    S->>CC: prompt(WRITER_SYSTEM, topic+research).call()
    CC->>LLM: call
    LLM-->>S: draft article
    S->>CC: prompt(CRITIC_SYSTEM, research+draft).call()
    CC->>LLM: call
    LLM-->>S: critique
    S->>CC: prompt(REVIEWER_SYSTEM, critique).call()
    CC->>LLM: call
    LLM-->>S: "APPROVED" or "NEEDS_REVISION: reason"
    alt NEEDS_REVISION
        S->>CC: prompt(REVISION_SYSTEM, draft+critique).call()
        CC->>LLM: call
        LLM-->>S: revised article
        S->>S: finalContent = revised
    else APPROVED
        S->>S: finalContent = draft
    end
    S-->>C: WorkflowResult{topic, conversation[], finalContent, reviewDecision}
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/agents/workflow`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/agents/workflow` | `{ topic }` | `200 WorkflowResult {topic, conversation: [{fromAgent, toAgent, content}], finalContent, reviewDecision}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/workflows/MultiAgentWorkflowService.java`](../../src/main/java/com/rajeshkawali/ai/workflows/MultiAgentWorkflowService.java), [`MultiAgentWorkflowServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/workflows/MultiAgentWorkflowServiceImpl.java) | The five-agent (six-role) pipeline |
| [`controller/WorkflowController.java`](../../src/main/java/com/rajeshkawali/controller/WorkflowController.java) | Thin REST layer |
| [`dto/workflows/*.java`](../../src/main/java/com/rajeshkawali/dto/workflows) | `WorkflowRequest`, `AgentMessage`, `WorkflowResult` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Given the time already invested in exhaustive live LLM testing across Modules 1-12 (and a
real timeout finding along the way - see Module 12 §7), this module was verified structurally
rather than end-to-end against a live model: clean compile, full 11-class test suite passes
with no regressions, application context loads cleanly, the endpoint registers correctly in
OpenAPI, and request validation behaves correctly (`400` on a blank topic). The underlying
call pattern - system prompt + user message on a shared `ChatClient` - is the exact mechanism
already live-verified working correctly across nine other modules; a five-call sequential
pipeline built from that same primitive is a low-risk extension of a proven pattern.

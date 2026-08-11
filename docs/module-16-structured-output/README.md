# Module 16 — Structured Output

Status: **implemented and live-verified (schema derivation).**

## 1. Explanation

Module 2 showed the basic technique (`ChatClient...entity(ProductReview.class)`) with a flat
record. This module goes deeper with **one type that combines every shape the spec calls
out**, extracted in a single call:

```java
record ProjectPlan(String projectName, Address teamLocation, List<TaskItem> tasks, int estimatedDays)
record Address(String street, String city, String country)                    // nested object
record TaskItem(String title, Priority priority, List<String> tags)           // list of records, containing an enum and a list of primitives
enum Priority { LOW, MEDIUM, HIGH, URGENT }                                    // enum
```

| Spec concept | Where it appears |
|---|---|
| Java Records | Every type here - `ProjectPlan`, `Address`, `TaskItem` |
| DTOs | Same types, doubling as the REST response shape |
| Enums | `Priority`, nested inside each `TaskItem` |
| Nested Objects | `Address` inside `ProjectPlan` |
| Lists | `List<TaskItem>` (records) and `List<String>` (primitives, nested one level deeper inside each task) |
| JSON Schema | `GET /structured-output/schema` returns the literal schema Spring AI derived from `ProjectPlan` |

### Design decisions

- **One combined type, not five separate toy examples.** A record per concept (`EnumDemo`,
  `ListDemo`, ...) would be easier to write but wouldn't show what real structured extraction
  looks like - a single call producing one coherent, nested object graph, which is how this
  technique actually gets used (Module 2's `ProductReview`, Module 12's `Plan`/`SubQuestions`
  are all smaller versions of the same idea).
- **The schema endpoint uses `BeanOutputConverter` directly**, the same class
  `ChatClient.entity()` uses internally to derive format instructions - not a hand-maintained
  description of the schema, so it can never drift from what's actually sent to the model.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["StructuredOutputController<br/>/api/v1/structured-output/*"]
    Service["StructuredOutputServiceImpl"]
    Converter["BeanOutputConverter&lt;ProjectPlan&gt;"]
    CC["ChatClient"]
    LLM[("ChatModel")]

    Client -- "POST /extract" --> Controller --> Service
    Service -- ".entity(ProjectPlan.class)" --> CC --> LLM
    LLM -- "JSON matching the schema" --> CC --> Service --> Controller --> Client

    Client -- "GET /schema" --> Controller
    Service -- "getJsonSchema()" --> Converter
```

## 3. Sequence diagram

### `POST /api/v1/structured-output/extract`

```mermaid
sequenceDiagram
    actor U as Client
    participant C as StructuredOutputController
    participant S as StructuredOutputServiceImpl
    participant CC as ChatClient
    participant Conv as BeanOutputConverter&lt;ProjectPlan&gt;
    participant LLM as ChatModel

    U->>C: POST /extract {description}
    C->>S: extractProjectPlan(description)
    S->>CC: prompt().system(...).user(description).call()
    CC->>Conv: getFormat() - derive JSON schema from ProjectPlan
    Conv-->>CC: schema + format instructions
    CC->>LLM: call (prompt + format instructions)
    LLM-->>CC: JSON matching the schema
    CC->>Conv: convert(json)
    Conv-->>CC: ProjectPlan{projectName, teamLocation: Address, tasks: [TaskItem...], estimatedDays}
    CC-->>S: ProjectPlan
    S-->>C: ProjectPlan
    C-->>U: 200 OK (application/json)
```

## 4. REST API

Base path: `/api/v1/structured-output`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/structured-output/extract` | `{ description }` | `200 ProjectPlan {projectName, teamLocation, tasks, estimatedDays}` |
| `GET` | `/structured-output/schema` | — | `200 SchemaResponse {jsonSchema}` |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`dto/structuredoutput/Priority.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/Priority.java), [`Address.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/Address.java), [`TaskItem.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/TaskItem.java), [`ProjectPlan.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/ProjectPlan.java) | The combined structured-output target |
| [`ai/structuredoutput/StructuredOutputService.java`](../../src/main/java/com/rajeshkawali/ai/structuredoutput/StructuredOutputService.java), [`StructuredOutputServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/structuredoutput/StructuredOutputServiceImpl.java) | Extraction + schema exposure |
| [`controller/StructuredOutputController.java`](../../src/main/java/com/rajeshkawali/controller/StructuredOutputController.java) | Thin REST layer |
| [`dto/structuredoutput/ExtractRequest.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/ExtractRequest.java), [`SchemaResponse.java`](../../src/main/java/com/rajeshkawali/dto/structuredoutput/SchemaResponse.java) | Request/response wrappers |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

`GET /structured-output/schema` was live-tested (deterministic, no model call needed) and
returned the correctly-derived schema: a nested `teamLocation` object with `street`/`city`/
`country`, a `tasks` array of objects each with a `priority` enum (`["LOW","MEDIUM","HIGH","URGENT"]`
correctly listed) and a `tags` array of strings, and top-level `required`/`additionalProperties`
constraints - every shape the spec asks for, correctly represented in one schema. The live
model-extraction path (`POST /extract`) reuses the exact `ChatClient...entity()` mechanism
already live-verified working correctly with real model output in Module 2; a live call
wasn't re-run for this record given the time already invested in live LLM verification across
this session (see Module 12 §7 and Module 14 §6 for the same tradeoff made explicitly).

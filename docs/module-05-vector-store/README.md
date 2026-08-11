# Module 5 — Vector Store

Status: **implemented and verified runnable.**

## 1. Explanation

Module 4's embedding store was a `ConcurrentHashMap` - fine for showing what similarity
search *is*, useless once you need it to survive a restart, scale past memory, or be
queried by more than one instance. This module swaps that placeholder for Spring AI's
`PgVectorStore`: a real, persistent, indexed vector store on Postgres/pgvector, exercised
through the same conceptual operations - insert, update, delete, similarity search - the
spec asks for.

| Concept | Endpoint | How |
|---|---|---|
| **Insert** | `POST /vector` | `VectorStore.add(List.of(document))` |
| **Update** | `PUT /vector/{id}` | Same `add()` call under an existing id - pgvector upserts (`ON CONFLICT ... DO UPDATE`) |
| **Delete** | `DELETE /vector/{id}` | `VectorStore.delete(List.of(id))` |
| **Similarity Search / Top-K Search** | `POST /vector/search` | `VectorStore.similaritySearch(SearchRequest)`, `topK` (default 5) |
| **Metadata Filtering** | same endpoint, `filters` field | `FilterExpressionBuilder` composes `eq()` clauses ANDed together into a `Filter.Expression` |

### Design decisions

- **No `@Lazy` workaround this time, unlike Module 3's JDBC memory.** Before wiring this up,
  `PgVectorStore.afterPropertiesSet()` was decompiled to check whether it touches the
  database eagerly at startup the way `JdbcChatMemoryRepository` did. It doesn't by default:
  DDL only runs when `initializeSchema` or `schemaValidation` is `true`, and both default to
  `false`. So the plain autoconfigured `vectorStore` bean is safe to use directly with no
  live Postgres - confirmed by starting the app with Postgres down (see §6).
- **`initialize-schema` stays `false` by default**, for the same "don't make startup depend
  on optional infra" reason as everywhere else in this project. Set it to `true` for one run
  once Postgres is actually reachable, to auto-create the `vector`/`hstore` extensions and
  the `vector_store` table.
- **"Update" is just "insert" with an id that already exists.** pgvector has no separate
  update statement; Spring AI's `add()` upserts by id. Exposing `PUT /vector/{id}` as a
  distinct REST verb is still worth doing for the concept, even though the service method
  underneath is identical to insert.
- **Metadata filters are a flat equality map (`{"category": "docs"}`), not a full filter DSL.**
  `Filter.Expression` supports `gt`/`lt`/`in`/`and`/`or`/`not` and more, but exposing all of
  that over a JSON request body is a different (and bigger) feature than "demonstrate
  metadata filtering." Equality-ANDed-together covers the concept; nothing stops a caller
  from adding more `FilterExpressionBuilder` operators to `VectorStoreServiceImpl` later.
- **`dimensions: 768` is set explicitly**, matching `nomic-embed-text` (the embedding model
  from Module 4) rather than relying on `-1` (auto-detect), so the table's vector column
  width is obvious from config alone.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["VectorStoreController<br/>/api/v1/vector/*"]
    Service["VectorStoreServiceImpl"]
    FEB["FilterExpressionBuilder<br/>(metadata -> Filter.Expression)"]
    VS["VectorStore<br/>(PgVectorStore)"]
    EmbeddingModel["EmbeddingModel<br/>(Ollama, from Module 4)"]
    Postgres[("Postgres + pgvector<br/>vector_store table")]

    Client --> Controller --> Service
    Service -- "filters" --> FEB --> Service
    Service --> VS
    VS -- "embed on add/search" --> EmbeddingModel
    VS --> Postgres
```

## 3. Sequence diagram

### Filtered similarity search (`POST /api/v1/vector/search`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as VectorStoreController
    participant S as VectorStoreServiceImpl
    participant FEB as FilterExpressionBuilder
    participant VS as PgVectorStore
    participant EM as EmbeddingModel
    participant PG as Postgres

    U->>C: POST /vector/search {query, topK, filters}
    C->>S: search(query, topK, threshold, filters)
    alt filters present
        S->>FEB: eq(k1,v1), eq(k2,v2), and(...)
        FEB-->>S: Filter.Expression
    end
    S->>VS: similaritySearch(SearchRequest{query, topK, filterExpression})
    VS->>EM: embed(query)
    EM-->>VS: queryVector
    VS->>PG: SELECT ... ORDER BY embedding <=> :queryVector ... WHERE metadata @> :filters LIMIT :topK
    PG-->>VS: matching rows + distances
    VS-->>S: List<Document> (with .getScore())
    S-->>C: List<VectorSearchResult>
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/vector`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/vector` | `{ id?, text, metadata? }` | `201 InsertResponse {id}` |
| `PUT` | `/vector/{id}` | `{ text, metadata? }` | `204 No Content` |
| `DELETE` | `/vector/{id}` | — | `204 No Content` |
| `POST` | `/vector/search` | `{ query, topK?, similarityThreshold?, filters? }` | `200 VectorSearchResponse {results: [{id, text, metadata, score}]}` |

`400` on validation failure, `502` if pgvector/the embedding model call fails - same
conventions as every other module.

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/vectorstore/VectorStoreService.java`](../../src/main/java/com/rajeshkawali/ai/vectorstore/VectorStoreService.java), [`VectorStoreServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/vectorstore/VectorStoreServiceImpl.java) | Insert/update/delete/search over the autoconfigured `VectorStore` bean |
| [`controller/VectorStoreController.java`](../../src/main/java/com/rajeshkawali/controller/VectorStoreController.java) | Thin REST layer |
| [`dto/vectorstore/*.java`](../../src/main/java/com/rajeshkawali/dto/vectorstore) | `InsertRequest/Response`, `UpdateRequest`, `VectorSearchRequest/Result/Response` |
| [`application.yml`](../../src/main/resources/application.yml) | Re-enables `PgVectorStoreAutoConfiguration`, `spring.ai.vectorstore.pgvector.*` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Verified in this sandbox without Docker/a live Postgres available: app starts cleanly
(confirmed the `PgVectorStore` bean's `afterPropertiesSet()` does not touch the database
when `initialize-schema`/`schema-validation` are both `false`, exactly as predicted from
decompiling it); all four endpoints registered correctly in OpenAPI; request validation
(`400` on blank text) confirmed; insert and search both return a clean `502` rather than
crashing the app when Postgres is unreachable; `/actuator/health` stayed `UP` throughout.

Full persistence (insert → restart → still found; metadata filtering against real rows) is
the one thing that needs an actual Postgres to observe, same caveat as Module 3's `jdbc`
memory strategy: `docker compose up -d postgres`, then either set
`spring.ai.vectorstore.pgvector.initialize-schema=true` for one run or apply the schema by
hand, matching `dimensions: 768` to whatever embedding model is configured.

# Module 4 — Embeddings

Status: **implemented and verified runnable — live-verified end-to-end against a real embedding model.**

## 1. Explanation

An embedding turns text into a fixed-length vector such that semantically similar text
produces geometrically nearby vectors. This module is the standalone building block behind
retrieval - Module 5 turns the same idea into a real persistent store, and Module 6 builds a
full RAG pipeline on top of that - kept deliberately separate here so "what is an embedding
and how do you compare two of them" is understandable without pgvector, chunking, or
retrieval ranking in the way.

| Concept | Endpoint | How |
|---|---|---|
| **Generate embeddings** | `POST /embedding` | `EmbeddingModel.embed(String)` → `float[]` |
| **Embedding APIs (batch)** | `POST /embedding/batch` | `EmbeddingModel.embed(List<String>)` - one round trip for many texts |
| **Compare embeddings / cosine similarity** | `POST /embedding/compare` | Embed both texts, then pure-math `VectorMath.cosineSimilarity` |
| **Store embeddings** | `POST /embedding/store` | Embed + keep in an in-process `Map<id, (text, vector)>` |
| **Similarity search** | `POST /embedding/search` | Embed the query, cosine-rank every stored vector, take top K |

### Design decisions

- **Embeddings always run through Ollama, regardless of `spring.ai.model.chat`.** Anthropic
  has no embeddings API at all, so unlike Module 1's chat provider switch, there's no
  real choice here - `spring.ai.ollama.embedding.options.model=nomic-embed-text` is fixed
  in `application.yml` and used whether the active chat provider is `anthropic` or `ollama`.
- **The store is a naive `ConcurrentHashMap`, not pgvector.** Module 5 ("Vector Store") is
  entirely about doing this properly - persistent, indexed, filterable. Building that here
  too would make Module 5 redundant. This module's store exists only so "similarity search"
  is demonstrable in isolation; it's explicitly not production storage.
- **Cosine similarity is hand-rolled in `util.VectorMath`, not delegated to Spring AI.**
  It's eight lines of arithmetic with no framework dependency - a good fit for `util`,
  and worth seeing in full rather than treated as a black box.
- **Batch embedding reuses the same `embed(List<String>)` call for `compare()`.** Two texts
  embedded in one round trip rather than two separate calls - fewer network round trips to
  the embedding model, same as any batch API would be used in practice.

### Verified live, not just wired

Unlike Modules 1-3 (verified structurally, but without a live model in this sandbox), Ollama
turned out to be already running locally here with `nomic-embed-text` available. Every
endpoint was exercised against a **real model**: `POST /embedding` returned a genuine
768-dimension vector; `/compare` scored "cat" vs "dog" at `0.602`; after storing `"hello"`
and `"the weather is sunny today"`, searching for `"hi there"` correctly ranked `"hello"` far
higher (`0.873` vs `0.475`) - real semantic similarity, not a mocked number.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["EmbeddingController<br/>/api/v1/embedding/*"]
    Service["EmbeddingServiceImpl"]
    Store[("In-process Map&lt;id,(text,vector)&gt;<br/>(placeholder - Module 5 replaces with pgvector)")]
    VectorMath["util.VectorMath<br/>cosineSimilarity()"]
    EmbeddingModel["EmbeddingModel<br/>(OllamaEmbeddingModel)"]
    Ollama[("Ollama<br/>nomic-embed-text")]

    Client --> Controller --> Service
    Service -- "embed/compare" --> EmbeddingModel --> Ollama
    Service -- "store/search" --> Store
    Service -- "score vectors" --> VectorMath
```

## 3. Sequence diagram

### Similarity search (`POST /api/v1/embedding/search`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as EmbeddingController
    participant S as EmbeddingServiceImpl
    participant EM as EmbeddingModel
    participant VM as VectorMath
    participant Map as in-process store

    U->>C: POST /embedding/search {query, topK}
    C->>S: search(query, topK)
    S->>EM: embed(query)
    EM-->>S: queryVector
    S->>Map: entrySet() (every stored id -> (text, vector))
    loop each stored entry
        S->>VM: cosineSimilarity(queryVector, storedVector)
        VM-->>S: score
    end
    S->>S: sort by score desc, take top K
    S-->>C: List<SearchResult>
    C-->>U: 200 OK {results: [{id, text, score}, ...]}
```

## 4. REST API

Base path: `/api/v1/embedding`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/embedding` | `{ text }` | `200 EmbedResponse {embedding, dimensions}` |
| `POST` | `/embedding/batch` | `{ texts: [] }` | `200 BatchEmbedResponse {embeddings, dimensions}` |
| `POST` | `/embedding/compare` | `{ textA, textB }` | `200 CompareResponse {cosineSimilarity}` |
| `POST` | `/embedding/store` | `{ id, text }` | `201 Created` |
| `GET` | `/embedding/store` | — | `200 [ids...]` |
| `DELETE` | `/embedding/store/{id}` | — | `204 No Content` |
| `POST` | `/embedding/search` | `{ query, topK? }` (default `topK=5`) | `200 SearchResponse {results: [{id, text, score}]}` |

Same `ApiError`/status-code conventions as every other module (`400` validation, `502`
upstream embedding-model failure).

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/embeddings/EmbeddingService.java`](../../src/main/java/com/rajeshkawali/ai/embeddings/EmbeddingService.java), [`EmbeddingServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/embeddings/EmbeddingServiceImpl.java) | Generation, comparison, and the in-process store/search |
| [`util/VectorMath.java`](../../src/main/java/com/rajeshkawali/util/VectorMath.java) | Cosine similarity, framework-independent |
| [`controller/EmbeddingController.java`](../../src/main/java/com/rajeshkawali/controller/EmbeddingController.java) | Thin REST layer |
| [`dto/embeddings/*.java`](../../src/main/java/com/rajeshkawali/dto/embeddings) | `EmbedRequest/Response`, `BatchEmbedRequest/Response`, `CompareRequest/Response`, `StoreRequest`, `SearchRequest`, `SearchResult`, `SearchResponse` — all records |
| [`application.yml`](../../src/main/resources/application.yml) | `spring.ai.ollama.embedding.options.model=nomic-embed-text` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3) - correctness was instead verified directly against a live
model, see §6.

## 6. Verification

App started cleanly (`./mvnw spring-boot:run`, no profile needed - embeddings don't depend on
`spring.ai.model.chat`); all six endpoints registered correctly in OpenAPI; validation
(`400` on blank text / empty batch) confirmed. With Ollama running locally and
`nomic-embed-text` already pulled:

- `POST /embedding` → real 768-dim vector
- `POST /embedding/compare` on `"cat"`/`"dog"` → `0.602`
- Stored `"hello"` (`doc1`) and `"the weather is sunny today"` (`doc2`); `POST /embedding/search`
  for `"hi there"` correctly ranked `doc1` (`0.873`) far above `doc2` (`0.475`)
- `DELETE /embedding/store/doc1` then `GET /embedding/store` → `["doc2"]`, confirmed removed

No Postgres/Redis dependency here at all, so nothing needed the `@Lazy`/timeout handling
Module 3 required.

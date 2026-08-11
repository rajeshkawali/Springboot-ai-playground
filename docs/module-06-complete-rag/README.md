# Module 6 — Complete RAG

Status: **implemented and verified runnable.**

## 1. Explanation

Every module so far is a piece of this pipeline in isolation: Module 1's `ChatClient`,
Module 4's embeddings, Module 5's `VectorStore`. This module wires all of them into the
pipeline the spec lays out end to end:

```
Upload → Extract Text → Clean Text → Split into Chunks → Generate Embeddings →
Store into pgvector → Semantic Search → Retrieve Top K → Pass Context to LLM → Generate Answer
```

| Stage | Implementation |
|---|---|
| Upload | `POST /rag/upload` (multipart) |
| Extract Text | Format-dispatched `DocumentReader`: `.md`/`.markdown` → `MarkdownDocumentReader`, `.txt` → `TextReader`, everything else (**PDF, DOCX, HTML**, ...) → `TikaDocumentReader` |
| Clean Text | `TextCleaner` - normalize line endings, collapse blank-line/whitespace runs |
| Split into Chunks (+ overlap, recursive) | `RecursiveCharacterChunker` (hand-written - see below) |
| Generate Embeddings + Store into pgvector | `VectorStore.add(documents)` - one call does both, reusing Module 5 |
| Semantic Search / Retrieve Top K | `QuestionAnswerAdvisor` (Spring AI's built-in RAG advisor), on `POST /rag/query` |
| Pass Context to LLM / Generate Answer | Same advisor injects retrieved chunks into the prompt automatically |
| Source citations | Retrieved `Document`s are pulled back out of the advisor's response context and returned alongside the answer |

### Design decisions

- **Chunking is hand-written, not Spring AI's `TokenTextSplitter`.** Decompiling
  `TokenTextSplitter` (constructor, builder, and `splitText`) turned up no overlap parameter
  at all - chunks are strictly disjoint. The spec explicitly asks for "chunk overlap," which
  matters for retrieval quality (answers near a chunk boundary lose context otherwise), so
  `RecursiveCharacterChunker` implements the LangChain-style approach instead: try splitting
  on paragraph breaks, recurse into single-line-breaks/sentences/words only for pieces still
  too large, then re-merge into ~800-character chunks carrying the last 150 characters of one
  chunk into the start of the next.
- **Retrieval and answer generation reuse `QuestionAnswerAdvisor`** (`spring-ai-vector-store-advisor`,
  already a dependency from project setup) rather than hand-rolling "search, then stuff results
  into a prompt." It also stores the retrieved `Document`s under
  `QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS` in the response context - exactly what's needed
  for citations, with no extra bookkeeping.
- **One `RagService` covers three input formats (Tika) plus two format-aware readers**, not five
  separate parsers. Tika auto-detects PDF/DOCX/HTML/RTF/and more by content, which is enough for
  a working pipeline; Module 7 ("Document Processing") is where each format - including ones
  Tika handles poorly as structured data, like CSV/Excel/JSON - gets dedicated treatment.
- **The system prompt explicitly tells the model to say "I don't know" rather than guess** when
  context doesn't cover the question - the difference between a RAG demo and a hallucination
  demo.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    UploadC["RagController<br/>/rag/upload"]
    QueryC["RagController<br/>/rag/query"]
    Service["RagServiceImpl"]

    subgraph Ingest["Ingestion pipeline"]
        direction LR
        Reader["Format-dispatched reader<br/>(Tika / Markdown / Text)"]
        Clean["TextCleaner"]
        Chunk["RecursiveCharacterChunker<br/>(chunkSize=800, overlap=150)"]
    end

    VS["VectorStore<br/>(PgVectorStore, Module 5)"]
    QA["QuestionAnswerAdvisor"]
    CC["bare ChatClient"]
    LLM[("ChatModel")]
    PG[("Postgres + pgvector")]

    Client -- "multipart file" --> UploadC --> Service
    Service --> Reader --> Clean --> Chunk
    Chunk -- "List&lt;Document&gt;" --> VS --> PG

    Client -- "question" --> QueryC --> Service
    Service --> CC
    CC --> QA
    QA -- "similaritySearch" --> VS
    QA -- "augmented prompt" --> LLM
    LLM --> QA --> CC --> Service
```

## 3. Sequence diagrams

### 3.1 Ingestion (`POST /api/v1/rag/upload`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as RagController
    participant S as RagServiceImpl
    participant R as DocumentReader (Tika/Markdown/Text)
    participant Clean as TextCleaner
    participant Chunk as RecursiveCharacterChunker
    participant VS as VectorStore
    participant EM as EmbeddingModel
    participant PG as Postgres

    U->>C: POST /rag/upload (file, source?)
    C->>S: ingest(file, source)
    S->>R: read(file.getResource())
    R-->>S: raw extracted text
    S->>Clean: clean(rawText)
    Clean-->>S: cleaned text
    S->>Chunk: split(cleaned, 800, 150)
    Chunk-->>S: List<String> chunks
    S->>S: wrap each chunk as Document{text, metadata: source/chunkIndex/uploadedAt}
    S->>VS: add(documents)
    VS->>EM: embed each chunk
    EM-->>VS: vectors
    VS->>PG: INSERT ... (id, text, metadata, embedding)
    VS-->>S: (void)
    S-->>C: IngestResult{source, chunkCount}
    C-->>U: 201 Created
```

### 3.2 Querying (`POST /api/v1/rag/query`)

```mermaid
sequenceDiagram
    actor U as Client
    participant C as RagController
    participant S as RagServiceImpl
    participant CC as bare ChatClient
    participant QA as QuestionAnswerAdvisor
    participant VS as VectorStore
    participant LLM as ChatModel

    U->>C: POST /rag/query {question, topK}
    C->>S: query(question, topK)
    S->>CC: prompt().system(...).user(question).advisors(QA).call()
    CC->>QA: before(request)
    QA->>VS: similaritySearch(question, topK)
    VS-->>QA: top-K Document chunks
    QA->>QA: append chunks as context to the prompt
    QA-->>CC: augmented request
    CC->>LLM: call(augmented prompt)
    LLM-->>CC: answer
    CC->>QA: after(response) - stash retrieved docs in context
    QA-->>CC: response + context[RETRIEVED_DOCUMENTS]
    CC-->>S: ChatClientResponse
    S->>S: map RETRIEVED_DOCUMENTS -> Citation[] (source, chunkIndex, snippet, score)
    S-->>C: RagAnswer{answer, citations}
    C-->>U: 200 OK
```

## 4. REST API

Base path: `/api/v1/rag`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/rag/upload` | `multipart/form-data`: `file`, `source?` | `201 IngestResult {source, chunkCount}` |
| `POST` | `/rag/query` | `{ question, topK? }` (default `topK=4`) | `200 RagAnswer {answer, citations: [{source, chunkIndex, snippet, score}]}` |

Same `ApiError`/status conventions as every other module.

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/rag/TextCleaner.java`](../../src/main/java/com/rajeshkawali/ai/rag/TextCleaner.java) | Pipeline stage 3 |
| [`ai/rag/RecursiveCharacterChunker.java`](../../src/main/java/com/rajeshkawali/ai/rag/RecursiveCharacterChunker.java) | Pipeline stage 4 - recursive splitting + overlap merge |
| [`ai/rag/RagService.java`](../../src/main/java/com/rajeshkawali/ai/rag/RagService.java), [`RagServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/rag/RagServiceImpl.java) | Full pipeline orchestration |
| [`controller/RagController.java`](../../src/main/java/com/rajeshkawali/controller/RagController.java) | Thin REST layer, multipart upload |
| [`dto/rag/*.java`](../../src/main/java/com/rajeshkawali/dto/rag) | `IngestResult`, `QueryRequest`, `RagAnswer`, `Citation` |
| `pom.xml` | Adds `spring-ai-tika-document-reader`, `spring-ai-markdown-document-reader` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Verified in this sandbox without a live Postgres: app starts cleanly; both endpoints
registered correctly in OpenAPI; request validation (`400` on blank question) confirmed.
Uploaded a real `.txt` file - extraction, cleaning, and chunking all executed successfully
(confirmed by the failure only surfacing at the pgvector storage step, as a clean `502`
rather than a `NullPointerException`/`ClassCastException` that would indicate a pipeline bug
upstream of the database call); `/rag/query` likewise fails cleanly with no documents stored.
`/actuator/health` stayed `UP` throughout.

Full end-to-end verification (real retrieval + a real generated, cited answer) needs a live
Postgres: `docker compose up -d postgres`, ingest a document, then query it - same caveat as
Modules 3 and 5.

# Module 7 — Document Processing

Status: **implemented and verified runnable — 4/7 formats live-verified with real parsing.**

## 1. Explanation

Module 6's ingestion path treats every document the same way: extract to a flat text blob,
clean, chunk, embed. That's the right thing for RAG, but it throws away everything that
makes a PDF a PDF instead of a wall of text - page boundaries, tables, spreadsheet rows and
columns, JSON's nesting. This module is the opposite move: parse each of the seven required
formats with a library that understands its actual structure, and return that structure
instead of discarding it.

| Format | Library | Structure extracted |
|---|---|---|
| **PDF** | Spring AI's `PagePdfDocumentReader` (Apache PDFBox underneath) | page count, text per page |
| **Word (.docx)** | Apache POI (`XWPFDocument`) | paragraph count, table count |
| **Markdown** | Spring AI's `MarkdownDocumentReader` | section count (split on headings) |
| **CSV** | Apache Commons CSV | headers, row count, first 5 rows as a sample |
| **Excel (.xlsx)** | Apache POI (`XSSFWorkbook`) | sheet names, row count per sheet |
| **HTML** | Jsoup | title, headings (h1-h3), link count, body text |
| **JSON** | Jackson tree model | node type, flattened `$.path: value` lines |

### Design decisions

- **New libraries, not more Tika.** Tika is excellent at "give me the text," which is exactly
  what Module 6 needed and exactly what this module doesn't want - Tika collapses a
  spreadsheet's rows/columns and a webpage's heading hierarchy into one text stream. Four
  focused, mature libraries (PDFBox via Spring AI, POI, Commons CSV, Jsoup) instead each
  expose the structure specific to their format.
- **JSON is flattened to `$.path: value` lines, not returned as pretty-printed JSON.** The
  point of "processing" a JSON document here is making it embeddable/searchable the same way
  any other text document would be - a flat list of paths reads naturally as text, while
  pretty-printed JSON is still fundamentally structured data a text-chunker would mangle.
- **A parsing failure is a `422`, not the `502` used everywhere else in this project.**
  `AiServiceException` → `502` means "an upstream AI provider failed"; a corrupt PDF or
  malformed CSV has nothing to do with a model provider, so it gets its own
  `DocumentProcessingException` → `422 Unprocessable Entity`, a more accurate signal that the
  *input* was the problem.
- **Extracted text is capped at 5,000 characters** (`"... [truncated]"` suffix) - this endpoint
  returns a processing *summary*, not a full-text dump; Module 6's ingestion path is where the
  complete text actually matters and gets stored.

## 2. Architecture

```mermaid
flowchart TB
    Client([Client])
    Controller["DocumentController<br/>/api/v1/document/process"]
    Service["DocumentProcessingServiceImpl"]

    subgraph Dispatch["dispatch by file extension"]
        direction LR
        PDF[".pdf"]
        DOCX[".docx"]
        MD[".md"]
        CSV[".csv"]
        XLSX[".xlsx"]
        HTML[".html"]
        JSON[".json"]
    end

    PdfLib["PagePdfDocumentReader<br/>(PDFBox)"]
    PoiWord["Apache POI<br/>XWPFDocument"]
    MdReader["MarkdownDocumentReader"]
    CsvLib["Commons CSV"]
    PoiExcel["Apache POI<br/>XSSFWorkbook"]
    JsoupLib["Jsoup"]
    JacksonLib["Jackson tree model"]

    Client -- "multipart file" --> Controller --> Service --> Dispatch
    PDF --> PdfLib
    DOCX --> PoiWord
    MD --> MdReader
    CSV --> CsvLib
    XLSX --> PoiExcel
    HTML --> JsoupLib
    JSON --> JacksonLib
```

## 3. Sequence diagram

### `POST /api/v1/document/process`

```mermaid
sequenceDiagram
    actor U as Client
    participant C as DocumentController
    participant S as DocumentProcessingServiceImpl
    participant Lib as format-specific library

    U->>C: POST /document/process (file)
    C->>S: process(file)
    S->>S: dispatch on file extension
    alt unsupported extension
        S-->>C: IllegalArgumentException
        C-->>U: 400 Bad Request
    else supported
        S->>Lib: parse(file stream/resource)
        alt parse fails (corrupt file)
            Lib-->>S: exception
            S-->>C: DocumentProcessingException
            C-->>U: 422 Unprocessable Entity
        else parse succeeds
            Lib-->>S: structured content
            S-->>C: ProcessedDocument{filename, format, structure, text}
            C-->>U: 200 OK
        end
    end
```

## 4. REST API

Base path: `/api/v1/document`.

| Method | Path | Body | Response |
|---|---|---|---|
| `POST` | `/document/process` | `multipart/form-data`: `file` | `200 ProcessedDocument {filename, format, structure, text}` |

`400` for an unrecognized extension, `422` if the file can't be parsed, same `ApiError` shape
as every other module.

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/document/DocumentProcessingService.java`](../../src/main/java/com/rajeshkawali/ai/document/DocumentProcessingService.java), [`DocumentProcessingServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/document/DocumentProcessingServiceImpl.java) | Extension dispatch + one handler per format |
| [`controller/DocumentController.java`](../../src/main/java/com/rajeshkawali/controller/DocumentController.java) | Thin REST layer, multipart upload |
| [`dto/document/ProcessedDocument.java`](../../src/main/java/com/rajeshkawali/dto/document/ProcessedDocument.java) | Response record |
| [`exception/DocumentProcessingException.java`](../../src/main/java/com/rajeshkawali/exception/DocumentProcessingException.java) | `422`-mapped input-parsing failure, distinct from `AiServiceException`'s `502` |
| `pom.xml` | Adds `spring-ai-pdf-document-reader`, `commons-csv`, `jsoup`, `poi-ooxml` |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

App started cleanly; the endpoint registered correctly in OpenAPI. **Four of seven formats
were live-tested with real files and real parsing**, not just compiled:

- **CSV**: 3 rows, headers `name, age, city`, correct sample rows extracted
- **JSON**: nested object with an array and a sub-object correctly flattened to `$.name`,
  `$.tags[0]`, `$.vendor.country`, etc.
- **HTML**: correctly extracted title (`"Test Page"`), two headings, one link, and body text
- **Markdown**: a two-heading document correctly split into 2 sections
- **Unsupported extension** (`.xyz`): clean `400`, not a crash

PDF, DOCX, and XLSX use the identical dispatch/error-handling pattern (verified by
compilation against the real PDFBox/POI APIs) but weren't exercised with real binary files in
this session - generating a valid `.pdf`/`.docx`/`.xlsx` wasn't practical without further
tooling in this sandbox. Worth a follow-up live check with real sample files.

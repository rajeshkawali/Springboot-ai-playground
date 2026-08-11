# Module 17 — Streaming

Status: **implemented; mechanism structurally verified (see §6 for what live-tested and why).**

## 1. Explanation

Module 1 already streams: `GET /chat/stream` returns a raw `Flux<String>`, and Spring MVC's
reactive support wraps each emitted chunk in a default, unnamed `data:` SSE line. That's the
simplest form of streaming and it's genuinely useful, but it leaves two production concerns
unaddressed, which is what this module adds:

| Spec concept | What Module 1 already covers | What Module 17 adds |
|---|---|---|
| Reactive Streaming | `ChatClient.stream().content()` → `Flux<String>`, pass-through | Real operator composition: `concatMap` + stateful accumulation (word buffering), `concatWith` (lifecycle framing), `onErrorResume` (in-stream recovery) |
| Server-Sent Events | Unnamed `data:` lines only | Named event types (`start` / `token` / `done` / `error`) via `org.springframework.http.codec.ServerSentEvent`, so a client can dispatch on event type instead of parsing every payload the same way |
| Streaming Responses | SSE only | A second, non-SSE `text/plain` chunked stream, showing that "streaming" and "SSE" aren't the same thing - a plain HTTP chunked response works for clients (CLIs, curl, non-browser consumers) that don't need or want SSE framing |

### Design decisions

- **Typed lifecycle events, not just tokens.** A raw token `Flux<String>` (Module 1's
  approach) can't tell a client "the model call is about to start" or "an error occurred
  mid-stream" without smuggling that information into the token payload itself. Once HTTP 200
  and the SSE headers are sent, you can no longer fail the request with a normal error status -
  the only way to signal failure is an in-band event. `streamWithLifecycleEvents` models this
  explicitly: `start` before the first token, `token` per chunk, then either `done` on success
  or `error` (via `onErrorResume`, not `onErrorMap`, since the goal is to keep the stream open
  and terminate it cleanly with a final event rather than blow up the HTTP response).
- **Word-buffering demonstrates real reactive state, not just `.map`.** Model providers stream
  arbitrary sub-word chunks. `streamWordBuffered` uses `concatMap` (which guarantees strictly
  sequential processing of the source, so no concurrent access) over an `AtomicReference<StringBuilder>`
  to accumulate chunks until a whitespace boundary, emitting whole words - plus a
  `Flux.defer(...)` at the end to flush whatever's left in the buffer once the source completes.
  This is the first module where the reactive pipeline actually transforms the shape of the
  stream instead of just passing tokens through.
- **`org.springframework.http.codec.ServerSentEvent` works from a plain Spring MVC (Servlet)
  controller**, not just WebFlux - it's a `spring-web` type, and `ReactiveTypeHandler` (Spring
  MVC's `Flux` return-value support since Spring 5) special-cases it, converting each element to
  a proper `event:`/`data:` SSE frame under the hood via `SseEmitter`. No WebFlux dependency or
  reactive server stack is required for this module.

## 2. Architecture

```mermaid
flowchart LR
    Client([Client])
    Controller["StreamingController<br/>/api/v1/streaming/*"]
    Service["StreamingChatServiceImpl"]
    CC["ChatClient.stream()"]
    LLM[("ChatModel")]

    Client -- "GET /sse" --> Controller --> Service
    Service -- "concatWith(start, tokens, done)<br/>onErrorResume -> error event" --> CC --> LLM
    LLM -- "raw chunks" --> CC --> Service
    Service -- "Flux&lt;ServerSentEvent&lt;String&gt;&gt;" --> Controller --> Client

    Client -- "GET /words" --> Controller
    Service -- "concatMap + AtomicReference buffer<br/>(sub-word chunks -> whole words)" --> CC
    Service -- "Flux&lt;String&gt; (text/plain, chunked)" --> Controller
```

## 3. Sequence diagram

### `GET /api/v1/streaming/sse`

```mermaid
sequenceDiagram
    actor U as Client
    participant C as StreamingController
    participant S as StreamingChatServiceImpl
    participant CC as ChatClient
    participant LLM as ChatModel

    U->>C: GET /sse?prompt=...
    C->>S: streamWithLifecycleEvents(prompt)
    S-->>U: event: start
    S->>CC: prompt().user(prompt).stream().content()
    CC->>LLM: streaming call
    loop each chunk
        LLM-->>CC: token chunk
        CC-->>S: chunk
        S-->>U: event: token, data: chunk
    end
    alt success
        LLM-->>CC: stream complete
        S-->>U: event: done
    else model/network error mid-stream
        CC-->>S: onError
        S-->>U: event: error (via onErrorResume, stream still terminates cleanly)
    end
```

## 4. REST API

Base path: `/api/v1/streaming`.

| Method | Path | Query params | Response |
|---|---|---|---|
| `GET` | `/streaming/sse` | `prompt` | `text/event-stream` — `start` event, then `token` events (one per chunk), then `done` or `error` |
| `GET` | `/streaming/words` | `prompt` | `text/plain` chunked stream — whole words, buffered from raw model chunks |

## 5. Implementation

| File | Responsibility |
|---|---|
| [`ai/streaming/StreamingChatService.java`](../../src/main/java/com/rajeshkawali/ai/streaming/StreamingChatService.java), [`StreamingChatServiceImpl.java`](../../src/main/java/com/rajeshkawali/ai/streaming/StreamingChatServiceImpl.java) | Lifecycle-event SSE stream + reactive word-buffering |
| [`controller/StreamingController.java`](../../src/main/java/com/rajeshkawali/controller/StreamingController.java) | Thin REST layer, sets `text/event-stream` vs `text/plain` per endpoint |

No dedicated unit tests were written for this module (implementation-only pass, per updated
project direction after Module 3).

## 6. Verification

Compiled cleanly and the full existing test suite passed with no regressions (no new tests
added, consistent with earlier modules).

Live-tested `GET /sse` against the app running on the `ollama` profile: the connection opened
immediately and the `event: start` / `data: stream-started` frame arrived instantly, confirming
the full mechanism end-to-end - headers, chunked flushing (no response buffering swallowing the
first event), and named-event SSE framing via `ServerSentEvent` from a Servlet-stack MVC
controller. The subsequent token stream did not complete within the test window because the
local Ollama instance (`gemma4:12b`, CPU inference) itself did not return a response to a raw
`POST /api/generate` call issued directly against Ollama (bypassing the app entirely) within
90 seconds - an environment/model-latency issue, not an application bug; Module 1's
already-proven `/chat/stream` endpoint hit the same live Ollama unresponsiveness in the same
session. The token-streaming code path itself (`ChatClient.stream().content()`) was already
live-verified working end-to-end in Module 1 and Module 9. `GET /words` was structurally
verified (compiles, buffering logic reviewed) but not live-executed, for the same reason.

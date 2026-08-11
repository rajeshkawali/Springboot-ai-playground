package com.rajeshkawali.controller;

import com.rajeshkawali.ai.langchain4j.LangChain4jService;
import com.rajeshkawali.dto.langchain4j.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

/**
 * Module 9 - LangChain4j Features REST API.
 */
@Tag(name = "LangChain4j", description = "Module 9 - AI Services, chat memory, tool support, streaming, and a small embedding-store RAG pipeline via LangChain4j")
@RestController
@RequestMapping("/api/v1/langchain4j")
public class LangChain4jController {

    private final LangChain4jService langChain4jService;

    public LangChain4jController(LangChain4jService langChain4jService) {
        this.langChain4jService = langChain4jService;
    }

    @Operation(summary = "Chat via a LangChain4j AI Service, with memory and tool calling")
    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request) {
        return langChain4jService.chat(request.conversationId(), request.message());
    }

    @Operation(summary = "Streamed chat via LangChain4j's callback-based TokenStream")
    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(@RequestParam String message) {
        return langChain4jService.streamChat(message);
    }

    @Operation(summary = "Parse, split, embed, and store a document in LangChain4j's in-memory embedding store")
    @PostMapping("/documents")
    public ResponseEntity<IngestResponse> ingest(@Valid @RequestBody IngestRequest request) {
        IngestResponse result = langChain4jService.ingestDocument(request.text(), request.source());
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @Operation(summary = "Answer a question retrieved from previously ingested documents")
    @PostMapping("/documents/query")
    public RagQueryResponse query(@Valid @RequestBody RagQueryRequest request) {
        return new RagQueryResponse(langChain4jService.queryDocuments(request.question()));
    }
}

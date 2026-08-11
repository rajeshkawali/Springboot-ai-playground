package com.rajeshkawali.controller;

import com.rajeshkawali.ai.rag.RagService;
import com.rajeshkawali.dto.rag.IngestResult;
import com.rajeshkawali.dto.rag.QueryRequest;
import com.rajeshkawali.dto.rag.RagAnswer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Module 6 - Complete RAG REST API.
 */
@Tag(name = "RAG", description = "Module 6 - Complete Retrieval Augmented Generation pipeline")
@RestController
@RequestMapping("/api/v1/rag")
public class RagController {

    private final RagService ragService;

    public RagController(RagService ragService) {
        this.ragService = ragService;
    }

    @Operation(summary = "Upload a document (PDF/DOCX/TXT/Markdown/HTML) to extract, chunk, embed, and store")
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    public ResponseEntity<IngestResult> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "source", required = false) String source) {
        IngestResult result = ragService.ingest(file, source);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @Operation(summary = "Ask a question answered from previously ingested documents, with citations")
    @PostMapping("/query")
    public RagAnswer query(@Valid @RequestBody QueryRequest request) {
        int topK = request.topK() == null ? 0 : request.topK();
        return ragService.query(request.question(), topK);
    }
}

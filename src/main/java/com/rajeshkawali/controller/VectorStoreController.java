package com.rajeshkawali.controller;

import com.rajeshkawali.ai.vectorstore.VectorStoreService;
import com.rajeshkawali.dto.vectorstore.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Module 5 - Vector Store REST API, backed by pgvector.
 */
@Tag(name = "Vector Store", description = "Module 5 - Vector Store: insert/update/delete and similarity search over pgvector")
@RestController
@RequestMapping("/api/v1/vector")
public class VectorStoreController {

    private final VectorStoreService vectorStoreService;

    public VectorStoreController(VectorStoreService vectorStoreService) {
        this.vectorStoreService = vectorStoreService;
    }

    @Operation(summary = "Embed and insert a document, optionally with metadata")
    @PostMapping
    public ResponseEntity<InsertResponse> insert(@Valid @RequestBody InsertRequest request) {
        String id = vectorStoreService.insert(request.id(), request.text(), request.metadata());
        return ResponseEntity.status(HttpStatus.CREATED).body(new InsertResponse(id));
    }

    @Operation(summary = "Upsert a document's text/metadata under an existing id")
    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable String id, @Valid @RequestBody UpdateRequest request) {
        vectorStoreService.update(id, request.text(), request.metadata());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Delete a document by id")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        vectorStoreService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Top-K similarity search, with optional similarity threshold and metadata filters")
    @PostMapping("/search")
    public VectorSearchResponse search(@Valid @RequestBody VectorSearchRequest request) {
        int topK = (request.topK() == null) ? 0 : request.topK();
        var results = vectorStoreService.search(
                request.query(), topK, request.similarityThreshold(), request.filters());
        return new VectorSearchResponse(results);
    }
}

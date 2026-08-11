package com.rajeshkawali.controller;

import com.rajeshkawali.ai.embeddings.EmbeddingService;
import com.rajeshkawali.dto.embeddings.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Module 4 - Embeddings REST API.
 */
@Tag(name = "Embeddings", description = "Module 4 - Embeddings: generation, comparison, and a naive in-memory similarity search")
@RestController
@RequestMapping("/api/v1/embedding")
public class EmbeddingController {

    private final EmbeddingService embeddingService;

    public EmbeddingController(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    @Operation(summary = "Generate an embedding vector for one piece of text")
    @PostMapping
    public EmbedResponse embed(@Valid @RequestBody EmbedRequest request) {
        float[] vector = embeddingService.embed(request.text());
        return new EmbedResponse(vector, vector.length);
    }

    @Operation(summary = "Generate embedding vectors for several texts in one call")
    @PostMapping("/batch")
    public BatchEmbedResponse embedBatch(@Valid @RequestBody BatchEmbedRequest request) {
        List<float[]> vectors = embeddingService.embedBatch(request.texts());
        int dimensions = vectors.isEmpty() ? 0 : vectors.get(0).length;
        return new BatchEmbedResponse(vectors, dimensions);
    }

    @Operation(summary = "Cosine similarity between the embeddings of two texts")
    @PostMapping("/compare")
    public CompareResponse compare(@Valid @RequestBody CompareRequest request) {
        return new CompareResponse(embeddingService.cosineSimilarity(request.textA(), request.textB()));
    }

    @Operation(summary = "Embed and store a piece of text under an id, for later similarity search")
    @PostMapping("/store")
    public ResponseEntity<Void> store(@Valid @RequestBody StoreRequest request) {
        embeddingService.store(request.id(), request.text());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @Operation(summary = "List ids currently held in the in-memory embedding store")
    @GetMapping("/store")
    public List<String> listIds() {
        return embeddingService.listIds();
    }

    @Operation(summary = "Remove a stored embedding")
    @DeleteMapping("/store/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        embeddingService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Top-K cosine-similarity search over the in-memory store")
    @PostMapping("/search")
    public SearchResponse search(@Valid @RequestBody SearchRequest request) {
        int topK = (request.topK() == null || request.topK() <= 0) ? 5 : request.topK();
        return new SearchResponse(embeddingService.search(request.query(), topK));
    }
}

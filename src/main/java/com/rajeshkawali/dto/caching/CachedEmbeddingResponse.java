package com.rajeshkawali.dto.caching;

public record CachedEmbeddingResponse(float[] embedding, long elapsedMillis) {
}

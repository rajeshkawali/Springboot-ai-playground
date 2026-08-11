package com.rajeshkawali.dto.vectorstore;

import java.util.Map;

public record VectorSearchResult(String id, String text, Map<String, Object> metadata, Double score) {
}

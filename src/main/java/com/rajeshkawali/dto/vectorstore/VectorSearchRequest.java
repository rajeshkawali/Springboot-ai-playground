package com.rajeshkawali.dto.vectorstore;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * @param query               the search text
 * @param topK                default 5 when omitted/non-positive
 * @param similarityThreshold optional 0.0-1.0 cutoff; omitted means accept all
 * @param filters             optional equality filters ANDed together, e.g. {"category": "docs"}
 */
public record VectorSearchRequest(

        @NotBlank(message = "must not be blank")
        String query,

        Integer topK,

        Double similarityThreshold,

        Map<String, Object> filters) {
}

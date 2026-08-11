package com.rajeshkawali.dto.vectorstore;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * @param id       optional; a UUID is generated when omitted
 * @param text     the document text to embed and store
 * @param metadata arbitrary key/value pairs, filterable later via {@link VectorSearchRequest#filters()}
 */
public record InsertRequest(
        String id,

        @NotBlank(message = "must not be blank")
        String text,

        Map<String, Object> metadata) {
}

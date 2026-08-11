package com.rajeshkawali.dto.embeddings;

import jakarta.validation.constraints.NotBlank;

public record SearchRequest(

        @NotBlank(message = "must not be blank")
        String query,

        Integer topK) {
}

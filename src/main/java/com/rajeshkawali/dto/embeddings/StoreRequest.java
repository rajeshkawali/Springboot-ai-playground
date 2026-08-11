package com.rajeshkawali.dto.embeddings;

import jakarta.validation.constraints.NotBlank;

public record StoreRequest(

        @NotBlank(message = "must not be blank")
        String id,

        @NotBlank(message = "must not be blank")
        String text) {
}

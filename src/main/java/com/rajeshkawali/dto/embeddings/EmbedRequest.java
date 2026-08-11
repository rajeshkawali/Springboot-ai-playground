package com.rajeshkawali.dto.embeddings;

import jakarta.validation.constraints.NotBlank;

public record EmbedRequest(

        @NotBlank(message = "must not be blank")
        String text) {
}

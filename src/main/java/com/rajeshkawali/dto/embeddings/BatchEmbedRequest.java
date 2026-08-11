package com.rajeshkawali.dto.embeddings;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record BatchEmbedRequest(

        @NotEmpty(message = "must contain at least one text")
        List<String> texts) {
}

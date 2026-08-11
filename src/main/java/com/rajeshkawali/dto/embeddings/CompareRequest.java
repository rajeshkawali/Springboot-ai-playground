package com.rajeshkawali.dto.embeddings;

import jakarta.validation.constraints.NotBlank;

public record CompareRequest(

        @NotBlank(message = "must not be blank")
        String textA,

        @NotBlank(message = "must not be blank")
        String textB) {
}

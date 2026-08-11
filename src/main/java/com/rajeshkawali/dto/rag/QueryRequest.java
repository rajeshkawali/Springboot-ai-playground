package com.rajeshkawali.dto.rag;

import jakarta.validation.constraints.NotBlank;

public record QueryRequest(

        @NotBlank(message = "must not be blank")
        String question,

        Integer topK) {
}

package com.rajeshkawali.dto.langchain4j;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(

        @NotBlank(message = "must not be blank")
        String message,

        String conversationId) {
}

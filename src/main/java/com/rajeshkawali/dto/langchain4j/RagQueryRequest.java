package com.rajeshkawali.dto.langchain4j;

import jakarta.validation.constraints.NotBlank;

public record RagQueryRequest(

        @NotBlank(message = "must not be blank")
        String question) {
}

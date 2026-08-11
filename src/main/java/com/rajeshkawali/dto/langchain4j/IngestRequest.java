package com.rajeshkawali.dto.langchain4j;

import jakarta.validation.constraints.NotBlank;

public record IngestRequest(

        @NotBlank(message = "must not be blank")
        String text,

        String source) {
}

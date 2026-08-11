package com.rajeshkawali.dto.prompt;

import jakarta.validation.constraints.NotBlank;

public record StructuredPromptRequest(

        @NotBlank(message = "must not be blank")
        String text) {
}

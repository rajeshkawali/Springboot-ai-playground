package com.rajeshkawali.dto.tools;

import jakarta.validation.constraints.NotBlank;

public record ToolChatRequest(

        @NotBlank(message = "must not be blank")
        String message) {
}

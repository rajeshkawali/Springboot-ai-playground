package com.rajeshkawali.dto.memory;

import jakarta.validation.constraints.NotBlank;

public record MemoryChatRequest(

        @NotBlank(message = "must not be blank")
        String message,

        String conversationId) {
}

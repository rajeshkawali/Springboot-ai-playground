package com.rajeshkawali.dto.chat;

import jakarta.validation.constraints.NotBlank;

/**
 * @param conversationId optional; when omitted a fresh id is generated server-side.
 *                        Reuse the same id across calls to keep a running conversation.
 */
public record ChatRequest(

        @NotBlank(message = "must not be blank")
        String message,

        String conversationId) {
}

package com.rajeshkawali.dto.chat;

import java.time.Instant;

public record ChatResponse(
        String conversationId,
        String provider,
        String model,
        String content,
        Instant timestamp) {
}

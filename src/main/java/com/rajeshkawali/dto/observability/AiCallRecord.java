package com.rajeshkawali.dto.observability;

import java.time.Instant;

public record AiCallRecord(
        Instant timestamp,
        String provider,
        String model,
        long latencyMs,
        Integer inputTokens,
        Integer outputTokens,
        double estimatedCostUsd,
        String promptPreview,
        String responsePreview) {
}

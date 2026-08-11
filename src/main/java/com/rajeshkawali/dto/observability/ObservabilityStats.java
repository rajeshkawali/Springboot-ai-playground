package com.rajeshkawali.dto.observability;

public record ObservabilityStats(
        int totalCalls, double totalCostUsd, double avgLatencyMs, long totalInputTokens, long totalOutputTokens) {
}

package com.rajeshkawali.ai.observability;

import com.rajeshkawali.dto.observability.AiCallRecord;
import com.rajeshkawali.dto.observability.ObservabilityStats;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ObservabilityServiceImpl implements ObservabilityService {

    private final AiCallObservationHandler handler;

    public ObservabilityServiceImpl(AiCallObservationHandler handler) {
        this.handler = handler;
    }

    @Override
    public List<AiCallRecord> recentCalls(int limit) {
        List<AiCallRecord> all = handler.recentCalls();
        return all.size() <= limit ? all : all.subList(0, limit);
    }

    @Override
    public ObservabilityStats stats() {
        List<AiCallRecord> all = handler.recentCalls();
        double totalCost = all.stream().mapToDouble(AiCallRecord::estimatedCostUsd).sum();
        double avgLatency = all.stream().mapToLong(AiCallRecord::latencyMs).filter(l -> l >= 0).average().orElse(0);
        long totalInput = all.stream().filter(r -> r.inputTokens() != null).mapToLong(AiCallRecord::inputTokens).sum();
        long totalOutput = all.stream().filter(r -> r.outputTokens() != null).mapToLong(AiCallRecord::outputTokens).sum();
        return new ObservabilityStats(all.size(), totalCost, avgLatency, totalInput, totalOutput);
    }
}

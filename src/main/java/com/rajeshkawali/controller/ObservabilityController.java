package com.rajeshkawali.controller;

import com.rajeshkawali.ai.observability.ObservabilityService;
import com.rajeshkawali.dto.observability.AiCallRecord;
import com.rajeshkawali.dto.observability.ObservabilityStats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Module 14 - Observability REST API. Every other module's {@code ChatModel} calls show up
 * here automatically - see {@code AiCallObservationHandler}.
 */
@Tag(name = "Observability", description = "Module 14 - prompt/response logging, latency, token usage, and estimated cost, across every module")
@RestController
@RequestMapping("/api/v1/observability")
public class ObservabilityController {

    private final ObservabilityService observabilityService;

    public ObservabilityController(ObservabilityService observabilityService) {
        this.observabilityService = observabilityService;
    }

    @Operation(summary = "Most recent AI calls across the whole application, newest first")
    @GetMapping("/calls")
    public List<AiCallRecord> calls(@RequestParam(defaultValue = "20") int limit) {
        return observabilityService.recentCalls(limit);
    }

    @Operation(summary = "Aggregate stats (call count, total cost, average latency, token totals) over recent calls")
    @GetMapping("/stats")
    public ObservabilityStats stats() {
        return observabilityService.stats();
    }
}

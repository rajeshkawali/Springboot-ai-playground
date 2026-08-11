package com.rajeshkawali.controller;

import com.rajeshkawali.dto.guardrails.InjectionCheckResult;
import com.rajeshkawali.dto.guardrails.PiiCheckResult;
import com.rajeshkawali.dto.guardrails.TextCheckRequest;
import com.rajeshkawali.dto.guardrails.ValidationCheckResult;
import com.rajeshkawali.guardrails.PiiDetector;
import com.rajeshkawali.guardrails.PromptInjectionDetector;
import com.rajeshkawali.guardrails.TextValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 15 - Guardrails REST API. Every check here is deterministic (no model call), so
 * these endpoints respond instantly regardless of any provider's availability. Rate limiting
 * itself isn't an endpoint - it's enforced on every {@code /api/v1/*} request by
 * {@code RateLimitFilter}, registered in {@code GuardrailsConfig}.
 */
@Tag(name = "Guardrails", description = "Module 15 - prompt injection detection, input/output validation, PII detection/redaction")
@RestController
@RequestMapping("/api/v1/guardrails")
public class GuardrailsController {

    private final PromptInjectionDetector injectionDetector;
    private final PiiDetector piiDetector;
    private final TextValidator textValidator;

    public GuardrailsController(
            PromptInjectionDetector injectionDetector, PiiDetector piiDetector, TextValidator textValidator) {
        this.injectionDetector = injectionDetector;
        this.piiDetector = piiDetector;
        this.textValidator = textValidator;
    }

    @Operation(summary = "Screen text for common prompt-injection phrasing")
    @PostMapping("/check-injection")
    public InjectionCheckResult checkInjection(@Valid @RequestBody TextCheckRequest request) {
        var outcome = injectionDetector.check(request.text());
        return new InjectionCheckResult(outcome.injectionSuspected(), outcome.matchedPatterns());
    }

    @Operation(summary = "Detect and redact common PII shapes (email, phone, SSN, credit card)")
    @PostMapping("/check-pii")
    public PiiCheckResult checkPii(@Valid @RequestBody TextCheckRequest request) {
        var outcome = piiDetector.check(request.text());
        return new PiiCheckResult(outcome.piiDetected(), outcome.types(), outcome.redactedText());
    }

    @Operation(summary = "Validate text before it reaches a model (length, blocked terms)")
    @PostMapping("/validate-input")
    public ValidationCheckResult validateInput(@Valid @RequestBody TextCheckRequest request) {
        var outcome = textValidator.validateInput(request.text());
        return new ValidationCheckResult(outcome.valid(), outcome.issues());
    }

    @Operation(summary = "Validate a model's output before it reaches the user (system-prompt leakage, blocked terms)")
    @PostMapping("/validate-output")
    public ValidationCheckResult validateOutput(@Valid @RequestBody TextCheckRequest request) {
        var outcome = textValidator.validateOutput(request.text());
        return new ValidationCheckResult(outcome.valid(), outcome.issues());
    }
}

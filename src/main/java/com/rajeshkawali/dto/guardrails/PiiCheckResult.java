package com.rajeshkawali.dto.guardrails;

import java.util.List;

public record PiiCheckResult(boolean piiDetected, List<String> types, String redactedText) {
}

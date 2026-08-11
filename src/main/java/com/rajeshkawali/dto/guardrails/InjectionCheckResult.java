package com.rajeshkawali.dto.guardrails;

import java.util.List;

public record InjectionCheckResult(boolean injectionSuspected, List<String> matchedPatterns) {
}

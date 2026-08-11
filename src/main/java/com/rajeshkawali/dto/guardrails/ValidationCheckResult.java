package com.rajeshkawali.dto.guardrails;

import java.util.List;

public record ValidationCheckResult(boolean valid, List<String> issues) {
}

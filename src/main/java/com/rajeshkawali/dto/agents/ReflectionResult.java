package com.rajeshkawali.dto.agents;

public record ReflectionResult(
        String question, String draftAnswer, String critique, String finalAnswer, boolean wasRevised) {
}

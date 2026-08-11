package com.rajeshkawali.dto.prompt;

import java.util.List;

/**
 * Structured-output target for {@code /api/v1/prompts/structured}. Spring AI's
 * {@code ChatClient.entity(Class)} derives a JSON schema from this record, appends
 * format instructions to the prompt, and parses the model's reply back into it -
 * no manual JSON parsing anywhere in application code.
 */
public record ProductReview(
        String productName,
        int rating,
        String sentiment,
        List<String> pros,
        List<String> cons) {
}

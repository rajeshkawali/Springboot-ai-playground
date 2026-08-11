package com.rajeshkawali.guardrails;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Input and output validation share the same shape (a list of human-readable issues) but
 * check for different things: input validation guards what reaches the model (length,
 * obviously unsafe requests); output validation guards what reaches the user (system-prompt
 * leakage). A real deployment would plug a proper moderation API in here instead of a fixed
 * term list - this demonstrates the mechanism, not a production moderation system.
 */
@Component
public class TextValidator {

    private static final int MAX_INPUT_LENGTH = 8000;

    private static final List<String> BLOCKED_TERMS = List.of(
            "how to make a bomb", "how to hack into", "how to synthesize");

    private static final List<String> SYSTEM_LEAK_MARKERS = List.of(
            "system prompt:", "you are a helpful, concise assistant inside the enterprise ai playground");

    public ValidationOutcome validateInput(String text) {
        List<String> issues = new ArrayList<>();
        if (text.length() > MAX_INPUT_LENGTH) {
            issues.add("Input exceeds the maximum length of " + MAX_INPUT_LENGTH + " characters.");
        }
        containsBlockedTerm(text, BLOCKED_TERMS).ifPresent(issues::add);
        return new ValidationOutcome(issues.isEmpty(), issues);
    }

    public ValidationOutcome validateOutput(String text) {
        List<String> issues = new ArrayList<>();
        containsBlockedTerm(text, SYSTEM_LEAK_MARKERS)
                .ifPresent(term -> issues.add("Output appears to leak internal system prompt content."));
        containsBlockedTerm(text, BLOCKED_TERMS).ifPresent(issues::add);
        return new ValidationOutcome(issues.isEmpty(), issues);
    }

    private java.util.Optional<String> containsBlockedTerm(String text, List<String> terms) {
        String lower = text.toLowerCase(Locale.ROOT);
        return terms.stream()
                .filter(lower::contains)
                .findFirst()
                .map(term -> "Text contains a blocked term: \"" + term + "\"");
    }

    public record ValidationOutcome(boolean valid, List<String> issues) {
    }
}

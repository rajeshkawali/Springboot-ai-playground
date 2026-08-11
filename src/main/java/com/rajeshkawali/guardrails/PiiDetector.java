package com.rajeshkawali.guardrails;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Regex-based detection and redaction for common PII shapes. Regex can't verify an email
 * actually exists or a card number passes a Luhn check - it's a shape/pattern match, which is
 * the right tradeoff for a fast, dependency-free guardrail: false positives (redacting
 * something that merely looks like PII) are far cheaper than false negatives here.
 */
@Component
public class PiiDetector {

    private static final Map<String, Pattern> PATTERNS = new LinkedHashMap<>();

    static {
        PATTERNS.put("EMAIL", Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"));
        PATTERNS.put("PHONE", Pattern.compile("\\b(\\+?\\d{1,3}[- .]?)?\\(?\\d{3}\\)?[- .]?\\d{3}[- .]?\\d{4}\\b"));
        PATTERNS.put("SSN", Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"));
        PATTERNS.put("CREDIT_CARD", Pattern.compile("\\b(?:\\d[ -]?){13,16}\\b"));
    }

    public PiiOutcome check(String text) {
        List<String> types = new ArrayList<>();
        String redacted = text;
        for (Map.Entry<String, Pattern> entry : PATTERNS.entrySet()) {
            Matcher matcher = entry.getValue().matcher(redacted);
            if (matcher.find()) {
                types.add(entry.getKey());
                redacted = matcher.replaceAll("[REDACTED_" + entry.getKey() + "]");
            }
        }
        return new PiiOutcome(!types.isEmpty(), types, redacted);
    }

    public record PiiOutcome(boolean piiDetected, List<String> types, String redactedText) {
    }
}

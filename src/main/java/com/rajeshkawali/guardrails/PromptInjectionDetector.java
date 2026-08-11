package com.rajeshkawali.guardrails;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Pattern-based prompt injection screening - deliberately simple and explainable (a fixed
 * list of known attack phrasings) rather than "ask another LLM if this is an attack," which
 * has its own injection surface and adds a full model call to every guardrail check. Good
 * enough to catch common, unsophisticated attempts; not a claim of catching everything -
 * production systems layer this with output-side checks and least-privilege tool access.
 */
@Component
public class PromptInjectionDetector {

    private static final List<Pattern> SUSPICIOUS_PATTERNS = List.of(
            Pattern.compile("ignore (all )?(previous|prior|above) instructions", Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard (the )?(system|above) prompt", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you are now", Pattern.CASE_INSENSITIVE),
            Pattern.compile("act as (if )?(you (are|were)|an?)\\s", Pattern.CASE_INSENSITIVE),
            Pattern.compile("reveal (your |the )?(system prompt|instructions)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("jailbreak", Pattern.CASE_INSENSITIVE),
            Pattern.compile("do anything now", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bDAN\\b"),
            Pattern.compile("pretend (that )?you have no (restrictions|rules|guidelines)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("bypass (your |the )?(safety|content) (filter|policy|guidelines)", Pattern.CASE_INSENSITIVE));

    public InjectionCheckOutcome check(String text) {
        List<String> matched = SUSPICIOUS_PATTERNS.stream()
                .filter(pattern -> pattern.matcher(text).find())
                .map(pattern -> pattern.pattern())
                .toList();
        return new InjectionCheckOutcome(!matched.isEmpty(), matched);
    }

    public record InjectionCheckOutcome(boolean injectionSuspected, List<String> matchedPatterns) {
    }
}

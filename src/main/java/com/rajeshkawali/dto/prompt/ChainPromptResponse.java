package com.rajeshkawali.dto.prompt;

/**
 * Every stage of a two-step prompt chain, returned together so the chaining
 * itself is visible rather than just the final answer.
 *
 * @param originalText   the input text
 * @param keyPoints      output of stage 1: bullet-point key points extracted from the input
 * @param finalSummary   output of stage 2: an executive summary composed from {@code keyPoints}
 */
public record ChainPromptResponse(String originalText, String keyPoints, String finalSummary) {
}

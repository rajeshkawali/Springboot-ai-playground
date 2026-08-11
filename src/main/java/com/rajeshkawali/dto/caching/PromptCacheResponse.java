package com.rajeshkawali.dto.caching;

/**
 * cacheReadInputTokens/cacheWriteInputTokens come straight from Anthropic's usage block
 * (via Spring AI's provider-agnostic {@code Usage} interface) - a non-zero
 * cacheWriteInputTokens means this call paid to store the system prompt in Anthropic's cache;
 * a non-zero cacheReadInputTokens on a later call means it was served from that cache instead
 * of being reprocessed.
 */
public record PromptCacheResponse(
        String content,
        Integer promptTokens,
        Long cacheReadInputTokens,
        Long cacheWriteInputTokens,
        long elapsedMillis) {
}

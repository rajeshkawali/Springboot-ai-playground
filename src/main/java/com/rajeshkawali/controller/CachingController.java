package com.rajeshkawali.controller;

import com.rajeshkawali.ai.caching.CachingDemoService;
import com.rajeshkawali.dto.caching.CachedChatResponse;
import com.rajeshkawali.dto.caching.CachedEmbeddingResponse;
import com.rajeshkawali.dto.caching.ChatCacheRequest;
import com.rajeshkawali.dto.caching.PromptCacheRequest;
import com.rajeshkawali.dto.caching.PromptCacheResponse;
import com.rajeshkawali.dto.embeddings.EmbedRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Module 19 - Caching REST API. Timing is measured here, in the controller, rather than inside
 * {@link CachingDemoService}'s {@code @Cacheable} methods: on a cache hit, Spring's caching
 * proxy never invokes the method body at all, so timing from inside it would only ever measure
 * cache misses. Measuring around the call (hit or miss) is what actually shows the cache
 * working - repeat the same call twice and watch elapsedMillis drop.
 */
@Tag(name = "Caching", description = "Module 19 - Redis-backed embedding/response caches, plus Anthropic's native prompt caching")
@RestController
@RequestMapping("/api/v1/caching")
public class CachingController {

    private final CachingDemoService cachingDemoService;

    public CachingController(CachingDemoService cachingDemoService) {
        this.cachingDemoService = cachingDemoService;
    }

    @Operation(summary = "Embed text through a Redis-backed cache (24h TTL) - call twice with the same text to see elapsedMillis drop")
    @PostMapping("/embedding")
    public CachedEmbeddingResponse embed(@Valid @RequestBody EmbedRequest request) {
        long start = System.nanoTime();
        float[] embedding = cachingDemoService.embed(request.text());
        return new CachedEmbeddingResponse(embedding, elapsedMillis(start));
    }

    @Operation(summary = "Stateless chat completion through a Redis-backed cache (10min TTL) - call twice with the same prompt to see elapsedMillis drop")
    @PostMapping("/response")
    public CachedChatResponse chat(@Valid @RequestBody ChatCacheRequest request) {
        long start = System.nanoTime();
        String content = cachingDemoService.chat(request.prompt());
        return new CachedChatResponse(content, elapsedMillis(start));
    }

    @Operation(summary = "Chat against a large static system prompt using Anthropic's native prompt caching - "
            + "call twice to see cacheWriteInputTokens (first call) become cacheReadInputTokens (later calls)")
    @PostMapping("/prompt")
    public PromptCacheResponse promptCache(@Valid @RequestBody PromptCacheRequest request) {
        long start = System.nanoTime();
        ChatResponse response = cachingDemoService.promptCacheChat(request.question());
        var usage = response.getMetadata().getUsage();
        return new PromptCacheResponse(
                response.getResult().getOutput().getText(),
                usage.getPromptTokens(),
                usage.getCacheReadInputTokens(),
                usage.getCacheWriteInputTokens(),
                elapsedMillis(start));
    }

    private static long elapsedMillis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}

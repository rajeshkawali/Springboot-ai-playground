package com.rajeshkawali.ai.tools;

import com.rajeshkawali.ai.embeddings.EmbeddingService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * "Spring Beans" as tools: this class doesn't do any work itself - it's a thin wrapper that
 * injects and delegates to Module 4's already-existing {@link EmbeddingService} bean.
 * Demonstrates that a tool class is a normal Spring component and can reuse any part of the
 * existing application, not just standalone logic written specifically for tool-calling.
 */
@Component
public class EmbeddingSimilarityTool {

    private final EmbeddingService embeddingService;

    public EmbeddingSimilarityTool(EmbeddingService embeddingService) {
        this.embeddingService = embeddingService;
    }

    @Tool(description = "Compute the semantic similarity between two texts, from 0 (unrelated) to 1 (same meaning)")
    public String compareTexts(
            @ToolParam(description = "first text") String textA,
            @ToolParam(description = "second text") String textB) {
        try {
            double score = embeddingService.cosineSimilarity(textA, textB);
            return "Cosine similarity: " + String.format(Locale.ROOT, "%.3f", score);
        } catch (Exception ex) {
            return "Could not compute similarity: " + ex.getMessage();
        }
    }
}

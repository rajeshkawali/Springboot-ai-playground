package com.rajeshkawali.ai.caching;

import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.anthropic.AnthropicCacheOptions;
import org.springframework.ai.anthropic.AnthropicCacheStrategy;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
public class CachingDemoServiceImpl implements CachingDemoService {

    /**
     * A deliberately large, static block of reference material - the kind of thing a real
     * support/RAG system prompt looks like. Anthropic only caches system-prompt blocks past a
     * model-specific minimum length (roughly 1024 tokens for Sonnet-class models), so this is
     * built long enough to clear that threshold; a short "you are a helpful assistant" prompt
     * would silently never get cached.
     */
    private static final String LARGE_SYSTEM_PROMPT = buildKnowledgeBase();

    private final EmbeddingModel embeddingModel;
    private final ChatClient chatClient;

    public CachingDemoServiceImpl(EmbeddingModel embeddingModel, ChatClient.Builder chatClientBuilder) {
        this.embeddingModel = embeddingModel;
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    @Cacheable(CachingConfig.EMBEDDING_CACHE)
    public float[] embed(String text) {
        try {
            return embeddingModel.embed(text);
        } catch (Exception ex) {
            throw new AiServiceException("Embedding generation failed", ex);
        }
    }

    @Override
    @Cacheable(CachingConfig.RESPONSE_CACHE)
    public String chat(String prompt) {
        try {
            return chatClient.prompt().user(prompt).call().content();
        } catch (Exception ex) {
            throw new AiServiceException("Chat completion failed", ex);
        }
    }

    @Override
    public ChatResponse promptCacheChat(String question) {
        try {
            return chatClient.prompt()
                    .system(LARGE_SYSTEM_PROMPT)
                    .user(question)
                    .options(AnthropicChatOptions.builder()
                            .cacheOptions(AnthropicCacheOptions.builder()
                                    .strategy(AnthropicCacheStrategy.SYSTEM_ONLY)
                                    .build()))
                    .call()
                    .chatResponse();
        } catch (Exception ex) {
            throw new AiServiceException("Prompt-cache chat call failed", ex);
        }
    }

    private static String buildKnowledgeBase() {
        StringBuilder sb = new StringBuilder(
                "You are the support assistant for the Enterprise AI Playground. "
                        + "Answer using only the reference material below.\n\n");
        String[] topics = {
                "authentication", "rate limiting", "embeddings", "vector search", "chat memory",
                "document ingestion", "tool calling", "multi-agent workflows", "observability",
                "guardrails", "structured output", "streaming responses", "caching", "deployment"
        };
        for (int i = 0; i < 40; i++) {
            String topic = topics[i % topics.length];
            sb.append("Reference entry #").append(i + 1).append(" (topic: ").append(topic).append("): ")
                    .append("This entry describes standard operating guidance for the '").append(topic)
                    .append("' subsystem of the Enterprise AI Playground, including expected behavior, ")
                    .append("common failure modes, and the recommended remediation steps an operator ")
                    .append("should follow before escalating to engineering. Consult the module-specific ")
                    .append("documentation for exact endpoint paths and configuration property names.\n");
        }
        return sb.toString();
    }
}

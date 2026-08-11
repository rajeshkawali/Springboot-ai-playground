package com.rajeshkawali.ai.langchain4j;

import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.anthropic.AnthropicStreamingChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import dev.langchain4j.model.ollama.OllamaEmbeddingModel;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import dev.langchain4j.rag.content.retriever.ContentRetriever;
import dev.langchain4j.rag.content.retriever.EmbeddingStoreContentRetriever;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.embedding.EmbeddingStore;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.inmemory.InMemoryEmbeddingStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires LangChain4j's own model/memory/embedding-store abstractions - entirely separate from
 * Spring AI's, sharing only the same underlying provider APIs and API keys. The chat model
 * provider mirrors Module 1's {@code spring.ai.model.chat} switch for a consistent story,
 * even though LangChain4j has no autoconfiguration-based equivalent of its own.
 */
@Configuration
public class LangChain4jConfig {

    /**
     * Unlike Spring AI's Anthropic client (used everywhere else in this app, including with
     * no key configured), LangChain4j's {@code AnthropicChatModel.builder().build()} validates
     * eagerly - {@code apiKey cannot be null or blank} - and throws immediately during bean
     * construction, which would crash the whole app at startup with no key set. A non-blank
     * placeholder default lets construction succeed; with no real key, the failure just moves
     * to where it happens everywhere else in this project - a clean, wrapped {@code 502} on
     * the first real call, not a hard startup crash.
     * <p>
     * {@code @Value}'s {@code :default} syntax alone doesn't cover this: {@code application.yml}
     * already resolves {@code spring.ai.anthropic.api-key} to {@code ${ANTHROPIC_API_KEY:}} - an
     * empty string, not an absent property - so the property is always "present" and the
     * {@code @Value} default never triggers. Blank has to be checked explicitly instead.
     */
    private static String resolveAnthropicApiKey(String configuredKey) {
        return (configuredKey == null || configuredKey.isBlank()) ? "unconfigured" : configuredKey;
    }

    @Bean
    public ChatModel langchain4jChatModel(
            @Value("${spring.ai.model.chat:anthropic}") String provider,
            @Value("${spring.ai.anthropic.api-key:}") String anthropicApiKey,
            @Value("${spring.ai.anthropic.chat.options.model:claude-sonnet-4-5}") String anthropicModel,
            @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String ollamaBaseUrl,
            @Value("${spring.ai.ollama.chat.options.model:llama3.1}") String ollamaModel) {
        if ("ollama".equalsIgnoreCase(provider)) {
            return OllamaChatModel.builder().baseUrl(ollamaBaseUrl).modelName(ollamaModel).build();
        }
        return AnthropicChatModel.builder().apiKey(resolveAnthropicApiKey(anthropicApiKey)).modelName(anthropicModel).build();
    }

    @Bean
    public StreamingChatModel langchain4jStreamingChatModel(
            @Value("${spring.ai.model.chat:anthropic}") String provider,
            @Value("${spring.ai.anthropic.api-key:}") String anthropicApiKey,
            @Value("${spring.ai.anthropic.chat.options.model:claude-sonnet-4-5}") String anthropicModel,
            @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String ollamaBaseUrl,
            @Value("${spring.ai.ollama.chat.options.model:llama3.1}") String ollamaModel) {
        if ("ollama".equalsIgnoreCase(provider)) {
            return OllamaStreamingChatModel.builder().baseUrl(ollamaBaseUrl).modelName(ollamaModel).build();
        }
        return AnthropicStreamingChatModel.builder().apiKey(resolveAnthropicApiKey(anthropicApiKey)).modelName(anthropicModel).build();
    }

    /**
     * Anthropic has no embeddings API, so - same reasoning as Module 4 - this always runs
     * through Ollama regardless of the active chat provider.
     */
    @Bean
    public dev.langchain4j.model.embedding.EmbeddingModel langchain4jEmbeddingModel(
            @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String ollamaBaseUrl) {
        return OllamaEmbeddingModel.builder().baseUrl(ollamaBaseUrl).modelName("nomic-embed-text").build();
    }

    @Bean
    public EmbeddingStore<TextSegment> langchain4jEmbeddingStore() {
        return new InMemoryEmbeddingStore<>();
    }

    @Bean
    public EmbeddingStoreIngestor langchain4jIngestor(
            dev.langchain4j.model.embedding.EmbeddingModel embeddingModel, EmbeddingStore<TextSegment> embeddingStore) {
        return EmbeddingStoreIngestor.builder()
                // LangChain4j's recursive splitter, unlike Spring AI's TokenTextSplitter
                // (Module 6), supports overlap natively: chunkSize=300, overlap=50 chars.
                .documentSplitter(DocumentSplitters.recursive(300, 50))
                .embeddingModel(embeddingModel)
                .embeddingStore(embeddingStore)
                .build();
    }

    @Bean
    public Assistant assistant(ChatModel langchain4jChatModel) {
        return AiServices.builder(Assistant.class)
                .chatModel(langchain4jChatModel)
                .chatMemoryProvider(id -> MessageWindowChatMemory.builder().id(id).maxMessages(20).build())
                .tools(new TextStatsTool())
                .build();
    }

    @Bean
    public StreamingAssistant streamingAssistant(StreamingChatModel langchain4jStreamingChatModel) {
        return AiServices.builder(StreamingAssistant.class)
                .streamingChatModel(langchain4jStreamingChatModel)
                .build();
    }

    @Bean
    public DocumentAssistant documentAssistant(
            ChatModel langchain4jChatModel,
            dev.langchain4j.model.embedding.EmbeddingModel embeddingModel,
            EmbeddingStore<TextSegment> embeddingStore) {
        ContentRetriever retriever = EmbeddingStoreContentRetriever.builder()
                .embeddingStore(embeddingStore)
                .embeddingModel(embeddingModel)
                .maxResults(3)
                .minScore(0.5)
                .build();
        return AiServices.builder(DocumentAssistant.class)
                .chatModel(langchain4jChatModel)
                .contentRetriever(retriever)
                .build();
    }
}

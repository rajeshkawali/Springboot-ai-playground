package com.rajeshkawali.ai.langchain4j;

import com.rajeshkawali.dto.langchain4j.ChatResponse;
import com.rajeshkawali.dto.langchain4j.IngestResponse;
import com.rajeshkawali.exception.AiServiceException;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.store.embedding.EmbeddingStoreIngestor;
import dev.langchain4j.store.embedding.IngestionResult;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.UUID;

@Service
public class LangChain4jServiceImpl implements LangChain4jService {

    private final Assistant assistant;
    private final StreamingAssistant streamingAssistant;
    private final DocumentAssistant documentAssistant;
    private final EmbeddingStoreIngestor ingestor;

    public LangChain4jServiceImpl(
            Assistant assistant,
            StreamingAssistant streamingAssistant,
            DocumentAssistant documentAssistant,
            EmbeddingStoreIngestor ingestor) {
        this.assistant = assistant;
        this.streamingAssistant = streamingAssistant;
        this.documentAssistant = documentAssistant;
        this.ingestor = ingestor;
    }

    @Override
    public ChatResponse chat(String conversationId, String message) {
        String resolvedId = (conversationId == null || conversationId.isBlank())
                ? UUID.randomUUID().toString() : conversationId;
        try {
            String content = assistant.chat(resolvedId, message);
            return new ChatResponse(resolvedId, content);
        } catch (Exception ex) {
            throw new AiServiceException("LangChain4j chat failed for conversationId=" + resolvedId, ex);
        }
    }

    @Override
    public Flux<String> streamChat(String message) {
        return Flux.create(sink -> {
            try {
                streamingAssistant.chat(message)
                        .onPartialResponse(sink::next)
                        .onCompleteResponse(response -> sink.complete())
                        .onError(sink::error)
                        .start();
            } catch (Exception ex) {
                sink.error(new AiServiceException("LangChain4j streaming chat failed", ex));
            }
        });
    }

    @Override
    public IngestResponse ingestDocument(String text, String source) {
        String effectiveSource = (source == null || source.isBlank()) ? "unnamed" : source;
        try {
            IngestionResult result = ingestor.ingest(Document.from(text));
            Integer tokens = result.tokenUsage() == null ? null : result.tokenUsage().inputTokenCount();
            return new IngestResponse(effectiveSource, tokens == null ? 0 : tokens);
        } catch (Exception ex) {
            throw new AiServiceException("LangChain4j document ingestion failed for " + effectiveSource, ex);
        }
    }

    @Override
    public String queryDocuments(String question) {
        try {
            return documentAssistant.answer(question);
        } catch (Exception ex) {
            throw new AiServiceException("LangChain4j RAG query failed", ex);
        }
    }
}

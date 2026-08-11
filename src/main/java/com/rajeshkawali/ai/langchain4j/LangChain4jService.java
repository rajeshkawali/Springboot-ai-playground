package com.rajeshkawali.ai.langchain4j;

import com.rajeshkawali.dto.langchain4j.ChatResponse;
import com.rajeshkawali.dto.langchain4j.IngestResponse;
import reactor.core.publisher.Flux;

/**
 * Module 9 - LangChain4j Features. Thin adapter from LangChain4j's AI Service proxies to
 * this app's usual service-layer/DTO shape.
 */
public interface LangChain4jService {

    ChatResponse chat(String conversationId, String message);

    Flux<String> streamChat(String message);

    IngestResponse ingestDocument(String text, String source);

    String queryDocuments(String question);
}

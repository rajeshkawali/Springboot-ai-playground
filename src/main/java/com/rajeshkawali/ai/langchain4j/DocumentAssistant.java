package com.rajeshkawali.ai.langchain4j;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/**
 * An AI Service with a {@code ContentRetriever} attached ({@link LangChain4jConfig}) - every
 * call is automatically preceded by a similarity search against the in-memory embedding store,
 * with matching segments injected as context. LangChain4j's RAG wiring, contrasting with
 * Spring AI's {@code QuestionAnswerAdvisor} used for the same purpose in Module 6.
 */
public interface DocumentAssistant {

    @SystemMessage("Answer strictly from the provided context. If it doesn't contain the answer, say so plainly.")
    String answer(@UserMessage String question);
}

package com.rajeshkawali.ai.langchain4j;

import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

/**
 * Same AI Service pattern as {@link Assistant}, but returning {@link TokenStream}: LangChain4j
 * detects the return type and routes the call through the configured {@code StreamingChatModel}
 * instead, delivering tokens via callbacks rather than a reactive publisher - a different
 * streaming style from Spring AI's {@code Flux}-based one (see Module 1).
 */
public interface StreamingAssistant {

    TokenStream chat(@UserMessage String message);
}

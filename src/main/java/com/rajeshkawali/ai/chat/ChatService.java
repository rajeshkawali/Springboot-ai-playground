package com.rajeshkawali.ai.chat;

import com.rajeshkawali.dto.chat.ChatResponse;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import reactor.core.publisher.Flux;

/**
 * Module 1 - Basic Chat.
 * <p>
 * Three distinct interaction modes over the same underlying {@code ChatClient}:
 * a stateless single-turn call, a stateful multi-turn conversation backed by
 * {@link org.springframework.ai.chat.memory.ChatMemory}, and a streamed variant
 * of the conversation.
 */
public interface ChatService {

    /**
     * Single-turn call with no memory: every invocation is independent.
     */
    ChatResponse chat(String message);

    /**
     * Multi-turn call: prior turns for {@code conversationId} are replayed as
     * context. Pass {@code null} to start a new conversation; the generated id
     * is returned on the response so the caller can continue it.
     */
    ChatResponse converse(String conversationId, String message);

    /**
     * Same semantics as {@link #converse}, but the assistant's reply is streamed
     * token-by-token instead of returned as one blocking response.
     */
    Flux<String> streamConverse(String conversationId, String message);

    ConversationHistoryResponse history(String conversationId);

    void clearHistory(String conversationId);
}

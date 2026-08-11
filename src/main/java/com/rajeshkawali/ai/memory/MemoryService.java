package com.rajeshkawali.ai.memory;

import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.dto.memory.MemoryChatResponse;

/**
 * Module 3 - Chat Memory. The same conversational operations (converse / inspect
 * history / clear) run against whichever named {@link org.springframework.ai.chat.memory.ChatMemory}
 * bean {@link MemoryStrategy} points to, so the five strategies in {@link ChatMemoryConfig}
 * can be compared side by side through one API shape.
 */
public interface MemoryService {

    MemoryChatResponse converse(MemoryStrategy strategy, String conversationId, String message);

    ConversationHistoryResponse history(MemoryStrategy strategy, String conversationId);

    void clear(MemoryStrategy strategy, String conversationId);
}

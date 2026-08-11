package com.rajeshkawali.ai.memory;

import com.rajeshkawali.dto.chat.ChatMessageDto;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.dto.memory.MemoryChatResponse;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class MemoryServiceImpl implements MemoryService {

    private static final Logger log = LoggerFactory.getLogger(MemoryServiceImpl.class);

    private static final String SYSTEM_PROMPT = "You are a helpful assistant. Keep replies short.";

    private final ApplicationContext applicationContext;
    private final ChatClient chatClient;

    /**
     * A bare {@code ChatClient} - deliberately not Module 1's {@code ChatClient} bean,
     * which carries a default {@code MessageChatMemoryAdvisor} bound to a single memory.
     * This module attaches a different memory advisor per call depending on
     * {@link MemoryStrategy}, so starting from an unopinionated client avoids writing
     * every turn into two memories at once.
     */
    public MemoryServiceImpl(ApplicationContext applicationContext, ChatClient.Builder chatClientBuilder) {
        this.applicationContext = applicationContext;
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public MemoryChatResponse converse(MemoryStrategy strategy, String conversationId, String message) {
        String resolvedId = resolveConversationId(conversationId);
        log.debug("Memory-backed turn, strategy={}, conversationId={}", strategy.value(), resolvedId);
        try {
            ChatMemory memory = resolveMemory(strategy);
            String content = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(message)
                    .advisors(MessageChatMemoryAdvisor.builder(memory).build())
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, resolvedId))
                    .call()
                    .content();
            return new MemoryChatResponse(resolvedId, strategy.value(), content);
        } catch (Exception ex) {
            throw new AiServiceException(
                    "Memory-backed conversation turn failed for strategy=" + strategy.value(), ex);
        }
    }

    @Override
    public ConversationHistoryResponse history(MemoryStrategy strategy, String conversationId) {
        try {
            var messages = resolveMemory(strategy).get(conversationId).stream()
                    .map(m -> new ChatMessageDto(m.getMessageType().getValue(), m.getText()))
                    .toList();
            return new ConversationHistoryResponse(conversationId, messages);
        } catch (Exception ex) {
            throw new AiServiceException("Reading history failed for strategy=" + strategy.value(), ex);
        }
    }

    @Override
    public void clear(MemoryStrategy strategy, String conversationId) {
        try {
            resolveMemory(strategy).clear(conversationId);
        } catch (Exception ex) {
            throw new AiServiceException("Clearing memory failed for strategy=" + strategy.value(), ex);
        }
    }

    private ChatMemory resolveMemory(MemoryStrategy strategy) {
        return applicationContext.getBean(strategy.value(), ChatMemory.class);
    }

    private String resolveConversationId(String conversationId) {
        return (conversationId == null || conversationId.isBlank()) ? UUID.randomUUID().toString() : conversationId;
    }
}

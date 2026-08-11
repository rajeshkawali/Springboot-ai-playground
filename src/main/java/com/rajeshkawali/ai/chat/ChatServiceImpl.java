package com.rajeshkawali.ai.chat;

import com.rajeshkawali.dto.chat.ChatMessageDto;
import com.rajeshkawali.dto.chat.ChatResponse;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ChatServiceImpl implements ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatServiceImpl.class);

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final String activeProvider;

    public ChatServiceImpl(
            ChatClient chatClient,
            ChatMemory chatMemory,
            @Value("${spring.ai.model.chat:anthropic}") String activeProvider) {
        this.chatClient = chatClient;
        this.chatMemory = chatMemory;
        this.activeProvider = activeProvider;
    }

    @Override
    public ChatResponse chat(String message) {
        log.debug("Stateless chat call, provider={}", activeProvider);
        try {
            var response = chatClient.prompt()
                    .user(message)
                    .call()
                    .chatResponse();
            return toChatResponse(null, response);
        } catch (Exception ex) {
            throw new AiServiceException("Chat completion failed", ex);
        }
    }

    @Override
    public ChatResponse converse(String conversationId, String message) {
        String resolvedId = resolveConversationId(conversationId);
        log.debug("Conversation call, conversationId={}, provider={}", resolvedId, activeProvider);
        try {
            var response = chatClient.prompt()
                    .user(message)
                    .advisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, resolvedId))
                    .call()
                    .chatResponse();
            return toChatResponse(resolvedId, response);
        } catch (Exception ex) {
            throw new AiServiceException("Conversation turn failed for conversationId=" + resolvedId, ex);
        }
    }

    @Override
    public Flux<String> streamConverse(String conversationId, String message) {
        String resolvedId = resolveConversationId(conversationId);
        log.debug("Streaming conversation call, conversationId={}, provider={}", resolvedId, activeProvider);
        return chatClient.prompt()
                .user(message)
                .advisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, resolvedId))
                .stream()
                .content()
                .onErrorMap(ex -> new AiServiceException("Streaming turn failed for conversationId=" + resolvedId, ex));
    }

    @Override
    public ConversationHistoryResponse history(String conversationId) {
        List<Message> messages = chatMemory.get(conversationId);
        List<ChatMessageDto> dtos = messages.stream()
                .map(m -> new ChatMessageDto(m.getMessageType().getValue(), m.getText()))
                .toList();
        return new ConversationHistoryResponse(conversationId, dtos);
    }

    @Override
    public void clearHistory(String conversationId) {
        chatMemory.clear(conversationId);
    }

    private String resolveConversationId(String conversationId) {
        return (conversationId == null || conversationId.isBlank()) ? UUID.randomUUID().toString() : conversationId;
    }

    private ChatResponse toChatResponse(String conversationId, org.springframework.ai.chat.model.ChatResponse response) {
        String content = response.getResult().getOutput().getText();
        String model = response.getMetadata().getModel();
        return new ChatResponse(conversationId, activeProvider, model, content, Instant.now());
    }
}

package com.rajeshkawali.ai.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * {@link ChatMemoryRepository} backed by Redis - Spring AI ships no Redis chat-memory
 * repository out of the box (only a Redis <em>vector store</em>), so this is a small,
 * from-scratch implementation of the extension point Spring AI does define.
 * <p>
 * Messages are stored as flat {role, content} pairs rather than the actual
 * {@code Message} subtypes, since {@link Message} isn't a Jackson-friendly polymorphic
 * type out of the box - reconstructing by {@link org.springframework.ai.chat.messages.MessageType}
 * on read avoids coupling this repository to Spring AI's exact class hierarchy.
 * <p>
 * A conversation's messages live under one string key holding a JSON array; a Redis
 * set tracks known conversation ids for {@link #findConversationIds()}.
 * <p>
 * Uses its own private (classic, {@code com.fasterxml.jackson.databind}) {@link ObjectMapper}
 * rather than injecting one: Spring Boot 4.1 defaults to Jackson 3 (auto-configuring only a
 * {@code tools.jackson.databind.json.JsonMapper} bean), so no {@code com.fasterxml...ObjectMapper}
 * bean exists in the context at all. This is purely an internal Redis storage format, not an
 * HTTP payload, so borrowing the app's web-facing mapper isn't needed anyway.
 */
@Component
public class RedisChatMemoryRepository implements ChatMemoryRepository {

    private static final String KEY_PREFIX = "chat:memory:";
    private static final String INDEX_KEY = "chat:memory:index";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public RedisChatMemoryRepository(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public List<String> findConversationIds() {
        Set<String> ids = redisTemplate.opsForSet().members(INDEX_KEY);
        return ids == null ? List.of() : new ArrayList<>(ids);
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        String json = redisTemplate.opsForValue().get(key(conversationId));
        return (json == null || json.isBlank()) ? List.of() : deserialize(json);
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        redisTemplate.opsForValue().set(key(conversationId), serialize(messages));
        redisTemplate.opsForSet().add(INDEX_KEY, conversationId);
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        redisTemplate.delete(key(conversationId));
        redisTemplate.opsForSet().remove(INDEX_KEY, conversationId);
    }

    private static String key(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    private String serialize(List<Message> messages) {
        try {
            List<StoredMessage> stored = messages.stream()
                    .map(m -> new StoredMessage(m.getMessageType().getValue(), m.getText()))
                    .toList();
            return objectMapper.writeValueAsString(stored);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize chat memory messages for Redis", ex);
        }
    }

    private List<Message> deserialize(String json) {
        try {
            List<StoredMessage> stored = objectMapper.readValue(json, new TypeReference<List<StoredMessage>>() {
            });
            return stored.stream().map(RedisChatMemoryRepository::toMessage).toList();
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize chat memory messages from Redis", ex);
        }
    }

    private static Message toMessage(StoredMessage stored) {
        return switch (stored.type()) {
            case "assistant" -> new AssistantMessage(stored.content());
            case "system" -> new SystemMessage(stored.content());
            default -> new UserMessage(stored.content());
        };
    }

    private record StoredMessage(String type, String content) {
    }
}

package com.rajeshkawali.ai.memory;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises {@link RedisChatMemoryRepository} against a real Redis, matching the
 * {@code redis:7-alpine} image used in docker-compose.yml - not a Mockito fake.
 * <p>
 * {@code disabledWithoutDocker = true} means this class is skipped (not failed) when no
 * Docker daemon is reachable, which is the case in the sandbox this module was built in;
 * it runs for real in any environment with Docker available.
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisChatMemoryRepositoryIntegrationTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    private RedisChatMemoryRepository newRepository() {
        LettuceConnectionFactory connectionFactory =
                new LettuceConnectionFactory(redis.getHost(), redis.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        StringRedisTemplate redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.afterPropertiesSet();
        return new RedisChatMemoryRepository(redisTemplate);
    }

    @Test
    void saveAndFindByConversationId_roundTripsMessagesThroughRealRedis() {
        RedisChatMemoryRepository repository = newRepository();

        repository.saveAll("conv-1", List.of(
                new SystemMessage("be terse"),
                new UserMessage("hi"),
                new AssistantMessage("hello")));

        List<Message> result = repository.findByConversationId("conv-1");

        assertThat(result).hasSize(3);
        assertThat(result.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(result.get(1)).isInstanceOf(UserMessage.class);
        assertThat(result.get(2)).isInstanceOf(AssistantMessage.class);
        assertThat(result.get(2).getText()).isEqualTo("hello");
    }

    @Test
    void findConversationIds_includesEverySavedConversation() {
        RedisChatMemoryRepository repository = newRepository();

        repository.saveAll("conv-a", List.of(new UserMessage("a")));
        repository.saveAll("conv-b", List.of(new UserMessage("b")));

        assertThat(repository.findConversationIds()).contains("conv-a", "conv-b");
    }

    @Test
    void deleteByConversationId_removesMessagesAndIndexEntry() {
        RedisChatMemoryRepository repository = newRepository();
        repository.saveAll("conv-1", List.of(new UserMessage("hi")));

        repository.deleteByConversationId("conv-1");

        assertThat(repository.findByConversationId("conv-1")).isEmpty();
        assertThat(repository.findConversationIds()).doesNotContain("conv-1");
    }
}

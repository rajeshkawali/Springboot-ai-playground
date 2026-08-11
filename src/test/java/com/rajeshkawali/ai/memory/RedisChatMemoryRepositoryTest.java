package com.rajeshkawali.ai.memory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisChatMemoryRepositoryTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private SetOperations<String, String> setOperations;

    private RedisChatMemoryRepository repository;

    @BeforeEach
    void setUp() {
        repository = new RedisChatMemoryRepository(redisTemplate);
    }

    @Test
    void saveAll_writesJsonUnderConversationKeyAndIndexesId() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        repository.saveAll("conv-1", List.of(new UserMessage("hi")));

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq("chat:memory:conv-1"), jsonCaptor.capture());
        assertThat(jsonCaptor.getValue()).contains("\"type\":\"user\"").contains("\"content\":\"hi\"");
        verify(setOperations).add("chat:memory:index", "conv-1");
    }

    @Test
    void saveAll_thenFindByConversationId_roundTripsMessagesByRole() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        Map<String, String> fakeStore = new HashMap<>();
        doAnswer(inv -> fakeStore.put(inv.getArgument(0), inv.getArgument(1)))
                .when(valueOperations).set(anyString(), anyString());
        when(valueOperations.get(anyString())).thenAnswer(inv -> fakeStore.get((String) inv.getArgument(0)));

        repository.saveAll("conv-1", List.of(
                new SystemMessage("sys"), new UserMessage("hi"), new AssistantMessage("hello")));
        List<Message> result = repository.findByConversationId("conv-1");

        assertThat(result).hasSize(3);
        assertThat(result.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(result.get(0).getText()).isEqualTo("sys");
        assertThat(result.get(1)).isInstanceOf(UserMessage.class);
        assertThat(result.get(2)).isInstanceOf(AssistantMessage.class);
        assertThat(result.get(2).getText()).isEqualTo("hello");
    }

    @Test
    void findByConversationId_returnsEmptyListWhenNothingStored() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("chat:memory:conv-x")).thenReturn(null);

        assertThat(repository.findByConversationId("conv-x")).isEmpty();
    }

    @Test
    void findConversationIds_returnsIndexSetMembers() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(setOperations.members("chat:memory:index")).thenReturn(Set.of("a", "b"));

        assertThat(repository.findConversationIds()).containsExactlyInAnyOrder("a", "b");
    }

    @Test
    void deleteByConversationId_deletesKeyAndRemovesFromIndex() {
        when(redisTemplate.opsForSet()).thenReturn(setOperations);

        repository.deleteByConversationId("conv-1");

        verify(redisTemplate).delete("chat:memory:conv-1");
        verify(setOperations).remove("chat:memory:index", "conv-1");
    }
}

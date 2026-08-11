package com.rajeshkawali.ai.memory;

import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.dto.memory.MemoryChatResponse;
import com.rajeshkawali.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.context.ApplicationContext;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemoryServiceImplTest {

    @Mock
    private ApplicationContext applicationContext;
    @Mock
    private ChatClient.Builder chatClientBuilder;
    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;
    @Mock
    private ChatMemory chatMemory;

    private MemoryServiceImpl service;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        service = new MemoryServiceImpl(applicationContext, chatClientBuilder);

        lenient().when(chatClient.prompt()).thenReturn(requestSpec);
        lenient().when(requestSpec.system(anyString())).thenReturn(requestSpec);
        lenient().when(requestSpec.user(anyString())).thenReturn(requestSpec);
        lenient().when(requestSpec.advisors(any(Advisor.class))).thenReturn(requestSpec);
        lenient().when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        lenient().when(requestSpec.call()).thenReturn(callResponseSpec);
    }

    @Test
    void converse_resolvesMemoryBeanByStrategyName() {
        when(applicationContext.getBean("redis", ChatMemory.class)).thenReturn(chatMemory);
        when(callResponseSpec.content()).thenReturn("hello");

        MemoryChatResponse response = service.converse(MemoryStrategy.REDIS, "conv-1", "hi");

        assertThat(response.strategy()).isEqualTo("redis");
        assertThat(response.conversationId()).isEqualTo("conv-1");
        assertThat(response.content()).isEqualTo("hello");
        verify(applicationContext).getBean("redis", ChatMemory.class);
    }

    @Test
    void converse_generatesConversationIdWhenNoneProvided() {
        when(applicationContext.getBean("in-memory", ChatMemory.class)).thenReturn(chatMemory);
        when(callResponseSpec.content()).thenReturn("hello");

        MemoryChatResponse response = service.converse(MemoryStrategy.IN_MEMORY, null, "hi");

        assertThat(response.conversationId()).isNotBlank();
    }

    @Test
    void history_mapsMemoryMessagesToDtos() {
        when(applicationContext.getBean("window", ChatMemory.class)).thenReturn(chatMemory);
        when(chatMemory.get("conv-1")).thenReturn(List.of(new UserMessage("hi")));

        ConversationHistoryResponse response = service.history(MemoryStrategy.WINDOW, "conv-1");

        assertThat(response.conversationId()).isEqualTo("conv-1");
        assertThat(response.messages()).hasSize(1);
        assertThat(response.messages().get(0).role()).isEqualTo("user");
        assertThat(response.messages().get(0).content()).isEqualTo("hi");
    }

    @Test
    void clear_delegatesToResolvedMemory() {
        when(applicationContext.getBean("summary", ChatMemory.class)).thenReturn(chatMemory);

        service.clear(MemoryStrategy.SUMMARY, "conv-1");

        verify(chatMemory).clear("conv-1");
    }

    @Test
    void converse_wrapsProviderFailureInAiServiceException() {
        when(applicationContext.getBean("jdbc", ChatMemory.class)).thenReturn(chatMemory);
        when(requestSpec.call()).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> service.converse(MemoryStrategy.JDBC, "conv-1", "hi"))
                .isInstanceOf(AiServiceException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }
}

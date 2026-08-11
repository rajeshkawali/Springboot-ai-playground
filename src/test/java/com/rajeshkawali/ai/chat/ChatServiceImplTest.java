package com.rajeshkawali.ai.chat;

import com.rajeshkawali.dto.chat.ChatResponse;
import com.rajeshkawali.dto.chat.ConversationHistoryResponse;
import com.rajeshkawali.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.Generation;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceImplTest {

    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;
    @Mock
    private ChatClient.StreamResponseSpec streamResponseSpec;
    @Mock
    private ChatMemory chatMemory;

    private ChatServiceImpl chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatServiceImpl(chatClient, chatMemory, "anthropic");
    }

    private static org.springframework.ai.chat.model.ChatResponse aiResponse(String text, String model) {
        return org.springframework.ai.chat.model.ChatResponse.builder()
                .generations(List.of(new Generation(new AssistantMessage(text))))
                .metadata(ChatResponseMetadata.builder().model(model).build())
                .build();
    }

    @Test
    void chat_returnsContentAndProviderMetadata_withNoConversationId() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatResponse()).thenReturn(aiResponse("Hello there", "claude-sonnet-4-5"));

        ChatResponse result = chatService.chat("hi");

        assertThat(result.content()).isEqualTo("Hello there");
        assertThat(result.provider()).isEqualTo("anthropic");
        assertThat(result.model()).isEqualTo("claude-sonnet-4-5");
        assertThat(result.conversationId()).isNull();
    }

    @Test
    void chat_wrapsProviderFailureInAiServiceException() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenThrow(new RuntimeException("upstream 500"));

        assertThatThrownBy(() -> chatService.chat("hi"))
                .isInstanceOf(AiServiceException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }

    @SuppressWarnings("unchecked")
    @Test
    void converse_generatesConversationIdWhenNoneProvided() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Advisor.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatResponse()).thenReturn(aiResponse("Hi again", "claude-sonnet-4-5"));

        ChatResponse result = chatService.converse(null, "hi");

        assertThat(result.conversationId()).isNotBlank();
    }

    @SuppressWarnings("unchecked")
    @Test
    void converse_reusesProvidedConversationId() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Advisor.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatResponse()).thenReturn(aiResponse("continuing", "claude-sonnet-4-5"));

        ChatResponse result = chatService.converse("conv-42", "hi again");

        assertThat(result.conversationId()).isEqualTo("conv-42");
    }

    @SuppressWarnings("unchecked")
    @Test
    void streamConverse_emitsTokensFromChatClient() {
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Advisor.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamResponseSpec);
        when(streamResponseSpec.content()).thenReturn(Flux.just("Hel", "lo"));

        StepVerifier.create(chatService.streamConverse("conv-1", "hi"))
                .expectNext("Hel")
                .expectNext("lo")
                .verifyComplete();
    }

    @Test
    void history_mapsChatMemoryMessagesToDtos() {
        when(chatMemory.get("conv-1")).thenReturn(List.of(
                new UserMessage("hi"),
                new AssistantMessage("hello")));

        ConversationHistoryResponse response = chatService.history("conv-1");

        assertThat(response.conversationId()).isEqualTo("conv-1");
        assertThat(response.messages()).hasSize(2);
        assertThat(response.messages().get(0).role()).isEqualTo("user");
        assertThat(response.messages().get(0).content()).isEqualTo("hi");
        assertThat(response.messages().get(1).role()).isEqualTo("assistant");
        assertThat(response.messages().get(1).content()).isEqualTo("hello");
    }

    @Test
    void clearHistory_delegatesToChatMemory() {
        chatService.clearHistory("conv-1");

        verify(chatMemory).clear("conv-1");
    }
}

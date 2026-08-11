package com.rajeshkawali.ai.memory;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SummaryChatMemoryTest {

    @Mock
    private ChatMemoryRepository repository;
    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    private SummaryChatMemory memory;

    @BeforeEach
    void setUp() {
        memory = new SummaryChatMemory(repository, chatClient, 2);
    }

    @Test
    void add_belowThreshold_storesVerbatimWithoutCallingTheModel() {
        when(repository.findByConversationId("conv-1")).thenReturn(List.of());

        memory.add("conv-1", List.of(new UserMessage("hi")));

        verify(repository).saveAll("conv-1", List.of(new UserMessage("hi")));
        verifyNoInteractions(chatClient);
    }

    @Test
    void add_overflow_summarizesOldestMessagesAndKeepsNewestRaw() {
        when(repository.findByConversationId("conv-1")).thenReturn(List.of(
                new UserMessage("turn1"), new AssistantMessage("reply1"),
                new UserMessage("turn2"), new AssistantMessage("reply2")));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("Summary of early turns.");

        memory.add("conv-1", List.of(new UserMessage("turn3"), new AssistantMessage("reply3")));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Message>> savedCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(eq("conv-1"), savedCaptor.capture());
        List<Message> saved = savedCaptor.getValue();

        assertThat(saved).hasSize(3); // 1 summary message + 2 kept raw (rawWindowSize=2)
        assertThat(saved.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(saved.get(0).getText()).isEqualTo(SummaryChatMemory.SUMMARY_MARKER + "Summary of early turns.");
        assertThat(saved.get(1).getText()).isEqualTo("turn3");
        assertThat(saved.get(2).getText()).isEqualTo("reply3");
    }

    @Test
    void add_withExistingSummary_forwardsPriorSummaryTextIntoTheUpdatePrompt() {
        Message existingSummary = new SystemMessage(SummaryChatMemory.SUMMARY_MARKER + "earlier discussion about X");
        when(repository.findByConversationId("conv-1")).thenReturn(List.of(
                existingSummary,
                new UserMessage("turn1"), new AssistantMessage("reply1"),
                new UserMessage("turn2"), new AssistantMessage("reply2")));
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.content()).thenReturn("Updated summary.");

        memory.add("conv-1", List.of(new UserMessage("turn3"), new AssistantMessage("reply3")));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec).user(promptCaptor.capture());
        assertThat(promptCaptor.getValue()).contains("earlier discussion about X");
    }

    @Test
    void get_delegatesToRepository() {
        when(repository.findByConversationId("conv-1")).thenReturn(List.of(new UserMessage("hi")));

        assertThat(memory.get("conv-1")).hasSize(1);
    }

    @Test
    void clear_delegatesToRepository() {
        memory.clear("conv-1");

        verify(repository).deleteByConversationId("conv-1");
    }
}

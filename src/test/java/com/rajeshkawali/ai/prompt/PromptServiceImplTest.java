package com.rajeshkawali.ai.prompt;

import com.rajeshkawali.dto.prompt.ChainPromptResponse;
import com.rajeshkawali.dto.prompt.FewShotExample;
import com.rajeshkawali.dto.prompt.PromptResponse;
import com.rajeshkawali.dto.prompt.ProductReview;
import com.rajeshkawali.exception.AiServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PromptServiceImplTest {

    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    private PromptServiceImpl promptService;

    @BeforeEach
    void setUp() {
        promptService = new PromptServiceImpl(chatClient);
        lenient().when(chatClient.prompt()).thenReturn(requestSpec);
        lenient().when(requestSpec.user(anyString())).thenReturn(requestSpec);
        lenient().when(requestSpec.system(anyString())).thenReturn(requestSpec);
        lenient().when(requestSpec.messages(any(Message.class))).thenReturn(requestSpec);
        lenient().when(requestSpec.messages(anyList())).thenReturn(requestSpec);
        lenient().when(requestSpec.call()).thenReturn(callResponseSpec);
    }

    @Test
    void rolePrompt_includesSystemAndAssistantPrefillWhenPresent() {
        when(callResponseSpec.content()).thenReturn("assistant reply");

        PromptResponse response = promptService.rolePrompt("be terse", "hi", "Sure,");

        verify(requestSpec).system("be terse");
        verify(requestSpec).user("hi");
        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(requestSpec).messages(messageCaptor.capture());
        assertThat(messageCaptor.getValue()).isInstanceOf(AssistantMessage.class);
        assertThat(messageCaptor.getValue().getText()).isEqualTo("Sure,");

        assertThat(response.content()).isEqualTo("assistant reply");
        assertThat(response.renderedPrompt())
                .contains("SYSTEM: be terse")
                .contains("USER: hi")
                .contains("ASSISTANT (prefill): Sure,");
    }

    @Test
    void rolePrompt_omitsOptionalSectionsWhenAbsent() {
        when(callResponseSpec.content()).thenReturn("reply");

        PromptResponse response = promptService.rolePrompt(null, "just a question", null);

        verify(requestSpec, never()).system(anyString());
        verify(requestSpec, never()).messages(any(Message.class));
        assertThat(response.renderedPrompt()).doesNotContain("SYSTEM").doesNotContain("ASSISTANT");
    }

    @Test
    void templatePrompt_rendersVariablesBeforeSending() {
        when(callResponseSpec.content()).thenReturn("Bonjour le monde");

        PromptResponse response = promptService.templatePrompt(
                "Translate '{text}' into {language}.",
                Map.of("text", "hello world", "language", "French"));

        assertThat(response.renderedPrompt()).isEqualTo("Translate 'hello world' into French.");
        verify(requestSpec).user("Translate 'hello world' into French.");
        assertThat(response.content()).isEqualTo("Bonjour le monde");
    }

    @Test
    void fewShotPrompt_buildsAlternatingUserAssistantMessagesEndingInQuestion() {
        when(callResponseSpec.content()).thenReturn("positive");

        PromptResponse response = promptService.fewShotPrompt(
                "Classify sentiment.",
                List.of(new FewShotExample("I love it", "positive"), new FewShotExample("I hate it", "negative")),
                "It's fine I guess");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Message>> messagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(requestSpec).messages(messagesCaptor.capture());
        List<Message> messages = messagesCaptor.getValue();

        assertThat(messages).hasSize(6); // instruction + 2*(input/output) + question
        assertThat(messages.get(0).getMessageType()).isEqualTo(MessageType.SYSTEM);
        assertThat(messages.get(1).getMessageType()).isEqualTo(MessageType.USER);
        assertThat(messages.get(2).getMessageType()).isEqualTo(MessageType.ASSISTANT);
        assertThat(messages.get(5).getText()).isEqualTo("It's fine I guess");
        assertThat(response.content()).isEqualTo("positive");
    }

    @Test
    void structuredPrompt_returnsEntityFromChatClient() {
        ProductReview expected = new ProductReview("Widget", 4, "positive", List.of("durable"), List.of("pricey"));
        when(callResponseSpec.entity(ProductReview.class)).thenReturn(expected);

        ProductReview result = promptService.structuredPrompt("The widget is durable but pricey, 4/5.");

        assertThat(result).isEqualTo(expected);
    }

    @Test
    void chainPrompt_feedsFirstCallOutputIntoSecondCallInput() {
        when(callResponseSpec.content()).thenReturn("- point one\n- point two", "Executive summary text");

        ChainPromptResponse response = promptService.chainPrompt("a long article");

        assertThat(response.originalText()).isEqualTo("a long article");
        assertThat(response.keyPoints()).isEqualTo("- point one\n- point two");
        assertThat(response.finalSummary()).isEqualTo("Executive summary text");

        ArgumentCaptor<String> userCaptor = ArgumentCaptor.forClass(String.class);
        verify(requestSpec, times(2)).user(userCaptor.capture());
        assertThat(userCaptor.getAllValues().get(0)).isEqualTo("a long article");
        // ST4's renderer normalizes embedded newlines to the platform line separator,
        // so assert on individual lines rather than a raw "\n"-joined substring.
        assertThat(userCaptor.getAllValues().get(1)).contains("- point one").contains("- point two");
    }

    @Test
    void rolePrompt_wrapsProviderFailureInAiServiceException() {
        when(requestSpec.call()).thenThrow(new RuntimeException("upstream down"));

        assertThatThrownBy(() -> promptService.rolePrompt(null, "hi", null))
                .isInstanceOf(AiServiceException.class)
                .hasCauseInstanceOf(RuntimeException.class);
    }
}

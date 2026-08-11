package com.rajeshkawali.ai.prompt;

import com.rajeshkawali.dto.prompt.*;
import com.rajeshkawali.exception.AiServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PromptServiceImpl implements PromptService {

    private static final Logger log = LoggerFactory.getLogger(PromptServiceImpl.class);

    private static final String CHAIN_EXTRACT_SYSTEM =
            "You are an expert analyst. Extract the 3-5 most important key points from " +
            "the given text as a concise bulleted list. Output nothing else.";

    private static final String CHAIN_SUMMARIZE_TEMPLATE = """
            Compose a single, concise executive-summary paragraph based on these key points. \
            Do not simply restate the bullets - synthesize them into flowing prose.

            Key points:
            {keyPoints}""";

    private final ChatClient chatClient;

    public PromptServiceImpl(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @Override
    public PromptResponse rolePrompt(String system, String user, String assistantPrefill) {
        try {
            var spec = chatClient.prompt().user(user);
            if (hasText(system)) {
                spec = spec.system(system);
            }
            if (hasText(assistantPrefill)) {
                spec = spec.messages(new AssistantMessage(assistantPrefill));
            }
            String content = spec.call().content();

            StringBuilder rendered = new StringBuilder();
            if (hasText(system)) {
                rendered.append("SYSTEM: ").append(system).append("\n\n");
            }
            rendered.append("USER: ").append(user);
            if (hasText(assistantPrefill)) {
                rendered.append("\n\nASSISTANT (prefill): ").append(assistantPrefill);
            }
            return new PromptResponse(rendered.toString(), content);
        } catch (Exception ex) {
            throw new AiServiceException("Role-based prompt failed", ex);
        }
    }

    @Override
    public PromptResponse templatePrompt(String template, Map<String, Object> variables) {
        Map<String, Object> resolvedVariables = variables == null ? Map.of() : variables;
        String rendered = PromptTemplate.builder()
                .template(template)
                .variables(resolvedVariables)
                .build()
                .render();
        try {
            String content = chatClient.prompt().user(rendered).call().content();
            return new PromptResponse(rendered, content);
        } catch (Exception ex) {
            throw new AiServiceException("Template prompt failed", ex);
        }
    }

    @Override
    public PromptResponse fewShotPrompt(String instruction, List<FewShotExample> examples, String question) {
        List<Message> messages = new ArrayList<>();
        if (hasText(instruction)) {
            messages.add(new SystemMessage(instruction));
        }
        for (FewShotExample example : examples) {
            messages.add(new UserMessage(example.input()));
            messages.add(new AssistantMessage(example.output()));
        }
        messages.add(new UserMessage(question));

        try {
            String content = chatClient.prompt().messages(messages).call().content();
            String rendered = messages.stream()
                    .map(m -> m.getMessageType().getValue().toUpperCase() + ": " + m.getText())
                    .collect(Collectors.joining("\n\n"));
            return new PromptResponse(rendered, content);
        } catch (Exception ex) {
            throw new AiServiceException("Few-shot prompt failed", ex);
        }
    }

    @Override
    public ProductReview structuredPrompt(String text) {
        try {
            return chatClient.prompt()
                    .system("You analyze product reviews and extract structured data from free text.")
                    .user(text)
                    .call()
                    .entity(ProductReview.class);
        } catch (Exception ex) {
            throw new AiServiceException("Structured prompt failed", ex);
        }
    }

    @Override
    public ChainPromptResponse chainPrompt(String text) {
        try {
            log.debug("Prompt chain stage 1: extract key points");
            String keyPoints = chatClient.prompt()
                    .system(CHAIN_EXTRACT_SYSTEM)
                    .user(text)
                    .call()
                    .content();

            log.debug("Prompt chain stage 2: summarize key points");
            String summaryPrompt = PromptTemplate.builder()
                    .template(CHAIN_SUMMARIZE_TEMPLATE)
                    .variables(Map.of("keyPoints", keyPoints))
                    .build()
                    .render();
            String finalSummary = chatClient.prompt().user(summaryPrompt).call().content();

            return new ChainPromptResponse(text, keyPoints, finalSummary);
        } catch (Exception ex) {
            throw new AiServiceException("Prompt chain failed", ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

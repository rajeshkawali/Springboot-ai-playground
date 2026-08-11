package com.rajeshkawali.ai.structuredoutput;

import com.rajeshkawali.dto.structuredoutput.ProjectPlan;
import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

@Service
public class StructuredOutputServiceImpl implements StructuredOutputService {

    private static final String SYSTEM_PROMPT =
            "Extract a structured project plan from the description. Assign each task a sensible priority and a few relevant tags.";

    private final ChatClient chatClient;
    private final BeanOutputConverter<ProjectPlan> converter = new BeanOutputConverter<>(ProjectPlan.class);

    public StructuredOutputServiceImpl(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public ProjectPlan extractProjectPlan(String description) {
        try {
            return chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(description)
                    .call()
                    .entity(ProjectPlan.class);
        } catch (Exception ex) {
            throw new AiServiceException("Structured output extraction failed", ex);
        }
    }

    @Override
    public String getJsonSchema() {
        return converter.getJsonSchema();
    }
}

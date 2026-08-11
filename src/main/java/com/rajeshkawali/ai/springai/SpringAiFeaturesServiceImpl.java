package com.rajeshkawali.ai.springai;

import com.rajeshkawali.exception.AiServiceException;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class SpringAiFeaturesServiceImpl implements SpringAiFeaturesService {

    private final ChatClient chatClient;
    private final CurrentTimeTool currentTimeTool;

    public SpringAiFeaturesServiceImpl(ChatClient.Builder chatClientBuilder, CurrentTimeTool currentTimeTool) {
        this.chatClient = chatClientBuilder.build();
        this.currentTimeTool = currentTimeTool;
    }

    @Override
    public String toolCallingDemo(String userMessage) {
        try {
            return chatClient.prompt()
                    .user(userMessage)
                    .tools(currentTimeTool)
                    .call()
                    .content();
        } catch (Exception ex) {
            throw new AiServiceException("Tool-calling demo failed", ex);
        }
    }
}

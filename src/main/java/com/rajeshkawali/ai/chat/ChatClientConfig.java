package com.rajeshkawali.ai.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the single autoconfigured {@link ChatClient.Builder} - backed by whichever
 * {@code ChatModel} {@code spring.ai.model.chat} selected (Anthropic or Ollama) - into an
 * application-wide {@link ChatClient} with the default system prompt.
 * <p>
 * Deliberately carries <b>no</b> default memory advisor. An earlier version attached
 * {@code MessageChatMemoryAdvisor} here as a default, which meant every caller of this
 * shared bean - including {@code ChatServiceImpl.chat()} (explicitly stateless) and all of
 * {@code PromptServiceImpl}'s endpoints (which were never meant to carry memory at all) -
 * ran through it, and both crashed with "conversationId cannot be null" the first time they
 * were exercised against a live model. Callers that do want memory attach
 * {@code MessageChatMemoryAdvisor} themselves, per call, with an explicit conversation id -
 * see {@code ChatServiceImpl.converse()}, which does exactly that, the same pattern
 * {@code MemoryServiceImpl} (Module 3) already used.
 */
@Configuration
public class ChatClientConfig {

    private static final String DEFAULT_SYSTEM_PROMPT = """
            You are a helpful, concise assistant inside the Enterprise AI Playground, \
            an educational reference application. Answer directly and avoid unnecessary \
            preamble.""";

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(DEFAULT_SYSTEM_PROMPT)
                .build();
    }
}

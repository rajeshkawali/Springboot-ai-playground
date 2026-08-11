package com.rajeshkawali.ai.memory;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * Module 3 - Chat Memory: five named {@link ChatMemory} beans, one per strategy, all
 * looked up by name (matching {@link MemoryStrategy#value()}) in
 * {@code MemoryServiceImpl} rather than injected as a single ambiguous collection.
 * <p>
 * Defining any {@code ChatMemory} bean here causes Spring AI's own
 * {@code ChatMemoryAutoConfiguration} default bean to back off entirely
 * ({@code @ConditionalOnMissingBean}), so {@code in-memory} below - marked
 * {@link Primary} - transparently becomes the bean Module 1's {@code ChatClientConfig}
 * already injects by type. Its behaviour is unchanged: still an in-memory, 20-message
 * window, just now defined explicitly instead of by an autoconfiguration default.
 */
@Configuration
public class ChatMemoryConfig {

    /** Matches Spring AI's own {@code MessageWindowChatMemory} default, made explicit. */
    private static final int DEFAULT_WINDOW = 20;

    /** Small enough that trimming is visible within a handful of demo turns. */
    private static final int SMALL_WINDOW = 6;

    /** Raw messages kept verbatim before {@link SummaryChatMemory} folds the rest into a summary. */
    private static final int SUMMARY_RAW_WINDOW = 4;

    @Bean("in-memory")
    @Primary
    public ChatMemory inMemoryChatMemory() {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(DEFAULT_WINDOW)
                .build();
    }

    @Bean("window")
    public ChatMemory windowChatMemory() {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(SMALL_WINDOW)
                .build();
    }

    @Bean("redis")
    public ChatMemory redisChatMemory(RedisChatMemoryRepository redisChatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(redisChatMemoryRepository)
                .maxMessages(DEFAULT_WINDOW)
                .build();
    }

    /**
     * Deliberately not the framework's autoconfigured {@code JdbcChatMemoryRepository}
     * bean (excluded in application.yml) - that bean resolves its SQL dialect against a
     * live connection at construction time, which would crash startup with no Postgres
     * running. {@code @Lazy} here defers construction (and that connection attempt)
     * until the "jdbc" strategy is actually used.
     */
    @Bean
    @Lazy
    public JdbcChatMemoryRepository jdbcChatMemoryRepository(JdbcTemplate jdbcTemplate, DataSource dataSource) {
        return JdbcChatMemoryRepository.builder()
                .jdbcTemplate(jdbcTemplate)
                .dataSource(dataSource)
                .build();
    }

    @Bean("jdbc")
    @Lazy
    public ChatMemory jdbcChatMemory(JdbcChatMemoryRepository jdbcChatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(jdbcChatMemoryRepository)
                .maxMessages(DEFAULT_WINDOW)
                .build();
    }

    @Bean("summary")
    public ChatMemory summaryChatMemory(ChatClient.Builder chatClientBuilder) {
        return new SummaryChatMemory(new InMemoryChatMemoryRepository(), chatClientBuilder.build(), SUMMARY_RAW_WINDOW);
    }
}

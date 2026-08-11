package com.rajeshkawali.ai.memory;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.prompt.PromptTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * A {@link ChatMemory} that keeps only the most recent {@code rawWindowSize} messages
 * verbatim; anything older is folded into a single running summary (an LLM call) instead
 * of being dropped outright, the way {@link org.springframework.ai.chat.memory.MessageWindowChatMemory}
 * would. The summary is stored as a specially-marked leading {@link SystemMessage} in the
 * same {@link ChatMemoryRepository}, so no separate storage is needed.
 * <p>
 * This trades an extra LLM call on overflow for a much longer effective memory horizon
 * than a raw window can offer at a fixed token budget - the same tradeoff behind
 * LangChain's {@code ConversationSummaryBufferMemory}.
 */
public class SummaryChatMemory implements ChatMemory {

    // Package-private (not private) so tests can assert against it without duplicating the literal.
    static final String SUMMARY_MARKER = "[Conversation summary so far]: ";

    private static final String SUMMARY_TEMPLATE = """
            Update the running summary of this conversation to fold in the new messages \
            below. Keep it concise - a few sentences at most, third person, factual.

            Existing summary: {existingSummary}

            New messages:
            {transcript}""";

    private final ChatMemoryRepository repository;
    private final ChatClient chatClient;
    private final int rawWindowSize;

    public SummaryChatMemory(ChatMemoryRepository repository, ChatClient chatClient, int rawWindowSize) {
        this.repository = repository;
        this.chatClient = chatClient;
        this.rawWindowSize = rawWindowSize;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        List<Message> combined = new ArrayList<>(repository.findByConversationId(conversationId));
        combined.addAll(messages);
        repository.saveAll(conversationId, compact(combined));
    }

    @Override
    public List<Message> get(String conversationId) {
        return repository.findByConversationId(conversationId);
    }

    @Override
    public void clear(String conversationId) {
        repository.deleteByConversationId(conversationId);
    }

    private List<Message> compact(List<Message> combined) {
        String existingSummary = null;
        List<Message> rest = combined;
        if (!combined.isEmpty() && isSummary(combined.get(0))) {
            existingSummary = combined.get(0).getText().substring(SUMMARY_MARKER.length());
            rest = combined.subList(1, combined.size());
        }

        if (rest.size() <= rawWindowSize) {
            return combined;
        }

        int overflow = rest.size() - rawWindowSize;
        List<Message> toSummarize = rest.subList(0, overflow);
        List<Message> keep = rest.subList(overflow, rest.size());

        String newSummary = summarize(existingSummary, toSummarize);

        List<Message> result = new ArrayList<>();
        result.add(new SystemMessage(SUMMARY_MARKER + newSummary));
        result.addAll(keep);
        return result;
    }

    private boolean isSummary(Message message) {
        return message.getMessageType() == MessageType.SYSTEM && message.getText().startsWith(SUMMARY_MARKER);
    }

    private String summarize(String existingSummary, List<Message> toSummarize) {
        String transcript = toSummarize.stream()
                .map(m -> m.getMessageType().getValue() + ": " + m.getText())
                .collect(Collectors.joining("\n"));

        String promptText = PromptTemplate.builder()
                .template(SUMMARY_TEMPLATE)
                .variables(Map.of(
                        "existingSummary", existingSummary == null ? "(none yet)" : existingSummary,
                        "transcript", transcript))
                .build()
                .render();

        return chatClient.prompt().user(promptText).call().content();
    }
}

package com.rajeshkawali.ai.langchain4j;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/**
 * A LangChain4j "AI Service" - a plain interface LangChain4j implements at runtime with a
 * dynamic proxy, deriving prompt construction, memory lookup, and tool wiring entirely from
 * annotations and the configuration passed to {@link dev.langchain4j.service.AiServices}.
 * There is no equivalent to this declarative style in Spring AI's fluent {@code ChatClient}.
 */
public interface Assistant {

    @SystemMessage("You are a helpful, concise assistant. Use tools when they let you answer more accurately.")
    String chat(@MemoryId String conversationId, @UserMessage String message);
}

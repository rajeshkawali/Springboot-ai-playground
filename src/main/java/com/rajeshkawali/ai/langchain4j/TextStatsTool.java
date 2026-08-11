package com.rajeshkawali.ai.langchain4j;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/**
 * LangChain4j's own tool-calling annotations - {@code @Tool}/{@code @P}, distinct from
 * Spring AI's {@code @Tool}/{@code @ToolParam} used for the same purpose in Module 8, but the
 * same underlying idea: derive a callable schema from a plain Java method.
 */
public class TextStatsTool {

    @Tool("Count words and characters in a piece of text")
    public String countStats(@P("the text to analyze") String text) {
        int words = text.isBlank() ? 0 : text.trim().split("\\s+").length;
        return "words=" + words + ", characters=" + text.length();
    }
}

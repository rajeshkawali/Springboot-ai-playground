package com.rajeshkawali.ai.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * "Java Methods" as tools: plain string-processing methods, no external dependency of any
 * kind - the whole point is that any ordinary Java method can become a callable tool once
 * annotated, nothing special about the method body itself.
 */
@Component
public class TextUtilsTool {

    @Tool(description = "Reverse a string")
    public String reverse(@ToolParam(description = "text to reverse") String text) {
        return new StringBuilder(text).reverse().toString();
    }

    @Tool(description = "Convert text to upper case")
    public String toUpperCase(@ToolParam(description = "text to convert") String text) {
        return text.toUpperCase(Locale.ROOT);
    }

    @Tool(description = "Count the vowels in a piece of text")
    public String countVowels(@ToolParam(description = "text to analyze") String text) {
        long count = text.chars().filter(c -> "aeiouAEIOU".indexOf(c) >= 0).count();
        return "Vowel count: " + count;
    }
}

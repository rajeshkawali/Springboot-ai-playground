package com.rajeshkawali.ai.prompt;

import com.rajeshkawali.dto.prompt.*;

import java.util.List;
import java.util.Map;

/**
 * Module 2 - Prompt Engineering. Every method builds a prompt a different way
 * over the same {@code ChatClient} wired in Module 1, to isolate one concept at a time.
 */
public interface PromptService {

    /**
     * System / User / Assistant roles as three explicit message types, including
     * optional assistant-message priming (prefill).
     */
    PromptResponse rolePrompt(String system, String user, String assistantPrefill);

    /**
     * Renders a {@code {variable}}-style template with the given values, then sends
     * the rendered text as the user message.
     */
    PromptResponse templatePrompt(String template, Map<String, Object> variables);

    /**
     * Prepends input/output example pairs as alternating user/assistant messages
     * before the real question, steering the model's answer style with examples
     * instead of instructions.
     */
    PromptResponse fewShotPrompt(String instruction, List<FewShotExample> examples, String question);

    /**
     * Asks the model to analyze free text and return it as a typed {@link ProductReview}
     * via {@code ChatClient.entity()} - schema-driven format instructions, zero manual JSON parsing.
     */
    ProductReview structuredPrompt(String text);

    /**
     * Two sequential prompts where the first call's output becomes the second call's
     * input: extract key points, then compose a summary from them.
     */
    ChainPromptResponse chainPrompt(String text);
}

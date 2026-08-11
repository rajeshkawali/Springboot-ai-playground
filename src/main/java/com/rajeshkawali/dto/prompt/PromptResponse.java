package com.rajeshkawali.dto.prompt;

/**
 * @param renderedPrompt exactly what was sent to the model - shown for transparency,
 *                        not something a real API would normally echo back
 * @param content        the model's reply
 */
public record PromptResponse(String renderedPrompt, String content) {
}

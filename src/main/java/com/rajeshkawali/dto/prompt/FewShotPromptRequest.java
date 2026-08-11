package com.rajeshkawali.dto.prompt;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * @param instruction optional system-level instruction framing the task
 * @param examples    input/output pairs shown to the model before the real question
 * @param question    the real question, answered in the style of the examples
 */
public record FewShotPromptRequest(

        String instruction,

        @NotEmpty(message = "must contain at least one example")
        List<@Valid FewShotExample> examples,

        @NotBlank(message = "must not be blank")
        String question) {
}

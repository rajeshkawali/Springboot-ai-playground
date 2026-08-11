package com.rajeshkawali.dto.prompt;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/**
 * @param template  a {@code {variable}}-style template, e.g. {@code "Translate '{text}' into {language}."}
 * @param variables values substituted into the template's placeholders
 */
public record TemplatePromptRequest(

        @NotBlank(message = "must not be blank")
        String template,

        Map<String, Object> variables) {
}

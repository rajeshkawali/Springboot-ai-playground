package com.rajeshkawali.dto.prompt;

import jakarta.validation.constraints.NotBlank;

/**
 * @param system           optional system prompt; sets behaviour/persona
 * @param user             the user's message
 * @param assistantPrefill optional - when present, seeded as the start of the
 *                         assistant's turn so the model continues from it
 *                         instead of starting fresh (assistant-prompt priming)
 */
public record RolePromptRequest(
        String system,

        @NotBlank(message = "must not be blank")
        String user,

        String assistantPrefill) {
}

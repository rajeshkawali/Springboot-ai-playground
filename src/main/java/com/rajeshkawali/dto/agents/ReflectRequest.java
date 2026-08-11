package com.rajeshkawali.dto.agents;

import jakarta.validation.constraints.NotBlank;

public record ReflectRequest(

        @NotBlank(message = "must not be blank")
        String question) {
}

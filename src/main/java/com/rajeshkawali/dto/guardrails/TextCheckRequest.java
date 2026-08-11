package com.rajeshkawali.dto.guardrails;

import jakarta.validation.constraints.NotBlank;

public record TextCheckRequest(

        @NotBlank(message = "must not be blank")
        String text) {
}

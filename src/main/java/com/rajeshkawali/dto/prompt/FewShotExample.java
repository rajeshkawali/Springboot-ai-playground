package com.rajeshkawali.dto.prompt;

import jakarta.validation.constraints.NotBlank;

public record FewShotExample(

        @NotBlank(message = "must not be blank")
        String input,

        @NotBlank(message = "must not be blank")
        String output) {
}

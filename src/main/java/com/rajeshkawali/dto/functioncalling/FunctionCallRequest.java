package com.rajeshkawali.dto.functioncalling;

import jakarta.validation.constraints.NotBlank;

public record FunctionCallRequest(

        @NotBlank(message = "must not be blank")
        String message) {
}

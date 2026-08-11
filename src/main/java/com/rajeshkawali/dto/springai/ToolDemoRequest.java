package com.rajeshkawali.dto.springai;

import jakarta.validation.constraints.NotBlank;

public record ToolDemoRequest(

        @NotBlank(message = "must not be blank")
        String message) {
}

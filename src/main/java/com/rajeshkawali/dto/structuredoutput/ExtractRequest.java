package com.rajeshkawali.dto.structuredoutput;

import jakarta.validation.constraints.NotBlank;

public record ExtractRequest(

        @NotBlank(message = "must not be blank")
        String description) {
}

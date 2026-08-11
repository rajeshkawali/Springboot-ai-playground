package com.rajeshkawali.dto.workflows;

import jakarta.validation.constraints.NotBlank;

public record WorkflowRequest(

        @NotBlank(message = "must not be blank")
        String topic) {
}

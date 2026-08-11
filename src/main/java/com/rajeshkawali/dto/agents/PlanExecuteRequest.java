package com.rajeshkawali.dto.agents;

import jakarta.validation.constraints.NotBlank;

public record PlanExecuteRequest(

        @NotBlank(message = "must not be blank")
        String goal) {
}

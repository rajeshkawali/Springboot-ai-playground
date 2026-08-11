package com.rajeshkawali.dto.agents;

import jakarta.validation.constraints.NotBlank;

public record ResearchRequest(

        @NotBlank(message = "must not be blank")
        String topic) {
}

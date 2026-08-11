package com.rajeshkawali.dto.vectorstore;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record UpdateRequest(

        @NotBlank(message = "must not be blank")
        String text,

        Map<String, Object> metadata) {
}

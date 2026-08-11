package com.rajeshkawali.dto.security;

import jakarta.validation.constraints.NotBlank;

public record TokenRequest(

        @NotBlank(message = "must not be blank")
        String username,

        @NotBlank(message = "must not be blank")
        String password) {
}

package com.rajeshkawali.dto.caching;

import jakarta.validation.constraints.NotBlank;

public record ChatCacheRequest(

        @NotBlank(message = "must not be blank")
        String prompt) {
}

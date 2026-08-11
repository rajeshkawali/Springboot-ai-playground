package com.rajeshkawali.dto.caching;

import jakarta.validation.constraints.NotBlank;

public record PromptCacheRequest(

        @NotBlank(message = "must not be blank")
        String question) {
}

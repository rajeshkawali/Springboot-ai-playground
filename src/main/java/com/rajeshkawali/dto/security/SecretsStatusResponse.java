package com.rajeshkawali.dto.security;

public record SecretsStatusResponse(
        boolean anthropicApiKeyConfigured,
        boolean jwtSecretExplicitlyConfigured,
        boolean apiKeysConfigured,
        boolean demoPasswordConfigured) {
}

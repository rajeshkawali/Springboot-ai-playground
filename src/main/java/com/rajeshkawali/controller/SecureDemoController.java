package com.rajeshkawali.controller;

import com.rajeshkawali.dto.security.SecretsStatusResponse;
import com.rajeshkawali.dto.security.WhoAmIResponse;
import com.rajeshkawali.security.JwtService;
import com.rajeshkawali.security.SecurityProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.stream.Collectors;

/**
 * Module 18 - endpoints under /api/v1/secure require a valid JWT bearer token or X-API-Key
 * header, enforced by SecurityConfig. Everything else in this application stays open, per
 * that class's javadoc.
 */
@Tag(name = "Secure Demo", description = "Module 18 - endpoints that require JWT or API-key authentication")
@RestController
@RequestMapping("/api/v1/secure")
public class SecureDemoController {

    private final SecurityProperties securityProperties;
    private final JwtService jwtService;
    private final String anthropicApiKey;

    public SecureDemoController(
            SecurityProperties securityProperties,
            JwtService jwtService,
            @Value("${spring.ai.anthropic.api-key:}") String anthropicApiKey) {
        this.securityProperties = securityProperties;
        this.jwtService = jwtService;
        this.anthropicApiKey = anthropicApiKey;
    }

    @Operation(summary = "Echo the authenticated principal and which mechanism authenticated it")
    @GetMapping("/whoami")
    public WhoAmIResponse whoAmI(Authentication authentication) {
        String authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));
        String authMethod = String.valueOf(authentication.getDetails());
        return new WhoAmIResponse(authentication.getName(), authorities, authMethod);
    }

    @Operation(summary = "Report which secrets are configured, without ever exposing their values")
    @GetMapping("/secrets-status")
    public SecretsStatusResponse secretsStatus() {
        return new SecretsStatusResponse(
                anthropicApiKey != null && !anthropicApiKey.isBlank(),
                jwtService.isSecretExplicitlyConfigured(),
                !securityProperties.apiKeys().isEmpty(),
                securityProperties.demoPassword() != null && !securityProperties.demoPassword().isBlank());
    }
}

package com.rajeshkawali.controller;

import com.rajeshkawali.dto.security.TokenRequest;
import com.rajeshkawali.dto.security.TokenResponse;
import com.rajeshkawali.security.JwtProperties;
import com.rajeshkawali.security.JwtService;
import com.rajeshkawali.security.SecurityProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Module 18 - issues JWTs for the demo user configured via app.security.demo-user /
 * app.security.demo-password. There is no real user store in this reference app; this exists
 * purely to demonstrate the token-issuance half of JWT auth against a secret that is never
 * hardcoded (see SecurityConfig / JwtService).
 */
@Tag(name = "Auth", description = "Module 18 - JWT token issuance for the demo user")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final JwtService jwtService;
    private final SecurityProperties securityProperties;
    private final JwtProperties jwtProperties;

    public AuthController(JwtService jwtService, SecurityProperties securityProperties, JwtProperties jwtProperties) {
        this.jwtService = jwtService;
        this.securityProperties = securityProperties;
        this.jwtProperties = jwtProperties;
    }

    @Operation(summary = "Exchange the configured demo username/password for a JWT bearer token")
    @PostMapping("/token")
    public TokenResponse token(@Valid @RequestBody TokenRequest request) {
        String expectedPassword = securityProperties.demoPassword();
        if (expectedPassword == null || expectedPassword.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "app.security.demo-password is not configured - no demo credentials to authenticate against");
        }
        if (!java.util.Objects.equals(securityProperties.demoUser(), request.username()) || !expectedPassword.equals(request.password())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        String token = jwtService.issueToken(request.username());
        return new TokenResponse(token, "Bearer", jwtProperties.expirationMinutes());
    }
}

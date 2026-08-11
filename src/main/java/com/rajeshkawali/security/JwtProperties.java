package com.rajeshkawali.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(String secret, long expirationMinutes) {

    public JwtProperties {
        if (expirationMinutes <= 0) {
            expirationMinutes = 60;
        }
    }
}

package com.rajeshkawali.dto.security;

public record TokenResponse(String accessToken, String tokenType, long expiresInMinutes) {
}

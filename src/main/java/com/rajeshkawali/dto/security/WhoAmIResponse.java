package com.rajeshkawali.dto.security;

public record WhoAmIResponse(String principal, String authorities, String authMethod) {
}

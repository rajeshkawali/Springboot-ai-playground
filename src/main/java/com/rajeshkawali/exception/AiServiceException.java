package com.rajeshkawali.exception;

/**
 * Wraps a failure from an underlying AI provider (Anthropic, Ollama, ...) so
 * controllers never leak provider-specific exception types to callers.
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}

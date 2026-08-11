package com.rajeshkawali.common;

import java.time.Instant;

/**
 * Uniform error body returned by every controller in the application.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path) {

    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(Instant.now(), status, error, message, path);
    }
}

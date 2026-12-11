package com.dependencyx.backend.dto;

import java.time.Instant;

/**
 * Standard error envelope returned by the global exception handler.
 */
public record ApiError(
        int status,
        String error,
        String message,
        Instant timestamp
) {

    public static ApiError of(int status, String error, String message) {
        return new ApiError(status, error, message, Instant.now());
    }
}

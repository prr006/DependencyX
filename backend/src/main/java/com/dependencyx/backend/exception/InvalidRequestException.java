package com.dependencyx.backend.exception;

/**
 * A request that is syntactically valid but violates a domain-level constraint.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}

package com.dependencyx.backend.service;

/**
 * Thrown when a pom.xml cannot be parsed or analysed.
 */
public class PomParseException extends RuntimeException {

    public PomParseException(String message) {
        super(message);
    }

    public PomParseException(String message, Throwable cause) {
        super(message, cause);
    }
}

package com.dependencyx.backend.exception;

/**
 * Raised when a requested project does not exist.
 */
public class ProjectNotFoundException extends RuntimeException {

    public ProjectNotFoundException(Long id) {
        super("Project not found: " + id);
    }

    public ProjectNotFoundException(String message) {
        super(message);
    }
}

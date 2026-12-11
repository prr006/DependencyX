package com.dependencyx.backend.dto;

/**
 * Request body for analysing a pom.xml.
 *
 * <p>Either {@code pomContent} (the raw XML) must be supplied, or the pom is
 * uploaded as a multipart file (handled by the controller).</p>
 */
public record AnalysisRequest(
        String name,
        String pomContent
) {
}

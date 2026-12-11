package com.dependencyx.backend.dto;

import com.dependencyx.backend.service.PomAnalyzer;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for analysing a pom.xml.
 *
 * <p>Either {@code pomContent} (the raw XML) must be supplied, or the pom is
 * uploaded as a multipart file (handled by the controller).</p>
 */
public record AnalysisRequest(
        @Size(max = 200, message = "Project name must be 200 characters or fewer")
        String name,

        @NotBlank(message = "pomContent must not be empty")
        @Size(max = PomAnalyzer.MAX_POM_LENGTH,
                message = "pom.xml content is too large")
        String pomContent
) {
}

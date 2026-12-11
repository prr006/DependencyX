package com.dependencyx.backend.dto;

import java.time.Instant;

/**
 * Lightweight summary used in project listings.
 */
public record ProjectSummaryDto(
        Long id,
        String name,
        String groupId,
        String artifactId,
        String version,
        int dependencyCount,
        int outdatedCount,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProjectSummaryDto of(com.dependencyx.backend.model.Project p, int dependencyCount, int outdatedCount) {
        return new ProjectSummaryDto(
                p.getId(),
                p.getName(),
                p.getGroupId(),
                p.getArtifactId(),
                p.getVersion(),
                dependencyCount,
                outdatedCount,
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}

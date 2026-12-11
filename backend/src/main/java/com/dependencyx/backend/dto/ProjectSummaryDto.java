package com.dependencyx.backend.dto;

import com.dependencyx.backend.model.Dependency;
import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.model.Project;

import java.time.Instant;

/**
 * Lightweight summary used in project listings and dashboard roll-ups.
 */
public record ProjectSummaryDto(
        Long id,
        String name,
        String groupId,
        String artifactId,
        String version,
        int dependencyCount,
        int outdatedCount,
        int upToDateCount,
        int unknownCount,
        Instant createdAt,
        Instant updatedAt
) {

    public static ProjectSummaryDto of(Project project) {
        int total = 0;
        int outdated = 0;
        int upToDate = 0;
        int unknown = 0;
        for (Dependency dependency : project.getDependencies()) {
            total++;
            if (dependency.isOutdated()) {
                outdated++;
            }
            if (dependency.getStatus() == DependencyStatus.UP_TO_DATE) {
                upToDate++;
            } else if (dependency.getStatus() == DependencyStatus.UNKNOWN) {
                unknown++;
            }
        }
        return new ProjectSummaryDto(
                project.getId(),
                project.getName(),
                project.getGroupId(),
                project.getArtifactId(),
                project.getVersion(),
                total,
                outdated,
                upToDate,
                unknown,
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}

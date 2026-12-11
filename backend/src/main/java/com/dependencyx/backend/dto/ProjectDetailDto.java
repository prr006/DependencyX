package com.dependencyx.backend.dto;

import java.time.Instant;
import java.util.List;

/**
 * Full project view including its dependencies and roll-up statistics.
 */
public record ProjectDetailDto(
        Long id,
        String name,
        String groupId,
        String artifactId,
        String version,
        String packaging,
        String parentGroupId,
        String parentArtifactId,
        String parentVersion,
        Instant createdAt,
        Instant updatedAt,
        List<DependencyDto> dependencies,
        AnalysisStats stats
) {

    public record AnalysisStats(
            int total,
            int outdated,
            int upToDate,
            int snapshot,
            int unknown,
            int managed,
            int plugins,
            int dependencyErrors
    ) {}
}

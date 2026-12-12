package com.dependencyx.backend.dto;

/**
 * JSON view of a single extracted dependency.
 */
public record DependencyDto(
        Long id,
        String groupId,
        String artifactId,
        String version,
        String scope,
        String type,
        String classifier,
        boolean optional,
        String category,
        String latestVersion,
        String status,
        boolean outdated,
        String lookupError
) {

    public static DependencyDto from(com.dependencyx.backend.model.Dependency d) {
        return new DependencyDto(
                d.getId(),
                d.getGroupId(),
                d.getArtifactId(),
                d.getVersion(),
                d.getScope(),
                d.getType(),
                d.getClassifier(),
                d.isOptional(),
                d.getCategory() == null ? null : d.getCategory().name(),
                d.getLatestVersion(),
                d.getStatus() == null ? null : d.getStatus().name(),
                d.isOutdated(),
                d.getLookupError()
        );
    }
}

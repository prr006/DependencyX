package com.dependencyx.backend.model;

import jakarta.persistence.*;

/**
 * A single dependency (or plugin) extracted from an analysed project's pom.xml.
 */
@Entity
@Table(name = "dependencies", indexes = {
        @Index(name = "idx_dep_project", columnList = "project_id"),
        @Index(name = "idx_dep_gav", columnList = "groupId,artifactId")
})
public class Dependency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false)
    private String groupId;

    @Column(nullable = false)
    private String artifactId;

    private String version;

    @Column(nullable = false)
    private String scope = "compile";

    private String type = "jar";
    private String classifier;

    /**
     * Whether the dependency is marked {@code <optional>true</optional>} in the pom.
     *
     * <p>Deliberately a nullable {@link Boolean}: databases created before this
     * flag existed are upgraded with {@code ddl-auto: update}, which cannot add
     * a {@code NOT NULL} column without a default to a non-empty table — the
     * DDL error is swallowed and every query then fails with
     * {@code Column "OPTIONAL_DEP" not found}. A nullable column is added
     * cleanly; legacy rows read back as {@code false} through
     * {@link #isOptional()}.</p>
     */
    @Column(name = "optional_dep")
    private Boolean optional = false;

    /** Category: declared dependency vs build plugin. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DependencyCategory category = DependencyCategory.DEPENDENCY;

    /** Latest version known upstream (null when not resolved). */
    private String latestVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DependencyStatus status = DependencyStatus.UNKNOWN;

    /** True when a strictly newer version exists upstream. */
    private boolean outdated = false;

    /** Populated when the upstream lookup failed. */
    @Column(length = 2_000)
    private String lookupError;

    protected Dependency() {
        // JPA
    }

    public Dependency(String groupId, String artifactId) {
        this.groupId = groupId;
        this.artifactId = artifactId;
    }

    public String getCoordinates() {
        return groupId + ":" + artifactId + (version != null ? ":" + version : "");
    }

    // ---- accessors ----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }

    public String getArtifactId() { return artifactId; }
    public void setArtifactId(String artifactId) { this.artifactId = artifactId; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }

    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getClassifier() { return classifier; }
    public void setClassifier(String classifier) { this.classifier = classifier; }

    public boolean isOptional() { return Boolean.TRUE.equals(optional); }
    public void setOptional(boolean optional) { this.optional = optional; }

    public DependencyCategory getCategory() { return category; }
    public void setCategory(DependencyCategory category) { this.category = category; }

    public String getLatestVersion() { return latestVersion; }
    public void setLatestVersion(String latestVersion) { this.latestVersion = latestVersion; }

    public DependencyStatus getStatus() { return status; }
    public void setStatus(DependencyStatus status) { this.status = status; }

    public boolean isOutdated() { return outdated; }
    public void setOutdated(boolean outdated) { this.outdated = outdated; }

    public String getLookupError() { return lookupError; }
    public void setLookupError(String lookupError) { this.lookupError = lookupError; }
}

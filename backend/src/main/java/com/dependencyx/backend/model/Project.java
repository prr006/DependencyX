package com.dependencyx.backend.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * A persisted Maven project that has been analysed by DependencyX.
 */
@Entity
@Table(name = "projects", indexes = {
        @Index(name = "idx_project_gav", columnList = "groupId,artifactId,version")
})
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    private String groupId;
    private String artifactId;
    private String version;
    private String packaging = "jar";

    private String parentGroupId;
    private String parentArtifactId;
    private String parentVersion;

    @Column(length = 5_000_000)
    private String pomContent;

    @OneToMany(mappedBy = "project", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("groupId ASC, artifactId ASC")
    private List<Dependency> dependencies = new ArrayList<>();

    /**
     * Creation stamp. Like {@code @UpdateTimestamp} (removed for the same
     * reason), Hibernate's {@code @CreationTimestamp} overwrites a value set
     * from {@code @PrePersist} with a later clock read, which left
     * {@code updatedAt} before {@code createdAt}. The entity therefore owns
     * both stamps; {@code @Column(updatable = false)} still protects
     * {@code createdAt} on every update.
     */
    @Column(updatable = false)
    private Instant createdAt;

    /**
     * Last modification stamp, owned by this entity rather than by Hibernate's
     * {@code @UpdateTimestamp}. Probing Hibernate 6.4.4 showed that
     * {@code @UpdateTimestamp} silently overwrites any explicitly assigned
     * value during flush, which defeats a caller-supplied strictly-increasing
     * guarantee at PostgreSQL {@code timestamp(6)} precision. The lifecycle
     * callbacks below keep automatic stamping on insert and update while
     * making {@link #advanceTimestamp} the single ordering authority.
     */
    private Instant updatedAt;

    /** Automatic initial timestamps on every creation path. */
    @PrePersist
    void onCreateTimestamps() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (updatedAt == null || updatedAt.isBefore(createdAt)) {
            updatedAt = createdAt;
        }
    }

    /**
     * Guarantees on every update path — including future ones that never call
     * {@link #setUpdatedAt} explicitly — that the persisted {@code updatedAt}
     * is strictly later at microsecond precision than the stored value.
     */
    @PreUpdate
    void onUpdateTimestamp() {
        updatedAt = advanceTimestamp(updatedAt, Instant.now());
    }

    /**
     * Returns a value that, once persisted at microsecond precision
     * (PostgreSQL {@code timestamp(6)}, H2 {@code TIMESTAMP(6)}), is strictly
     * later than the stored form of {@code previous}:
     *
     * <ul>
     *   <li>clock ties and values that differ only below microsecond
     *       precision advance by one microsecond;</li>
     *   <li>clock rollback advances from the previous value instead of going
     *       backwards;</li>
     *   <li>{@code previous} is rounded <em>up</em> to the next microsecond
     *       when it has sub-microsecond parts, so the result stays strict
     *       under both truncating and rounding database round-trips.</li>
     * </ul>
     */
    public static Instant advanceTimestamp(Instant previous, Instant now) {
        if (previous == null) {
            return now;
        }
        Instant floorNow = now.truncatedTo(ChronoUnit.MICROS);
        Instant ceilPrevious = previous.truncatedTo(ChronoUnit.MICROS);
        if (previous.getNano() % 1_000 != 0) {
            ceilPrevious = ceilPrevious.plus(1, ChronoUnit.MICROS);
        }
        return floorNow.isAfter(ceilPrevious)
                ? now
                : ceilPrevious.plus(1, ChronoUnit.MICROS);
    }

    protected Project() {
        // JPA
    }

    public Project(String name) {
        this.name = name;
    }

    public void addDependency(Dependency dependency) {
        dependency.setProject(this);
        this.dependencies.add(dependency);
    }

    // ---- accessors ----

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }

    public String getArtifactId() { return artifactId; }
    public void setArtifactId(String artifactId) { this.artifactId = artifactId; }

    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }

    public String getPackaging() { return packaging; }
    public void setPackaging(String packaging) { this.packaging = packaging; }

    public String getParentGroupId() { return parentGroupId; }
    public void setParentGroupId(String parentGroupId) { this.parentGroupId = parentGroupId; }

    public String getParentArtifactId() { return parentArtifactId; }
    public void setParentArtifactId(String parentArtifactId) { this.parentArtifactId = parentArtifactId; }

    public String getParentVersion() { return parentVersion; }
    public void setParentVersion(String parentVersion) { this.parentVersion = parentVersion; }

    public String getPomContent() { return pomContent; }
    public void setPomContent(String pomContent) { this.pomContent = pomContent; }

    public List<Dependency> getDependencies() { return dependencies; }
    public void setDependencies(List<Dependency> dependencies) { this.dependencies = dependencies; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}

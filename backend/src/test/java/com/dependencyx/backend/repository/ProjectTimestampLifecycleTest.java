package com.dependencyx.backend.repository;

import com.dependencyx.backend.model.Project;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lifecycle contract of {@code projects.updated_at} under Hibernate 6.4.4.
 *
 * <p>Empirical finding that shaped the design: Hibernate's
 * {@code @UpdateTimestamp} silently overwrites explicitly assigned values at
 * flush, so a caller-side strictly-increasing guarantee never reached the
 * database. The entity now owns the stamp via {@code @PrePersist} /
 * {@code @PreUpdate}. These tests prove, against the real flush pipeline:</p>
 *
 * <ol>
 *   <li>creation still auto-stamps {@code createdAt} and {@code updatedAt};</li>
 *   <li>an update path that never touches {@code updatedAt} still persists a
 *       strictly later value (the {@code @PreUpdate} value must survive the
 *       flush — if it were dropped, this test fails);</li>
 *   <li>an explicitly assigned (even regressing) value cannot violate the
 *       strict ordering of the stored timestamp.</li>
 * </ol>
 */
@SpringBootTest
@ActiveProfiles("h2")
@Transactional
class ProjectTimestampLifecycleTest {

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private EntityManager entityManager;

    private Project saved(String name) {
        Project saved = projectRepository.save(new Project(name));
        entityManager.flush();
        entityManager.clear();
        return saved;
    }

    private Project reload(Long id) {
        entityManager.flush();
        entityManager.clear();
        return entityManager.find(Project.class, id);
    }

    @Test
    void creationAutomaticallyStampsBothTimestamps() {
        Project saved = saved("ts-insert");
        Project reloaded = reload(saved.getId());

        assertNotNull(reloaded.getCreatedAt(), "createdAt must be auto-stamped");
        assertNotNull(reloaded.getUpdatedAt(), "updatedAt must be auto-stamped on insert");
        assertFalse(reloaded.getUpdatedAt().isBefore(reloaded.getCreatedAt()));
    }

    @Test
    void updatesWithoutAnExplicitTimestampStrictlyAdvanceTheStoredValue() {
        Project saved = saved("ts-path");
        Instant stored = reload(saved.getId()).getUpdatedAt();
        assertNotNull(stored);

        // Simulate a future update path that never calls setUpdatedAt.
        Project loaded = entityManager.find(Project.class, saved.getId());
        loaded.setName("ts-path-renamed");
        projectRepository.save(loaded);

        Instant updated = reload(saved.getId()).getUpdatedAt();
        assertNotNull(updated);
        assertTrue(updated.isAfter(stored),
                "@PreUpdate must persist a strictly later updatedAt: stored="
                        + stored + " after=" + updated);
    }

    @Test
    void anExplicitlyAssignedValueCannotRegressTheStoredTimestamp() {
        Project saved = saved("ts-explicit");
        Instant stored = reload(saved.getId()).getUpdatedAt();
        assertNotNull(stored);

        Project loaded = entityManager.find(Project.class, saved.getId());
        loaded.setName("ts-explicit-renamed");
        loaded.setUpdatedAt(Instant.parse("2000-01-01T00:00:00Z")); // far in the past
        projectRepository.save(loaded);

        Instant updated = reload(saved.getId()).getUpdatedAt();
        assertNotNull(updated);
        assertTrue(updated.isAfter(stored),
                "regressing assignment must be corrected before flush: stored="
                        + stored + " after=" + updated);
    }
}

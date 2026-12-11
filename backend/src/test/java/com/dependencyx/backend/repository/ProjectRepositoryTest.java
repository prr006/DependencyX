package com.dependencyx.backend.repository;

import com.dependencyx.backend.dto.ProjectSummaryDto;
import com.dependencyx.backend.model.Dependency;
import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.model.Project;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("h2")
class ProjectRepositoryTest {

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private DependencyRepository dependencyRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void persistsDependenciesAndSummaryCounts() {
        Project project = new Project("Persistence Demo");
        project.setGroupId("com.example");
        project.setArtifactId("demo");
        project.setVersion("1.0.0");

        Dependency outdated = dependency("org.example", "old-lib", "1.0.0");
        outdated.setStatus(DependencyStatus.OUTDATED);
        outdated.setLatestVersion("2.0.0");
        outdated.setOutdated(true);

        Dependency current = dependency("org.example", "current-lib", "2.0.0");
        current.setStatus(DependencyStatus.UP_TO_DATE);
        current.setLatestVersion("2.0.0");

        Dependency optional = dependency("org.example", "optional-lib", "1.0.0");
        optional.setStatus(DependencyStatus.UNKNOWN);
        optional.setOptional(true);

        project.addDependency(outdated);
        project.addDependency(current);
        project.addDependency(optional);

        Project saved = projectRepository.saveAndFlush(project);
        entityManager.clear();

        Project loaded = projectRepository.findById(saved.getId()).orElseThrow();
        assertEquals(3, loaded.getDependencies().size());
        assertTrue(loaded.getDependencies().stream().anyMatch(Dependency::isOptional));

        ProjectSummaryDto summary = ProjectSummaryDto.of(loaded);
        assertEquals(3, summary.dependencyCount());
        assertEquals(1, summary.outdatedCount());
        assertEquals(1, summary.upToDateCount());
        assertEquals(1, summary.unknownCount());

        List<Project> all = projectRepository.findAllByOrderByIdDesc();
        assertEquals(1, all.size());
        assertEquals(3, all.get(0).getDependencies().size());
    }

    @Test
    void deletingProjectCascadesDependencies() {
        Project project = new Project("Delete Demo");
        project.addDependency(dependency("com.example", "dep", "1.0.0"));
        Project saved = projectRepository.saveAndFlush(project);

        projectRepository.deleteById(saved.getId());
        projectRepository.flush();
        entityManager.clear();

        assertFalse(projectRepository.existsById(saved.getId()));
        assertEquals(0, dependencyRepository.count());
    }

    @Test
    void entityGraphLoadsDependenciesForListRendering() {
        Project project = new Project("Graph Demo");
        project.addDependency(dependency("com.example", "dep", "1.0.0"));
        projectRepository.saveAndFlush(project);
        entityManager.clear();

        List<Project> all = projectRepository.findAllByOrderByIdDesc();
        assertTrue(entityManager.getEntityManager()
                .getEntityManagerFactory()
                .getPersistenceUnitUtil()
                .isLoaded(all.get(0), "dependencies"));
    }

    private Dependency dependency(String groupId, String artifactId, String version) {
        Dependency dependency = new Dependency(groupId, artifactId);
        dependency.setVersion(version);
        return dependency;
    }
}

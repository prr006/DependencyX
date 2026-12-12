package com.dependencyx.backend.service;

import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.dto.ProjectSummaryDto;
import com.dependencyx.backend.exception.ProjectNotFoundException;
import com.dependencyx.backend.model.Dependency;
import com.dependencyx.backend.model.Project;
import com.dependencyx.backend.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * CRUD + refresh operations for persisted projects.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final AnalysisService analysisService;
    private final VersionChecker versionChecker;

    public ProjectService(ProjectRepository projectRepository,
                          AnalysisService analysisService,
                          VersionChecker versionChecker) {
        this.projectRepository = projectRepository;
        this.analysisService = analysisService;
        this.versionChecker = versionChecker;
    }

    @Transactional(readOnly = true)
    public List<ProjectSummaryDto> listProjects() {
        return projectRepository.findAllByOrderByIdDesc().stream()
                .map(ProjectSummaryDto::of)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProjectDetailDto getProject(Long id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        return analysisService.toDetailDto(project);
    }

    @Transactional
    public void deleteProject(Long id) {
        if (!projectRepository.existsById(id)) {
            throw new ProjectNotFoundException(id);
        }
        projectRepository.deleteById(id);
    }

    /**
     * Re-run version freshness checks against the already-stored dependencies
     * (no re-parsing of the pom).
     */
    @Transactional
    public ProjectDetailDto refreshProject(Long id) {
        Project project = projectRepository.findById(id)
                .orElseThrow(() -> new ProjectNotFoundException(id));
        for (Dependency dependency : project.getDependencies()) {
            if (dependency.getGroupId() == null || dependency.getArtifactId() == null) {
                continue;
            }
            Optional<String> latest = versionChecker.fetchLatestVersion(
                    dependency.getGroupId(), dependency.getArtifactId());
            VersionChecker.Evaluation evaluation = versionChecker.evaluate(
                    dependency.getVersion(), latest);
            dependency.setStatus(evaluation.status());
            dependency.setOutdated(evaluation.outdated());
            dependency.setLatestVersion(evaluation.latestVersion());
            dependency.setLookupError(evaluation.error());
        }
        // Refreshing is an analysis event even when no dependency row changes, so
        // the entity must be dirty for an UPDATE to fire at all. Assigning the
        // microsecond-strict advanced value here (Project.advanceTimestamp,
        // re-applied by @PreUpdate) guarantees a strictly later persisted
        // updatedAt even when the clock ties or steps back.
        project.setUpdatedAt(Project.advanceTimestamp(project.getUpdatedAt(), Instant.now()));
        Project saved = projectRepository.save(project);
        return analysisService.toDetailDto(saved);
    }
}

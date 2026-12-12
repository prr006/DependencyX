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
     * Wall-clock timestamps are not guaranteed to advance: clock ticks can tie,
     * NTP corrections can step time backwards, and persisted columns may be
     * truncated to a coarser precision. Force every refresh to produce a
     * strictly later {@code updatedAt} than the value already stored so that
     * "refresh advances the timestamp" is a real contract instead of a
     * timing-dependent hope.
     */
    static Instant advanceTimestamp(Instant previous, Instant now) {
        if (previous != null && !now.isAfter(previous)) {
            return previous.plusNanos(1);
        }
        return now;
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
        // make sure the project's updated timestamp reflects it. advanceTimestamp
        // guarantees a strictly later value even when the clock ties or steps back.
        project.setUpdatedAt(advanceTimestamp(project.getUpdatedAt(), Instant.now()));
        Project saved = projectRepository.save(project);
        return analysisService.toDetailDto(saved);
    }
}

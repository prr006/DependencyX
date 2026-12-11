package com.dependencyx.backend.service;

import com.dependencyx.backend.dto.DependencyDto;
import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.model.Dependency;
import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.model.Project;
import com.dependencyx.backend.repository.DependencyRepository;
import com.dependencyx.backend.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Orchestrates dependency analysis: parses a pom.xml, runs version freshness checks
 * and persists the resulting project.
 */
@Service
public class AnalysisService {

    private final PomAnalyzer pomAnalyzer;
    private final VersionChecker versionChecker;
    private final ProjectRepository projectRepository;
    private final DependencyRepository dependencyRepository;

    public AnalysisService(PomAnalyzer pomAnalyzer,
                           VersionChecker versionChecker,
                           ProjectRepository projectRepository,
                           DependencyRepository dependencyRepository) {
        this.pomAnalyzer = pomAnalyzer;
        this.versionChecker = versionChecker;
        this.projectRepository = projectRepository;
        this.dependencyRepository = dependencyRepository;
    }

    /**
     * Analyse a pom.xml and persist it as a new project.
     */
    @Transactional
    public ProjectDetailDto analyzeAndSave(String name, String pomContent) {
        Project project = buildProject(name, pomContent);
        Project saved = projectRepository.save(project);
        return toDetailDto(saved);
    }

    /**
     * Analyse a pom.xml without persisting it (pure inspection).
     */
    public ProjectDetailDto analyzeOnly(String name, String pomContent) {
        Project project = buildProject(name, pomContent);
        return toDetailDto(project);
    }

    private Project buildProject(String name, String pomContent) {
        PomAnalyzer.PomAnalysis pa = pomAnalyzer.analyze(pomContent);

        String resolvedName = (name != null && !name.isBlank())
                ? name
                : (pa.name != null ? pa.name : pa.artifactId);
        Project project = new Project(resolvedName);
        project.setGroupId(pa.groupId);
        project.setArtifactId(pa.artifactId);
        project.setVersion(pa.version);
        project.setPackaging(pa.packaging != null ? pa.packaging : "jar");
        if (pa.parent != null) {
            project.setParentGroupId(pa.parent.groupId);
            project.setParentArtifactId(pa.parent.artifactId);
            project.setParentVersion(pa.parent.version);
        }
        project.setPomContent(pomContent);

        List<Dependency> dependencies = pa.dependencies.parallelStream()
                .map(this::toDependency)
                .collect(Collectors.toList());
        dependencies.forEach(project::addDependency);
        return project;
    }

    private Dependency toDependency(PomAnalyzer.DependencySpec spec) {
        Dependency dependency = new Dependency(spec.groupId, spec.artifactId);
        dependency.setVersion(spec.version);
        dependency.setScope(spec.scope);
        dependency.setType(spec.type);
        dependency.setClassifier(spec.classifier);
        dependency.setCategory(spec.category);

        if (spec.groupId == null || spec.artifactId == null) {
            dependency.setStatus(DependencyStatus.UNKNOWN);
            dependency.setLookupError("missing coordinates");
            return dependency;
        }

        Optional<String> latest = versionChecker.fetchLatestVersion(spec.groupId, spec.artifactId);
        VersionChecker.Evaluation evaluation = versionChecker.evaluate(spec.version, latest);
        dependency.setStatus(evaluation.status());
        dependency.setOutdated(evaluation.outdated());
        dependency.setLatestVersion(evaluation.latestVersion());
        dependency.setLookupError(evaluation.error());
        return dependency;
    }

    @Transactional(readOnly = true)
    public ProjectDetailDto toDetailDto(Project project) {
        List<DependencyDto> dtos = project.getDependencies().stream()
                .map(DependencyDto::from)
                .collect(Collectors.toList());

        int total = dtos.size();
        int outdated = 0, upToDate = 0, snapshot = 0, unknown = 0, managed = 0, plugins = 0, errors = 0;
        for (DependencyDto d : dtos) {
            if (Boolean.TRUE.equals(d.outdated())) {
                outdated++;
            }
            if (d.status() != null) {
                switch (d.status()) {
                    case "UP_TO_DATE" -> upToDate++;
                    case "SNAPSHOT" -> snapshot++;
                    case "UNKNOWN" -> unknown++;
                    case "MANAGED" -> managed++;
                    default -> { }
                }
            }
            if ("PLUGIN".equals(d.category())) {
                plugins++;
            }
            if (d.lookupError() != null && !d.lookupError().isBlank()) {
                errors++;
            }
        }

        ProjectDetailDto.AnalysisStats stats = new ProjectDetailDto.AnalysisStats(
                total, outdated, upToDate, snapshot, unknown, managed, plugins, errors);

        return new ProjectDetailDto(
                project.getId(),
                project.getName(),
                project.getGroupId(),
                project.getArtifactId(),
                project.getVersion(),
                project.getPackaging(),
                project.getParentGroupId(),
                project.getParentArtifactId(),
                project.getParentVersion(),
                project.getCreatedAt(),
                project.getUpdatedAt(),
                dtos,
                stats);
    }
}

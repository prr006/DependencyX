package com.dependencyx.backend.service;

import com.dependencyx.backend.dto.DependencyDto;
import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.exception.InvalidRequestException;
import com.dependencyx.backend.model.Dependency;
import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.model.Project;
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

    public static final int MAX_PROJECT_NAME_LENGTH = 200;

    private final PomAnalyzer pomAnalyzer;
    private final VersionChecker versionChecker;
    private final ProjectRepository projectRepository;

    public AnalysisService(PomAnalyzer pomAnalyzer,
                           VersionChecker versionChecker,
                           ProjectRepository projectRepository) {
        this.pomAnalyzer = pomAnalyzer;
        this.versionChecker = versionChecker;
        this.projectRepository = projectRepository;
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
        PomAnalyzer.PomAnalysis analysis = pomAnalyzer.analyze(pomContent);

        String requestedName = name == null ? null : name.trim();
        if (requestedName != null && requestedName.length() > MAX_PROJECT_NAME_LENGTH) {
            throw new InvalidRequestException("Project name must be "
                    + MAX_PROJECT_NAME_LENGTH + " characters or fewer");
        }

        String resolvedName = requestedName != null && !requestedName.isEmpty()
                ? requestedName
                : analysis.name;
        if (resolvedName == null || resolvedName.isBlank()) {
            resolvedName = analysis.artifactId;
        }

        Project project = new Project(resolvedName);
        project.setGroupId(analysis.groupId);
        project.setArtifactId(analysis.artifactId);
        project.setVersion(analysis.version);
        project.setPackaging(analysis.packaging != null ? analysis.packaging : "jar");
        if (analysis.parent != null) {
            project.setParentGroupId(analysis.parent.groupId);
            project.setParentArtifactId(analysis.parent.artifactId);
            project.setParentVersion(analysis.parent.version);
        }
        project.setPomContent(pomContent);

        List<Dependency> dependencies = analysis.dependencies.parallelStream()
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
        dependency.setOptional(spec.optional);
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
            if (d.outdated()) {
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

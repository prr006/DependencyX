package com.dependencyx.backend.controller;

import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.dto.ProjectSummaryDto;
import com.dependencyx.backend.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
@Tag(name = "Projects", description = "Persisted project analysis records")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    @Operation(summary = "List all analysed projects (newest first)")
    public List<ProjectSummaryDto> listProjects() {
        return projectService.listProjects();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get the full analysis for a project")
    public ProjectDetailDto getProject(@PathVariable Long id) {
        return projectService.getProject(id);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a project and its dependencies")
    public ResponseEntity<Void> deleteProject(@PathVariable Long id) {
        projectService.deleteProject(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/refresh")
    @Operation(summary = "Re-run version freshness checks for a stored project")
    public ProjectDetailDto refreshProject(@PathVariable Long id) {
        return projectService.refreshProject(id);
    }
}

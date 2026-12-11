package com.dependencyx.backend.controller;

import com.dependencyx.backend.dto.AnalysisRequest;
import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.service.AnalysisService;
import com.dependencyx.backend.service.PomParseException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Endpoints for analysing a pom.xml, either by posting its raw content or by
 * uploading the file. Both persisted and pure-inspection analyses are available.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Analysis", description = "Analyse Maven pom.xml files")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Analyse a pom.xml (provided inline) without persisting it")
    public ProjectDetailDto analyzeInline(@Valid @RequestBody AnalysisRequest request) {
        if (request.pomContent() == null || request.pomContent().isBlank()) {
            throw new PomParseException("pomContent must not be empty");
        }
        return analysisService.analyzeOnly(request.name(), request.pomContent());
    }

    @PostMapping(value = "/analyze/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Analyse an uploaded pom.xml file without persisting it")
    public ProjectDetailDto analyzeUpload(@RequestParam("file") MultipartFile file,
                                          @RequestParam(value = "name", required = false) String name) {
        String content = readContent(file);
        return analysisService.analyzeOnly(name, content);
    }

    @PostMapping(value = "/projects", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Analyse a pom.xml and persist it as a new project")
    public ProjectDetailDto createProject(@Valid @RequestBody AnalysisRequest request) {
        if (request.pomContent() == null || request.pomContent().isBlank()) {
            throw new PomParseException("pomContent must not be empty");
        }
        return analysisService.analyzeAndSave(request.name(), request.pomContent());
    }

    @PostMapping(value = "/projects/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a pom.xml and persist it as a new project")
    public ProjectDetailDto createProjectUpload(@RequestParam("file") MultipartFile file,
                                                @RequestParam(value = "name", required = false) String name) {
        String content = readContent(file);
        return analysisService.analyzeAndSave(name, content);
    }

    private String readContent(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new PomParseException("Uploaded file is empty");
        }
        try {
            return new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new PomParseException("Could not read uploaded file: " + e.getMessage());
        }
    }
}

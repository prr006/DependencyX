package com.dependencyx.backend.controller;

import com.dependencyx.backend.dto.AnalysisRequest;
import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.service.AnalysisService;
import com.dependencyx.backend.service.PomAnalyzer;
import com.dependencyx.backend.service.PomParseException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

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
        return analysisService.analyzeOnly(request.name(), request.pomContent());
    }

    @PostMapping(value = "/analyze/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Analyse an uploaded pom.xml file without persisting it")
    public ProjectDetailDto analyzeUpload(@RequestParam("file") MultipartFile file,
                                          @RequestParam(value = "name", required = false) String name) {
        return analysisService.analyzeOnly(name, readContent(file));
    }

    @PostMapping(value = "/projects", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Analyse a pom.xml and persist it as a new project")
    public ProjectDetailDto createProject(@Valid @RequestBody AnalysisRequest request) {
        return analysisService.analyzeAndSave(request.name(), request.pomContent());
    }

    @PostMapping(value = "/projects/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a pom.xml and persist it as a new project")
    public ProjectDetailDto createProjectUpload(@RequestParam("file") MultipartFile file,
                                                @RequestParam(value = "name", required = false) String name) {
        return analysisService.analyzeAndSave(name, readContent(file));
    }

    private String readContent(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new PomParseException("Uploaded file is empty");
        }
        if (file.getSize() > PomAnalyzer.MAX_POM_LENGTH) {
            throw new PomParseException("Uploaded pom.xml is too large");
        }
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            if (content.length() > PomAnalyzer.MAX_POM_LENGTH) {
                throw new PomParseException("Uploaded pom.xml is too large");
            }
            return content;
        } catch (IOException e) {
            throw new PomParseException("Could not read the uploaded pom.xml");
        }
    }
}

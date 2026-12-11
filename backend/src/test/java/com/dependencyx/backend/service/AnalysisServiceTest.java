package com.dependencyx.backend.service;

import com.dependencyx.backend.dto.ProjectDetailDto;
import com.dependencyx.backend.exception.InvalidRequestException;
import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.repository.ProjectRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalysisServiceTest {

    private static final String POM = """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.example</groupId>
                <artifactId>demo</artifactId>
                <version>1.0.0</version>
                <name>Demo Service</name>
                <dependencies>
                    <dependency>
                        <groupId>org.example</groupId>
                        <artifactId>lib</artifactId>
                        <version>1.0.0</version>
                        <optional>true</optional>
                    </dependency>
                </dependencies>
            </project>
            """;

    private final VersionChecker versionChecker = mock(VersionChecker.class);
    private final AnalysisService service = new AnalysisService(
            new PomAnalyzer(), versionChecker, mock(ProjectRepository.class));

    @Test
    void analyseOnlyBuildsStatsAndKeepsOptionalFlag() {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.of("2.0.0"));
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        ProjectDetailDto result = service.analyzeOnly(null, POM);

        assertEquals("Demo Service", result.name());
        assertEquals(1, result.stats().total());
        assertEquals(1, result.stats().outdated());
        assertTrue(result.dependencies().get(0).optional());
        assertEquals(DependencyStatus.OUTDATED.name(), result.dependencies().get(0).status());
    }

    @Test
    void prefersExplicitProjectName() {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.empty());
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        ProjectDetailDto result = service.analyzeOnly("  Custom Name  ", POM);
        assertEquals("Custom Name", result.name());
    }

    @Test
    void rejectsOversizedProjectName() {
        InvalidRequestException ex = assertThrows(InvalidRequestException.class,
                () -> service.analyzeOnly("x".repeat(201), POM));
        assertTrue(ex.getMessage().contains("200"));
    }
}

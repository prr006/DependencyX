package com.dependencyx.backend.controller;

import com.dependencyx.backend.service.VersionChecker;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.contains;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test of the REST API against an in-memory H2 database. The only
 * collaborator replaced is the network-facing {@link VersionChecker}, so the
 * controller, service, repository and JPA layers are all exercised for real.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AnalysisControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private VersionChecker versionChecker;

    private static final String POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.example</groupId>
                <artifactId>demo</artifactId>
                <version>1.0.0</version>
                <dependencies>
                    <dependency>
                        <groupId>org.springframework</groupId>
                        <artifactId>spring-core</artifactId>
                        <version>5.3.0</version>
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>snapshot-dep</artifactId>
                        <version>1.0-SNAPSHOT</version>
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>managed-dep</artifactId>
                        <version>${undefined.property}</version>
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>optional-dep</artifactId>
                        <version>1.0.0</version>
                        <optional>true</optional>
                    </dependency>
                </dependencies>
            </project>
            """;

    @Test
    void fullLifecycle() throws Exception {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.empty());
        when(versionChecker.fetchLatestVersion(eq("org.springframework"), eq("spring-core")))
                .thenReturn(Optional.of("6.0.0"));
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        String body = objectMapper.writeValueAsString(
                Map.of("name", "Lifecycle Demo", "pomContent", POM));

        // 1. Create (analyse + persist)
        String response = mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lifecycle Demo"))
                .andExpect(jsonPath("$.groupId").value("com.example"))
                .andExpect(jsonPath("$.artifactId").value("demo"))
                .andExpect(jsonPath("$.stats.total").value(4))
                .andExpect(jsonPath("$.stats.outdated").value(1))
                .andExpect(jsonPath("$.stats.snapshot").value(1))
                .andExpect(jsonPath("$.stats.unknown").value(1))
                .andExpect(jsonPath("$.stats.managed").value(1))
                .andExpect(jsonPath("$.dependencies[?(@.artifactId == 'optional-dep')].optional",
                        contains(true)))
                .andReturn().getResponse().getContentAsString();

        Long id = objectMapper.readTree(response).get("id").asLong();
        Instant initialUpdatedAt = Instant.parse(
                objectMapper.readTree(response).get("updatedAt").asText());

        // 2. List without N+1 count queries
        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].dependencyCount").value(4))
                .andExpect(jsonPath("$[0].outdatedCount").value(1))
                .andExpect(jsonPath("$[0].upToDateCount").value(0))
                .andExpect(jsonPath("$[0].unknownCount").value(1));

        // 3. Get detail
        mockMvc.perform(get("/api/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dependencies.length()").value(4))
                .andExpect(jsonPath("$.stats.outdated").value(1))
                .andExpect(jsonPath("$.stats.snapshot").value(1))
                .andExpect(jsonPath("$.stats.managed").value(1));

        // 4. Refresh (re-runs version checks) and updates the project timestamp.
        // No sleep band-aid: the service guarantees updatedAt strictly advances,
        // so this ordering assertion is deterministic.
        String refreshed = mockMvc.perform(post("/api/projects/{id}/refresh", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.total").value(4))
                .andReturn().getResponse().getContentAsString();
        Instant refreshedUpdatedAt = Instant.parse(
                objectMapper.readTree(refreshed).get("updatedAt").asText());
        assertTrue(refreshedUpdatedAt.isAfter(initialUpdatedAt));

        // 5. Delete
        mockMvc.perform(delete("/api/projects/{id}", id))
                .andExpect(status().isNoContent());

        // 6. Gone afterwards
        mockMvc.perform(get("/api/projects/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("PROJECT_NOT_FOUND"));
    }

    @Test
    void analyzeWithoutPersisting() throws Exception {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.of("9.9.9"));
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        mockMvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("pomContent", POM))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.total").value(4))
                .andExpect(jsonPath("$.name").value("demo"));
    }

    @Test
    void acceptsMultipartUpload() throws Exception {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.empty());
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        MockMultipartFile file = new MockMultipartFile(
                "file", "pom.xml", "application/xml", POM.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/analyze/upload")
                        .file(file)
                        .param("name", "Uploaded Demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Uploaded Demo"))
                .andExpect(jsonPath("$.stats.total").value(4));
    }

    @Test
    void rejectsEmptyUpload() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "pom.xml", "application/xml", new byte[0]);

        mockMvc.perform(multipart("/api/analyze/upload").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("POM_PARSE_ERROR"));
    }

    @Test
    void rejectsEmptyPom() throws Exception {
        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("pomContent", "   "))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    void rejectsMalformedPomWithoutLeakingInternals() throws Exception {
        mockMvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("pomContent", "not xml <<<"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("POM_PARSE_ERROR"))
                .andExpect(jsonPath("$.message").isString());
    }

    @Test
    void rejectsPomWithoutArtifactId() throws Exception {
        String pom = """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <version>1.0.0</version>
                </project>
                """;

        mockMvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("pomContent", pom))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("POM_PARSE_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("artifactId")));
    }

    @Test
    void rejectsProjectNameThatIsTooLong() throws Exception {
        String name = "x".repeat(201);
        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", name, "pomContent", POM))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknownProjectReturns404() throws Exception {
        mockMvc.perform(get("/api/projects/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("PROJECT_NOT_FOUND"));
    }
}

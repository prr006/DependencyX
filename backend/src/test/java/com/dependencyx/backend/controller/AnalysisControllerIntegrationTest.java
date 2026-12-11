package com.dependencyx.backend.controller;

import com.dependencyx.backend.service.VersionChecker;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
                </dependencies>
            </project>
            """;

    @Test
    void fullLifecycle() throws Exception {
        // Stub the network layer: spring-core has a newer release, everything else unknown.
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.empty());
        when(versionChecker.fetchLatestVersion(eq("org.springframework"), eq("spring-core")))
                .thenReturn(Optional.of("6.0.0"));
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        String body = objectMapper.writeValueAsString(
                java.util.Map.of("name", "Lifecycle Demo", "pomContent", POM));

        // 1. Create (analyse + persist)
        String response = mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Lifecycle Demo"))
                .andExpect(jsonPath("$.groupId").value("com.example"))
                .andExpect(jsonPath("$.artifactId").value("demo"))
                .andExpect(jsonPath("$.stats.total").value(3))
                .andExpect(jsonPath("$.stats.outdated").value(1))
                .andExpect(jsonPath("$.stats.snapshot").value(1))
                .andExpect(jsonPath("$.stats.managed").value(1))
                .andReturn().getResponse().getContentAsString();

        Long id = objectMapper.readTree(response).get("id").asLong();

        // 2. List
        mockMvc.perform(get("/api/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].dependencyCount").value(3))
                .andExpect(jsonPath("$[0].outdatedCount").value(1));

        // 3. Get detail
        mockMvc.perform(get("/api/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dependencies.length()").value(3))
                // spring-core (5.3.0) is outdated vs the stubbed latest 6.0.0
                .andExpect(jsonPath("$.stats.outdated").value(1))
                .andExpect(jsonPath("$.stats.snapshot").value(1))
                .andExpect(jsonPath("$.stats.managed").value(1));

        // 4. Refresh (re-runs version checks)
        mockMvc.perform(post("/api/projects/{id}/refresh", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.total").value(3));

        // 5. Delete
        mockMvc.perform(delete("/api/projects/{id}", id))
                .andExpect(status().isNoContent());

        // 6. Gone afterwards
        mockMvc.perform(get("/api/projects/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void analyzeWithoutPersisting() throws Exception {
        when(versionChecker.fetchLatestVersion(any(), any())).thenReturn(Optional.of("9.9.9"));
        when(versionChecker.evaluate(any(), any())).thenCallRealMethod();

        mockMvc.perform(post("/api/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("pomContent", POM))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.total").value(3))
                .andExpect(jsonPath("$.name").value("demo"));
    }

    @Test
    void rejectsEmptyPom() throws Exception {
        mockMvc.perform(post("/api/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("pomContent", "   "))))
                .andExpect(status().isBadRequest());
    }
}

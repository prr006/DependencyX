package com.dependencyx.backend.repository;

import com.dependencyx.backend.model.Project;
import com.dependencyx.backend.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Real-PostgreSQL verification of timestamp persistence after refresh
 * (H2 results are not presented as PostgreSQL evidence).
 *
 * <p>Runs only when {@code DEPENDENCYX_TEST_PG_URL} points at a disposable
 * test database — never a production database. The test proves against the
 * live {@code timestamp(6) with time zone} columns that:</p>
 *
 * <ol>
 *   <li>the column types/precision are what the app relies on;</li>
 *   <li>refresh writes a strictly later {@code updatedAt} that a subsequent
 *       <em>database read</em> (fresh JDBC connection) observes;</li>
 *   <li>back-to-back refreshes keep advancing at persisted precision;</li>
 *   <li>the API serves the same timestamp the database stored.</li>
 * </ol>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("postgres")
@EnabledIfEnvironmentVariable(named = "DEPENDENCYX_TEST_PG_URL", matches = ".+")
class ProjectPostgresTimestampTest {

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("DEPENDENCYX_TEST_PG_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("DEPENDENCYX_TEST_PG_USER"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("DEPENDENCYX_TEST_PG_PASSWORD", ""));
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "update");
    }

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    private Instant readStored(Long id, String column) {
        Instant value = jdbcTemplate.queryForObject(
                "SELECT " + column + " FROM projects WHERE id = ?", Instant.class, id);
        assertNotNull(value, column + " must be stored");
        return value;
    }

    @Test
    void refreshPersistsStrictlyLaterUpdatedAtAtDatabasePrecision() throws Exception {
        // 1. Column contract on this actual database.
        String dataType = jdbcTemplate.queryForObject(
                "SELECT data_type FROM information_schema.columns "
                        + "WHERE table_name = 'projects' AND column_name = 'updated_at'",
                String.class);
        assertEquals("timestamp with time zone", dataType);
        Integer precision = jdbcTemplate.queryForObject(
                "SELECT datetime_precision FROM information_schema.columns "
                        + "WHERE table_name = 'projects' AND column_name = 'updated_at'",
                Integer.class);
        assertEquals(6, precision, "PostgreSQL timestamp(6) expected");

        // 2. Create through the real repository (entity callbacks stamp it).
        //    No dependencies: refresh then runs end-to-end without any
        //    version-lookup (no network, no mocked collaborators).
        Project project = new Project("pg-timestamp-check");
        project.setGroupId("com.example");
        project.setArtifactId("pg-timestamp-check");
        project.setVersion("1.0.0");
        Project saved = projectRepository.save(project);
        Long id = saved.getId();
        Instant createdAt = readStored(id, "created_at");
        Instant t0 = readStored(id, "updated_at");

        // 3. Refresh through the real service, then read back with fresh JDBC.
        projectService.refreshProject(id);
        Instant t1 = readStored(id, "updated_at");
        assertTrue(t1.isAfter(t0),
                "refresh must persist a strictly later updated_at: t0=" + t0 + " t1=" + t1);
        assertEquals(createdAt, readStored(id, "created_at"),
                "created_at must never change on refresh");

        // 4. Back-to-back refreshes at wall-clock speed keep advancing.
        projectService.refreshProject(id);
        projectService.refreshProject(id);
        Instant t3 = readStored(id, "updated_at");
        assertTrue(t3.isAfter(t1),
                "repeated refreshes must keep advancing: t1=" + t1 + " t3=" + t3);

        // 5. The API exposes the stored value.
        String apiUpdatedAt = mockMvc.perform(get("/api/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").exists())
                .andReturn().getResponse().getContentAsString();
        com.fasterxml.jackson.databind.JsonNode tree =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(apiUpdatedAt);
        Instant fromApi = Instant.parse(tree.get("updatedAt").asText());
        assertEquals(t3, fromApi, "API updatedAt must equal the stored database value");
    }
}

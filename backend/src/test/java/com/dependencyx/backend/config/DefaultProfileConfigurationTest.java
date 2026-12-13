package com.dependencyx.backend.config;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Regression tests for the default-profile switch: normal application startup
 * must select the {@code postgres} profile (application-postgres.yml) without
 * any environment variable, while {@code SPRING_PROFILES_ACTIVE=h2} must keep
 * working as the explicit opt-in for the embedded database.
 */
class DefaultProfileConfigurationTest {

    @Test
    @SuppressWarnings("unchecked")
    void normalStartupDefaultsToThePostgresProfile() throws Exception {
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("application.yml")) {
            assertNotNull(in, "application.yml must be on the classpath");
            Map<String, Object> yaml = new Yaml().load(in);
            Map<String, Object> spring = (Map<String, Object>) yaml.get("spring");
            assertNotNull(spring, "spring section missing from application.yml");
            Map<String, Object> profiles = (Map<String, Object>) spring.get("profiles");
            assertNotNull(profiles, "spring.profiles section missing from application.yml");
            assertEquals("${SPRING_PROFILES_ACTIVE:postgres}", profiles.get("active"),
                    "mvn spring-boot:run must default to the postgres profile");
        }
    }

    @Test
    void bothProfileConfigurationsRemainAvailable() {
        ClassLoader loader = getClass().getClassLoader();
        assertNotNull(loader.getResource("application-postgres.yml"),
                "postgres profile configuration must be preserved");
        assertNotNull(loader.getResource("application-h2.yml"),
                "SPRING_PROFILES_ACTIVE=h2 must remain a working opt-in");
    }
}

package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyStatus;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionCheckerTest {

    private final VersionChecker checker = new VersionChecker(new RestTemplate());

    private static final String METADATA = """
            <?xml version="1.0" encoding="UTF-8"?>
            <metadata>
                <groupId>org.springframework</groupId>
                <artifactId>spring-core</artifactId>
                <versioning>
                    <latest>6.0.0</latest>
                    <release>6.0.0</release>
                    <versions>
                        <version>5.3.0</version>
                        <version>5.3.39</version>
                        <version>6.0.0</version>
                    </versions>
                    <lastUpdated>20240101000000</lastUpdated>
                </versioning>
            </metadata>
            """;

    @Test
    void parsesLatestFromMetadata() {
        Optional<String> latest = checker.parseLatestVersion(METADATA);
        assertTrue(latest.isPresent());
        assertEquals("6.0.0", latest.get());
    }

    @Test
    void fallsBackToVersionListWhenLatestMissing() {
        String body = """
                <metadata>
                  <groupId>g</groupId><artifactId>a</artifactId>
                  <versioning>
                    <versions><version>1.0</version><version>1.2</version></versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("1.2"), checker.parseLatestVersion(body));
    }

    @Test
    void returnsEmptyForBlankBody() {
        assertTrue(checker.parseLatestVersion("").isEmpty());
        assertTrue(checker.parseLatestVersion(null).isEmpty());
    }

    @Test
    void evaluatesOutdated() {
        Optional<String> latest = Optional.of("6.0.0");
        VersionChecker.Evaluation ev = checker.evaluate("5.3.0", latest);
        assertEquals(DependencyStatus.OUTDATED, ev.status());
        assertTrue(ev.outdated());
        assertEquals("6.0.0", ev.latestVersion());
    }

    @Test
    void evaluatesUpToDate() {
        VersionChecker.Evaluation ev = checker.evaluate("6.0.0", Optional.of("6.0.0"));
        assertEquals(DependencyStatus.UP_TO_DATE, ev.status());
        assertFalse(ev.outdated());
    }

    @Test
    void evaluatesSnapshot() {
        VersionChecker.Evaluation ev = checker.evaluate("1.0-SNAPSHOT", Optional.of("1.0"));
        assertEquals(DependencyStatus.SNAPSHOT, ev.status());
    }

    @Test
    void evaluatesManagedWhenVersionUnresolved() {
        VersionChecker.Evaluation ev = checker.evaluate("${lib.version}", Optional.of("2.0"));
        assertEquals(DependencyStatus.MANAGED, ev.status());
    }

    @Test
    void evaluatesUnknownWhenLatestMissing() {
        VersionChecker.Evaluation ev = checker.evaluate("1.0", Optional.empty());
        assertEquals(DependencyStatus.UNKNOWN, ev.status());
    }
}

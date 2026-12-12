package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyStatus;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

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

    @Test
    void normalMetadataStillParsesAfterHardening() {
        String body = """
                <metadata>
                  <groupId>com.example</groupId>
                  <artifactId>demo</artifactId>
                  <versioning>
                    <release>2.1.0</release>
                    <versions><version>2.0.0</version><version>2.1.0</version></versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("2.1.0"), checker.parseLatestVersion(body));
    }

    @Test
    void rejectsMetadataWithDoctypeAndExternalFileEntity() throws Exception {
        Path sentinel = Files.createTempFile("dependencyx-xxe-metadata", ".txt");
        try {
            Files.writeString(sentinel, "SENTINEL_METADATA_CONTENT");
            String body = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE metadata [
                      <!ENTITY xxe SYSTEM "%s">
                    ]>
                    <metadata>
                      <groupId>com.example</groupId>
                      <artifactId>demo</artifactId>
                      <versioning>
                        <latest>&xxe;</latest>
                      </versioning>
                    </metadata>
                    """.formatted(sentinel.toUri());
            Optional<String> latest = checker.parseLatestVersion(body);
            // If the external entity had been resolved, the sentinel text would
            // come back as the "latest version"; rejection proves it was not.
            assertTrue(latest.isEmpty());
            assertFalse(latest.orElse("").contains("SENTINEL_METADATA_CONTENT"));
        } finally {
            Files.deleteIfExists(sentinel);
        }
    }

    @Test
    void rejectsMetadataWithDoctypeAndExternalHttpEntityWithoutNetworkAccess() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/xxe.xml", exchange -> {
            hits.incrementAndGet();
            byte[] body = "SENTINEL_HTTP_ENTITY_BODY".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream responseBody = exchange.getResponseBody()) {
                responseBody.write(body);
            }
        });
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/xxe.xml";
            String body = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <!DOCTYPE metadata [
                      <!ENTITY xxe SYSTEM "%s">
                    ]>
                    <metadata>
                      <groupId>com.example</groupId>
                      <artifactId>demo</artifactId>
                      <versioning>
                        <latest>&xxe;</latest>
                      </versioning>
                    </metadata>
                    """.formatted(endpoint);
            Optional<String> latest = checker.parseLatestVersion(body);
            assertTrue(latest.isEmpty());
            assertFalse(latest.orElse("").contains("SENTINEL_HTTP_ENTITY_BODY"));
            // External resolution was never attempted: the test-only endpoint
            // must not receive a single request.
            assertEquals(0, hits.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void failsGracefullyOnTruncatedMetadata() {
        assertTrue(checker.parseLatestVersion(
                "<metadata><versioning><release>1.0.0</release>").isEmpty());
    }
}

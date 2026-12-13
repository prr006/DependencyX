package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyStatus;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class VersionCheckerTest {

    private static final String REPOSITORY = "https://repo.example/maven2";
    private final VersionChecker checker = new VersionChecker(new RestTemplate(), REPOSITORY, true);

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
    void prefersReleaseOverSnapshotLatest() {
        String body = """
                <metadata>
                  <groupId>g</groupId><artifactId>a</artifactId>
                  <versioning>
                    <latest>2.0-SNAPSHOT</latest>
                    <release>1.9.0</release>
                    <versions><version>1.9.0</version><version>2.0-SNAPSHOT</version></versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("1.9.0"), checker.parseLatestVersion(body));
    }

    @Test
    void prefersLatestStableWhenReleaseIsBeta() {
        // Apache HttpClient: <release> points at the newest non-snapshot, which
        // can be a beta; the recommendation must stay on the newest stable.
        String body = """
                <metadata>
                  <groupId>org.apache.httpcomponents.client5</groupId>
                  <artifactId>httpclient5</artifactId>
                  <versioning>
                    <latest>5.7-beta1</latest>
                    <release>5.7-beta1</release>
                    <versions>
                      <version>5.4.1</version>
                      <version>5.6.1</version>
                      <version>5.7-beta1</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("5.6.1"), checker.parseLatestVersion(body));
    }

    @Test
    void prefersLatestStableWhenReleaseIsMilestone() {
        // JUnit Jupiter: 6.2.0-M1 outranks 6.1.3 numerically but must not be
        // recommended when a newer stable exists.
        String body = """
                <metadata>
                  <groupId>org.junit.jupiter</groupId>
                  <artifactId>junit-jupiter-api</artifactId>
                  <versioning>
                    <latest>6.2.0-M1</latest>
                    <release>6.2.0-M1</release>
                    <versions>
                      <version>6.1.2</version>
                      <version>6.1.3</version>
                      <version>6.2.0-M1</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("6.1.3"), checker.parseLatestVersion(body));
    }

    @Test
    void excludesEveryPrereleaseQualifierClassFromStableSelection() {
        String body = """
                <metadata>
                  <groupId>g</groupId>
                  <artifactId>a</artifactId>
                  <versioning>
                    <release>2.0.0-M1</release>
                    <versions>
                      <version>1.0.0-alpha1</version>
                      <version>1.0.0-beta1</version>
                      <version>1.0.0-rc1</version>
                      <version>1.0.0-cr1</version>
                      <version>1.0.0-SNAPSHOT</version>
                      <version>2.0.0-M1</version>
                      <version>1.5.0</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("1.5.0"), checker.parseLatestVersion(body));
    }

    @Test
    void stableQualifierReleasesAreSelectedNormally() {
        // Release-shaped qualifiers must not be filtered out as "prereleases".
        String body = """
                <metadata>
                  <groupId>g</groupId>
                  <artifactId>a</artifactId>
                  <versioning>
                    <release>2.0.0.RELEASE</release>
                    <versions>
                      <version>1.0.0</version>
                      <version>2.0.0.Final</version>
                      <version>2.0.0.RELEASE</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("2.0.0.RELEASE"), checker.parseLatestVersion(body));
    }

    @Test
    void stableReleaseWinsWhenNewerPrereleasesAreListed() {
        String body = """
                <metadata>
                  <groupId>g</groupId>
                  <artifactId>a</artifactId>
                  <versioning>
                    <release>5.6.1</release>
                    <versions>
                      <version>5.6.1</version>
                      <version>5.7-beta1</version>
                      <version>6.0.0-M1</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("5.6.1"), checker.parseLatestVersion(body));
    }

    @Test
    void fallsBackToPrereleaseOnlyWhenNoStableExists() {
        // An artifact that has never published a stable version keeps the
        // historical behaviour instead of losing the recommendation entirely.
        String body = """
                <metadata>
                  <groupId>g</groupId>
                  <artifactId>a</artifactId>
                  <versioning>
                    <release>1.0.0-rc1</release>
                    <versions>
                      <version>0.9.0-beta2</version>
                      <version>1.0.0-rc1</version>
                    </versions>
                  </versioning>
                </metadata>
                """;
        assertEquals(Optional.of("1.0.0-rc1"), checker.parseLatestVersion(body));
    }

    @Test
    void fallsBackToVersionListWhenLatestAndReleaseMissing() {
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
    void returnsEmptyForBlankOrMalformedBody() {
        assertTrue(checker.parseLatestVersion("").isEmpty());
        assertTrue(checker.parseLatestVersion(null).isEmpty());
        assertTrue(checker.parseLatestVersion("<not-metadata>").isEmpty());
    }

    @Test
    void fetchesMetadataOverHttp() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        VersionChecker httpChecker = new VersionChecker(restTemplate, REPOSITORY + "/", true);

        server.expect(requestTo(REPOSITORY + "/org/springframework/spring-core/maven-metadata.xml"))
                .andRespond(withSuccess(METADATA, MediaType.APPLICATION_XML));

        assertEquals(Optional.of("6.0.0"),
                httpChecker.fetchLatestVersion("org.springframework", "spring-core"));
        server.verify();
    }

    @Test
    void returnsEmptyWhenRepositoryFails() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        VersionChecker httpChecker = new VersionChecker(restTemplate, REPOSITORY, true);

        server.expect(requestTo(REPOSITORY + "/com/example/demo/maven-metadata.xml"))
                .andRespond(withServerError());

        assertTrue(httpChecker.fetchLatestVersion("com.example", "demo").isEmpty());
        server.verify();
    }

    @Test
    void rejectsUnsafeCoordinatesWithoutNetworkAccess() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        VersionChecker httpChecker = new VersionChecker(restTemplate, REPOSITORY, true);

        assertTrue(httpChecker.fetchLatestVersion("../../secret", "pom").isEmpty());
        assertTrue(httpChecker.fetchLatestVersion("com.example", "..%2Fsecret").isEmpty());
        server.verify();
    }

    @Test
    void skipsNetworkWhenDisabled() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        VersionChecker offlineChecker = new VersionChecker(restTemplate, REPOSITORY, false);

        assertTrue(offlineChecker.fetchLatestVersion("com.example", "demo").isEmpty());
        server.verify();
    }

    @Test
    void evaluatesOutdated() {
        VersionChecker.Evaluation ev = checker.evaluate("5.3.0", Optional.of("6.0.0"));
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
    void evaluatesManagedWhenVersionUnresolvedOrMissing() {
        assertEquals(DependencyStatus.MANAGED,
                checker.evaluate("${lib.version}", Optional.of("2.0")).status());
        assertEquals(DependencyStatus.MANAGED,
                checker.evaluate(null, Optional.of("2.0")).status());
    }

    @Test
    void evaluatesUnknownWhenLatestMissing() {
        VersionChecker.Evaluation ev = checker.evaluate("1.0", Optional.empty());
        assertEquals(DependencyStatus.UNKNOWN, ev.status());
        assertFalse(ev.outdated());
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

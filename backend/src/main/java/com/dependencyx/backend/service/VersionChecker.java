package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyStatus;
import com.dependencyx.backend.util.VersionComparator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlElementWrapper;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlProperty;
import com.fasterxml.jackson.dataformat.xml.annotation.JacksonXmlRootElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import javax.xml.stream.XMLInputFactory;

/**
 * Resolves the latest available version of a Maven artifact from a remote repository
 * (Maven Central by default) and evaluates the freshness of a declared version.
 *
 * <p>All network access is best-effort: when the repository is unreachable (offline
 * environments, rate limiting, unknown coordinates) the lookup degrades gracefully to
 * an {@link DependencyStatus#UNKNOWN} result instead of throwing.</p>
 */
@Service
public class VersionChecker {

    private static final Logger log = LoggerFactory.getLogger(VersionChecker.class);

    private final RestTemplate restTemplate;
    private final XmlMapper xmlMapper = createHardenedXmlMapper();

    @Value("${dependencyx.repository.url:https://repo1.maven.org/maven2}")
    private String repositoryUrl;

    /** When false, network lookups are skipped entirely (pure offline mode). */
    @Value("${dependencyx.repository.enabled:true}")
    private boolean enabled;

    public VersionChecker(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
        this.restTemplate.getMessageConverters().stream()
                .filter(c -> c instanceof StringHttpMessageConverter)
                .map(c -> (StringHttpMessageConverter) c)
                .forEach(c -> c.setDefaultCharset(StandardCharsets.UTF_8));
    }

    /**
     * Builds the metadata mapper on a StAX factory with DTD processing and
     * external entity resolution disabled (standard {@code javax.xml.stream}
     * security properties), so a malicious {@code maven-metadata.xml} cannot
     * read local files or reach the network. Documents that still fail to parse
     * degrade to {@code Optional.empty()} via {@link #parseLatestVersion(String)}.
     */
    private static XmlMapper createHardenedXmlMapper() {
        XmlMapper mapper = new XmlMapper();
        XMLInputFactory factory = mapper.getFactory().getXMLInputFactory();
        try {
            // Never process DTDs: rejects DOCTYPE and entity declarations outright.
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            // Never resolve external entities: no file:// or http:// access.
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        } catch (IllegalArgumentException e) {
            // Fail closed: never parse with a factory that cannot honour the settings.
            throw new IllegalStateException(
                    "XML parser does not support the required XXE protections", e);
        }
        return mapper;
    }

    /**
     * @return the latest released version for the artifact, or empty if it could not
     *         be resolved.
     */
    public Optional<String> fetchLatestVersion(String groupId, String artifactId) {
        if (!enabled || groupId == null || artifactId == null) {
            return Optional.empty();
        }
        String url = buildMetadataUrl(groupId, artifactId);
        try {
            String body = restTemplate.getForObject(url, String.class);
            return parseLatestVersion(body);
        } catch (ResourceAccessException | HttpClientErrorException e) {
            log.debug("Could not reach repository for {}/{}: {}", groupId, artifactId, e.toString());
            return Optional.empty();
        } catch (Exception e) {
            log.debug("Failed to read metadata for {}/{}: {}", groupId, artifactId, e.toString());
            return Optional.empty();
        }
    }

    /**
     * Parse a Maven {@code maven-metadata.xml} body and return the latest version.
     * Exposed for unit testing without performing any network access.
     */
    public Optional<String> parseLatestVersion(String body) {
        if (body == null || body.isBlank()) {
            return Optional.empty();
        }
        try {
            MavenMetadata metadata = xmlMapper.readValue(body, MavenMetadata.class);
            if (metadata.versioning == null) {
                return Optional.empty();
            }
            String latest = metadata.versioning.latest;
            if (latest == null || latest.isBlank()) {
                latest = metadata.versioning.release;
            }
            if ((latest == null || latest.isBlank()) && metadata.versioning.versions != null
                    && !metadata.versioning.versions.isEmpty()) {
                latest = VersionComparator.max(metadata.versioning.versions);
            }
            return Optional.ofNullable(latest).filter(v -> !v.isBlank());
        } catch (Exception e) {
            log.debug("Failed to parse metadata body: {}", e.toString());
            return Optional.empty();
        }
    }

    /**
     * Evaluate the status of a declared dependency version relative to the latest
     * upstream version.
     */
    public Evaluation evaluate(String declaredVersion, Optional<String> latest) {
        if (declaredVersion == null || declaredVersion.contains("${")) {
            return new Evaluation(DependencyStatus.MANAGED, false, latest.orElse(null), null);
        }
        if (VersionComparator.isSnapshot(declaredVersion)) {
            return new Evaluation(DependencyStatus.SNAPSHOT, false, latest.orElse(null), null);
        }
        if (latest.isEmpty()) {
            return new Evaluation(DependencyStatus.UNKNOWN, false, null, "metadata unavailable");
        }
        String latestVersion = latest.get();
        if (declaredVersion.equals(latestVersion)) {
            return new Evaluation(DependencyStatus.UP_TO_DATE, false, latestVersion, null);
        }
        if (VersionComparator.isNewer(latestVersion, declaredVersion)) {
            return new Evaluation(DependencyStatus.OUTDATED, true, latestVersion, null);
        }
        return new Evaluation(DependencyStatus.UP_TO_DATE, false, latestVersion, null);
    }

    private String buildMetadataUrl(String groupId, String artifactId) {
        String groupPath = groupId.replace('.', '/');
        return String.format("%s/%s/%s/maven-metadata.xml", repositoryUrl, groupPath, artifactId);
    }

    public record Evaluation(DependencyStatus status, boolean outdated, String latestVersion, String error) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JacksonXmlRootElement(localName = "metadata")
    static class MavenMetadata {
        @JacksonXmlProperty(localName = "groupId")
        public String groupId;
        @JacksonXmlProperty(localName = "artifactId")
        public String artifactId;
        @JacksonXmlProperty(localName = "versioning")
        public Versioning versioning;

        @JsonIgnoreProperties(ignoreUnknown = true)
        static class Versioning {
            @JacksonXmlProperty(localName = "latest")
            public String latest;
            @JacksonXmlProperty(localName = "release")
            public String release;
            @JacksonXmlElementWrapper(localName = "versions")
            @JacksonXmlProperty(localName = "version")
            public List<String> versions;
        }
    }
}

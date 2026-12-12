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
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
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
    private static final Pattern SAFE_COORDINATE = Pattern.compile("[A-Za-z0-9_.+\\-]+");

    private final RestTemplate restTemplate;
    private final XmlMapper xmlMapper = createHardenedXmlMapper();
    private final String repositoryUrl;
    private final boolean enabled;

    public VersionChecker(RestTemplate restTemplate,
                          @Value("${dependencyx.repository.url:https://repo1.maven.org/maven2}")
                          String repositoryUrl,
                          @Value("${dependencyx.repository.enabled:true}") boolean enabled) {
        this.restTemplate = restTemplate;
        this.repositoryUrl = normalizeRepositoryUrl(repositoryUrl);
        this.enabled = enabled;
        this.restTemplate.getMessageConverters().stream()
                .filter(c -> c instanceof StringHttpMessageConverter)
                .map(c -> (StringHttpMessageConverter) c)
                .forEach(c -> c.setDefaultCharset(StandardCharsets.UTF_8));
    }

    /**
     * Build the XmlMapper used for metadata parsing with DTD support and external
     * entity resolution disabled, so malicious metadata can neither read local
     * files nor reach the network. Parsing failures degrade to {@code Optional.empty()}
     * via the existing catch-all in {@link #parseLatestVersion(String)}.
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
        if (!enabled || isBlank(groupId) || isBlank(artifactId)) {
            return Optional.empty();
        }
        String safeGroupId = groupId.trim();
        String safeArtifactId = artifactId.trim();
        if (!SAFE_COORDINATE.matcher(safeGroupId).matches()
                || !SAFE_COORDINATE.matcher(safeArtifactId).matches()) {
            log.debug("Skipping repository lookup for unsafe coordinates {}:{}",
                    safeGroupId, safeArtifactId);
            return Optional.empty();
        }
        String url = buildMetadataUrl(safeGroupId, safeArtifactId);
        try {
            String body = restTemplate.getForObject(url, String.class);
            return parseLatestVersion(body);
        } catch (RestClientException e) {
            log.debug("Could not fetch repository metadata for {}:{}: {}",
                    groupId, artifactId, e.toString());
            return Optional.empty();
        } catch (Exception e) {
            log.debug("Failed to read repository metadata for {}:{}: {}",
                    groupId, artifactId, e.toString());
            return Optional.empty();
        }
    }

    /**
     * Parse a Maven {@code maven-metadata.xml} body and return the preferred release.
     * The {@code release} element is preferred over {@code latest} because {@code latest}
     * may point at a snapshot. If neither exists, the highest listed version is used.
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
            String version = firstNonBlank(
                    metadata.versioning.release,
                    metadata.versioning.latest);
            if (version == null && metadata.versioning.versions != null) {
                version = VersionComparator.max(metadata.versioning.versions);
            }
            return Optional.ofNullable(version);
        } catch (Exception e) {
            log.debug("Failed to parse repository metadata: {}", e.toString());
            return Optional.empty();
        }
    }

    /**
     * Evaluate the status of a declared dependency version relative to the latest
     * upstream version.
     */
    public Evaluation evaluate(String declaredVersion, Optional<String> latest) {
        String declared = trimToNull(declaredVersion);
        String latestVersion = latest == null ? null : trimToNull(latest.orElse(null));

        if (declared == null || declared.contains("${")) {
            return new Evaluation(DependencyStatus.MANAGED, false, latestVersion, null);
        }
        if (VersionComparator.isSnapshot(declared)) {
            return new Evaluation(DependencyStatus.SNAPSHOT, false, latestVersion, null);
        }
        if (latestVersion == null) {
            return new Evaluation(DependencyStatus.UNKNOWN, false, null, "metadata unavailable");
        }
        if (declared.equals(latestVersion)) {
            return new Evaluation(DependencyStatus.UP_TO_DATE, false, latestVersion, null);
        }
        if (VersionComparator.isNewer(latestVersion, declared)) {
            return new Evaluation(DependencyStatus.OUTDATED, true, latestVersion, null);
        }
        return new Evaluation(DependencyStatus.UP_TO_DATE, false, latestVersion, null);
    }

    private String buildMetadataUrl(String groupId, String artifactId) {
        String groupPath = groupId.replace('.', '/');
        return String.format("%s/%s/%s/maven-metadata.xml", repositoryUrl, groupPath, artifactId);
    }

    private String normalizeRepositoryUrl(String url) {
        if (url == null || url.isBlank()) {
            return "https://repo1.maven.org/maven2";
        }
        String trimmed = url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private String firstNonBlank(String first, String second) {
        String value = trimToNull(first);
        return value != null ? value : trimToNull(second);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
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

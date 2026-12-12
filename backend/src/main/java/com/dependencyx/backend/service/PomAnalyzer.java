package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyCategory;
import org.apache.maven.model.Activation;
import org.apache.maven.model.Build;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.Profile;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Parses an actual Maven {@code pom.xml} using Apache Maven's {@link MavenXpp3Reader}
 * and extracts the project coordinates, parent and declared dependencies (and build
 * plugins), resolving {@code ${property}} placeholders against the pom's own properties.
 */
@Component
public class PomAnalyzer {

    /** Matches the maximum number of characters accepted for an uploaded pom. */
    public static final int MAX_POM_LENGTH = 5_000_000;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");
    private static final int MAX_RESOLVE_DEPTH = 10;
    private static final String DEFAULT_PLUGIN_GROUP = "org.apache.maven.plugins";

    /** Result of analysing a single pom.xml. */
    public static class PomAnalysis {
        public final String groupId;
        public final String artifactId;
        public final String version;
        public final String packaging;
        public final String name;
        public final ParentInfo parent;
        public final List<DependencySpec> dependencies;

        public PomAnalysis(String groupId, String artifactId, String version, String packaging,
                           String name, ParentInfo parent, List<DependencySpec> dependencies) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.version = version;
            this.packaging = packaging;
            this.name = name;
            this.parent = parent;
            this.dependencies = dependencies;
        }
    }

    public static class ParentInfo {
        public final String groupId;
        public final String artifactId;
        public final String version;

        public ParentInfo(String groupId, String artifactId, String version) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.version = version;
        }
    }

    public static class DependencySpec {
        public final String groupId;
        public final String artifactId;
        public final String version;
        public final String scope;
        public final String type;
        public final String classifier;
        public final boolean optional;
        public final DependencyCategory category;

        public DependencySpec(String groupId, String artifactId, String version,
                              String scope, String type, String classifier, boolean optional,
                              DependencyCategory category) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.version = version;
            this.scope = scope == null || scope.isBlank() ? "compile" : scope;
            this.type = type == null || type.isBlank() ? "jar" : type;
            this.classifier = classifier;
            this.optional = optional;
            this.category = category;
        }

        public String coordinates() {
            return groupId + ":" + artifactId + (version != null ? ":" + version : "");
        }
    }

    /**
     * Parse the given pom.xml content and return a structured analysis.
     *
     * @throws PomParseException when the content is not a valid, usable Maven pom.
     */
    public PomAnalysis analyze(String pomContent) {
        if (pomContent == null || pomContent.isBlank()) {
            throw new PomParseException("pom.xml content is empty");
        }
        if (pomContent.length() > MAX_POM_LENGTH) {
            throw new PomParseException("pom.xml content exceeds the maximum of "
                    + MAX_POM_LENGTH + " characters");
        }

        // Maven model reader (see rejectDtdAndExternalEntities).
        rejectDtdAndExternalEntities(pomContent);

        Model model;
        try {
            MavenXpp3Reader reader = new MavenXpp3Reader();
            model = reader.read(new StringReader(pomContent));
        } catch (IOException | XmlPullParserException e) {
            throw new PomParseException("Failed to parse pom.xml: " + safeParserMessage(e), e);
        }

        String modelVersion = trimToNull(model.getModelVersion());
        if (modelVersion == null) {
            throw new PomParseException("pom.xml is missing <modelVersion>");
        }
        if (!"4.0.0".equals(modelVersion)) {
            throw new PomParseException("Unsupported modelVersion '" + modelVersion
                    + "'; DependencyX supports Maven POM modelVersion 4.0.0");
        }

        Map<String, String> props = new LinkedHashMap<>();
        Properties modelProps = model.getProperties();
        if (modelProps != null) {
            for (String name : modelProps.stringPropertyNames()) {
                props.put(name, modelProps.getProperty(name));
            }
        }

        Parent parentModel = model.getParent();
        ParentInfo parent = resolveParent(parentModel, props);

        String groupId = trimToNull(resolve(model.getGroupId(), props));
        if (groupId == null && parent != null) {
            groupId = parent.groupId;
        }
        String artifactId = trimToNull(resolve(model.getArtifactId(), props));
        String version = trimToNull(resolve(model.getVersion(), props));
        if (version == null && parent != null) {
            version = parent.version;
        }

        // Add effective built-in properties so dependencies can use ${project.version}
        // even when the project version is inherited from its parent.
        addBuiltInProperties(props, groupId, artifactId, version,
                model.getPackaging(), parent);
        groupId = trimToNull(resolve(groupId, props));
        artifactId = trimToNull(resolve(artifactId, props));
        version = trimToNull(resolve(version, props));
        parent = resolveParent(parentModel, props);

        if (groupId == null) {
            throw new PomParseException("pom.xml is missing <groupId> (or an inheritable parent groupId)");
        }
        if (artifactId == null) {
            throw new PomParseException("pom.xml is missing <artifactId>");
        }
        if (version == null) {
            throw new PomParseException("pom.xml is missing <version> (or an inheritable parent version)");
        }

        List<DependencySpec> deps = new ArrayList<>();
        for (Dependency d : model.getDependencies()) {
            deps.add(toDependencySpec(d, props, DependencyCategory.DEPENDENCY));
        }

        // Dependencies declared in profiles that are active by default.
        if (model.getProfiles() != null) {
            for (Profile profile : model.getProfiles()) {
                Activation activation = profile.getActivation();
                boolean activeByDefault = activation != null && activation.isActiveByDefault();
                if (activeByDefault && profile.getDependencies() != null) {
                    for (Dependency d : profile.getDependencies()) {
                        deps.add(toDependencySpec(d, props, DependencyCategory.DEPENDENCY));
                    }
                }
            }
        }

        // Build plugins
        Build build = model.getBuild();
        if (build != null && build.getPlugins() != null) {
            for (Plugin plugin : build.getPlugins()) {
                String pluginGroup = trimToNull(resolve(plugin.getGroupId(), props));
                String pluginArtifact = trimToNull(resolve(plugin.getArtifactId(), props));
                if (pluginArtifact == null) {
                    throw new PomParseException("A build plugin is missing <artifactId>");
                }
                deps.add(new DependencySpec(
                        pluginGroup == null ? DEFAULT_PLUGIN_GROUP : pluginGroup,
                        pluginArtifact,
                        trimToNull(resolve(plugin.getVersion(), props)),
                        "build",
                        "maven-plugin",
                        null,
                        false,
                        DependencyCategory.PLUGIN));
            }
        }

        String resolvedName = trimToNull(resolve(model.getName(), props));
        String packaging = trimToNull(model.getPackaging());
        return new PomAnalysis(groupId, artifactId, version,
                packaging != null ? packaging : "jar",
                resolvedName != null ? resolvedName : artifactId,
                parent,
                deps);
    }

    /**
     * Parse the whole pom with a hardened StAX reader before the Maven model reader
     * sees it. DTD processing and external entity resolution are disabled so a
     * malicious DOCTYPE can neither read local files nor reach the network; any
     * such construct fails safely as a {@link PomParseException}.
     */
    private void rejectDtdAndExternalEntities(String pomContent) {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        try {
            // Never process DTDs: rejects DOCTYPE and entity declarations outright.
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            // Never resolve external entities: no file:// or http:// access.
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            // Match MavenXpp3Reader's non-namespace-aware parsing so the guard
            // accepts exactly the documents the Maven reader accepts.
            factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, false);
        } catch (IllegalArgumentException e) {
            // Fail closed: never parse with a factory that cannot honour the settings.
            throw new IllegalStateException(
                    "XML parser does not support the required XXE protections", e);
        }
        try {
            XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(pomContent));
            try {
                while (reader.hasNext()) {
                    reader.next();
                }
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new PomParseException("Failed to parse pom.xml: " + safeParserMessage(e), e);
        }
    }

    private ParentInfo resolveParent(Parent parent, Map<String, String> props) {
        if (parent == null) {
            return null;
        }
        String parentGroupId = trimToNull(resolve(parent.getGroupId(), props));
        String parentArtifactId = trimToNull(resolve(parent.getArtifactId(), props));
        String parentVersion = trimToNull(resolve(parent.getVersion(), props));
        return new ParentInfo(parentGroupId, parentArtifactId, parentVersion);
    }

    private DependencySpec toDependencySpec(Dependency dependency,
                                           Map<String, String> props,
                                           DependencyCategory category) {
        String groupId = trimToNull(resolve(dependency.getGroupId(), props));
        String artifactId = trimToNull(resolve(dependency.getArtifactId(), props));
        if (groupId == null || artifactId == null) {
            String partial = (groupId != null ? groupId : "?") + ":"
                    + (artifactId != null ? artifactId : "?");
            throw new PomParseException("Dependency " + partial
                    + " is missing a groupId or artifactId");
        }
        return new DependencySpec(
                groupId,
                artifactId,
                trimToNull(resolve(dependency.getVersion(), props)),
                trimToNull(resolve(dependency.getScope(), props)),
                trimToNull(resolve(dependency.getType(), props)),
                trimToNull(resolve(dependency.getClassifier(), props)),
                dependency.isOptional(),
                category);
    }

    private void addBuiltInProperties(Map<String, String> props,
                                      String groupId,
                                      String artifactId,
                                      String version,
                                      String packaging,
                                      ParentInfo parent) {
        putIfPresent(props, "project.groupId", groupId);
        putIfPresent(props, "project.artifactId", artifactId);
        putIfPresent(props, "project.version", version);
        putIfPresent(props, "project.packaging", packaging);
        putIfPresent(props, "pom.groupId", groupId);
        putIfPresent(props, "pom.artifactId", artifactId);
        putIfPresent(props, "pom.version", version);
        putIfPresent(props, "groupId", groupId);
        putIfPresent(props, "artifactId", artifactId);
        putIfPresent(props, "version", version);
        if (parent != null) {
            putIfPresent(props, "project.parent.groupId", parent.groupId);
            putIfPresent(props, "project.parent.artifactId", parent.artifactId);
            putIfPresent(props, "project.parent.version", parent.version);
            putIfPresent(props, "parent.groupId", parent.groupId);
            putIfPresent(props, "parent.artifactId", parent.artifactId);
            putIfPresent(props, "parent.version", parent.version);
        }
    }

    private void putIfPresent(Map<String, String> props, String key, String value) {
        if (value != null) {
            props.put(key, value);
        }
    }

    /**
     * Resolve ${prop} placeholders recursively. Unresolvable placeholders are left
     * untouched (so the raw token remains visible in the analysis).
     */
    private String resolve(String value, Map<String, String> props) {
        if (value == null) {
            return null;
        }
        String result = value;
        for (int depth = 0; depth < MAX_RESOLVE_DEPTH; depth++) {
            Matcher matcher = PLACEHOLDER.matcher(result);
            StringBuffer resolved = new StringBuffer();
            boolean replaced = false;
            while (matcher.find()) {
                String key = matcher.group(1).trim();
                String replacement = lookup(key, props);
                if (replacement != null) {
                    replaced = true;
                    matcher.appendReplacement(resolved, Matcher.quoteReplacement(replacement));
                } else {
                    matcher.appendReplacement(resolved, Matcher.quoteReplacement(matcher.group(0)));
                }
            }
            matcher.appendTail(resolved);
            result = resolved.toString();
            if (!replaced) {
                break;
            }
        }
        return result;
    }

    private String lookup(String key, Map<String, String> props) {
        if (key == null) {
            return null;
        }
        return props.get(key);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String safeParserMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return "invalid XML";
        }
        // Parser messages contain line/column information useful to the user, but
        // never include stack traces or internal class names.
        return message.replaceAll("\\s+", " ").trim();
    }
}

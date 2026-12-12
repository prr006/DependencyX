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
        public final DependencyCategory category;

        public DependencySpec(String groupId, String artifactId, String version,
                              String scope, String type, String classifier, DependencyCategory category) {
            this.groupId = groupId;
            this.artifactId = artifactId;
            this.version = version;
            this.scope = scope == null ? "compile" : scope;
            this.type = type == null ? "jar" : type;
            this.classifier = classifier;
            this.category = category;
        }

        public String coordinates() {
            return groupId + ":" + artifactId + (version != null ? ":" + version : "");
        }
    }

    /**
     * Parse the given pom.xml content and return a structured analysis.
     *
     * @throws PomParseException when the content is not a valid Maven pom.
     */
    public PomAnalysis analyze(String pomContent) {
        if (pomContent == null || pomContent.isBlank()) {
            throw new PomParseException("pom.xml content is empty");
        }
        // XXE guard: reject documents that carry a DTD before they reach the
        // Maven model reader (see rejectDtdAndExternalEntities).
        rejectDtdAndExternalEntities(pomContent);
        Model model;
        try {
            MavenXpp3Reader reader = new MavenXpp3Reader();
            model = reader.read(new StringReader(pomContent));
        } catch (IOException | XmlPullParserException e) {
            throw new PomParseException("Failed to parse pom.xml: " + e.getMessage(), e);
        }

        Map<String, String> props = buildPropertyMap(model);

        String groupId = resolve(model.getGroupId(), props);
        String version = resolve(model.getVersion(), props);
        String artifactId = model.getArtifactId();
        // Inherited coordinates from the parent
        if (groupId == null && model.getParent() != null) {
            groupId = resolve(model.getParent().getGroupId(), props);
        }
        if (version == null && model.getParent() != null) {
            version = resolve(model.getParent().getVersion(), props);
        }

        ParentInfo parent = null;
        Parent p = model.getParent();
        if (p != null) {
            parent = new ParentInfo(p.getGroupId(), p.getArtifactId(), resolve(p.getVersion(), props));
        }

        List<DependencySpec> deps = new ArrayList<>();
        for (Dependency d : model.getDependencies()) {
            deps.add(new DependencySpec(
                    d.getGroupId(),
                    d.getArtifactId(),
                    resolve(d.getVersion(), props),
                    d.getScope(),
                    d.getType(),
                    d.getClassifier(),
                    DependencyCategory.DEPENDENCY));
        }

        // Dependencies declared in profiles that are active by default.
        // Maven stores this flag on the profile's Activation object, which may be null.
        if (model.getProfiles() != null) {
            for (Profile profile : model.getProfiles()) {
                Activation activation = profile.getActivation();
                boolean activeByDefault = activation != null && activation.isActiveByDefault();
                if (activeByDefault && profile.getDependencies() != null) {
                    for (Dependency d : profile.getDependencies()) {
                        deps.add(new DependencySpec(
                                d.getGroupId(),
                                d.getArtifactId(),
                                resolve(d.getVersion(), props),
                                d.getScope(),
                                d.getType(),
                                d.getClassifier(),
                                DependencyCategory.DEPENDENCY));
                    }
                }
            }
        }

        // Build plugins
        Build build = model.getBuild();
        if (build != null && build.getPlugins() != null) {
            for (Plugin plugin : build.getPlugins()) {
                String g = plugin.getGroupId() != null ? plugin.getGroupId() : DEFAULT_PLUGIN_GROUP;
                deps.add(new DependencySpec(
                        g,
                        plugin.getArtifactId(),
                        resolve(plugin.getVersion(), props),
                        "build",
                        "maven-plugin",
                        null,
                        DependencyCategory.PLUGIN));
            }
        }

        return new PomAnalysis(groupId, artifactId, version, model.getPackaging(),
                model.getName() != null ? model.getName() : artifactId, parent, deps);
    }

    /**
     * XXE guard: parses the document once with a StAX parser that has DTD
     * processing and external entity resolution disabled, so a DOCTYPE
     * declaration (the only way to introduce internal or external entities)
     * fails here with the existing {@link PomParseException} mechanism instead
     * of ever reaching the Maven model reader. Uses the standard
     * {@code javax.xml.stream} security properties — no string/regex filtering.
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
            String detail = e.getMessage();
            if (detail == null || detail.isBlank()) {
                detail = "invalid XML";
            }
            throw new PomParseException(
                    "Failed to parse pom.xml: " + detail.replaceAll("\\s+", " ").trim(), e);
        }
    }

    private Map<String, String> buildPropertyMap(Model model) {
        Map<String, String> props = new LinkedHashMap<>();
        Properties modelProps = model.getProperties();
        if (modelProps != null) {
            for (String name : modelProps.stringPropertyNames()) {
                props.put(name, modelProps.getProperty(name));
            }
        }
        // Maven built-in / standard properties
        putIfPresent(props, "project.groupId", model.getGroupId());
        putIfPresent(props, "project.artifactId", model.getArtifactId());
        putIfPresent(props, "project.version", model.getVersion());
        putIfPresent(props, "project.packaging", model.getPackaging());
        putIfPresent(props, "pom.groupId", model.getGroupId());
        putIfPresent(props, "pom.artifactId", model.getArtifactId());
        putIfPresent(props, "pom.version", model.getVersion());
        putIfPresent(props, "groupId", model.getGroupId());
        putIfPresent(props, "artifactId", model.getArtifactId());
        putIfPresent(props, "version", model.getVersion());
        Parent p = model.getParent();
        if (p != null) {
            putIfPresent(props, "project.parent.groupId", p.getGroupId());
            putIfPresent(props, "project.parent.artifactId", p.getArtifactId());
            putIfPresent(props, "project.parent.version", p.getVersion());
        }
        return props;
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
        int depth = 0;
        Matcher m = PLACEHOLDER.matcher(result);
        while (m.find()) {
            if (depth++ > MAX_RESOLVE_DEPTH) {
                break;
            }
            String key = m.group(1).trim();
            String replacement = lookup(key, props);
            if (replacement != null) {
                result = result.replace(m.group(0), replacement);
                m = PLACEHOLDER.matcher(result);
            } else {
                // leave the placeholder as-is
                break;
            }
        }
        return result;
    }

    private String lookup(String key, Map<String, String> props) {
        if (key == null) {
            return null;
        }
        if (props.containsKey(key)) {
            return props.get(key);
        }
        if (key.startsWith("env.")) {
            return System.getenv(key.substring(4));
        }
        return null;
    }
}

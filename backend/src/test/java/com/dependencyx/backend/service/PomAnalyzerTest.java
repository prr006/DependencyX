package com.dependencyx.backend.service;

import com.dependencyx.backend.model.DependencyCategory;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PomAnalyzerTest {

    private final PomAnalyzer analyzer = new PomAnalyzer();

    private static final String SAMPLE_POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
                <modelVersion>4.0.0</modelVersion>
                <groupId>com.example</groupId>
                <artifactId>demo</artifactId>
                <version>1.0.0</version>
                <properties>
                    <junit.version>5.10.0</junit.version>
                    <plugin.version>3.11.0</plugin.version>
                    <artifact.prefix>spring-</artifact.prefix>
                    <suffix>web</suffix>
                </properties>
                <dependencies>
                    <dependency>
                        <groupId>org.junit.jupiter</groupId>
                        <artifactId>junit-jupiter</artifactId>
                        <version>${junit.version}</version>
                        <scope>test</scope>
                    </dependency>
                    <dependency>
                        <groupId>org.springframework</groupId>
                        <artifactId>spring-core</artifactId>
                        <version>5.3.0</version>
                        <optional>true</optional>
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>internal</artifactId>
                        <version>${undeclared.property}</version>
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>${artifact.prefix}${suffix}</artifactId>
                        <version>1.2.3</version>
                    </dependency>
                </dependencies>
                <profiles>
                    <profile>
                        <id>default-tools</id>
                        <activation><activeByDefault>true</activeByDefault></activation>
                        <dependencies>
                            <dependency>
                                <groupId>com.example</groupId>
                                <artifactId>tools</artifactId>
                                <version>2.0.0</version>
                                <scope>provided</scope>
                            </dependency>
                        </dependencies>
                    </profile>
                    <profile>
                        <id>inactive-tools</id>
                        <dependencies>
                            <dependency>
                                <groupId>com.example</groupId>
                                <artifactId>inactive</artifactId>
                                <version>9.9.9</version>
                            </dependency>
                        </dependencies>
                    </profile>
                </profiles>
                <build>
                    <plugins>
                        <plugin>
                            <groupId>org.apache.maven.plugins</groupId>
                            <artifactId>maven-compiler-plugin</artifactId>
                            <version>${plugin.version}</version>
                        </plugin>
                    </plugins>
                </build>
            </project>
            """;

    @Test
    void extractsProjectCoordinates() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        assertEquals("com.example", analysis.groupId);
        assertEquals("demo", analysis.artifactId);
        assertEquals("1.0.0", analysis.version);
        assertEquals("jar", analysis.packaging);
    }

    @Test
    void resolvesPropertyPlaceholders() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> junit = find(analysis, "junit-jupiter");
        assertTrue(junit.isPresent());
        assertEquals("5.10.0", junit.get().version);
        assertEquals("test", junit.get().scope);
    }

    @Test
    void resolvesAllPlaceholdersInOneValue() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> dependency = find(analysis, "spring-web");
        assertTrue(dependency.isPresent());
        assertEquals("spring-web", dependency.get().artifactId);
        assertEquals("1.2.3", dependency.get().version);
    }

    @Test
    void keepsUnresolvablePlaceholders() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> internal = find(analysis, "internal");
        assertTrue(internal.isPresent());
        assertTrue(internal.get().version.contains("undeclared.property"));
    }

    @Test
    void doesNotResolveServerEnvironmentVariables() {
        String pom = """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>env-demo</artifactId>
                    <version>1.0.0</version>
                    <name>${env.PATH}</name>
                    <dependencies>
                        <dependency>
                            <groupId>com.example</groupId>
                            <artifactId>lib</artifactId>
                            <version>${env.PATH}</version>
                        </dependency>
                    </dependencies>
                </project>
                """;
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(pom);
        assertEquals("${env.PATH}", analysis.name);
        assertEquals("${env.PATH}", find(analysis, "lib").orElseThrow().version);
    }

    @Test
    void extractsOptionalFlag() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        assertTrue(find(analysis, "spring-core").orElseThrow().optional);
        assertFalse(find(analysis, "junit-jupiter").orElseThrow().optional);
    }

    @Test
    void extractsActiveByDefaultProfileDependencies() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> tools = find(analysis, "tools");
        assertTrue(tools.isPresent());
        assertEquals("provided", tools.get().scope);
        assertTrue(find(analysis, "inactive").isEmpty());
    }

    @Test
    void extractsBuildPlugins() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> plugin = find(analysis, "maven-compiler-plugin");
        assertTrue(plugin.isPresent());
        assertEquals(DependencyCategory.PLUGIN, plugin.get().category);
        assertEquals("3.11.0", plugin.get().version);
        assertEquals("build", plugin.get().scope);
    }

    @Test
    void countsAllDeclaredDependenciesAndPlugins() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        // 4 dependencies + 1 default-profile dependency + 1 plugin
        assertEquals(6, analysis.dependencies.size());
    }

    @Test
    void resolvesCoordinatesInheritedFromParent() {
        String pom = """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                    <modelVersion>4.0.0</modelVersion>
                    <parent>
                        <groupId>com.example</groupId>
                        <artifactId>parent</artifactId>
                        <version>2.4.0</version>
                    </parent>
                    <artifactId>child</artifactId>
                    <dependencies>
                        <dependency>
                            <groupId>com.example</groupId>
                            <artifactId>sibling</artifactId>
                            <version>${project.version}</version>
                        </dependency>
                    </dependencies>
                </project>
                """;
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(pom);
        assertEquals("com.example", analysis.groupId);
        assertEquals("2.4.0", analysis.version);
        assertNotNull(analysis.parent);
        assertEquals("2.4.0", analysis.parent.version);
        assertEquals("2.4.0", find(analysis, "sibling").orElseThrow().version);
    }

    @Test
    void rejectsEmptyPom() {
        assertThrows(PomParseException.class, () -> analyzer.analyze("   "));
    }

    @Test
    void rejectsContentBeyondConfiguredLimit() {
        String oversized = "x".repeat(PomAnalyzer.MAX_POM_LENGTH + 1);
        PomParseException ex = assertThrows(PomParseException.class,
                () -> analyzer.analyze(oversized));
        assertTrue(ex.getMessage().contains("maximum"));
    }

    @Test
    void rejectsInvalidXml() {
        Exception ex = assertThrows(PomParseException.class,
                () -> analyzer.analyze("this is definitely not xml <<<"));
        assertNotNull(ex);
    }

    @Test
    void rejectsMissingModelVersion() {
        PomParseException ex = assertThrows(PomParseException.class, () -> analyzer.analyze("""
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>demo</artifactId>
                    <version>1.0.0</version>
                </project>
                """));
        assertTrue(ex.getMessage().contains("modelVersion"));
    }

    @Test
    void rejectsUnsupportedModelVersion() {
        PomParseException ex = assertThrows(PomParseException.class, () -> analyzer.analyze("""
                <project>
                    <modelVersion>4.1.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>demo</artifactId>
                    <version>1.0.0</version>
                </project>
                """));
        assertTrue(ex.getMessage().contains("4.0.0"));
    }

    @Test
    void rejectsMissingArtifactId() {
        PomParseException ex = assertThrows(PomParseException.class, () -> analyzer.analyze("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <version>1.0.0</version>
                </project>
                """));
        assertTrue(ex.getMessage().contains("artifactId"));
    }

    @Test
    void rejectsDependencyWithoutCoordinates() {
        PomParseException ex = assertThrows(PomParseException.class, () -> analyzer.analyze("""
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>com.example</groupId>
                    <artifactId>demo</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <artifactId>no-group</artifactId>
                            <version>1.0</version>
                        </dependency>
                    </dependencies>
                </project>
                """));
        assertTrue(ex.getMessage().contains("groupId"));
    }

    private Optional<PomAnalyzer.DependencySpec> find(PomAnalyzer.PomAnalysis analysis, String artifactId) {
        return analysis.dependencies.stream()
                .filter(dependency -> artifactId.equals(dependency.artifactId))
                .findFirst();
    }
}

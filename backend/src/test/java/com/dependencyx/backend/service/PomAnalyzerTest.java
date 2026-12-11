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
                    </dependency>
                    <dependency>
                        <groupId>com.example</groupId>
                        <artifactId>internal</artifactId>
                        <version>${undeclared.property}</version>
                    </dependency>
                </dependencies>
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
    }

    @Test
    void resolvesPropertyPlaceholders() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> junit = analysis.dependencies.stream()
                .filter(d -> "junit-jupiter".equals(d.artifactId))
                .findFirst();
        assertTrue(junit.isPresent());
        assertEquals("5.10.0", junit.get().version);
        assertEquals("test", junit.get().scope);
    }

    @Test
    void keepsUnresolvablePlaceholders() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> internal = analysis.dependencies.stream()
                .filter(d -> "internal".equals(d.artifactId))
                .findFirst();
        assertTrue(internal.isPresent());
        assertTrue(internal.get().version.contains("undeclared.property"));
    }

    @Test
    void extractsBuildPlugins() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        Optional<PomAnalyzer.DependencySpec> plugin = analysis.dependencies.stream()
                .filter(d -> "maven-compiler-plugin".equals(d.artifactId))
                .findFirst();
        assertTrue(plugin.isPresent());
        assertEquals(DependencyCategory.PLUGIN, plugin.get().category);
        assertEquals("3.11.0", plugin.get().version);
    }

    @Test
    void countsAllDeclaredDependenciesAndPlugins() {
        PomAnalyzer.PomAnalysis analysis = analyzer.analyze(SAMPLE_POM);
        // 3 dependencies + 1 plugin
        assertEquals(4, analysis.dependencies.size());
    }

    @Test
    void rejectsEmptyPom() {
        assertThrows(PomParseException.class, () -> analyzer.analyze("   "));
    }

    @Test
    void rejectsInvalidXml() {
        Exception ex = assertThrows(PomParseException.class,
                () -> analyzer.analyze("this is definitely not xml <<<"));
        assertNotNull(ex);
    }
}

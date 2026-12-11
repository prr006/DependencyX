package com.dependencyx.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * DependencyX backend entry point.
 *
 * <p>DependencyX analyses Maven {@code pom.xml} files: it parses them with the
 * real Apache Maven model, extracts declared dependencies, persists the results
 * in a relational database (PostgreSQL by default, H2 as a zero-config fallback)
 * and enriches each dependency with the latest available version fetched from
 * Maven Central (when the network allows it).</p>
 */
@SpringBootApplication
public class DependencyXBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(DependencyXBackendApplication.class, args);
    }
}

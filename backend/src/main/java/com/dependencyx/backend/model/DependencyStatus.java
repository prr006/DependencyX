package com.dependencyx.backend.model;

/**
 * Freshness status of a single dependency compared to the latest version
 * available on the configured repository (Maven Central by default).
 */
public enum DependencyStatus {

    /** The dependency is on the latest known version. */
    UP_TO_DATE,

    /** A newer version exists upstream. */
    OUTDATED,

    /** The declared version is a SNAPSHOT or non-semantic placeholder. */
    SNAPSHOT,

    /** The upstream metadata could not be reached (offline / network error). */
    UNKNOWN,

    /** The version is managed by a BOM / parent and not explicitly declared. */
    MANAGED
}

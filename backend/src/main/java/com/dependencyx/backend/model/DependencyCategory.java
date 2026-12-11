package com.dependencyx.backend.model;

/**
 * Distinguishes a normal library dependency from a Maven build plugin.
 */
public enum DependencyCategory {
    DEPENDENCY,
    PLUGIN
}

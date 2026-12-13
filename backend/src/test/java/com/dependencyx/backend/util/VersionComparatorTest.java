package com.dependencyx.backend.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionComparatorTest {

    @Test
    void comparesSemanticVersions() {
        assertTrue(VersionComparator.isNewer("1.1", "1.0"));
        assertTrue(VersionComparator.isNewer("1.0.1", "1.0"));
        assertTrue(VersionComparator.isNewer("1.2.0", "1.1.9"));
        assertFalse(VersionComparator.isNewer("1.0", "1.1"));
        assertEquals(0, VersionComparator.compare("1.0", "1.0.0"));
        assertEquals(0, VersionComparator.compare("1.0", "1"));
    }

    @Test
    void releaseBeatsPreRelease() {
        assertTrue(VersionComparator.isNewer("1.0", "1.0-SNAPSHOT"));
        assertTrue(VersionComparator.isNewer("1.0", "1.0-alpha"));
        assertTrue(VersionComparator.isNewer("1.0", "1.0-beta"));
        assertTrue(VersionComparator.isNewer("1.0", "1.0-rc1"));
        assertFalse(VersionComparator.isNewer("1.0-alpha", "1.0"));
    }

    @Test
    void ordersQualifiers() {
        assertTrue(VersionComparator.isNewer("1.0-beta", "1.0-alpha"));
        assertTrue(VersionComparator.isNewer("1.0-rc1", "1.0-beta"));
        assertTrue(VersionComparator.isNewer("1.0", "1.0-rc1"));
    }

    @Test
    void handlesSnapshotMarker() {
        assertTrue(VersionComparator.isSnapshot("1.0-SNAPSHOT"));
        assertTrue(VersionComparator.isSnapshot("1.0.0-SNAPSHOT"));
        assertFalse(VersionComparator.isSnapshot("1.0"));
        assertFalse(VersionComparator.isSnapshot("1.0.RELEASE"));
    }

    @Test
    void ignoresLeadingV() {
        assertEquals(0, VersionComparator.compare("v1.2.3", "1.2.3"));
        assertTrue(VersionComparator.isNewer("V2.0", "1.9"));
    }

    @Test
    void followsMavenReleaseSuffixSemantics() {
        assertEquals(0, VersionComparator.compare("1.0.0.Final", "1.0.0"));
        assertEquals(0, VersionComparator.compare("1.0.0.RELEASE", "1.0.0"));
        assertTrue(VersionComparator.isNewer("1.0.0-sp1", "1.0.0"));
        assertTrue(VersionComparator.isNewer("1.0.0-rc2", "1.0.0-rc1"));
    }

    @Test
    void detectsDotSnapshotMarker() {
        assertTrue(VersionComparator.isSnapshot("1.0.0.SNAPSHOT"));
        assertTrue(VersionComparator.isSnapshot("snapshot"));
        assertFalse(VersionComparator.isSnapshot("SNAPSHOT-RELEASE"));
    }

    @Test
    void selectsMaximumVersion() {
        assertEquals("2.3.1",
                VersionComparator.max(List.of("1.0", "2.3.1", "2.0", "1.9.9")));
        assertEquals("1.0.0",
                VersionComparator.max(List.of("1.0.0-SNAPSHOT", "1.0.0")));
    }

    @Test
    void detectsPrereleaseQualifiers() {
        // Real-world regressions: HttpClient and JUnit Jupiter metadata.
        assertTrue(VersionComparator.isPrerelease("5.7-beta1"));
        assertTrue(VersionComparator.isPrerelease("6.2.0-M1"));
        // Every qualifier class named in the stable-selection contract.
        assertTrue(VersionComparator.isPrerelease("1.0.0-alpha"));
        assertTrue(VersionComparator.isPrerelease("2.0.0-beta2"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-M2"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-m1"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-rc1"));
        assertTrue(VersionComparator.isPrerelease("1.0.0.CR2"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-CR"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-SNAPSHOT"));
        assertTrue(VersionComparator.isPrerelease("1.0.0snapshot"));
        assertTrue(VersionComparator.isPrerelease("M1"));
        // Legacy single-letter aliases only when followed by a digit.
        assertTrue(VersionComparator.isPrerelease("1.0.0-a1"));
        assertTrue(VersionComparator.isPrerelease("1.0.0-b2"));
    }

    @Test
    void doesNotRejectCommonStableVersionShapes() {
        assertFalse(VersionComparator.isPrerelease("5.4.0"));
        assertFalse(VersionComparator.isPrerelease("6.1.3"));
        assertFalse(VersionComparator.isPrerelease("3.0.0"));
        assertFalse(VersionComparator.isPrerelease("2.0.0.RELEASE"));
        assertFalse(VersionComparator.isPrerelease("1.0.0.Final"));
        assertFalse(VersionComparator.isPrerelease("1.0.0-ga"));
        assertFalse(VersionComparator.isPrerelease("1.0.0-sp1"));
        assertFalse(VersionComparator.isPrerelease("2024.1.0"));
        assertFalse(VersionComparator.isPrerelease("v2.1.0"));
        // Tokens embedded in ordinary words must not match.
        assertFalse(VersionComparator.isPrerelease("1.0.0-maven"));
        assertFalse(VersionComparator.isPrerelease("2.0-build1"));
        assertFalse(VersionComparator.isPrerelease("1.0.0-secure"));
        assertFalse(VersionComparator.isPrerelease(null));
    }
}

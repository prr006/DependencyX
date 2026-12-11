package com.dependencyx.backend.util;

import org.apache.maven.artifact.versioning.ComparableVersion;

import java.util.List;
import java.util.Locale;

/**
 * Version ordering backed by Maven's own {@link ComparableVersion}.
 *
 * <p>Using the same implementation as Maven avoids subtle disagreements around
 * qualifiers, padding zeroes, snapshots and release suffixes. A leading {@code v}
 * is accepted as a convenience because many public artifacts publish tags such as
 * {@code v2.1.0} even though Maven coordinates normally omit it.</p>
 */
public final class VersionComparator {

    private VersionComparator() {
    }

    public static int compare(String v1, String v2) {
        return new ComparableVersion(normalize(v1)).compareTo(new ComparableVersion(normalize(v2)));
    }

    /** @return true when {@code candidate} is strictly newer than {@code reference}. */
    public static boolean isNewer(String candidate, String reference) {
        return compare(candidate, reference) > 0;
    }

    /** @return the greatest version from the list, or {@code null} for an empty list. */
    public static String max(List<String> versions) {
        String best = null;
        if (versions == null) {
            return null;
        }
        for (String version : versions) {
            if (version == null || version.isBlank()) {
                continue;
            }
            if (best == null || isNewer(version, best)) {
                best = version;
            }
        }
        return best;
    }

    public static boolean isSnapshot(String version) {
        if (version == null) {
            return false;
        }
        String normalized = version.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("snapshot")
                || normalized.endsWith("-snapshot")
                || normalized.endsWith(".snapshot")
                || normalized.contains("-snapshot-");
    }

    private static String normalize(String version) {
        if (version == null) {
            return "";
        }
        String normalized = version.trim();
        if (normalized.length() > 1
                && (normalized.charAt(0) == 'v' || normalized.charAt(0) == 'V')
                && Character.isDigit(normalized.charAt(1))) {
            return normalized.substring(1);
        }
        return normalized;
    }
}

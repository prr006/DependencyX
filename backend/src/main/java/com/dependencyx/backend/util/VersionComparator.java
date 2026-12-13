package com.dependencyx.backend.util;

import org.apache.maven.artifact.versioning.ComparableVersion;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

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

    /**
     * Qualifier-position match for prerelease markers: alpha, beta, milestone
     * ({@code m} / {@code M1}), RC, CR and SNAPSHOT. A token only counts when it
     * starts at a qualifier boundary — the start of the version, directly after
     * a digit, or after {@code -}, {@code .} or {@code _} — and ends at one too,
     * so words embedded in a version ({@code maven}, {@code build1},
     * {@code secure}) never match.
     */
    private static final Pattern PRERELEASE_QUALIFIER = Pattern.compile(
            "(?:^|(?<=[0-9])|[-._])"
                    + "(?:alpha|beta|milestone|rc|cr|snapshot|[abm][0-9]*)"
                    + "(?=[.-]|$|[0-9])",
            Pattern.CASE_INSENSITIVE);

    /**
     * True when {@code version} carries a prerelease qualifier — alpha, beta,
     * milestone ({@code M1}), RC, CR or SNAPSHOT — in qualifier position.
     *
     * <p>The check is deliberately conservative so stable version shapes are
     * never rejected: {@code 5.4.0}, {@code 2.0.0.RELEASE}, {@code 1.0.0.Final},
     * {@code 1.0.0-sp1}, {@code 1.0.0-ga} and {@code 2024.1.0} all stay stable.
     * Single-letter Maven aliases ({@code a} for alpha, {@code b} for beta,
     * {@code m} for milestone) only count when followed by a digit, which keeps
     * versions such as {@code 1.0.0-maven} or {@code 2.0-build1} stable.</p>
     */
    public static boolean isPrerelease(String version) {
        if (version == null) {
            return false;
        }
        return PRERELEASE_QUALIFIER.matcher(normalize(version)).find();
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

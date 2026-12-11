package com.dependencyx.backend.util;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * A pragmatic, Maven-aware version comparator.
 *
 * <p>This is a simplified model of Maven's {@code ComparableVersion} semantics and is
 * sufficient for the freshness checks DependencyX performs. It handles the cases that
 * matter for "outdated" detection:</p>
 * <ul>
 *   <li>dot-separated segments compared numerically/lexically ({@code 1.0 < 1.1 < 1.0.1});</li>
 *   <li>dash qualifiers such as {@code alpha}, {@code beta}, {@code rc}, {@code snapshot};</li>
 *   <li>numeric parts rank above string qualifiers ({@code 1.0 > 1.0-rc1});</li>
 *   <li>a release ranks above its pre-release ({@code 1.0 > 1.0-SNAPSHOT});</li>
 *   <li>trailing zeros are equivalent ({@code 1.0 == 1.0.0});</li>
 *   <li>an optional leading {@code v} is ignored.</li>
 * </ul>
 */
public final class VersionComparator {

    private VersionComparator() {
    }

    /** Canonical qualifier ordering (index = rank). */
    private static final String[] QUALIFIERS = {
            "alpha", "beta", "milestone", "rc", "snapshot", "", "ga", "final", "sp"
    };

    private static final int UNKNOWN_RANK = 50;

    public static int compare(String v1, String v2) {
        return compareParsed(normalize(v1), normalize(v2));
    }

    /** @return true when {@code candidate} is strictly newer than {@code reference}. */
    public static boolean isNewer(String candidate, String reference) {
        return compare(candidate, reference) > 0;
    }

    /** @return the lexicographically-/semantically-greatest version from the list. */
    public static String max(List<String> versions) {
        String best = null;
        for (String v : versions) {
            if (v == null || v.isBlank()) {
                continue;
            }
            if (best == null || isNewer(v, best)) {
                best = v;
            }
        }
        return best;
    }

    public static boolean isSnapshot(String version) {
        if (version == null) {
            return false;
        }
        String v = version.toLowerCase();
        return v.endsWith("-snapshot") || v.equals("snapshot") || v.contains("-snapshot-");
    }

    private static String normalize(String v) {
        if (v == null) {
            return "";
        }
        v = v.trim();
        if (v.toLowerCase().startsWith("v")) {
            v = v.substring(1);
        }
        return v;
    }

    private static int compareParsed(String a, String b) {
        List<String> ta = splitDots(a);
        List<String> tb = splitDots(b);
        int n = Math.max(ta.size(), tb.size());
        for (int i = 0; i < n; i++) {
            String x = i < ta.size() ? ta.get(i) : null;
            String y = i < tb.size() ? tb.get(i) : null;
            // Missing dot-segments compare as "0" so 1.0 == 1.0.0, but 1.0 < 1.0.1
            if (x == null) {
                x = "0";
            }
            if (y == null) {
                y = "0";
            }
            int c = compareToken(x, y);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    private static List<String> splitDots(String s) {
        List<String> r = new ArrayList<>();
        if (s.isEmpty()) {
            r.add("0");
            return r;
        }
        for (String p : s.split("\\.")) {
            r.add(p);
        }
        return r;
    }

    private static int compareToken(String x, String y) {
        List<String> px = splitDash(x);
        List<String> py = splitDash(y);
        int n = Math.max(px.size(), py.size());
        for (int i = 0; i < n; i++) {
            String a = i < px.size() ? px.get(i) : null;
            String b = i < py.size() ? py.get(i) : null;
            int c = comparePart(a, b);
            if (c != 0) {
                return c;
            }
        }
        return 0;
    }

    private static List<String> splitDash(String s) {
        List<String> r = new ArrayList<>();
        if (s.isEmpty()) {
            r.add("0");
            return r;
        }
        for (String p : s.split("-")) {
            if (!p.isEmpty()) {
                r.add(p);
            }
        }
        if (r.isEmpty()) {
            r.add("0");
        }
        return r;
    }

    private static int comparePart(String a, String b) {
        boolean an = isNumeric(a);
        boolean bn = isNumeric(b);
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            // missing on the left; an extra part on the right is newer only when numeric
            return bn ? -1 : 1;
        }
        if (b == null) {
            return an ? 1 : -1;
        }
        if (an && bn) {
            return new BigInteger(a).compareTo(new BigInteger(b));
        }
        if (an) {
            return 1; // numbers rank above qualifiers
        }
        if (bn) {
            return -1;
        }
        return compareQualifiers(a, b);
    }

    private static int compareQualifiers(String a, String b) {
        int ra = rankOf(a);
        int rb = rankOf(b);
        if (ra != rb) {
            return Integer.compare(ra, rb);
        }
        if (ra == UNKNOWN_RANK) {
            return a.compareToIgnoreCase(b);
        }
        return 0;
    }

    private static int rankOf(String q) {
        for (int i = 0; i < QUALIFIERS.length; i++) {
            if (QUALIFIERS[i].equalsIgnoreCase(q)) {
                return i;
            }
        }
        return UNKNOWN_RANK;
    }

    private static boolean isNumeric(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }
}

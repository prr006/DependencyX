package com.dependencyx.backend.service;

import com.dependencyx.backend.model.Project;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Deterministic unit tests for the timestamp ordering guarantee used by
 * {@link ProjectService#refreshProject}.
 *
 * <p>PostgreSQL persists {@code timestamp(6)} — microseconds. The previous
 * {@code plusNanos(1)} scheme produced values that collapsed onto the same
 * stored microsecond (ties, sub-microsecond differences, clock rollback), so
 * "refresh advances updatedAt" was not guaranteed at persisted precision.
 * {@link Project#advanceTimestamp} is the single ordering authority; these
 * tests pin every precision edge case without touching the wall clock.</p>
 */
class ProjectServiceTest {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void keepsASteadyClockAdvanceUnchanged() {
        Instant later = BASE.plusMillis(250);
        assertEquals(later, Project.advanceTimestamp(BASE, later));
    }

    @Test
    void advancesWhenTheClockTiesThePreviousTimestamp() {
        assertEquals(BASE.plus(1, ChronoUnit.MICROS),
                Project.advanceTimestamp(BASE, BASE));
    }

    @Test
    void advancesWhenTheClockStepsBackwards() {
        Instant steppedBack = BASE.minusSeconds(5);
        assertEquals(BASE.plus(1, ChronoUnit.MICROS),
                Project.advanceTimestamp(BASE, steppedBack));
    }

    @Test
    void advancesWhenTheDifferenceIsBelowMicrosecondPrecision() {
        // now is 400ns later — strictly after in memory, but both values
        // collapse onto the same persisted microsecond, so it must advance.
        assertEquals(BASE.plus(1, ChronoUnit.MICROS),
                Project.advanceTimestamp(BASE, BASE.plusNanos(400)));
    }

    @Test
    void acceptsAnExactMicrosecondAdvance() {
        Instant oneMicrosLater = BASE.plus(1, ChronoUnit.MICROS);
        assertEquals(oneMicrosLater, Project.advanceTimestamp(BASE, oneMicrosLater));
    }

    @Test
    void roundsThePreviousValueUpWhenItHasSubMicrosecondParts() {
        // previous = BASE + 1.5µs: a rounding database stores it as BASE+2µs,
        // a truncating one as BASE+1µs — the result must beat both.
        Instant previous = BASE.plusNanos(1_500);
        assertEquals(BASE.plus(3, ChronoUnit.MICROS),
                Project.advanceTimestamp(previous, previous));
    }

    @Test
    void advancesFromSubMicrosecondPreviousWhenNowStaysInTheSameMicrosecond() {
        Instant previous = BASE.plusNanos(1_500);
        Instant now = BASE.plusNanos(999); // floors to BASE+0µs < ceil(previous)
        assertEquals(BASE.plus(3, ChronoUnit.MICROS),
                Project.advanceTimestamp(previous, now));
    }

    @Test
    void rollbackWithSubMicrosecondPreviousStillAdvances() {
        Instant previous = BASE.plusNanos(1_500);
        Instant rolledBack = BASE.minusNanos(500);
        assertEquals(BASE.plus(3, ChronoUnit.MICROS),
                Project.advanceTimestamp(previous, rolledBack));
    }

    @Test
    void allowsAnyTimestampWhenThereIsNoPreviousValue() {
        Instant now = Instant.parse("2026-01-01T11:00:00Z");
        assertEquals(now, Project.advanceTimestamp(null, now));
    }
}

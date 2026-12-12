package com.dependencyx.backend.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression tests for the refresh timestamp ordering guarantee.
 *
 * <p>The integration suite asserts that a refresh leaves a strictly later
 * {@code updatedAt} than the create response. That assertion used to depend on
 * wall-clock luck (a {@code Thread.sleep} band-aid), which is flaky whenever
 * the clock ties, steps back through an NTP correction, or is truncated by
 * column precision. {@link ProjectService#advanceTimestamp} now makes the
 * guarantee deterministic, and these tests pin its edge cases.</p>
 */
class ProjectServiceTest {

    private static final Instant BASE = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void keepsASteadyClockAdvanceUnchanged() {
        Instant later = BASE.plusMillis(250);
        assertEquals(later, ProjectService.advanceTimestamp(BASE, later));
    }

    @Test
    void advancesWhenTheClockTiesThePreviousTimestamp() {
        assertEquals(BASE.plusNanos(1), ProjectService.advanceTimestamp(BASE, BASE));
    }

    @Test
    void advancesWhenTheClockStepsBackwards() {
        Instant steppedBack = BASE.minusSeconds(5);
        assertEquals(BASE.plusNanos(1), ProjectService.advanceTimestamp(BASE, steppedBack));
    }

    @Test
    void allowsAnyTimestampWhenThereIsNoPreviousValue() {
        Instant now = Instant.parse("2026-01-01T11:00:00Z");
        assertEquals(now, ProjectService.advanceTimestamp(null, now));
    }
}

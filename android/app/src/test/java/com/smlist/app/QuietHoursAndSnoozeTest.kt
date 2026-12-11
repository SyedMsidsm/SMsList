package com.smlist.app

import com.smlist.app.domain.QuietHoursEvaluator
import com.smlist.app.domain.SnoozeCalculator
import com.smlist.app.domain.SnoozePlanResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class QuietHoursAndSnoozeTest {
    @Test
    fun quietHoursHandlesOvernightAndSameDayWindows() {
        // Overnight: 22:00 (1320) -> 07:00 (420)
        assertTrue(QuietHoursEvaluator.isInQuietHours(LocalTime.of(23, 30), true, 22 * 60, 7 * 60))
        assertTrue(QuietHoursEvaluator.isInQuietHours(LocalTime.of(6, 59), true, 22 * 60, 7 * 60))
        assertFalse(QuietHoursEvaluator.isInQuietHours(LocalTime.of(7, 0), true, 22 * 60, 7 * 60))
        assertFalse(QuietHoursEvaluator.isInQuietHours(LocalTime.of(15, 0), true, 22 * 60, 7 * 60))

        // Disabled -> never in quiet hours
        assertFalse(QuietHoursEvaluator.isInQuietHours(LocalTime.of(23, 30), false, 22 * 60, 7 * 60))

        // Same-day: 13:00 -> 15:00
        assertTrue(QuietHoursEvaluator.isInQuietHours(LocalTime.of(14, 0), true, 13 * 60, 15 * 60))
        assertFalse(QuietHoursEvaluator.isInQuietHours(LocalTime.of(15, 0), true, 13 * 60, 15 * 60))
    }

    @Test
    fun snoozePresetsAndCustomDurationWarnWhenPastDeadline() {
        val utc = ZoneId.of("UTC")
        val nowMs = LocalDateTime.of(2026, 12, 11, 17, 50).atZone(utc).toInstant().toEpochMilli()

        val fiveMin = SnoozeCalculator.byDuration(
            minutes = 5,
            nowEpochMs = nowMs,
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "18:00",
            zone = utc,
        ) as SnoozePlanResult.Valid
        assertEquals(nowMs + 5 * 60_000L, fiveMin.snoozedUntilEpochMs)
        assertFalse(fiveMin.isAfterDeadline)

        val thirtyMin = SnoozeCalculator.byDuration(
            minutes = 30,
            nowEpochMs = nowMs,
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "18:00",
            zone = utc,
        ) as SnoozePlanResult.Valid
        assertTrue("30m snooze at 17:50 must warn because deadline is 18:00", thirtyMin.isAfterDeadline)
    }

    @Test
    fun customSnoozeRejectsPastTimesAndNonPositiveDurations() {
        val utc = ZoneId.of("UTC")
        val nowMs = LocalDateTime.of(2026, 12, 11, 17, 50).atZone(utc).toInstant().toEpochMilli()

        val past = SnoozeCalculator.byCustomDateTime(
            targetLocalDateTime = LocalDateTime.of(2026, 12, 11, 17, 45),
            nowEpochMs = nowMs,
            deadlineLocalDate = null,
            deadlineLocalTime = null,
            zone = utc,
        )
        assertTrue(past is SnoozePlanResult.Invalid)

        val zeroMin = SnoozeCalculator.byDuration(0, nowMs, null, null, utc)
        assertTrue(zeroMin is SnoozePlanResult.Invalid)
    }
}

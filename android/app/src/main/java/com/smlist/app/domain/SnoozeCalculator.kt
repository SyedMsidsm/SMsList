package com.smlist.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

sealed interface SnoozePlanResult {
    data class Valid(
        val snoozedUntilEpochMs: Long,
        val isAfterDeadline: Boolean,
    ) : SnoozePlanResult

    data class Invalid(val message: String) : SnoozePlanResult
}

/**
 * Pure-Kotlin snooze planner:
 * - Preset durations (5, 10, 30, 60 min) and custom durations use elapsed offset from now.
 * - Custom date/time rejects the past.
 * - Never moves the task's deadline; reports a warning if snoozed past the deadline.
 */
object SnoozeCalculator {
    val PRESET_MINUTES = listOf(5, 10, 30, 60)

    fun byDuration(
        minutes: Int,
        nowEpochMs: Long,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): SnoozePlanResult {
        if (minutes <= 0) {
            return SnoozePlanResult.Invalid("Snooze duration must be at least 1 minute.")
        }
        val targetMs = nowEpochMs + minutes.toLong() * 60_000L
        return SnoozePlanResult.Valid(
            snoozedUntilEpochMs = targetMs,
            isAfterDeadline = isAfterDeadline(targetMs, deadlineLocalDate, deadlineLocalTime, zone),
        )
    }

    fun byCustomDateTime(
        targetLocalDateTime: LocalDateTime,
        nowEpochMs: Long,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): SnoozePlanResult {
        val targetMs = LocalWallClockResolver.resolveInstant(targetLocalDateTime, zone)
            .toInstant()
            .toEpochMilli()
        if (targetMs <= nowEpochMs) {
            return SnoozePlanResult.Invalid("Pick a future date and time to snooze.")
        }
        return SnoozePlanResult.Valid(
            snoozedUntilEpochMs = targetMs,
            isAfterDeadline = isAfterDeadline(targetMs, deadlineLocalDate, deadlineLocalTime, zone),
        )
    }

    private fun isAfterDeadline(
        snoozedUntilEpochMs: Long,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
        zone: ZoneId,
    ): Boolean {
        val dDate = deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return false
        val dTime = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: LocalTime.of(23, 59, 59)
        val deadlineMs = LocalWallClockResolver.resolveInstant(LocalDateTime.of(dDate, dTime), zone)
            .toInstant()
            .toEpochMilli()
        return snoozedUntilEpochMs > deadlineMs
    }

    fun formatSnoozedUntil(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val ldt = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDateTime()
        return TaskScheduleValidator.formatStart(ldt.toString()) ?: ldt.toString()
    }
}

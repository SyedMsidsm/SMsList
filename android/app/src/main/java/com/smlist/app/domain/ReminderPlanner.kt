package com.smlist.app.domain

import com.smlist.app.data.model.ReminderAnchorType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ReminderPlanResult {
    data class Planned(val triggerAtEpochMs: Long, val localTrigger: LocalDateTime) : ReminderPlanResult
    data class Invalid(val message: String) : ReminderPlanResult
}

/**
 * Pure-Kotlin reminder trigger planner:
 * - Validates referenced start or deadline exists.
 * - Uses local wall-clock resolution (DST-safe + timezone-aware) via LocalWallClockResolver.
 * - Date-only deadline anchors default to 9:00 AM local time (Decision D8).
 */
object ReminderPlanner {
    private val displayFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault())

    fun computeTrigger(
        anchorType: ReminderAnchorType,
        offsetMinutes: Int,
        customLocalDateTime: String?,
        startLocalDateTime: String?,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
        zone: ZoneId = ZoneId.systemDefault(),
        dateOnlyDefaultTime: LocalTime = LocalWallClockResolver.DEFAULT_DATE_ONLY_REMINDER_TIME,
    ): ReminderPlanResult {
        if (offsetMinutes < 0) {
            return ReminderPlanResult.Invalid("Advance minutes cannot be negative.")
        }

        val anchorLocal: LocalDateTime = when (anchorType) {
            ReminderAnchorType.START -> {
                val parsed = startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
                    ?: return ReminderPlanResult.Invalid("Set a start time before adding a start reminder.")
                parsed
            }
            ReminderAnchorType.DEADLINE -> {
                val dDate = deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: return ReminderPlanResult.Invalid("Set a deadline before adding a deadline reminder.")
                val dTime = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                    ?: dateOnlyDefaultTime
                LocalDateTime.of(dDate, dTime)
            }
            ReminderAnchorType.CUSTOM -> {
                val parsed = customLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
                    ?: return ReminderPlanResult.Invalid("Pick a custom date and time for this reminder.")
                parsed
            }
        }

        val triggerLocal = if (anchorType == ReminderAnchorType.CUSTOM) {
            anchorLocal
        } else {
            anchorLocal.minusMinutes(offsetMinutes.toLong())
        }

        val zoned = LocalWallClockResolver.resolveInstant(triggerLocal, zone)
        return ReminderPlanResult.Planned(
            triggerAtEpochMs = zoned.toInstant().toEpochMilli(),
            localTrigger = zoned.toLocalDateTime(),
        )
    }

    fun describeRule(
        anchorType: ReminderAnchorType,
        offsetMinutes: Int,
        customLocalDateTime: String?,
    ): String = when (anchorType) {
        ReminderAnchorType.START ->
            if (offsetMinutes == 0) "At start time" else "$offsetMinutes min before start"
        ReminderAnchorType.DEADLINE ->
            if (offsetMinutes == 0) "At deadline" else "$offsetMinutes min before deadline"
        ReminderAnchorType.CUSTOM -> {
            val formatted = customLocalDateTime
                ?.let { runCatching { LocalDateTime.parse(it).format(displayFmt) }.getOrNull() }
                ?: "Custom time"
            "Custom · $formatted"
        }
    }
}

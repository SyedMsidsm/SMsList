package com.smlist.app.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class ReschedulePreview(
    val newStartLocalDateTime: String?,
    val newDeadlineLocalDate: String,
    val newDeadlineLocalTime: String?,
)

/**
 * SPEC.md: "When moving a deadline with a scheduled start, preserve their offset
 * and show both resulting times before confirmation."
 */
object RescheduleCalculator {
    fun preview(
        originalStartLocalDateTime: String?,
        originalDeadlineLocalDate: String?,
        originalDeadlineLocalTime: String?,
        newDeadlineLocalDate: LocalDate,
        newDeadlineLocalTime: LocalTime?,
    ): ReschedulePreview {
        val origStart = originalStartLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        val origDeadlineDate = originalDeadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val origDeadlineTime = originalDeadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

        val newStart: LocalDateTime? = when {
            origStart == null -> null
            origDeadlineDate != null && origDeadlineTime != null && newDeadlineLocalTime != null -> {
                val origDeadline = LocalDateTime.of(origDeadlineDate, origDeadlineTime)
                val gap = Duration.between(origStart, origDeadline)
                LocalDateTime.of(newDeadlineLocalDate, newDeadlineLocalTime).minus(gap)
            }
            origDeadlineDate != null -> {
                val dayShift = ChronoUnit.DAYS.between(origDeadlineDate, newDeadlineLocalDate)
                origStart.plusDays(dayShift)
            }
            else -> LocalDateTime.of(newDeadlineLocalDate, origStart.toLocalTime())
        }

        return ReschedulePreview(
            newStartLocalDateTime = newStart?.toString(),
            newDeadlineLocalDate = newDeadlineLocalDate.toString(),
            newDeadlineLocalTime = newDeadlineLocalTime?.toString(),
        )
    }
}

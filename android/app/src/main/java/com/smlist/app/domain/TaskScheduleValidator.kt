package com.smlist.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val message: String) : ValidationResult
}

object TaskScheduleValidator {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.getDefault())

    fun validate(
        title: String,
        estimatedMinutes: Int?,
        startLocalDateTime: String?,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
    ): ValidationResult {
        if (title.isBlank()) {
            return ValidationResult.Invalid("Enter a task title.")
        }
        if (estimatedMinutes != null && estimatedMinutes <= 0) {
            return ValidationResult.Invalid("Estimated duration must be greater than 0 minutes.")
        }
        if (deadlineLocalTime != null && deadlineLocalDate == null) {
            return ValidationResult.Invalid("Pick a deadline date before setting a deadline time.")
        }

        val start = startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        if (startLocalDateTime != null && start == null) {
            return ValidationResult.Invalid("Start time format is invalid.")
        }

        val deadlineDate = deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (deadlineLocalDate != null && deadlineDate == null) {
            return ValidationResult.Invalid("Deadline date format is invalid.")
        }

        val deadlineTime = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (deadlineLocalTime != null && deadlineTime == null) {
            return ValidationResult.Invalid("Deadline time format is invalid.")
        }

        if (start != null && deadlineDate != null) {
            if (deadlineTime != null) {
                val deadlineDateTime = LocalDateTime.of(deadlineDate, deadlineTime)
                if (!deadlineDateTime.isAfter(start)) {
                    return ValidationResult.Invalid(
                        "Deadline must be after the start time. Move the deadline later or adjust the start time.",
                    )
                }
            } else if (deadlineDate.isBefore(start.toLocalDate())) {
                return ValidationResult.Invalid(
                    "Deadline date cannot be before the start date. Pick the same day or a later date.",
                )
            }
        }

        return ValidationResult.Valid
    }

    fun formatStart(startLocalDateTime: String?): String? {
        if (startLocalDateTime == null) return null
        return runCatching { LocalDateTime.parse(startLocalDateTime).format(dateTimeFormatter) }.getOrNull()
    }

    fun formatDeadline(deadlineLocalDate: String?, deadlineLocalTime: String?): String? {
        if (deadlineLocalDate == null) return null
        val date = runCatching { LocalDate.parse(deadlineLocalDate) }.getOrNull() ?: return null
        val time = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        return if (time != null) {
            LocalDateTime.of(date, time).format(dateTimeFormatter)
        } else {
            date.format(dateFormatter)
        }
    }

    fun formatEstimate(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val hours = minutes / 60
        val rem = minutes % 60
        return when {
            hours == 0 -> "$rem min"
            rem == 0 -> "${hours}h"
            else -> "${hours}h ${rem}m"
        }
    }

    fun formatTime(time: LocalTime): String = time.format(timeFormatter)
}

package com.smlist.app.domain

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure-Kotlin quiet-hours evaluator supporting both same-day windows (e.g. 13:00–15:00)
 * and overnight wrap-around windows (e.g. 22:00–07:00).
 */
object QuietHoursEvaluator {
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun isInQuietHours(
        now: LocalTime,
        enabled: Boolean,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
    ): Boolean {
        if (!enabled) return false
        val start = startMinutesOfDay.coerceIn(0, 1439)
        val end = endMinutesOfDay.coerceIn(0, 1439)
        if (start == end) return false // empty window
        val current = now.hour * 60 + now.minute
        return if (start < end) {
            current in start until end
        } else {
            // Overnight window: e.g., 22:00 (1320) -> 07:00 (420)
            current >= start || current < end
        }
    }

    fun formatMinutesOfDay(minutesOfDay: Int): String {
        val clamped = minutesOfDay.coerceIn(0, 1439)
        return LocalTime.of(clamped / 60, clamped % 60).format(timeFmt)
    }
}

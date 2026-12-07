package com.smlist.app.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class PlannedWorkItem(
    val id: String,
    val title: String,
    val startLocalDateTime: String?,
    val deadlineLocalDate: String?,
    val deadlineLocalTime: String?,
    val estimatedMinutes: Int?,
)

/**
 * SPEC.md: "Warn about overlapping planned work and estimates that cannot fit before a deadline.
 * Do not automatically move tasks."
 */
object ConflictDetector {
    fun checkEstimateFit(
        title: String,
        startLocalDateTime: String?,
        deadlineLocalDate: String?,
        deadlineLocalTime: String?,
        estimatedMinutes: Int?,
    ): String? {
        if (estimatedMinutes == null || estimatedMinutes <= 0) return null
        val start = startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() } ?: return null
        val dDate = deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val dTime = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: LocalTime.of(23, 59)
        val deadline = LocalDateTime.of(dDate, dTime)
        val availableMinutes = Duration.between(start, deadline).toMinutes()
        if (availableMinutes in 0 until estimatedMinutes.toLong()) {
            val label = if (title.isBlank()) "This task" else "\"$title\""
            return "$label needs $estimatedMinutes min, which does not fit in the $availableMinutes min window before its deadline."
        }
        return null
    }

    fun findConflicts(items: List<PlannedWorkItem>): List<String> {
        val warnings = mutableListOf<String>()

        // 1. Estimate fit warnings
        items.forEach { item ->
            checkEstimateFit(
                title = item.title,
                startLocalDateTime = item.startLocalDateTime,
                deadlineLocalDate = item.deadlineLocalDate,
                deadlineLocalTime = item.deadlineLocalTime,
                estimatedMinutes = item.estimatedMinutes,
            )?.let { warnings += it }
        }

        // 2. Overlapping planned work windows [start, end)
        val windows = items.mapNotNull { item ->
            val start = item.startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
                ?: return@mapNotNull null
            val end = computePlannedEnd(item, start) ?: return@mapNotNull null
            if (!end.isAfter(start)) return@mapNotNull null
            Triple(item, start, end)
        }.sortedBy { it.second }

        for (i in windows.indices) {
            val (itemA, _, endA) = windows[i]
            for (j in i + 1 until windows.size) {
                val (itemB, startB, _) = windows[j]
                if (startB.isBefore(endA)) {
                    warnings += "Overlap: \"${itemA.title}\" and \"${itemB.title}\" have overlapping planned times."
                } else {
                    break
                }
            }
        }

        return warnings
    }

    private fun computePlannedEnd(item: PlannedWorkItem, start: LocalDateTime): LocalDateTime? {
        val est = item.estimatedMinutes?.takeIf { it > 0 }
        if (est != null) return start.plusMinutes(est.toLong())
        val dDate = item.deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val dTime = item.deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (dDate != null && dTime != null) {
            return LocalDateTime.of(dDate, dTime)
        }
        return start.plusMinutes(30)
    }
}

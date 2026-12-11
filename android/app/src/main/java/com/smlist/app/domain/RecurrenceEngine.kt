package com.smlist.app.domain

import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.RepeatRuleType
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object RecurrenceEngine {
    private val endDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

    fun weekdayBit(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

    fun isWeekdaySelected(mask: Int, dayOfWeek: DayOfWeek): Boolean =
        (mask and weekdayBit(dayOfWeek)) != 0

    fun toggleWeekday(mask: Int, dayOfWeek: DayOfWeek): Int =
        mask xor weekdayBit(dayOfWeek)

    fun generateDates(
        anchorDate: LocalDate,
        series: RecurringSeriesEntity,
        throughDate: LocalDate,
    ): List<LocalDate> {
        val endDate = series.endDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val effectiveEnd = if (endDate != null && endDate.isBefore(throughDate)) endDate else throughDate
        if (effectiveEnd.isBefore(anchorDate)) return emptyList()

        val result = mutableListOf<LocalDate>()
        when (series.ruleType) {
            RepeatRuleType.DAILY -> {
                var d = anchorDate
                while (!d.isAfter(effectiveEnd)) {
                    result += d
                    d = d.plusDays(1)
                }
            }

            RepeatRuleType.WEEKDAYS -> {
                val mask = if (series.weekdaysMask == 0) weekdayBit(anchorDate.dayOfWeek) else series.weekdaysMask
                var d = anchorDate
                while (!d.isAfter(effectiveEnd)) {
                    if (isWeekdaySelected(mask, d.dayOfWeek)) {
                        result += d
                    }
                    d = d.plusDays(1)
                }
            }

            RepeatRuleType.WEEKLY -> {
                var d = anchorDate
                while (!d.isAfter(effectiveEnd)) {
                    result += d
                    d = d.plusWeeks(1)
                }
            }

            RepeatRuleType.MONTHLY -> {
                var monthOffset = 0L
                while (true) {
                    val candidate = anchorDate.plusMonths(monthOffset)
                    if (candidate.isAfter(effectiveEnd)) break
                    result += candidate
                    monthOffset++
                }
            }

            RepeatRuleType.EVERY_N_DAYS -> {
                val step = (series.intervalDays ?: 2).coerceAtLeast(1).toLong()
                var d = anchorDate
                while (!d.isAfter(effectiveEnd)) {
                    result += d
                    d = d.plusDays(step)
                }
            }
        }
        return result
    }

    /**
     * Generates missing occurrences for a recurring task up through [today] + [lookaheadDays],
     * skipping any date already present in [existingDateIsos] (whether open, completed, or deleted).
     */
    fun materializeMissingOccurrences(
        task: TaskEntity,
        series: RecurringSeriesEntity,
        existingDateIsos: Set<String>,
        today: LocalDate,
        nowEpochMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        lookaheadDays: Long = 30L,
    ): List<TaskOccurrenceEntity> {
        if (task.deletedAtEpochMs != null || task.completedAtEpochMs != null) return emptyList()

        val taskDeadlineDate = task.deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val taskDeadlineTime = task.deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val taskStart = task.startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        val createdDate = Instant.ofEpochMilli(task.createdAtEpochMs).atZone(zone).toLocalDate()

        val anchorDate = taskDeadlineDate ?: taskStart?.toLocalDate() ?: createdDate
        val throughDate = today.plusDays(lookaheadDays)
        val dates = generateDates(anchorDate, series, throughDate)

        // Compute start-to-deadline offset once so every occurrence keeps the same gap.
        val startDeadlineGap: Duration? = if (taskStart != null && taskDeadlineDate != null && taskDeadlineTime != null) {
            Duration.between(taskStart, LocalDateTime.of(taskDeadlineDate, taskDeadlineTime))
        } else {
            null
        }
        val startDayOffset: Long = if (taskStart != null && taskDeadlineDate != null) {
            ChronoUnit.DAYS.between(taskDeadlineDate, taskStart.toLocalDate())
        } else {
            0L
        }

        return dates.mapNotNull { occDate ->
            val iso = occDate.toString()
            if (iso in existingDateIsos) return@mapNotNull null

            val occDeadlineDate = iso
            val occDeadlineTime = task.deadlineLocalTime
            val occStart: String? = when {
                taskStart == null -> null
                startDeadlineGap != null && taskDeadlineTime != null ->
                    LocalDateTime.of(occDate, taskDeadlineTime).minus(startDeadlineGap).toString()
                else ->
                    LocalDateTime.of(occDate.plusDays(startDayOffset), taskStart.toLocalTime()).toString()
            }

            TaskOccurrenceEntity(
                taskId = task.id,
                seriesId = series.id,
                occurrenceDateIso = iso,
                startLocalDateTime = occStart,
                deadlineLocalDate = occDeadlineDate,
                deadlineLocalTime = occDeadlineTime,
                createdAtEpochMs = nowEpochMs,
                updatedAtEpochMs = nowEpochMs,
            )
        }
    }

    fun describeSeries(series: RecurringSeriesEntity): String {
        val base = when (series.ruleType) {
            RepeatRuleType.DAILY -> "Daily"
            RepeatRuleType.WEEKDAYS -> {
                val names = listOf(
                    DayOfWeek.MONDAY to "Mon",
                    DayOfWeek.TUESDAY to "Tue",
                    DayOfWeek.WEDNESDAY to "Wed",
                    DayOfWeek.THURSDAY to "Thu",
                    DayOfWeek.FRIDAY to "Fri",
                    DayOfWeek.SATURDAY to "Sat",
                    DayOfWeek.SUNDAY to "Sun",
                ).filter { (dow, _) -> isWeekdaySelected(series.weekdaysMask, dow) }
                    .map { it.second }
                if (names.isEmpty()) "Selected weekdays" else names.joinToString(", ")
            }
            RepeatRuleType.WEEKLY -> "Weekly"
            RepeatRuleType.MONTHLY -> "Monthly"
            RepeatRuleType.EVERY_N_DAYS -> "Every ${series.intervalDays ?: 2} days"
        }
        val endLabel = series.endDateIso
            ?.let { runCatching { LocalDate.parse(it).format(endDateFormatter) }.getOrNull() }
        return if (endLabel != null) "$base · until $endLabel" else base
    }
}

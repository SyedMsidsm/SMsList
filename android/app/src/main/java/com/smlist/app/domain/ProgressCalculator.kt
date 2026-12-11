package com.smlist.app.domain

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

data class CompletedEntry(
    val key: String,
    val taskId: String,
    val occurrenceId: String?,
    val title: String,
    val categoryId: String?,
    val isRecurring: Boolean,
    val completedAtEpochMs: Long,
    val completedDate: LocalDate,
)

data class WeeklyDayCount(
    val date: LocalDate,
    val shortLabel: String,
    val count: Int,
    val isToday: Boolean,
)

data class WeeklyProgressSummary(
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val days: List<WeeklyDayCount>,
    val weekTotal: Int,
    val completedHistory: List<CompletedEntry>,
)

/**
 * Pure-Kotlin completion history & weekly progress calculator (SPEC.md):
 * - Counts each occurrence strictly once on its actual completion date.
 * - Deduplicates single-task completion even if both TaskEntity and primary occurrence hold timestamps.
 * - Reopening/Undo removes the completion and corrects counts automatically.
 * - Never reports estimated duration as measured work time.
 */
object ProgressCalculator {
    private val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a", Locale.getDefault())

    fun compute(
        tasks: List<TaskEntity>,
        occurrences: List<TaskOccurrenceEntity>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): WeeklyProgressSummary {
        val liveTasks = tasks.filter { it.deletedAtEpochMs == null }
        val tasksById = liveTasks.associateBy { it.id }

        val entries = mutableListOf<CompletedEntry>()
        val countedSingleTaskIds = mutableSetOf<String>()

        // 1. Recurring occurrences: each completed occurrence counts once.
        occurrences
            .filter {
                it.seriesId != null &&
                    it.deletedAtEpochMs == null &&
                    it.completedAtEpochMs != null
            }
            .forEach { occ ->
                val task = tasksById[occ.taskId] ?: return@forEach
                val completedMs = occ.completedAtEpochMs ?: return@forEach
                val completedDate = Instant.ofEpochMilli(completedMs).atZone(zone).toLocalDate()
                entries += CompletedEntry(
                    key = "occ_${occ.id}",
                    taskId = task.id,
                    occurrenceId = occ.id,
                    title = task.title,
                    categoryId = task.categoryId,
                    isRecurring = true,
                    completedAtEpochMs = completedMs,
                    completedDate = completedDate,
                )
            }

        // 2. Non-recurring tasks: at most ONE entry per taskId.
        liveTasks
            .filter { it.seriesId == null && it.completedAtEpochMs != null }
            .forEach { task ->
                val completedMs = task.completedAtEpochMs ?: return@forEach
                if (countedSingleTaskIds.add(task.id)) {
                    val completedDate = Instant.ofEpochMilli(completedMs).atZone(zone).toLocalDate()
                    entries += CompletedEntry(
                        key = "task_${task.id}",
                        taskId = task.id,
                        occurrenceId = null,
                        title = task.title,
                        categoryId = task.categoryId,
                        isRecurring = false,
                        completedAtEpochMs = completedMs,
                        completedDate = completedDate,
                    )
                }
            }

        val sortedHistory = entries.sortedByDescending { it.completedAtEpochMs }
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val countsByDate = sortedHistory.groupingBy { it.completedDate }.eachCount()

        val days = (0L..6L).map { offset ->
            val date = weekStart.plusDays(offset)
            WeeklyDayCount(
                date = date,
                shortLabel = dayLabels[offset.toInt()],
                count = countsByDate[date] ?: 0,
                isToday = date == today,
            )
        }

        return WeeklyProgressSummary(
            weekStart = weekStart,
            weekEnd = weekEnd,
            days = days,
            weekTotal = days.sumOf { it.count },
            completedHistory = sortedHistory,
        )
    }

    fun formatCompletedAt(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDateTime().format(dateTimeFmt)
}

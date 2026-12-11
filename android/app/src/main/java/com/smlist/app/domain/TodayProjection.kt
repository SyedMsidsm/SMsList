package com.smlist.app.domain

import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import java.time.LocalDate
import java.time.LocalDateTime

data class OverdueSeriesGroup(
    val task: TaskEntity,
    val series: RecurringSeriesEntity,
    val missedOccurrences: List<TaskOccurrenceEntity>,
)

data class TodayFullView(
    val plan: TodayPlan,
    /** Maps taskId -> active today occurrenceId for recurring tasks so Done targets that exact occurrence. */
    val todayOccurrenceIdByTaskId: Map<String, String>,
    val overdueSeriesGroups: List<OverdueSeriesGroup>,
    val overdueSingleTasks: List<TaskEntity>,
)

object TodayProjection {
    fun build(
        tasks: List<TaskEntity>,
        seriesById: Map<String, RecurringSeriesEntity>,
        occurrences: List<TaskOccurrenceEntity>,
        now: LocalDateTime,
    ): TodayFullView {
        val today = now.toLocalDate()
        val todayIso = today.toString()

        val openOccurrencesByTask = occurrences
            .filter { it.deletedAtEpochMs == null && it.completedAtEpochMs == null }
            .groupBy { it.taskId }

        val projectedForOrderer = mutableListOf<TaskEntity>()
        val todayOccIdMap = mutableMapOf<String, String>()
        val overdueSeriesGroups = mutableListOf<OverdueSeriesGroup>()
        val overdueSingleTasks = mutableListOf<TaskEntity>()

        tasks.filter { it.deletedAtEpochMs == null && it.completedAtEpochMs == null }.forEach { task ->
            val series = task.seriesId?.let { seriesById[it] }
            if (series == null) {
                projectedForOrderer += task
                if (NextTaskOrderer.isOverdue(task, now)) {
                    overdueSingleTasks += task
                }
            } else {
                val taskOccs = openOccurrencesByTask[task.id].orEmpty().sortedBy { it.occurrenceDateIso }
                val missed = taskOccs.filter { it.occurrenceDateIso < todayIso }
                if (missed.isNotEmpty()) {
                    overdueSeriesGroups += OverdueSeriesGroup(
                        task = task,
                        series = series,
                        missedOccurrences = missed,
                    )
                }

                // Today's occurrence stays separate on Today (never merged into Overdue).
                val todayOcc = taskOccs.firstOrNull { it.occurrenceDateIso == todayIso }
                if (todayOcc != null) {
                    todayOccIdMap[task.id] = todayOcc.id
                    projectedForOrderer += task.copy(
                        startLocalDateTime = todayOcc.startLocalDateTime,
                        deadlineLocalDate = todayOcc.deadlineLocalDate,
                        deadlineLocalTime = todayOcc.deadlineLocalTime,
                    )
                }
            }
        }

        val plan = NextTaskOrderer.buildPlan(projectedForOrderer, now)
        return TodayFullView(
            plan = plan,
            todayOccurrenceIdByTaskId = todayOccIdMap,
            overdueSeriesGroups = overdueSeriesGroups,
            overdueSingleTasks = overdueSingleTasks,
        )
    }

    /** Returns all active items scheduled on [date] for the Calendar Day Agenda. */
    fun agendaForDate(
        date: LocalDate,
        tasks: List<TaskEntity>,
        occurrences: List<TaskOccurrenceEntity>,
    ): List<AgendaItem> {
        val dateIso = date.toString()
        val tasksById = tasks.filter { it.deletedAtEpochMs == null }.associateBy { it.id }
        val result = mutableListOf<AgendaItem>()

        // 1. Recurring occurrences scheduled on this date (seriesId != null avoids double-listing single tasks with reminder occurrences)
        occurrences
            .filter {
                it.seriesId != null &&
                    it.deletedAtEpochMs == null &&
                    it.completedAtEpochMs == null &&
                    (it.occurrenceDateIso == dateIso ||
                        it.deadlineLocalDate == dateIso ||
                        it.startLocalDateTime?.startsWith(dateIso) == true)
            }
            .forEach { occ ->
                val task = tasksById[occ.taskId] ?: return@forEach
                if (task.completedAtEpochMs != null) return@forEach
                result += AgendaItem(
                    key = "occ_${occ.id}",
                    task = task,
                    occurrenceId = occ.id,
                    startLocalDateTime = occ.startLocalDateTime,
                    deadlineLocalDate = occ.deadlineLocalDate,
                    deadlineLocalTime = occ.deadlineLocalTime,
                )
            }

        // 2. Non-recurring tasks scheduled on this date
        tasks
            .filter {
                it.deletedAtEpochMs == null &&
                    it.completedAtEpochMs == null &&
                    it.seriesId == null &&
                    (it.deadlineLocalDate == dateIso || it.startLocalDateTime?.startsWith(dateIso) == true)
            }
            .forEach { task ->
                result += AgendaItem(
                    key = "task_${task.id}",
                    task = task,
                    occurrenceId = null,
                    startLocalDateTime = task.startLocalDateTime,
                    deadlineLocalDate = task.deadlineLocalDate,
                    deadlineLocalTime = task.deadlineLocalTime,
                )
            }

        return result.sortedWith(
            compareBy(
                { it.startLocalDateTime ?: it.deadlineLocalTime ?: "99:99" },
                { it.task.createdAtEpochMs },
            ),
        )
    }

    /** Returns dates in [month] that have at least one active scheduled task or occurrence. */
    fun scheduledDatesInMonth(
        year: Int,
        month: Int,
        tasks: List<TaskEntity>,
        occurrences: List<TaskOccurrenceEntity>,
    ): Map<LocalDate, Int> {
        val counts = mutableMapOf<LocalDate, Int>()
        val prefix = "%04d-%02d-".format(year, month)
        val activeTaskIds = tasks.filter { it.deletedAtEpochMs == null && it.completedAtEpochMs == null }
            .map { it.id }.toSet()

        occurrences
            .filter {
                it.seriesId != null &&
                    it.deletedAtEpochMs == null &&
                    it.completedAtEpochMs == null &&
                    it.taskId in activeTaskIds
            }
            .forEach { occ ->
                val iso = occ.deadlineLocalDate ?: occ.occurrenceDateIso
                if (iso.startsWith(prefix)) {
                    runCatching { LocalDate.parse(iso) }.getOrNull()?.let { d ->
                        counts[d] = (counts[d] ?: 0) + 1
                    }
                }
            }

        tasks
            .filter { it.deletedAtEpochMs == null && it.completedAtEpochMs == null && it.seriesId == null }
            .forEach { task ->
                val iso = task.deadlineLocalDate ?: task.startLocalDateTime?.take(10)
                if (iso != null && iso.startsWith(prefix)) {
                    runCatching { LocalDate.parse(iso) }.getOrNull()?.let { d ->
                        counts[d] = (counts[d] ?: 0) + 1
                    }
                }
            }

        return counts
    }
}

data class AgendaItem(
    val key: String,
    val task: TaskEntity,
    val occurrenceId: String?,
    val startLocalDateTime: String?,
    val deadlineLocalDate: String?,
    val deadlineLocalTime: String?,
)

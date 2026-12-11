package com.smlist.app.domain

import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import java.time.LocalDateTime

enum class WidgetSizeClass {
    COMPACT,
    WIDE,
    EXPANDED,
}

data class WidgetTaskItem(
    val taskId: String,
    val occurrenceId: String?,
    val title: String,
    val subtitle: String,
    val isOverdue: Boolean,
    val isPinned: Boolean,
    val isUpcoming: Boolean = false,
)

sealed interface WidgetSnapshot {
    data class Ready(
        val hero: WidgetTaskItem,
        val rest: List<WidgetTaskItem>,
        val totalReadyCount: Int,
        val upcomingCount: Int,
        val upcoming: List<WidgetTaskItem> = emptyList(),
    ) : WidgetSnapshot

    data class UpcomingOnly(
        val taskId: String,
        val title: String,
        val startsText: String,
        val upcomingCount: Int,
    ) : WidgetSnapshot

    data object Empty : WidgetSnapshot
}

/**
 * Pure-Kotlin widget state & adaptive-size calculator.
 * Uses TodayProjection + NextTaskOrderer so home-screen widgets always match Today.
 */
object WidgetSnapshotBuilder {
    fun resolveSizeClass(
        minWidthDp: Int,
        minHeightDp: Int,
        fallback: WidgetSizeClass,
    ): WidgetSizeClass {
        if (minWidthDp <= 0 || minHeightDp <= 0) return fallback
        return when {
            minHeightDp >= 210 -> WidgetSizeClass.EXPANDED
            minWidthDp >= 220 -> WidgetSizeClass.WIDE
            else -> WidgetSizeClass.COMPACT
        }
    }

    fun build(
        tasks: List<TaskEntity>,
        seriesById: Map<String, RecurringSeriesEntity>,
        occurrences: List<TaskOccurrenceEntity>,
        now: LocalDateTime,
    ): WidgetSnapshot {
        val full = TodayProjection.build(tasks, seriesById, occurrences, now)
        val plan = full.plan
        val heroOrdered = plan.recommended

        if (heroOrdered != null) {
            val heroItem = toItem(
                ordered = heroOrdered,
                occurrenceId = full.todayOccurrenceIdByTaskId[heroOrdered.task.id],
            )
            val restItems = plan.restReady.map { ordered ->
                toItem(
                    ordered = ordered,
                    occurrenceId = full.todayOccurrenceIdByTaskId[ordered.task.id],
                )
            }
            val upcomingItems = plan.upcoming.map { task ->
                val startsLabel = TaskScheduleValidator.formatStart(task.startLocalDateTime)
                    ?.let { "Upcoming · Starts $it" }
                    ?: "Upcoming · Starts later"
                WidgetTaskItem(
                    taskId = task.id,
                    occurrenceId = full.todayOccurrenceIdByTaskId[task.id],
                    title = task.title,
                    subtitle = startsLabel,
                    isOverdue = false,
                    isPinned = false,
                    isUpcoming = true,
                )
            }
            return WidgetSnapshot.Ready(
                hero = heroItem,
                rest = restItems,
                totalReadyCount = 1 + restItems.size,
                upcomingCount = plan.upcoming.size,
                upcoming = upcomingItems,
            )
        }

        val firstUpcoming = plan.upcoming.firstOrNull()
        if (firstUpcoming != null) {
            val startsLabel = TaskScheduleValidator.formatStart(firstUpcoming.startLocalDateTime)
                ?.let { "Starts $it" }
                ?: "Starts later"
            return WidgetSnapshot.UpcomingOnly(
                taskId = firstUpcoming.id,
                title = firstUpcoming.title,
                startsText = startsLabel,
                upcomingCount = plan.upcoming.size,
            )
        }

        return WidgetSnapshot.Empty
    }

    private fun toItem(ordered: OrderedTask, occurrenceId: String?): WidgetTaskItem {
        val task = ordered.task
        val parts = mutableListOf<String>()
        TaskScheduleValidator.formatDeadline(task.deadlineLocalDate, task.deadlineLocalTime)?.let {
            parts += "Due $it"
        }
        TaskScheduleValidator.formatEstimate(task.estimatedMinutes)?.let {
            parts += it
        }
        val subtitle = if (parts.isNotEmpty()) parts.joinToString(" · ") else ordered.reason
        return WidgetTaskItem(
            taskId = task.id,
            occurrenceId = occurrenceId,
            title = task.title,
            subtitle = subtitle,
            isOverdue = ordered.isOverdue,
            isPinned = task.isPinned,
        )
    }
}

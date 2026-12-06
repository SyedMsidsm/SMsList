package com.smlist.app.domain

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class OrderedTask(
    val task: TaskEntity,
    val reason: String,
    val isOverdue: Boolean,
    val isImminent: Boolean,
)

data class TodayPlan(
    val recommended: OrderedTask?,
    val restReady: List<OrderedTask>,
    val upcoming: List<TaskEntity>,
)

/**
 * Pure-Kotlin implementation of SPEC.md "Next-task ordering":
 * 1. Eligible = unfinished, not deleted, and no start time or start time <= now.
 * 2. Eligible manually pinned task comes first.
 * 3. Upcoming (not overdue) deadlines whose latest sensible start (deadline - estimate,
 *    or deadline alone if estimate is unknown) is within 1 hour come next,
 *    sorted by earliest latest-start, then importance.
 * 4. Rest sorted by importance, overdue status, earliest deadline (undated last),
 *    then oldest creation time.
 */
object NextTaskOrderer {
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

    fun buildPlan(tasks: List<TaskEntity>, now: LocalDateTime): TodayPlan {
        val active = tasks.filter { it.completedAtEpochMs == null && it.deletedAtEpochMs == null }
        val (upcoming, eligible) = active.partition { isFutureStart(it, now) }

        val sortedUpcoming = upcoming.sortedWith(
            compareBy<TaskEntity>(
                { parseStart(it) ?: LocalDateTime.MAX },
                { it.createdAtEpochMs },
            ),
        )

        val evaluated = eligible.map { task ->
            val deadline = effectiveDeadline(task)
            val overdue = isOverdue(task, now)
            val latestStart = computeLatestStart(task, deadline)
            val imminent = !overdue && latestStart != null && !latestStart.isAfter(now.plusHours(1))
            EvaluatedTask(
                task = task,
                effectiveDeadline = deadline,
                latestStart = latestStart,
                isOverdue = overdue,
                isImminent = imminent,
            )
        }

        val sortedEligible = evaluated.sortedWith(
            Comparator { a, b ->
                val tierA = tierOf(a)
                val tierB = tierOf(b)
                if (tierA != tierB) return@Comparator tierA.compareTo(tierB)

                when (tierA) {
                    0 -> a.task.createdAtEpochMs.compareTo(b.task.createdAtEpochMs)
                    1 -> compareImminent(a, b)
                    else -> compareRest(a, b)
                }
            },
        )

        val ordered = sortedEligible.map { eval ->
            OrderedTask(
                task = eval.task,
                reason = buildReason(eval, now),
                isOverdue = eval.isOverdue,
                isImminent = eval.isImminent,
            )
        }

        return TodayPlan(
            recommended = ordered.firstOrNull(),
            restReady = ordered.drop(1),
            upcoming = sortedUpcoming,
        )
    }

    fun isFutureStart(task: TaskEntity, now: LocalDateTime): Boolean {
        val start = parseStart(task) ?: return false
        return start.isAfter(now)
    }

    fun isOverdue(task: TaskEntity, now: LocalDateTime): Boolean {
        val date = task.deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return false
        val time = task.deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        return if (time == null) {
            // Date-only deadline becomes overdue only after that local calendar day ends.
            now.toLocalDate().isAfter(date)
        } else {
            now.isAfter(LocalDateTime.of(date, time))
        }
    }

    fun effectiveDeadline(task: TaskEntity): LocalDateTime? {
        val date = task.deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val time = task.deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        return if (time != null) {
            LocalDateTime.of(date, time)
        } else {
            date.atTime(23, 59, 59)
        }
    }

    private fun parseStart(task: TaskEntity): LocalDateTime? =
        task.startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    private fun computeLatestStart(task: TaskEntity, deadline: LocalDateTime?): LocalDateTime? {
        if (deadline == null) return null
        val est = task.estimatedMinutes?.takeIf { it > 0 }
        return if (est != null) deadline.minusMinutes(est.toLong()) else deadline
    }

    private fun tierOf(eval: EvaluatedTask): Int = when {
        eval.task.isPinned -> 0
        eval.isImminent -> 1
        else -> 2
    }

    private fun importanceRank(importance: Importance): Int = when (importance) {
        Importance.HIGH -> 0
        Importance.MEDIUM -> 1
        Importance.LOW -> 2
    }

    private fun compareImminent(a: EvaluatedTask, b: EvaluatedTask): Int {
        val lsCmp = (a.latestStart ?: LocalDateTime.MAX).compareTo(b.latestStart ?: LocalDateTime.MAX)
        if (lsCmp != 0) return lsCmp
        val impCmp = importanceRank(a.task.importance).compareTo(importanceRank(b.task.importance))
        if (impCmp != 0) return impCmp
        val dlCmp = (a.effectiveDeadline ?: LocalDateTime.MAX).compareTo(b.effectiveDeadline ?: LocalDateTime.MAX)
        if (dlCmp != 0) return dlCmp
        return a.task.createdAtEpochMs.compareTo(b.task.createdAtEpochMs)
    }

    private fun compareRest(a: EvaluatedTask, b: EvaluatedTask): Int {
        val impCmp = importanceRank(a.task.importance).compareTo(importanceRank(b.task.importance))
        if (impCmp != 0) return impCmp
        val overdueCmp = b.isOverdue.compareTo(a.isOverdue) // true before false
        if (overdueCmp != 0) return overdueCmp
        val dlCmp = compareNullableDateTime(a.effectiveDeadline, b.effectiveDeadline)
        if (dlCmp != 0) return dlCmp
        return a.task.createdAtEpochMs.compareTo(b.task.createdAtEpochMs)
    }

    private fun compareNullableDateTime(a: LocalDateTime?, b: LocalDateTime?): Int = when {
        a == null && b == null -> 0
        a == null -> 1 // undated last
        b == null -> -1
        else -> a.compareTo(b)
    }

    private fun buildReason(eval: EvaluatedTask, now: LocalDateTime): String {
        val task = eval.task
        val dueLabel = formatShortDeadline(task, now)
        val estLabel = TaskScheduleValidator.formatEstimate(task.estimatedMinutes)

        if (task.isPinned) {
            return if (dueLabel != null) {
                "Pinned to do first · due $dueLabel."
            } else {
                "Pinned to do first."
            }
        }

        if (eval.isImminent && dueLabel != null) {
            return when {
                estLabel != null && eval.latestStart != null && !eval.latestStart.isAfter(now) ->
                    "Needs $estLabel; due $dueLabel — start now."
                estLabel != null ->
                    "Needs $estLabel; due $dueLabel."
                else ->
                    "Due $dueLabel (within the hour)."
            }
        }

        val impName = when (task.importance) {
            Importance.HIGH -> "High importance"
            Importance.MEDIUM -> "Medium importance"
            Importance.LOW -> "Low importance"
        }

        return when {
            eval.isOverdue && dueLabel != null -> "$impName · overdue (due $dueLabel)."
            eval.isOverdue -> "$impName · overdue."
            dueLabel != null -> "$impName · due $dueLabel."
            else -> "$impName · oldest waiting task."
        }
    }

    private fun formatShortDeadline(task: TaskEntity, now: LocalDateTime): String? {
        val date = task.deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val time = task.deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        val isToday = date == now.toLocalDate()
        return when {
            time != null && isToday -> "at ${time.format(timeFormatter)}"
            time != null -> "${date.format(shortDateFormatter)}, ${time.format(timeFormatter)}"
            isToday -> "today"
            else -> date.format(shortDateFormatter)
        }
    }

    private data class EvaluatedTask(
        val task: TaskEntity,
        val effectiveDeadline: LocalDateTime?,
        val latestStart: LocalDateTime?,
        val isOverdue: Boolean,
        val isImminent: Boolean,
    )
}

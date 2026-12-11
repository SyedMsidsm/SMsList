package com.smlist.app

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.domain.NextTaskOrderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NextTaskOrdererTest {
    private val now = LocalDateTime.of(2026, 12, 6, 10, 0)

    private fun task(
        id: String,
        title: String = id,
        importance: Importance = Importance.MEDIUM,
        estimate: Int? = null,
        start: String? = null,
        dueDate: String? = null,
        dueTime: String? = null,
        pinned: Boolean = false,
        createdAt: Long = 1000L,
        completedAt: Long? = null,
    ) = TaskEntity(
        id = id,
        title = title,
        importance = importance,
        estimatedMinutes = estimate,
        startLocalDateTime = start,
        deadlineLocalDate = dueDate,
        deadlineLocalTime = dueTime,
        isPinned = pinned,
        createdAtEpochMs = createdAt,
        updatedAtEpochMs = createdAt,
        completedAtEpochMs = completedAt,
    )

    @Test
    fun block3PhoneCheckScenario_imminentLowBeatsHighTomorrowAndOverdueMedium() {
        val highTomorrow = task(
            id = "high-tomorrow",
            importance = Importance.HIGH,
            dueDate = "2026-12-07",
            dueTime = "12:00",
            createdAt = 100,
        )
        val lowDue50mNeeds30m = task(
            id = "low-imminent",
            importance = Importance.LOW,
            estimate = 30,
            dueDate = "2026-12-06",
            dueTime = "10:50",
            createdAt = 200,
        )
        val overdueMedium = task(
            id = "overdue-med",
            importance = Importance.MEDIUM,
            dueDate = "2026-12-05",
            dueTime = "18:00",
            createdAt = 50,
        )

        val plan = NextTaskOrderer.buildPlan(listOf(highTomorrow, lowDue50mNeeds30m, overdueMedium), now)

        assertNotNull(plan.recommended)
        assertEquals("low-imminent", plan.recommended!!.task.id)
        assertTrue(plan.recommended!!.isImminent)
        assertTrue(plan.recommended!!.reason.contains("30 min"))
        assertEquals(listOf("high-tomorrow", "overdue-med"), plan.restReady.map { it.task.id })
    }

    @Test
    fun eligiblePinnedTaskMovesToTop_futureStartPinnedTaskDoesNot() {
        val urgent = task(
            id = "urgent",
            importance = Importance.HIGH,
            dueDate = "2026-12-06",
            dueTime = "10:30",
        )
        val pinnedReady = task(
            id = "pinned-ready",
            importance = Importance.LOW,
            pinned = true,
        )
        val plan1 = NextTaskOrderer.buildPlan(listOf(urgent, pinnedReady), now)
        assertEquals("pinned-ready", plan1.recommended!!.task.id)
        assertTrue(plan1.recommended!!.reason.contains("Pinned"))

        val pinnedFuture = task(
            id = "pinned-future",
            importance = Importance.HIGH,
            start = "2026-12-06T12:00",
            pinned = true,
        )
        val plan2 = NextTaskOrderer.buildPlan(listOf(urgent, pinnedFuture), now)
        assertEquals("urgent", plan2.recommended!!.task.id)
        assertEquals(listOf("pinned-future"), plan2.upcoming.map { it.id })
    }

    @Test
    fun unknownEstimateUsesDeadlineAloneForImminence() {
        val dueIn45mUnknownEst = task(
            id = "due-45m",
            importance = Importance.LOW,
            estimate = null,
            dueDate = "2026-12-06",
            dueTime = "10:45",
        )
        val dueIn75mUnknownEst = task(
            id = "due-75m",
            importance = Importance.HIGH,
            estimate = null,
            dueDate = "2026-12-06",
            dueTime = "11:15",
        )
        val plan = NextTaskOrderer.buildPlan(listOf(dueIn75mUnknownEst, dueIn45mUnknownEst), now)
        assertEquals("due-45m", plan.recommended!!.task.id)
        assertTrue(plan.recommended!!.isImminent)
    }

    @Test
    fun multipleImminentTasksSortByEarliestLatestStartThenImportance() {
        // latestStart = 10:15
        val lowEarlierLatestStart = task(
            id = "ls-1015",
            importance = Importance.LOW,
            estimate = 45,
            dueDate = "2026-12-06",
            dueTime = "11:00",
        )
        // latestStart = 10:30 (HIGH)
        val highLaterLatestStart = task(
            id = "ls-1030-high",
            importance = Importance.HIGH,
            estimate = 30,
            dueDate = "2026-12-06",
            dueTime = "11:00",
        )
        // latestStart = 10:30 (MEDIUM)
        val medSameLatestStart = task(
            id = "ls-1030-med",
            importance = Importance.MEDIUM,
            estimate = 30,
            dueDate = "2026-12-06",
            dueTime = "11:00",
        )

        val plan = NextTaskOrderer.buildPlan(
            listOf(medSameLatestStart, highLaterLatestStart, lowEarlierLatestStart),
            now,
        )
        val ids = listOf(plan.recommended!!.task.id) + plan.restReady.map { it.task.id }
        assertEquals(listOf("ls-1015", "ls-1030-high", "ls-1030-med"), ids)
    }

    @Test
    fun remainingTasksSortByImportanceOverdueDeadlineAndOldestCreated() {
        val oldLowOverdue = task(
            id = "low-overdue",
            importance = Importance.LOW,
            dueDate = "2026-12-01",
            createdAt = 10,
        )
        val highOverdue = task(
            id = "high-overdue",
            importance = Importance.HIGH,
            dueDate = "2026-12-05",
            createdAt = 500,
        )
        val highDueSoon = task(
            id = "high-soon",
            importance = Importance.HIGH,
            dueDate = "2026-12-08",
            createdAt = 600,
        )
        val highUndatedOld = task(
            id = "high-undated-old",
            importance = Importance.HIGH,
            createdAt = 100,
        )
        val highUndatedNew = task(
            id = "high-undated-new",
            importance = Importance.HIGH,
            createdAt = 200,
        )

        val plan = NextTaskOrderer.buildPlan(
            listOf(oldLowOverdue, highUndatedNew, highDueSoon, highUndatedOld, highOverdue),
            now,
        )
        val ids = listOf(plan.recommended!!.task.id) + plan.restReady.map { it.task.id }
        assertEquals(
            listOf("high-overdue", "high-soon", "high-undated-old", "high-undated-new", "low-overdue"),
            ids,
        )
    }

    @Test
    fun dateOnlyDeadlineBecomesOverdueOnlyAfterLocalDayEndsAndUndatedNeverOverdue() {
        val dueTodayDateOnly = task(id = "today", dueDate = "2026-12-06", dueTime = null)
        val dueYesterdayDateOnly = task(id = "yesterday", dueDate = "2026-12-05", dueTime = null)
        val undatedOld = task(id = "undated", createdAt = 1L)

        assertFalse(NextTaskOrderer.isOverdue(dueTodayDateOnly, now))
        assertTrue(NextTaskOrderer.isOverdue(dueYesterdayDateOnly, now))
        assertFalse(NextTaskOrderer.isOverdue(undatedOld, now))
    }

    @Test
    fun completedTasksAreExcludedFromTodayPlan() {
        val done = task(id = "done", importance = Importance.HIGH, completedAt = 999L)
        val open = task(id = "open", importance = Importance.LOW)
        val plan = NextTaskOrderer.buildPlan(listOf(done, open), now)
        assertEquals("open", plan.recommended!!.task.id)
        assertTrue(plan.restReady.isEmpty())
    }
}

package com.smlist.app

import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.domain.WidgetSizeClass
import com.smlist.app.domain.WidgetSnapshot
import com.smlist.app.domain.WidgetSnapshotBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class WidgetSnapshotBuilderTest {
    private val now = LocalDateTime.of(2026, 12, 11, 10, 0)

    @Test
    fun resolvesAdaptiveSizeClassFromLauncherBounds() {
        assertEquals(WidgetSizeClass.COMPACT, WidgetSnapshotBuilder.resolveSizeClass(150, 140, WidgetSizeClass.WIDE))
        assertEquals(WidgetSizeClass.WIDE, WidgetSnapshotBuilder.resolveSizeClass(280, 140, WidgetSizeClass.COMPACT))
        assertEquals(WidgetSizeClass.EXPANDED, WidgetSnapshotBuilder.resolveSizeClass(280, 260, WidgetSizeClass.COMPACT))
        assertEquals(WidgetSizeClass.WIDE, WidgetSnapshotBuilder.resolveSizeClass(0, 0, WidgetSizeClass.WIDE))
    }

    @Test
    fun producesReadyUpcomingOnlyAndEmptySnapshots() {
        assertEquals(
            WidgetSnapshot.Empty,
            WidgetSnapshotBuilder.build(emptyList(), emptyMap(), emptyList(), now),
        )

        val futureOnly = TaskEntity(
            id = "future-1",
            title = "Evening stretch",
            startLocalDateTime = "2026-12-11T19:00",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val upcoming = WidgetSnapshotBuilder.build(listOf(futureOnly), emptyMap(), emptyList(), now)
        assertTrue(upcoming is WidgetSnapshot.UpcomingOnly)
        assertEquals("Evening stretch", (upcoming as WidgetSnapshot.UpcomingOnly).title)

        val ready1 = TaskEntity(
            id = "r1",
            title = "Submit taxes",
            importance = Importance.HIGH,
            estimatedMinutes = 30,
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "10:45",
            createdAtEpochMs = 2L,
            updatedAtEpochMs = 2L,
        )
        val ready2 = TaskEntity(
            id = "r2",
            title = "Buy coffee",
            importance = Importance.LOW,
            createdAtEpochMs = 3L,
            updatedAtEpochMs = 3L,
        )
        val ready = WidgetSnapshotBuilder.build(listOf(futureOnly, ready2, ready1), emptyMap(), emptyList(), now)
        assertTrue(ready is WidgetSnapshot.Ready)
        val readySnap = ready as WidgetSnapshot.Ready
        assertEquals("r1", readySnap.hero.taskId)
        assertEquals(listOf("r2"), readySnap.rest.map { it.taskId })
        assertEquals(2, readySnap.totalReadyCount)
        assertEquals(1, readySnap.upcomingCount)
        assertEquals(listOf("future-1"), readySnap.upcoming.map { it.taskId })
        assertTrue(readySnap.upcoming.first().isUpcoming)
    }
}

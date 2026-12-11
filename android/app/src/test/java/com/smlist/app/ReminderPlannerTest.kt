package com.smlist.app

import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class ReminderPlannerTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun rejectsMissingAnchorForStartAndDeadlineReminders() {
        val noStart = ReminderPlanner.computeTrigger(
            anchorType = ReminderAnchorType.START,
            offsetMinutes = 10,
            customLocalDateTime = null,
            startLocalDateTime = null,
            deadlineLocalDate = "2026-12-12",
            deadlineLocalTime = "18:00",
            zone = utc,
        )
        assertTrue(noStart is ReminderPlanResult.Invalid)

        val noDeadline = ReminderPlanner.computeTrigger(
            anchorType = ReminderAnchorType.DEADLINE,
            offsetMinutes = 0,
            customLocalDateTime = null,
            startLocalDateTime = "2026-12-12T09:00",
            deadlineLocalDate = null,
            deadlineLocalTime = null,
            zone = utc,
        )
        assertTrue(noDeadline is ReminderPlanResult.Invalid)
    }

    @Test
    fun computesAdvanceBeforeDeadlineAndDateOnlyDefaultAt9Am() {
        val advance = ReminderPlanner.computeTrigger(
            anchorType = ReminderAnchorType.DEADLINE,
            offsetMinutes = 15,
            customLocalDateTime = null,
            startLocalDateTime = null,
            deadlineLocalDate = "2026-12-12",
            deadlineLocalTime = "18:00",
            zone = utc,
        ) as ReminderPlanResult.Planned
        assertEquals(LocalDateTime.of(2026, 12, 12, 17, 45), advance.localTrigger)

        // Decision D8: date-only deadline defaults to 9:00 AM local time.
        val dateOnly = ReminderPlanner.computeTrigger(
            anchorType = ReminderAnchorType.DEADLINE,
            offsetMinutes = 0,
            customLocalDateTime = null,
            startLocalDateTime = null,
            deadlineLocalDate = "2026-12-12",
            deadlineLocalTime = null,
            zone = utc,
        ) as ReminderPlanResult.Planned
        assertEquals(LocalTime.of(9, 0), dateOnly.localTrigger.toLocalTime())
    }

    @Test
    fun computesCustomReminderAndHandlesDstGap() {
        val ny = ZoneId.of("America/New_York")
        val dstGap = ReminderPlanner.computeTrigger(
            anchorType = ReminderAnchorType.CUSTOM,
            offsetMinutes = 0,
            customLocalDateTime = "2026-03-08T02:30",
            startLocalDateTime = null,
            deadlineLocalDate = null,
            deadlineLocalTime = null,
            zone = ny,
        ) as ReminderPlanResult.Planned
        assertEquals(LocalTime.of(3, 0), dstGap.localTrigger.toLocalTime())
    }
}

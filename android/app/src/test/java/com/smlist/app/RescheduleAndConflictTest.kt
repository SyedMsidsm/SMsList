package com.smlist.app

import com.smlist.app.domain.ConflictDetector
import com.smlist.app.domain.PlannedWorkItem
import com.smlist.app.domain.RescheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RescheduleAndConflictTest {
    @Test
    fun reschedulePreservesExactStartToDeadlineGapAndReturnsBothNewTimes() {
        // Original: Start Dec 6 14:00, Deadline Dec 6 16:30 (2h 30m gap).
        // Move deadline to Dec 9 11:00 -> New start must be Dec 9 08:30.
        val preview = RescheduleCalculator.preview(
            originalStartLocalDateTime = "2026-12-06T14:00",
            originalDeadlineLocalDate = "2026-12-06",
            originalDeadlineLocalTime = "16:30",
            newDeadlineLocalDate = LocalDate.of(2026, 12, 9),
            newDeadlineLocalTime = LocalTime.of(11, 0),
        )
        assertEquals("2026-12-09T08:30", preview.newStartLocalDateTime)
        assertEquals("2026-12-09", preview.newDeadlineLocalDate)
        assertEquals("11:00", preview.newDeadlineLocalTime)
    }

    @Test
    fun conflictDetectorWarnsWhenEstimateCannotFitBeforeDeadline() {
        val warning = ConflictDetector.checkEstimateFit(
            title = "Write report",
            startLocalDateTime = "2026-12-08T10:00",
            deadlineLocalDate = "2026-12-08",
            deadlineLocalTime = "10:30",
            estimatedMinutes = 60,
        )
        assertNotNull(warning)
        assertTrue(warning!!.contains("60 min"))

        val fits = ConflictDetector.checkEstimateFit(
            title = "Write report",
            startLocalDateTime = "2026-12-08T10:00",
            deadlineLocalDate = "2026-12-08",
            deadlineLocalTime = "11:00",
            estimatedMinutes = 60,
        )
        assertNull(fits)
    }

    @Test
    fun conflictDetectorWarnsOnOverlappingPlannedWork() {
        val items = listOf(
            PlannedWorkItem(
                id = "a",
                title = "Deep work",
                startLocalDateTime = "2026-12-08T09:00",
                deadlineLocalDate = "2026-12-08",
                deadlineLocalTime = "12:00",
                estimatedMinutes = 90,
            ),
            PlannedWorkItem(
                id = "b",
                title = "Call bank",
                startLocalDateTime = "2026-12-08T10:00",
                deadlineLocalDate = "2026-12-08",
                deadlineLocalTime = "11:00",
                estimatedMinutes = 30,
            ),
        )
        val warnings = ConflictDetector.findConflicts(items)
        assertEquals(1, warnings.size)
        assertTrue(warnings.first().contains("Deep work"))
        assertTrue(warnings.first().contains("Call bank"))
    }
}

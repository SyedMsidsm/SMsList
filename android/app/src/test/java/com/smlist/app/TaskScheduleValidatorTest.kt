package com.smlist.app

import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.domain.ValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskScheduleValidatorTest {
    @Test
    fun titleOnlyUndatedTaskIsValid() {
        val result = TaskScheduleValidator.validate(
            title = "Call dentist",
            estimatedMinutes = null,
            startLocalDateTime = null,
            deadlineLocalDate = null,
            deadlineLocalTime = null,
        )
        assertEquals(ValidationResult.Valid, result)
    }

    @Test
    fun blankTitleIsRejected() {
        val result = TaskScheduleValidator.validate(
            title = "   ",
            estimatedMinutes = null,
            startLocalDateTime = null,
            deadlineLocalDate = null,
            deadlineLocalTime = null,
        )
        assertTrue(result is ValidationResult.Invalid)
    }

    @Test
    fun deadlineBeforeOrEqualToStartIsRejected() {
        val before = TaskScheduleValidator.validate(
            title = "Submit form",
            estimatedMinutes = 30,
            startLocalDateTime = "2026-12-06T14:00",
            deadlineLocalDate = "2026-12-06",
            deadlineLocalTime = "13:30",
        )
        assertTrue("Deadline before start must be rejected", before is ValidationResult.Invalid)

        val equal = TaskScheduleValidator.validate(
            title = "Submit form",
            estimatedMinutes = 30,
            startLocalDateTime = "2026-12-06T14:00",
            deadlineLocalDate = "2026-12-06",
            deadlineLocalTime = "14:00",
        )
        assertTrue("Deadline equal to start must be rejected", equal is ValidationResult.Invalid)
    }

    @Test
    fun deadlineAfterStartIsValid() {
        val result = TaskScheduleValidator.validate(
            title = "Submit form",
            estimatedMinutes = 30,
            startLocalDateTime = "2026-12-06T14:00",
            deadlineLocalDate = "2026-12-06",
            deadlineLocalTime = "14:30",
        )
        assertEquals(ValidationResult.Valid, result)
    }

    @Test
    fun dateOnlyDeadlineRulesRespectStartDate() {
        val beforeDay = TaskScheduleValidator.validate(
            title = "Report",
            estimatedMinutes = null,
            startLocalDateTime = "2026-12-06T09:00",
            deadlineLocalDate = "2026-12-05",
            deadlineLocalTime = null,
        )
        assertTrue("Date-only deadline before start date must fail", beforeDay is ValidationResult.Invalid)

        val sameDay = TaskScheduleValidator.validate(
            title = "Report",
            estimatedMinutes = null,
            startLocalDateTime = "2026-12-06T09:00",
            deadlineLocalDate = "2026-12-06",
            deadlineLocalTime = null,
        )
        assertEquals(ValidationResult.Valid, sameDay)
    }

    @Test
    fun nonPositiveEstimateAndOrphanDeadlineTimeAreRejected() {
        val zeroEst = TaskScheduleValidator.validate(
            title = "Task",
            estimatedMinutes = 0,
            startLocalDateTime = null,
            deadlineLocalDate = null,
            deadlineLocalTime = null,
        )
        assertTrue(zeroEst is ValidationResult.Invalid)

        val orphanTime = TaskScheduleValidator.validate(
            title = "Task",
            estimatedMinutes = null,
            startLocalDateTime = null,
            deadlineLocalDate = null,
            deadlineLocalTime = "18:00",
        )
        assertTrue(orphanTime is ValidationResult.Invalid)
    }
}

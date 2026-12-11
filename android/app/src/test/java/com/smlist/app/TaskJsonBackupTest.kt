package com.smlist.app

import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.domain.BackupParseResult
import com.smlist.app.domain.BackupPayload
import com.smlist.app.domain.TaskJsonBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskJsonBackupTest {

    @Test
    fun exportAndParseRoundTripPreservesAllEntities() {
        val cat = CategoryEntity("cat-1", "Work", 100L, 110L)
        val series = RecurringSeriesEntity(
            id = "ser-1",
            ruleType = RepeatRuleType.WEEKDAYS,
            weekdaysMask = 0b0010101,
            intervalDays = null,
            endDateIso = "2027-01-31",
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 120L,
        )
        val task = TaskEntity(
            id = "task-1",
            title = "Prepare weekly deck",
            notes = "Link: https://example.com/slides",
            categoryId = cat.id,
            importance = Importance.HIGH,
            estimatedMinutes = 45,
            startLocalDateTime = "2026-12-12T09:00",
            deadlineLocalDate = "2026-12-12",
            deadlineLocalTime = "11:30",
            seriesId = series.id,
            isPinned = true,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 130L,
            completedAtEpochMs = null,
            deletedAtEpochMs = null,
        )
        val occ = TaskOccurrenceEntity(
            id = "occ-1",
            taskId = task.id,
            seriesId = series.id,
            occurrenceDateIso = "2026-12-12",
            startLocalDateTime = "2026-12-12T09:00",
            deadlineLocalDate = "2026-12-12",
            deadlineLocalTime = "11:30",
            completedAtEpochMs = null,
            deletedAtEpochMs = null,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 130L,
        )
        val rem = ReminderEntity(
            id = "rem-1",
            occurrenceId = occ.id,
            anchorType = ReminderAnchorType.DEADLINE,
            offsetMinutes = -15,
            customLocalDateTime = null,
            triggerAtEpochMs = 1_800_000_000_000L,
            snoozedUntilEpochMs = null,
            deliveryState = ReminderDeliveryState.PENDING,
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 130L,
        )

        val payload = BackupPayload(
            categories = listOf(cat),
            recurringSeries = listOf(series),
            tasks = listOf(task),
            occurrences = listOf(occ),
            reminders = listOf(rem),
        )

        val json = TaskJsonBackup.exportToJson(payload, exportedAtEpochMs = 999L)
        val parsed = TaskJsonBackup.parseFromJson(json)
        assertTrue("Expected Success but got $parsed", parsed is BackupParseResult.Success)
        val restored = (parsed as BackupParseResult.Success).payload
        assertEquals(payload, restored)
    }

    @Test
    fun exportOmitsSoftDeletedTasksAndTheirChildren() {
        val liveTask = TaskEntity("t-live", "Keep me", createdAtEpochMs = 1L, updatedAtEpochMs = 1L)
        val deletedTask = TaskEntity(
            id = "t-del",
            title = "Deleted pending undo",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
            deletedAtEpochMs = 2L,
        )
        val deletedOcc = TaskOccurrenceEntity(
            id = "occ-del",
            taskId = deletedTask.id,
            occurrenceDateIso = "2026-12-12",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
        )
        val deletedRem = ReminderEntity(
            id = "rem-del",
            occurrenceId = deletedOcc.id,
            anchorType = ReminderAnchorType.CUSTOM,
            triggerAtEpochMs = 5_000L,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
        )

        val json = TaskJsonBackup.exportToJson(
            BackupPayload(
                categories = emptyList(),
                recurringSeries = emptyList(),
                tasks = listOf(liveTask, deletedTask),
                occurrences = listOf(deletedOcc),
                reminders = listOf(deletedRem),
            ),
        )

        val restored = (TaskJsonBackup.parseFromJson(json) as BackupParseResult.Success).payload
        assertEquals(listOf("t-live"), restored.tasks.map { it.id })
        assertTrue(restored.occurrences.isEmpty())
        assertTrue(restored.reminders.isEmpty())
    }

    @Test
    fun parseRejectsEmptyMalformedWrongVersionOrBlankTitle() {
        assertTrue(TaskJsonBackup.parseFromJson("") is BackupParseResult.Failure)
        assertTrue(TaskJsonBackup.parseFromJson("{not json") is BackupParseResult.Failure)
        assertTrue(
            TaskJsonBackup.parseFromJson("""{"schemaVersion": 99, "tasks": []}""")
                is BackupParseResult.Failure,
        )
        assertTrue(
            TaskJsonBackup.parseFromJson("""{"schemaVersion": 1}""")
                is BackupParseResult.Failure,
        )
        assertTrue(
            TaskJsonBackup.parseFromJson("""{"schemaVersion": 1, "tasks": [{"id":"t1","title":"   "}]}""")
                is BackupParseResult.Failure,
        )
    }
}

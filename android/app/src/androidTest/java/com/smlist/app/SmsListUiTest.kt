package com.smlist.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.ui.progress.ProgressScreen
import com.smlist.app.ui.reminders.ReminderSetupScreen
import com.smlist.app.ui.tasks.TaskDetailsScreen
import com.smlist.app.ui.tasks.TaskEditorScreen
import com.smlist.app.ui.theme.SmsListTheme
import com.smlist.app.ui.today.TodayScreen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SmsListUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun taskEditorRejectsDeadlineBeforeStartWithErrorMessage() {
        var saved = false
        val invalidTask = TaskEntity(
            id = "t-invalid",
            title = "Bad schedule",
            startLocalDateTime = "2026-12-11T15:00",
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "14:00",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

        composeRule.setContent {
            SmsListTheme {
                TaskEditorScreen(
                    existingTask = invalidTask,
                    categories = emptyList(),
                    onCreateCategory = { _, _ -> },
                    onCancel = {},
                    onSave = { saved = true },
                )
            }
        }

        composeRule.onNodeWithText("Save").performClick()
        composeRule.onNodeWithText("Error: Deadline must be after the start time.", substring = true)
            .assertIsDisplayed()
        assertFalse("Editor must not save when deadline is before start", saved)
    }

    @Test
    fun taskDetailsRecurringDeleteDialogShowsExplicitOccurrenceVsSeriesChoices() {
        val recurringTask = TaskEntity(
            id = "t-rec",
            title = "Morning run",
            notes = "Check https://example.com and javascript:alert(1)",
            seriesId = "ser-1",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

        composeRule.setContent {
            SmsListTheme {
                TaskDetailsScreen(
                    task = recurringTask,
                    categoryName = null,
                    repeatLabel = "Daily",
                    activeOccurrenceId = "occ-today",
                    onBack = {},
                    onEdit = {},
                    onTogglePin = {},
                    onDeleteOccurrence = {},
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("Delete task").performClick()
        composeRule.onNodeWithText("Delete this occurrence only").assertIsDisplayed()
        composeRule.onNodeWithText("Stop future repeats & delete series").assertIsDisplayed()
    }

    @Test
    fun todayScreenShowsImminentTaskFirstAndGroupedOverdueSeries() {
        val now = LocalDateTime.of(2026, 12, 11, 10, 0)
        val series = RecurringSeriesEntity(
            id = "ser-walk",
            ruleType = RepeatRuleType.DAILY,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val walkTask = TaskEntity(
            id = "t-walk",
            title = "Daily walk",
            seriesId = series.id,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        val imminentLow = TaskEntity(
            id = "t-urgent",
            title = "Urgent 50m task",
            importance = Importance.LOW,
            estimatedMinutes = 30,
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "10:50",
            createdAtEpochMs = 2L,
            updatedAtEpochMs = 2L,
        )
        val missedOccs = listOf(
            TaskOccurrenceEntity(
                id = "occ-1",
                taskId = walkTask.id,
                seriesId = series.id,
                occurrenceDateIso = "2026-12-09",
                deadlineLocalDate = "2026-12-09",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
            ),
            TaskOccurrenceEntity(
                id = "occ-2",
                taskId = walkTask.id,
                seriesId = series.id,
                occurrenceDateIso = "2026-12-10",
                deadlineLocalDate = "2026-12-10",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L,
            ),
        )

        composeRule.setContent {
            SmsListTheme {
                TodayScreen(
                    tasks = listOf(walkTask, imminentLow),
                    seriesById = mapOf(series.id to series),
                    occurrences = missedOccs,
                    categoriesById = emptyMap(),
                    now = now,
                    onTaskClick = {},
                    onPinTask = {},
                    onUnpinTask = {},
                    onCompleteItem = { _, _ -> },
                    onDeleteOccurrence = {},
                    onRescheduleRequest = {},
                )
            }
        }

        composeRule.onNodeWithText("DO THIS NEXT").assertIsDisplayed()
        composeRule.onNodeWithText("Urgent 50m task").assertIsDisplayed()
        composeRule.onNodeWithText("Overdue").assertIsDisplayed()
        composeRule.onNodeWithText("Daily walk").assertIsDisplayed()
    }

    @Test
    fun reminderSetupScreenShowsDistinctPermissionTimingSoundStates() {
        composeRule.setContent {
            SmsListTheme {
                ReminderSetupScreen(
                    settings = ReminderSettings(),
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("1. Notification permission").assertIsDisplayed()
        composeRule.onNodeWithText("2. Precise timing (Alarms & reminders)").assertIsDisplayed()
        composeRule.onNodeWithText("3. Reminder sound").assertIsDisplayed()
        composeRule.onNodeWithText("Test reminder").assertIsDisplayed()
    }

    @Test
    fun progressScreenDisplaysCompletedHistoryAndTriggersReopen() {
        var reopened = false
        val today = LocalDate.of(2026, 12, 11)
        val completedMs = today.atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val doneTask = TaskEntity(
            id = "done-1",
            title = "Finished report",
            completedAtEpochMs = completedMs,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = completedMs,
        )

        composeRule.setContent {
            SmsListTheme {
                ProgressScreen(
                    tasks = listOf(doneTask),
                    occurrences = emptyList(),
                    categoriesById = emptyMap(),
                    today = today,
                    onReopen = { reopened = true },
                )
            }
        }

        composeRule.onNodeWithText("This week").assertIsDisplayed()
        composeRule.onNodeWithText("Finished report").assertIsDisplayed()
        composeRule.onNodeWithText("Reopen").performClick()
        assertTrue("Reopen button should trigger onReopen callback", reopened)
    }
}

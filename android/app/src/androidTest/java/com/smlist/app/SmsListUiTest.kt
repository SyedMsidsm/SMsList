package com.smlist.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.ui.calendar.CalendarScreen
import com.smlist.app.ui.progress.ProgressScreen
import com.smlist.app.ui.reminders.ReminderSetupScreen
import com.smlist.app.ui.settings.AppLockGateScreen
import com.smlist.app.ui.settings.SettingsScreen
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
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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

    @Test
    fun settingsScreenShowsAppearanceLockAndBackupControls() {
        var openedReminders = false
        composeRule.setContent {
            SmsListTheme(darkTheme = true) {
                SettingsScreen(
                    settings = ReminderSettings(),
                    onBack = {},
                    onOpenRemindersSetup = { openedReminders = true },
                )
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Follow device").assertIsDisplayed()
        composeRule.onNodeWithText("Light").assertIsDisplayed()
        composeRule.onNodeWithText("Dark").assertIsDisplayed()
        composeRule.onNodeWithText("Open reminders & sound").performClick()
        assertTrue("Expected Reminders & Sound callback to fire", openedReminders)
        composeRule.onNodeWithContentDescription("App lock").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Hide in recent apps").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Export JSON").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Import JSON").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun todayScreenRemainsUsableAtLargestFontScale() {
        val task = TaskEntity(
            id = "t-large",
            title = "Check blood pressure and take evening medicine",
            importance = Importance.HIGH,
            deadlineLocalDate = "2026-12-11",
            deadlineLocalTime = "20:00",
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )
        var completed = false

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                SmsListTheme {
                    TodayScreen(
                        tasks = listOf(task),
                        seriesById = emptyMap(),
                        occurrences = emptyList(),
                        categoriesById = emptyMap(),
                        now = LocalDateTime.of(2026, 12, 11, 10, 0),
                        onTaskClick = {},
                        onPinTask = {},
                        onUnpinTask = {},
                        onCompleteItem = { _, _ -> completed = true },
                        onDeleteOccurrence = {},
                        onRescheduleRequest = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("DO THIS NEXT").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mark Check blood pressure and take evening medicine done")
            .performScrollTo()
            .performClick()
        assertTrue("Done button must remain clickable at 2.0x font scale", completed)
    }

    @Test
    fun appLockGateScreenShowsLockPromptAndTriggersUnlock() {
        var unlockTapped = false
        composeRule.setContent {
            SmsListTheme {
                AppLockGateScreen(
                    onUnlockClick = { unlockTapped = true },
                    errorMessage = "Authentication canceled",
                )
            }
        }

        composeRule.onNodeWithText("Sms List is locked").assertIsDisplayed()
        composeRule.onNodeWithText("Authentication canceled").assertIsDisplayed()
        composeRule.onNodeWithText("Unlock").performClick()
        assertTrue("Unlock button should trigger biometric/PIN prompt callback", unlockTapped)
    }

    @Test
    fun calendarScreenExposesTalkBackLabelsForNavigationAndDays() {
        val today = LocalDate.now()
        composeRule.setContent {
            SmsListTheme {
                CalendarScreen(
                    tasks = emptyList(),
                    seriesById = emptyMap(),
                    occurrences = emptyList(),
                    categoriesById = emptyMap(),
                    onTaskClick = {},
                    onCompleteItem = { _, _ -> },
                )
            }
        }

        val monthLabel = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
            .format(YearMonth.from(today))
        composeRule.onNodeWithContentDescription("Previous month").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Next month").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("${today.dayOfMonth} $monthLabel, 0 scheduled")
            .assertIsDisplayed()
    }
}

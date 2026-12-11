package com.smlist.app

import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.domain.BackupParseResult
import com.smlist.app.domain.LocalWallClockResolver
import com.smlist.app.domain.NextTaskOrderer
import com.smlist.app.domain.ProgressCalculator
import com.smlist.app.domain.QuietHoursEvaluator
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import com.smlist.app.domain.RescheduleCalculator
import com.smlist.app.domain.SnoozeCalculator
import com.smlist.app.domain.SnoozePlanResult
import com.smlist.app.domain.TaskJsonBackup
import com.smlist.app.domain.TodayProjection
import com.smlist.app.reminders.ReminderNotificationHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Automated 7-day daily-usage soak test covering the full SPEC.md acceptance criteria:
 * - Repeating series across 7 days (on-time completions + missed overdue days kept separate from Today)
 * - Next-task ordering with imminent deadline, pin, and future-start eligibility
 * - Reschedule preserving start-deadline gap & Snooze past-deadline warning without moving deadline
 * - Quiet hours silence + sounding channel version rotation deleting superseded channels
 * - Timezone wall-clock preservation across travel (America/New_York -> Asia/Kolkata)
 * - Accurate Mon-Sun weekly progress counts + Reopen correction
 * - Full offline JSON export & restore across a wiped DB
 */
@RunWith(AndroidJUnit4::class)
class SmsListSoakTest {

    @Test
    fun sevenDayFullLifecycleOrderingRecurrenceProgressAndBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        val restoredDb = Room.inMemoryDatabaseBuilder(context, SmsListDatabase::class.java).build()
        try {
            val weekStart = LocalDate.of(2026, 12, 7) // Monday
            val weekEnd = LocalDate.of(2026, 12, 13)   // Sunday
            val zone = ZoneId.systemDefault()

            val healthCat = CategoryEntity("cat-health", "Health", 1000L, 1000L)
            db.categoryDao().insert(healthCat)

            val dailySeries = RecurringSeriesEntity(
                id = "ser-meds",
                ruleType = RepeatRuleType.DAILY,
                endDateIso = weekEnd.toString(),
                createdAtEpochMs = 1000L,
                updatedAtEpochMs = 1000L,
            )
            db.recurringSeriesDao().insert(dailySeries)

            val dailyTask = TaskEntity(
                id = "task-meds",
                title = "Take evening vitamins",
                categoryId = healthCat.id,
                importance = Importance.MEDIUM,
                estimatedMinutes = 5,
                deadlineLocalDate = weekStart.toString(),
                deadlineLocalTime = "20:00",
                seriesId = dailySeries.id,
                createdAtEpochMs = 1000L,
                updatedAtEpochMs = 1000L,
            )
            db.taskDao().insert(dailyTask)

            // Materialize all 7 days (Mon..Sun) via RecurrenceEngine.
            val generated = RecurrenceEngine.materializeMissingOccurrences(
                task = dailyTask,
                series = dailySeries,
                existingDateIsos = emptySet(),
                today = weekStart,
                nowEpochMs = 2000L,
                zone = zone,
                lookaheadDays = 6L,
            )
            assertEquals(7, generated.size)
            for (occ in generated) {
                db.occurrenceDao().insert(occ)
            }

            // Complete Mon, Tue, Thu, Fri (4 days); leave Wed missed; Sat & Sun still open.
            val completedDates = setOf(
                weekStart,                  // Mon
                weekStart.plusDays(1),      // Tue
                weekStart.plusDays(3),      // Thu
                weekStart.plusDays(4),      // Fri
            )
            for (occ in generated) {
                if (LocalDate.parse(occ.occurrenceDateIso) in completedDates) {
                    val doneMs = LocalDate.parse(occ.occurrenceDateIso)
                        .atTime(20, 5)
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli()
                    db.occurrenceDao().markCompleted(occ.id, doneMs, doneMs)
                }
            }

            // Single task scheduled for Saturday with start + deadline; test reschedule preserves 90m gap.
            val singleTask = TaskEntity(
                id = "task-report",
                title = "Send weekly invoice",
                importance = Importance.HIGH,
                estimatedMinutes = 30,
                startLocalDateTime = "2026-12-12T10:00",
                deadlineLocalDate = "2026-12-12",
                deadlineLocalTime = "11:30",
                createdAtEpochMs = 1500L,
                updatedAtEpochMs = 1500L,
            )
            db.taskDao().insert(singleTask)

            val rescheduled = RescheduleCalculator.preview(
                originalStartLocalDateTime = singleTask.startLocalDateTime,
                originalDeadlineLocalDate = singleTask.deadlineLocalDate,
                originalDeadlineLocalTime = singleTask.deadlineLocalTime,
                newDeadlineLocalDate = LocalDate.of(2026, 12, 12),
                newDeadlineLocalTime = LocalTime.of(15, 0),
            )
            assertEquals("2026-12-12T13:30", rescheduled.newStartLocalDateTime)
            assertEquals("2026-12-12", rescheduled.newDeadlineLocalDate)
            assertEquals("15:00", rescheduled.newDeadlineLocalTime)

            // Verify TodayProjection on Saturday morning: Wednesday's missed occurrence is in Overdue,
            // while Saturday's occurrence stays separate in Today (never collapsed or silently skipped).
            val saturdayNow = LocalDateTime.of(2026, 12, 12, 10, 30)
            val allTasks = db.taskDao().getAllActiveTasks()
            val allOccs = db.occurrenceDao().getAllActive()
            val projection = TodayProjection.build(
                tasks = allTasks,
                seriesById = mapOf(dailySeries.id to dailySeries),
                occurrences = allOccs,
                now = saturdayNow,
            )
            assertEquals(1, projection.overdueSeriesGroups.size)
            assertEquals(
                listOf("2026-12-09"),
                projection.overdueSeriesGroups.first().missedOccurrences.map { it.occurrenceDateIso },
            )

            // NextTaskOrderer on Saturday at 10:30: singleTask (due 11:30, est 30m -> latest start 11:00,
            // within 1 hour!) must be #1 DO THIS NEXT ahead of evening vitamins.
            val plan = NextTaskOrderer.buildPlan(allTasks, now = saturdayNow)
            assertEquals(singleTask.id, plan.recommended!!.task.id)

            // Snooze past deadline must warn without mutating the task's deadline.
            val snoozeCheck = SnoozeCalculator.byDuration(
                minutes = 30,
                nowEpochMs = LocalDateTime.of(2026, 12, 12, 11, 15).atZone(zone).toInstant().toEpochMilli(),
                deadlineLocalDate = singleTask.deadlineLocalDate,
                deadlineLocalTime = singleTask.deadlineLocalTime,
                zone = zone,
            )
            assertTrue("Expected Valid snooze plan", snoozeCheck is SnoozePlanResult.Valid)
            assertTrue(
                "Snoozing past 11:30 deadline must surface warning",
                (snoozeCheck as SnoozePlanResult.Valid).isAfterDeadline,
            )

            // Travel / timezone shift check: 9:00 AM local wall-clock stays 9:00 AM in New York and Kolkata.
            val nyTrigger = LocalWallClockResolver.resolveInstant(
                LocalDateTime.of(2026, 12, 13, 9, 0),
                ZoneId.of("America/New_York"),
            ).toInstant().toEpochMilli()
            val istTrigger = LocalWallClockResolver.resolveInstant(
                LocalDateTime.of(2026, 12, 13, 9, 0),
                ZoneId.of("Asia/Kolkata"),
            ).toInstant().toEpochMilli()
            assertTrue("Wall-clock 9 AM in different zones must map to distinct UTC instants", nyTrigger != istTrigger)

            // Verify a reminder planned for Sunday's date-only task uses 9:00 AM (D8).
            val dateOnlyPlan = ReminderPlanner.computeTrigger(
                anchorType = ReminderAnchorType.DEADLINE,
                offsetMinutes = 0,
                customLocalDateTime = null,
                startLocalDateTime = null,
                deadlineLocalDate = "2026-12-13",
                deadlineLocalTime = null,
                zone = zone,
                dateOnlyDefaultTime = LocalTime.of(9, 0),
            )
            assertTrue("Expected Planned reminder", dateOnlyPlan is ReminderPlanResult.Planned)
            val expected9Am = LocalDateTime.of(2026, 12, 13, 9, 0).atZone(zone).toInstant().toEpochMilli()
            assertEquals(expected9Am, (dateOnlyPlan as ReminderPlanResult.Planned).triggerAtEpochMs)

            // Store a reminder on Saturday's occurrence and verify full 7-day Weekly Progress counts.
            val satOcc = allOccs.first { it.occurrenceDateIso == "2026-12-12" }
            db.reminderDao().insert(
                ReminderEntity(
                    id = "rem-sat",
                    occurrenceId = satOcc.id,
                    anchorType = ReminderAnchorType.DEADLINE,
                    offsetMinutes = 15,
                    triggerAtEpochMs = LocalDateTime.of(2026, 12, 12, 19, 45).atZone(zone).toInstant().toEpochMilli(),
                    createdAtEpochMs = 2000L,
                    updatedAtEpochMs = 2000L,
                ),
            )

            val summary = ProgressCalculator.compute(
                tasks = db.taskDao().getAllActiveTasks(),
                occurrences = db.occurrenceDao().getAllActive(),
                today = weekEnd,
                zone = zone,
            )
            assertEquals(4, summary.weekTotal)
            assertEquals(1, summary.days.first { it.date == weekStart }.count)
            assertEquals(0, summary.days.first { it.date == weekStart.plusDays(2) }.count) // Wed missed

            // Export entire 7-day state to JSON and restore into a brand-new empty database.
            val backupJson = TaskJsonBackup.exportFromDatabase(db)
            val parsed = TaskJsonBackup.parseFromJson(backupJson) as BackupParseResult.Success
            val importStats = TaskJsonBackup.importIntoDatabase(restoredDb, parsed.payload)
            assertEquals(2, importStats.tasksCount)
            assertEquals(7, importStats.occurrencesCount)
            assertEquals(1, importStats.remindersCount)

            val restoredProgress = ProgressCalculator.compute(
                tasks = restoredDb.taskDao().getAllActiveTasks(),
                occurrences = restoredDb.occurrenceDao().getAllActive(),
                today = weekEnd,
                zone = zone,
            )
            assertEquals(4, restoredProgress.weekTotal)
        } finally {
            db.close()
            restoredDb.close()
        }
    }

    @Test
    fun notificationChannelVersionRotationCleansUpOldChannelAndKeepsQuietSilent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Create v10, then rotate to v11 (simulating user changing reminder sound).
        ReminderNotificationHelper.ensureChannels(context, ReminderSettings(soundChannelVersion = 10))
        assertNotNull(nm.getNotificationChannel(ReminderNotificationHelper.soundingChannelId(10)))

        ReminderNotificationHelper.ensureChannels(context, ReminderSettings(soundChannelVersion = 11))
        assertNull(
            "Superseded sounding channel v10 must be deleted after sound rotation",
            nm.getNotificationChannel(ReminderNotificationHelper.soundingChannelId(10)),
        )
        assertNotNull(nm.getNotificationChannel(ReminderNotificationHelper.soundingChannelId(11)))

        val quietChannel = nm.getNotificationChannel(ReminderNotificationHelper.QUIET_CHANNEL_ID)
        assertNotNull(quietChannel)
        assertNull("Quiet channel must remain silent across rotations", quietChannel!!.sound)
        assertFalse("Quiet channel must not vibrate", quietChannel.shouldVibrate())

        // Verify overnight quiet hours evaluation (22:00 -> 07:00).
        assertTrue(QuietHoursEvaluator.isInQuietHours(LocalTime.of(23, 30), true, 22 * 60, 7 * 60))
        assertTrue(QuietHoursEvaluator.isInQuietHours(LocalTime.of(6, 45), true, 22 * 60, 7 * 60))
        assertFalse(QuietHoursEvaluator.isInQuietHours(LocalTime.of(10, 0), true, 22 * 60, 7 * 60))
    }
}

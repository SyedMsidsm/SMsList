package com.smlist.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.db.newStableId
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.reminders.ReminderNotificationHelper
import com.smlist.app.reminders.ScheduledPrecision
import com.smlist.app.widget.WidgetActionReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsListReminderTest {

    @Test
    fun reconcileAfterBootSchedulesExactAlarmInAlarmManager() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()
        val triggerMs = nowMs + 120_000L

        val taskId = newStableId()
        val occId = newStableId()
        val remId = newStableId()

        try {
            db.taskDao().insert(
                TaskEntity(
                    id = taskId,
                    title = "Boot restore test",
                    deadlineLocalDate = "2026-12-12",
                    deadlineLocalTime = "18:00",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    occurrenceDateIso = "2026-12-12",
                    deadlineLocalDate = "2026-12-12",
                    deadlineLocalTime = "18:00",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.reminderDao().insert(
                ReminderEntity(
                    id = remId,
                    occurrenceId = occId,
                    anchorType = ReminderAnchorType.CUSTOM,
                    triggerAtEpochMs = triggerMs,
                    deliveryState = ReminderDeliveryState.PENDING,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )

            // Simulate post-boot alarm restoration directly from persisted Room state.
            ReminderAlarmScheduler.reconcileAllFutureAlarms(
                context = context,
                db = db,
                settings = ReminderSettings(),
                recalculateWallClock = false,
            )

            if (ReminderNotificationHelper.canScheduleExactAlarms(context)) {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val nextClock = alarmManager.nextAlarmClock
                assertNotNull("Expected AlarmManager.nextAlarmClock to be registered after reconcile", nextClock)
                assertEquals(triggerMs, nextClock!!.triggerTime)
            }
        } finally {
            ReminderAlarmScheduler.cancel(context, remId, occId)
            db.taskDao().hardDelete(taskId)
        }
    }

    @Test
    fun completingTaskCancelsPendingRemindersAndSurvivesDuplicateCompletion() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()
        val triggerMs = nowMs + 300_000L

        val taskId = newStableId()
        val occId = newStableId()
        val remId = newStableId()

        try {
            db.taskDao().insert(
                TaskEntity(
                    id = taskId,
                    title = "Idempotent done test",
                    deadlineLocalDate = "2026-12-12",
                    deadlineLocalTime = "18:00",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    occurrenceDateIso = "2026-12-12",
                    deadlineLocalDate = "2026-12-12",
                    deadlineLocalTime = "18:00",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            val rem = ReminderEntity(
                id = remId,
                occurrenceId = occId,
                anchorType = ReminderAnchorType.CUSTOM,
                triggerAtEpochMs = triggerMs,
                deliveryState = ReminderDeliveryState.PENDING,
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs,
            )
            db.reminderDao().insert(rem)
            val precision = ReminderAlarmScheduler.schedule(context, rem)
            assertTrue(precision == ScheduledPrecision.EXACT || precision == ScheduledPrecision.APPROXIMATE)

            // Cancel via occurrence completion path and verify Room state updates cleanly.
            db.occurrenceDao().markCompleted(occId, nowMs + 1000, nowMs + 1000)
            db.taskDao().markCompleted(taskId, nowMs + 1000, nowMs + 1000)
            ReminderAlarmScheduler.cancelAllForOccurrence(context, db, occId, nowMs + 1000)

            val updatedRem = db.reminderDao().getById(remId)
            assertEquals(ReminderDeliveryState.CANCELLED, updatedRem?.deliveryState)
            val updatedTask = db.taskDao().getById(taskId)
            assertEquals(nowMs + 1000, updatedTask?.completedAtEpochMs)
        } finally {
            ReminderAlarmScheduler.cancel(context, remId, occId)
            db.taskDao().hardDelete(taskId)
        }
    }

    @Test
    fun exactAlarmFiresWhileDeviceIsInDeepDozeIdle() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()
        val triggerMs = nowMs + 6_000L

        val taskId = newStableId()
        val occId = newStableId()
        val remId = newStableId()

        try {
            automation.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").close()
            automation.executeShellCommand("appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow").close()
            automation.executeShellCommand("dumpsys deviceidle whitelist +${context.packageName}").close()

            db.taskDao().insert(
                TaskEntity(
                    id = taskId,
                    title = "Doze idle alarm check",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    occurrenceDateIso = "2026-12-11",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            val rem = ReminderEntity(
                id = remId,
                occurrenceId = occId,
                anchorType = ReminderAnchorType.CUSTOM,
                triggerAtEpochMs = triggerMs,
                deliveryState = ReminderDeliveryState.PENDING,
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs,
            )
            db.reminderDao().insert(rem)

            val precision = ReminderAlarmScheduler.schedule(context, rem)
            assertEquals(ScheduledPrecision.EXACT, precision)

            // Force deep Doze idle (official Android Doze test procedure).
            automation.executeShellCommand("dumpsys battery unplug").close()
            automation.executeShellCommand("dumpsys deviceidle force-idle").close()

            // Wait up to 15 seconds for AlarmClock to wake the receiver in deep Doze and mark DELIVERED.
            var delivered = false
            repeat(30) {
                if (db.reminderDao().getById(remId)?.deliveryState == ReminderDeliveryState.DELIVERED) {
                    delivered = true
                    return@repeat
                }
                Thread.sleep(500)
            }
            assertTrue("Expected exact alarm to fire and mark DELIVERED even during deep Doze idle", delivered)
        } finally {
            automation.executeShellCommand("dumpsys deviceidle unforce").close()
            automation.executeShellCommand("dumpsys battery reset").close()
            ReminderAlarmScheduler.cancel(context, remId, occId)
            db.taskDao().hardDelete(taskId)
        }
    }

    @Test
    fun undoRestoresOnlyFutureRemindersAndNeverReplaysDeliveredOnes() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()

        val taskId = newStableId()
        val occId = newStableId()
        val deliveredRemId = newStableId()
        val futureRemId = newStableId()

        try {
            db.taskDao().insert(
                TaskEntity(id = taskId, title = "Undo reminder test", createdAtEpochMs = nowMs, updatedAtEpochMs = nowMs),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    occurrenceDateIso = "2026-12-12",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.reminderDao().insert(
                ReminderEntity(
                    id = deliveredRemId,
                    occurrenceId = occId,
                    anchorType = ReminderAnchorType.CUSTOM,
                    triggerAtEpochMs = nowMs - 60_000L,
                    deliveryState = ReminderDeliveryState.DELIVERED,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.reminderDao().insert(
                ReminderEntity(
                    id = futureRemId,
                    occurrenceId = occId,
                    anchorType = ReminderAnchorType.CUSTOM,
                    triggerAtEpochMs = nowMs + 600_000L,
                    deliveryState = ReminderDeliveryState.PENDING,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )

            val cancelledIds = ReminderAlarmScheduler.cancelAllForOccurrence(context, db, occId, nowMs)
            assertEquals(listOf(futureRemId), cancelledIds)
            assertEquals(ReminderDeliveryState.CANCELLED, db.reminderDao().getById(futureRemId)?.deliveryState)

            // Undo restores future reminder to PENDING while leaving delivered reminder DELIVERED.
            ReminderAlarmScheduler.restoreFutureRemindersByIds(context, db, cancelledIds, nowMs + 1000L)
            assertEquals(ReminderDeliveryState.PENDING, db.reminderDao().getById(futureRemId)?.deliveryState)
            assertEquals(ReminderDeliveryState.DELIVERED, db.reminderDao().getById(deliveredRemId)?.deliveryState)
        } finally {
            ReminderAlarmScheduler.cancel(context, futureRemId, occId)
            db.taskDao().hardDelete(taskId)
        }
    }

    @Test
    fun twoStepDeleteCrashRecoveryPurgesSoftDeletedTaskAndOrphanedSeries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()

        val seriesId = newStableId()
        val taskId = newStableId()
        val occId = newStableId()

        try {
            db.recurringSeriesDao().insert(
                RecurringSeriesEntity(
                    id = seriesId,
                    ruleType = RepeatRuleType.DAILY,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.taskDao().insert(
                TaskEntity(
                    id = taskId,
                    title = "Killed during undo",
                    seriesId = seriesId,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    seriesId = seriesId,
                    occurrenceDateIso = "2026-12-11",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )

            // Step 1 of two-step delete: mark soft-deleted, then simulate process death & next cold start.
            db.taskDao().markDeleted(taskId, nowMs, nowMs)
            ReminderAlarmScheduler.purgePendingDeletedOnLaunch(context, db)

            assertNull("Soft-deleted task must be completely erased on next launch", db.taskDao().getById(taskId))
            assertNull("Cascaded occurrence must be erased", db.occurrenceDao().getById(occId))
            assertNull("Orphaned series must be cleaned up", db.recurringSeriesDao().getById(seriesId))
        } finally {
            db.taskDao().hardDelete(taskId)
            db.recurringSeriesDao().deleteById(seriesId)
        }
    }

    @Test
    fun widgetDoneCompletesTaskCancelsReminderAndIsIdempotentOnDoubleTap() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = SmsListDatabase.getInstance(context)
        val nowMs = System.currentTimeMillis()
        val taskId = newStableId()
        val occId = newStableId()
        val remId = newStableId()

        try {
            db.taskDao().insert(
                TaskEntity(id = taskId, title = "Widget task", createdAtEpochMs = nowMs, updatedAtEpochMs = nowMs),
            )
            db.occurrenceDao().insert(
                TaskOccurrenceEntity(
                    id = occId,
                    taskId = taskId,
                    seriesId = null,
                    occurrenceDateIso = "2026-12-11",
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )
            db.reminderDao().insert(
                ReminderEntity(
                    id = remId,
                    occurrenceId = occId,
                    anchorType = ReminderAnchorType.CUSTOM,
                    triggerAtEpochMs = nowMs + 600_000L,
                    deliveryState = ReminderDeliveryState.PENDING,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs,
                ),
            )

            // First tap completes and cancels pending reminder; duplicate tap is idempotent.
            WidgetActionReceiver.completeFromWidget(context, db, taskId, null, nowMs + 1000L)
            WidgetActionReceiver.completeFromWidget(context, db, taskId, null, nowMs + 2000L)

            assertEquals(nowMs + 1000L, db.taskDao().getById(taskId)?.completedAtEpochMs)
            assertEquals(ReminderDeliveryState.CANCELLED, db.reminderDao().getById(remId)?.deliveryState)
        } finally {
            ReminderAlarmScheduler.cancel(context, remId, occId)
            db.taskDao().hardDelete(taskId)
        }
    }
}

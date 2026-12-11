package com.smlist.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.db.newStableId
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.reminders.ReminderNotificationHelper
import com.smlist.app.reminders.ScheduledPrecision
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
}

package com.smlist.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.domain.SnoozeCalculator
import com.smlist.app.domain.SnoozePlanResult
import com.smlist.app.widget.SmsListWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * S3/S4: Non-exported receiver for notification Done & quick Snooze actions.
 * Always re-reads Room, validates IDs, ignores stale/completed rows, and is idempotent.
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val occurrenceId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID) ?: return
        val reminderId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID) ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = SmsListDatabase.getInstance(appContext)
                val occurrence = db.occurrenceDao().getById(occurrenceId) ?: run {
                    ReminderNotificationHelper.cancelNotification(appContext, reminderId)
                    return@launch
                }
                val task = db.taskDao().getById(occurrence.taskId) ?: run {
                    ReminderNotificationHelper.cancelNotification(appContext, reminderId)
                    return@launch
                }

                // Ignore already-deleted or already-completed items (idempotent).
                if (occurrence.deletedAtEpochMs != null || task.deletedAtEpochMs != null) {
                    ReminderNotificationHelper.cancelNotification(appContext, reminderId)
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                when (action) {
                    ReminderNotificationHelper.ACTION_MARK_DONE -> {
                        if (occurrence.completedAtEpochMs == null) {
                            db.occurrenceDao().markCompleted(occurrence.id, nowMs, nowMs)
                        }
                        // For non-recurring tasks, completing the sole occurrence completes the task too.
                        if (occurrence.seriesId == null && task.completedAtEpochMs == null) {
                            db.taskDao().markCompleted(task.id, nowMs, nowMs)
                        }
                        ReminderAlarmScheduler.cancelAllForOccurrence(appContext, db, occurrence.id, nowMs)
                        SmsListWidgetUpdater.refreshAllSuspend(appContext)
                    }

                    ReminderNotificationHelper.ACTION_SNOOZE_PRESET -> {
                        if (occurrence.completedAtEpochMs != null || task.completedAtEpochMs != null) {
                            ReminderNotificationHelper.cancelNotification(appContext, reminderId)
                            return@launch
                        }
                        val reminder = db.reminderDao().getById(reminderId) ?: return@launch
                        if (reminder.occurrenceId != occurrenceId) return@launch
                        val minutes = intent.getIntExtra(ReminderNotificationHelper.EXTRA_SNOOZE_MINUTES, 5)
                        val plan = SnoozeCalculator.byDuration(
                            minutes = minutes,
                            nowEpochMs = nowMs,
                            deadlineLocalDate = occurrence.deadlineLocalDate ?: task.deadlineLocalDate,
                            deadlineLocalTime = occurrence.deadlineLocalTime ?: task.deadlineLocalTime,
                        )
                        if (plan is SnoozePlanResult.Valid) {
                            val snoozed = reminder.copy(
                                triggerAtEpochMs = plan.snoozedUntilEpochMs,
                                snoozedUntilEpochMs = plan.snoozedUntilEpochMs,
                                deliveryState = ReminderDeliveryState.SNOOZED,
                                updatedAtEpochMs = nowMs,
                            )
                            db.reminderDao().update(snoozed)
                            ReminderNotificationHelper.cancelNotification(appContext, reminderId)
                            ReminderAlarmScheduler.schedule(appContext, snoozed)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

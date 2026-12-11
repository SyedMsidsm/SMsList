package com.smlist.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.prefs.ReminderPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * S3/S4: Non-exported alarm receiver that validates reminder & occurrence state against Room
 * before posting a notification. Stale, completed, deleted, or unknown IDs are ignored.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID) ?: return
        val occurrenceId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID) ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = SmsListDatabase.getInstance(context.applicationContext)
                val reminder = db.reminderDao().getById(reminderId) ?: return@launch
                if (reminder.occurrenceId != occurrenceId) return@launch
                if (reminder.deliveryState != ReminderDeliveryState.PENDING &&
                    reminder.deliveryState != ReminderDeliveryState.SNOOZED
                ) {
                    return@launch
                }

                val occurrence = db.occurrenceDao().getById(occurrenceId) ?: return@launch
                if (occurrence.deletedAtEpochMs != null || occurrence.completedAtEpochMs != null) {
                    return@launch
                }

                val task = db.taskDao().getById(occurrence.taskId) ?: return@launch
                if (task.deletedAtEpochMs != null || task.completedAtEpochMs != null) {
                    return@launch
                }

                val settings = ReminderPreferences.get(context.applicationContext)
                ReminderNotificationHelper.postTaskReminder(
                    context = context.applicationContext,
                    task = task,
                    occurrence = occurrence,
                    reminder = reminder,
                    settings = settings,
                )

                val nowMs = System.currentTimeMillis()
                db.reminderDao().update(
                    reminder.copy(
                        deliveryState = ReminderDeliveryState.DELIVERED,
                        snoozedUntilEpochMs = null,
                        updatedAtEpochMs = nowMs,
                    ),
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

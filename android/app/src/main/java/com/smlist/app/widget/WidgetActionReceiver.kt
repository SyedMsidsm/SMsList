package com.smlist.app.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.reminders.ReminderNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Security S3 & S4: Non-exported receiver for widget Done taps.
 * Re-reads Room, ignores stale/deleted/completed rows (idempotent),
 * cancels pending alarms & notifications, and refreshes all widgets.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SmsListWidgetUpdater.ACTION_WIDGET_DONE) return
        val taskId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID) ?: return
        val occurrenceId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                completeFromWidget(
                    context = context.applicationContext,
                    db = SmsListDatabase.getInstance(context.applicationContext),
                    taskId = taskId,
                    occurrenceId = occurrenceId,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        suspend fun completeFromWidget(
            context: Context,
            db: SmsListDatabase,
            taskId: String,
            occurrenceId: String?,
            nowMs: Long = System.currentTimeMillis(),
        ) {
            val task = db.taskDao().getById(taskId)
            if (task == null || task.deletedAtEpochMs != null) {
                SmsListWidgetUpdater.refreshAllSuspend(context)
                return
            }

            if (occurrenceId != null) {
                val occ = db.occurrenceDao().getById(occurrenceId)
                if (occ != null && occ.taskId == taskId && occ.deletedAtEpochMs == null && occ.completedAtEpochMs == null) {
                    db.occurrenceDao().markCompleted(occ.id, nowMs, nowMs)
                    ReminderAlarmScheduler.cancelAllForOccurrence(context, db, occ.id, nowMs)
                }
            } else {
                if (task.completedAtEpochMs == null) {
                    db.taskDao().markCompleted(task.id, nowMs, nowMs)
                    db.occurrenceDao().getPrimarySingleOccurrence(task.id)?.let { singleOcc ->
                        db.occurrenceDao().markCompleted(singleOcc.id, nowMs, nowMs)
                        ReminderAlarmScheduler.cancelAllForOccurrence(context, db, singleOcc.id, nowMs)
                    }
                }
            }

            SmsListWidgetUpdater.refreshAllSuspend(context)
        }
    }
}

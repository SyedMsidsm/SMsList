package com.smlist.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.prefs.ReminderPreferences
import com.smlist.app.widget.SmsListWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * S3: Non-exported receiver that restores future alarms after reboot, clock change,
 * timezone change, or app update.
 */
class AlarmRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
        if (action !in allowed) return

        val recalculate = action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = SmsListDatabase.getInstance(appContext)
                val settings = ReminderPreferences.get(appContext)
                ReminderNotificationHelper.ensureChannels(appContext, settings)
                ReminderAlarmScheduler.reconcileAllFutureAlarms(
                    context = appContext,
                    db = db,
                    settings = settings,
                    recalculateWallClock = recalculate,
                )
                SmsListWidgetUpdater.refreshAllSuspend(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

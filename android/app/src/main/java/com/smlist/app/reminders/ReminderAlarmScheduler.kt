package com.smlist.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.smlist.app.MainActivity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import java.time.LocalTime
import java.time.ZoneId

enum class ScheduledPrecision {
    EXACT,
    APPROXIMATE,
    SKIPPED_PAST,
}

object ReminderAlarmScheduler {
    private fun requestCodeFor(reminderId: String): Int =
        (reminderId.hashCode() and 0x0FFFFFFF).coerceAtLeast(1000)

    private fun alarmPendingIntent(
        context: Context,
        reminderId: String,
        occurrenceId: String,
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID, occurrenceId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, reminder: ReminderEntity): ScheduledPrecision {
        val triggerAtMs = reminder.snoozedUntilEpochMs ?: reminder.triggerAtEpochMs
        if (triggerAtMs <= System.currentTimeMillis()) {
            return ScheduledPrecision.SKIPPED_PAST
        }

        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = alarmPendingIntent(appContext, reminder.id, reminder.occurrenceId)

        return if (ReminderNotificationHelper.canScheduleExactAlarms(appContext)) {
            // Decision D4: setAlarmClock() is the most reliable exact-alarm API on Samsung One UI.
            val showIntent = PendingIntent.getActivity(
                appContext,
                requestCodeFor(reminder.id) + 500_000,
                Intent(appContext, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMs, showIntent),
                operation,
            )
            ScheduledPrecision.EXACT
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                operation,
            )
            ScheduledPrecision.APPROXIMATE
        }
    }

    fun cancel(context: Context, reminderId: String, occurrenceId: String = "") {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = alarmPendingIntent(appContext, reminderId, occurrenceId)
        alarmManager.cancel(operation)
        operation.cancel()
        ReminderNotificationHelper.cancelNotification(appContext, reminderId)
    }

    suspend fun cancelAllForOccurrence(
        context: Context,
        db: SmsListDatabase,
        occurrenceId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<String> {
        val reminders = db.reminderDao().getForOccurrence(occurrenceId)
        val activeIds = reminders
            .filter {
                it.deliveryState == ReminderDeliveryState.PENDING ||
                    it.deliveryState == ReminderDeliveryState.SNOOZED
            }
            .map { it.id }
        reminders.forEach { cancel(context, it.id, occurrenceId) }
        db.reminderDao().cancelForOccurrence(occurrenceId, nowMs)
        return activeIds
    }

    /**
     * Undo support (SPEC.md): restores ONLY previously active reminders whose trigger time
     * is still strictly in the future — never replays already-delivered or past reminders.
     */
    suspend fun restoreFutureRemindersByIds(
        context: Context,
        db: SmsListDatabase,
        reminderIds: List<String>,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        reminderIds.forEach { remId ->
            val rem = db.reminderDao().getById(remId) ?: return@forEach
            if (rem.deliveryState != ReminderDeliveryState.CANCELLED) return@forEach
            val targetMs = rem.snoozedUntilEpochMs ?: rem.triggerAtEpochMs
            if (targetMs > nowMs) {
                val restoredState = if (rem.snoozedUntilEpochMs != null) {
                    ReminderDeliveryState.SNOOZED
                } else {
                    ReminderDeliveryState.PENDING
                }
                val restored = rem.copy(
                    deliveryState = restoredState,
                    updatedAtEpochMs = nowMs,
                )
                db.reminderDao().update(restored)
                schedule(context, restored)
            }
        }
    }

    /**
     * Two-step delete crash recovery (SPEC.md): if the app died during an Undo delete window,
     * finish erasing all soft-deleted tasks and orphaned series cleanly on next launch.
     */
    suspend fun purgePendingDeletedOnLaunch(
        context: Context,
        db: SmsListDatabase,
    ) {
        val pending = db.taskDao().getPendingDeleted()
        if (pending.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        pending.forEach { task ->
            db.occurrenceDao().getForTask(task.id).forEach { occ ->
                cancelAllForOccurrence(context, db, occ.id, nowMs)
            }
        }
        db.taskDao().purgePendingDeleted()
        db.recurringSeriesDao().deleteOrphanedSeries()
    }

    suspend fun reconcileAllFutureAlarms(
        context: Context,
        db: SmsListDatabase,
        settings: ReminderSettings,
        recalculateWallClock: Boolean,
    ) {
        val nowMs = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val dateOnlyTime = LocalTime.of(
            (settings.dateOnlyReminderMinutes / 60).coerceIn(0, 23),
            (settings.dateOnlyReminderMinutes % 60).coerceIn(0, 59),
        )

        val active = db.reminderDao().getAllActive()
        active.forEach { reminder ->
            val occ = db.occurrenceDao().getById(reminder.occurrenceId)
            val task = occ?.let { db.taskDao().getById(it.taskId) }
            val stillOpen = occ != null &&
                task != null &&
                occ.deletedAtEpochMs == null &&
                occ.completedAtEpochMs == null &&
                task.deletedAtEpochMs == null &&
                task.completedAtEpochMs == null

            if (!stillOpen) {
                cancel(context, reminder.id, reminder.occurrenceId)
                db.reminderDao().update(
                    reminder.copy(
                        deliveryState = ReminderDeliveryState.CANCELLED,
                        updatedAtEpochMs = nowMs,
                    ),
                )
                return@forEach
            }

            var updated = reminder
            if (recalculateWallClock && reminder.deliveryState == ReminderDeliveryState.PENDING) {
                val planned = ReminderPlanner.computeTrigger(
                    anchorType = reminder.anchorType,
                    offsetMinutes = reminder.offsetMinutes,
                    customLocalDateTime = reminder.customLocalDateTime,
                    startLocalDateTime = occ!!.startLocalDateTime ?: task!!.startLocalDateTime,
                    deadlineLocalDate = occ.deadlineLocalDate ?: task!!.deadlineLocalDate,
                    deadlineLocalTime = occ.deadlineLocalTime ?: task!!.deadlineLocalTime,
                    zone = zone,
                    dateOnlyDefaultTime = dateOnlyTime,
                )
                if (planned is ReminderPlanResult.Planned && planned.triggerAtEpochMs != reminder.triggerAtEpochMs) {
                    updated = reminder.copy(
                        triggerAtEpochMs = planned.triggerAtEpochMs,
                        updatedAtEpochMs = nowMs,
                    )
                    db.reminderDao().update(updated)
                }
            }

            val targetMs = updated.snoozedUntilEpochMs ?: updated.triggerAtEpochMs
            if (targetMs > nowMs) {
                schedule(context, updated)
            } else {
                // Never fire an unsolicited catch-up burst after power-off or clock jump.
                cancel(context, updated.id, updated.occurrenceId)
                db.reminderDao().update(
                    updated.copy(
                        deliveryState = ReminderDeliveryState.DELIVERED,
                        updatedAtEpochMs = nowMs,
                    ),
                )
            }
        }
    }
}

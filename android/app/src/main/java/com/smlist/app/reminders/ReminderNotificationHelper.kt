package com.smlist.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.smlist.app.MainActivity
import com.smlist.app.R
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.domain.QuietHoursEvaluator
import com.smlist.app.domain.TaskScheduleValidator
import java.time.LocalTime

data class ReminderSystemStatus(
    val notificationsAllowed: Boolean,
    val activeChannelBlockedOrSilent: Boolean,
    val exactAlarmsAllowed: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val inQuietHoursNow: Boolean,
    val soundFallbackMessage: String?,
)

object ReminderNotificationHelper {
    const val QUIET_CHANNEL_ID = "reminders_quiet"
    private const val SOUND_CHANNEL_PREFIX = "reminders_sound_v"

    const val EXTRA_TASK_ID = "com.smlist.app.extra.TASK_ID"
    const val EXTRA_OCCURRENCE_ID = "com.smlist.app.extra.OCCURRENCE_ID"
    const val EXTRA_REMINDER_ID = "com.smlist.app.extra.REMINDER_ID"
    const val EXTRA_SNOOZE_MINUTES = "com.smlist.app.extra.SNOOZE_MINUTES"

    const val ACTION_MARK_DONE = "com.smlist.app.action.MARK_DONE"
    const val ACTION_SNOOZE_PRESET = "com.smlist.app.action.SNOOZE_PRESET"

    private const val TEST_NOTIFICATION_ID = 900_001

    fun soundingChannelId(version: Int): String = "$SOUND_CHANNEL_PREFIX$version"

    fun notificationIdFor(reminderId: String): Int =
        (reminderId.hashCode() and 0x0FFFFFFF).coerceAtLeast(1000)

    fun hasNotificationPermission(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun ensureChannels(context: Context, settings: ReminderSettings): ResolvedSound {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val resolvedSound = CustomAudioImporter.resolveSound(context, settings)

        // 1. Quiet hours silent channel (no sound, no vibration).
        if (nm.getNotificationChannel(QUIET_CHANNEL_ID) == null) {
            val quiet = NotificationChannel(
                QUIET_CHANNEL_ID,
                context.getString(R.string.channel_reminders_quiet),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.channel_reminders_quiet_desc)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(quiet)
        }

        // 2. Versioned sounding channel (Android locks channel sound once created).
        val activeId = soundingChannelId(settings.soundChannelVersion)
        if (nm.getNotificationChannel(activeId) == null) {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sounding = NotificationChannel(
                activeId,
                context.getString(R.string.channel_reminders_sound),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_reminders_sound_desc)
                setSound(resolvedSound.uri, audioAttrs)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(sounding)
        }

        // Remove superseded sounding channel versions cleanly.
        nm.notificationChannels
            .filter { it.id.startsWith(SOUND_CHANNEL_PREFIX) && it.id != activeId }
            .forEach { old -> nm.deleteNotificationChannel(old.id) }

        return resolvedSound
    }

    fun readStatus(context: Context, settings: ReminderSettings): ReminderSystemStatus {
        val resolved = ensureChannels(context, settings)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val activeChannel = nm.getNotificationChannel(soundingChannelId(settings.soundChannelVersion))
        val channelBlockedOrSilent = activeChannel == null ||
            activeChannel.importance == NotificationManager.IMPORTANCE_NONE ||
            activeChannel.importance < NotificationManager.IMPORTANCE_DEFAULT ||
            activeChannel.sound == null

        return ReminderSystemStatus(
            notificationsAllowed = hasNotificationPermission(context),
            activeChannelBlockedOrSilent = channelBlockedOrSilent,
            exactAlarmsAllowed = canScheduleExactAlarms(context),
            batteryOptimizationIgnored = isBatteryOptimizationIgnored(context),
            inQuietHoursNow = QuietHoursEvaluator.isInQuietHours(
                now = LocalTime.now(),
                enabled = settings.quietHoursEnabled,
                startMinutesOfDay = settings.quietStartMinutes,
                endMinutesOfDay = settings.quietEndMinutes,
            ),
            soundFallbackMessage = resolved.fallbackMessage,
        )
    }

    fun postTaskReminder(
        context: Context,
        task: TaskEntity,
        occurrence: TaskOccurrenceEntity,
        reminder: ReminderEntity,
        settings: ReminderSettings,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context, settings)

        val inQuiet = QuietHoursEvaluator.isInQuietHours(
            now = LocalTime.now(),
            enabled = settings.quietHoursEnabled,
            startMinutesOfDay = settings.quietStartMinutes,
            endMinutesOfDay = settings.quietEndMinutes,
        )
        val notifId = notificationIdFor(reminder.id)
        val notification = buildTaskReminderNotification(
            context = context,
            task = task,
            occurrence = occurrence,
            reminder = reminder,
            settings = settings,
            inQuiet = inQuiet,
        )
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked between check and post; never crash.
        }
    }

    internal fun buildTaskReminderNotification(
        context: Context,
        task: TaskEntity,
        occurrence: TaskOccurrenceEntity,
        reminder: ReminderEntity,
        settings: ReminderSettings,
        inQuiet: Boolean,
    ): android.app.Notification {
        val channelId = if (inQuiet) QUIET_CHANNEL_ID else soundingChannelId(settings.soundChannelVersion)
        val notifId = notificationIdFor(reminder.id)

        // Explicit PendingIntents with FLAG_IMMUTABLE (Security S3).
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TASK_ID, task.id)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_MARK_DONE
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_OCCURRENCE_ID, occurrence.id)
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val donePi = PendingIntent.getBroadcast(
            context,
            notifId * 3 + 1,
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snooze5Intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ACTION_SNOOZE_PRESET
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_OCCURRENCE_ID, occurrence.id)
            putExtra(EXTRA_REMINDER_ID, reminder.id)
            putExtra(EXTRA_SNOOZE_MINUTES, 5)
        }
        val snooze5Pi = PendingIntent.getBroadcast(
            context,
            notifId * 3 + 2,
            snooze5Intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozePickerIntent = Intent(context, SnoozeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TASK_ID, task.id)
            putExtra(EXTRA_OCCURRENCE_ID, occurrence.id)
            putExtra(EXTRA_REMINDER_ID, reminder.id)
        }
        val snoozePickerPi = PendingIntent.getActivity(
            context,
            notifId * 3 + 3,
            snoozePickerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val deadlineText = TaskScheduleValidator.formatDeadline(
            occurrence.deadlineLocalDate ?: task.deadlineLocalDate,
            occurrence.deadlineLocalTime ?: task.deadlineLocalTime,
        )
        val bodyText = buildString {
            if (deadlineText != null) append("Due $deadlineText") else append("Reminder")
            if (inQuiet) append(" · Quiet hours (silent)")
        }

        // Security S5 / D6: Public lock-screen version hides task title until phone is unlocked.
        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_public_text))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(task.title)
            .setContentText(bodyText)
            .setContentIntent(contentPi)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (inQuiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .addAction(0, context.getString(R.string.action_done), donePi)
            .addAction(0, context.getString(R.string.action_snooze_5m), snooze5Pi)
            .addAction(0, context.getString(R.string.action_snooze_more), snoozePickerPi)

        if (settings.lockScreenPrivate) {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicNotification)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        return builder.build()
    }

    fun postTestReminder(context: Context, settings: ReminderSettings): String {
        if (!hasNotificationPermission(context)) {
            return "Notification permission is off. Enable notifications first."
        }
        val resolved = ensureChannels(context, settings)
        val inQuiet = QuietHoursEvaluator.isInQuietHours(
            now = LocalTime.now(),
            enabled = settings.quietHoursEnabled,
            startMinutesOfDay = settings.quietStartMinutes,
            endMinutesOfDay = settings.quietEndMinutes,
        )
        val channelId = if (inQuiet) QUIET_CHANNEL_ID else soundingChannelId(settings.soundChannelVersion)

        val publicNotif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notification_public_text))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Test reminder")
            .setContentText(
                if (inQuiet) {
                    "Quiet hours active — delivered silently."
                } else if (resolved.isBuiltIn) {
                    "Using built-in Sms List chime."
                } else {
                    "Using ${settings.customSoundDisplayName ?: "custom sound"}."
                },
            )
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (inQuiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(
                if (settings.lockScreenPrivate) {
                    NotificationCompat.VISIBILITY_PRIVATE
                } else {
                    NotificationCompat.VISIBILITY_PUBLIC
                },
            )
            .setPublicVersion(publicNotif)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notif)
        } catch (_: SecurityException) {
            return "Notification permission is off. Enable notifications first."
        }
        return when {
            inQuiet -> "Test reminder sent silently because Quiet hours are active right now."
            resolved.fallbackMessage != null -> "Test reminder sent. ${resolved.fallbackMessage}"
            else -> "Test reminder sent."
        }
    }

    fun cancelNotification(context: Context, reminderId: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(reminderId))
    }
}

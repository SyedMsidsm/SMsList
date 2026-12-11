package com.smlist.app

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.reminders.AudioImportResult
import com.smlist.app.reminders.CustomAudioImporter
import com.smlist.app.reminders.ReminderNotificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SmsListSecurityTest {

    @Test
    fun s3OnlyLauncherActivityAndWidgetProvidersAreExported() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pm = context.packageManager
        val flags = PackageManager.GET_ACTIVITIES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS
        @Suppress("DEPRECATION")
        val pkgInfo = pm.getPackageInfo(context.packageName, flags)

        val exportedAppActivities = (pkgInfo.activities ?: emptyArray())
            .filter { it.name.startsWith("com.smlist.app.") && it.exported }
            .map { it.name }
        assertEquals(listOf("com.smlist.app.MainActivity"), exportedAppActivities)

        val exportedAppReceivers = (pkgInfo.receivers ?: emptyArray())
            .filter { it.name.startsWith("com.smlist.app.") && it.exported }
            .map { it.name }
            .sorted()
        assertEquals(
            listOf(
                "com.smlist.app.widget.CompactWidgetProvider",
                "com.smlist.app.widget.ExpandedWidgetProvider",
                "com.smlist.app.widget.WideWidgetProvider",
            ),
            exportedAppReceivers,
        )

        val exportedProviders = (pkgInfo.providers ?: emptyArray()).filter { it.exported }
        assertTrue("No providers may be exported", exportedProviders.isEmpty())
    }

    @Test
    fun s5NotificationChannelsEnforcePrivateLockScreenAndSilentQuietHours() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = ReminderSettings(lockScreenPrivate = true)
        ReminderNotificationHelper.ensureChannels(context, settings)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val soundCh = nm.getNotificationChannel(ReminderNotificationHelper.soundingChannelId(settings.soundChannelVersion))
        val quietCh = nm.getNotificationChannel(ReminderNotificationHelper.QUIET_CHANNEL_ID)

        assertNotNull(soundCh)
        assertNotNull(quietCh)
        assertNull("Quiet channel must have no sound", quietCh!!.sound)
        assertFalse("Quiet channel must have no vibration", quietCh.shouldVibrate())

        val secretTitle = "Secret medical appointment"
        val task = TaskEntity("t-s5", secretTitle, createdAtEpochMs = 1L, updatedAtEpochMs = 1L)
        val occ = TaskOccurrenceEntity("o-s5", task.id, occurrenceDateIso = "2026-12-11", createdAtEpochMs = 1L, updatedAtEpochMs = 1L)
        val rem = ReminderEntity("r-s5", occ.id, ReminderAnchorType.CUSTOM, triggerAtEpochMs = 10_000L, createdAtEpochMs = 1L, updatedAtEpochMs = 1L)

        val notification = ReminderNotificationHelper.buildTaskReminderNotification(
            context = context,
            task = task,
            occurrence = occ,
            reminder = rem,
            settings = settings,
            inQuiet = false,
        )
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertNotNull("Public lock-screen version must be attached", notification.publicVersion)
        val publicText = notification.publicVersion!!.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val publicTitle = notification.publicVersion!!.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertEquals("Task reminder", publicText)
        assertFalse("Lock-screen public notification must never expose task title", publicText.contains(secretTitle))
        assertFalse("Lock-screen public title must never expose task title", publicTitle.contains(secretTitle))
    }

    @Test
    fun s7CustomAudioImporterValidatesMimeFallbackAndFileProviderUri() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = CustomAudioImporter.soundsDir(context)

        // 1. Non-audio file served via FileProvider (text/plain) must be rejected cleanly.
        val textFile = File(dir, "not_audio.txt").apply { writeText("hello") }
        val textUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", textFile)
        val rejected = CustomAudioImporter.importAndValidate(context, textUri)
        assertTrue("Non-audio MIME must be rejected", rejected is AudioImportResult.Failure)
        textFile.delete()

        // 2. Missing saved custom sound must fall back to built-in tone with visible message.
        val missingFallback = CustomAudioImporter.resolveSound(
            context,
            ReminderSettings(useCustomSound = true, customSoundFileName = "deleted_tone.wav"),
        )
        assertTrue(missingFallback.isBuiltIn)
        assertNotNull(missingFallback.fallbackMessage)

        // 3. Valid WAV copied from built-in chime into app-private sounds/ must resolve via FileProvider.
        val validWav = File(dir, "valid_chime.wav")
        context.resources.openRawResource(R.raw.smlist_chime).use { input ->
            validWav.outputStream().use { out -> input.copyTo(out) }
        }
        try {
            val wavUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", validWav)
            val imported = CustomAudioImporter.importAndValidate(context, wavUri)
            assertTrue("Valid WAV audio must pass MediaPlayer playback check: $imported", imported is AudioImportResult.Success)
            val fileName = (imported as AudioImportResult.Success).fileName
            val resolved = CustomAudioImporter.resolveSound(
                context,
                ReminderSettings(useCustomSound = true, customSoundFileName = fileName),
            )
            assertFalse(resolved.isBuiltIn)
            assertEquals("content", resolved.uri.scheme)
            assertEquals("${context.packageName}.fileprovider", resolved.uri.authority)
            assertNull(resolved.fallbackMessage)
            File(dir, fileName).delete()
        } finally {
            validWav.delete()
        }
    }

    @Test
    fun s10AppLockAndHideInRecentsDefaultOff() {
        val defaults = ReminderSettings()
        assertFalse("App lock (D7/S10) must be off by default", defaults.appLockEnabled)
        assertFalse("Hide in Recents (S10) must be off by default", defaults.hideInRecents)
    }
}

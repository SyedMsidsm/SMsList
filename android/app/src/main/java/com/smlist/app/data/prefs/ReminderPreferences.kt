package com.smlist.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sms_list_reminder_prefs",
)

data class ReminderSettings(
    val soundChannelVersion: Int = 1,
    val useCustomSound: Boolean = false,
    val customSoundFileName: String? = null,
    val customSoundDisplayName: String? = null,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 22 * 60, // 10:00 PM
    val quietEndMinutes: Int = 7 * 60, // 7:00 AM
    val dateOnlyReminderMinutes: Int = 9 * 60, // 9:00 AM (D8)
    val lockScreenPrivate: Boolean = true, // S5 / D6
)

object ReminderPreferences {
    private val KEY_CHANNEL_VERSION = intPreferencesKey("sound_channel_version")
    private val KEY_USE_CUSTOM_SOUND = booleanPreferencesKey("use_custom_sound")
    private val KEY_CUSTOM_SOUND_FILE = stringPreferencesKey("custom_sound_file")
    private val KEY_CUSTOM_SOUND_NAME = stringPreferencesKey("custom_sound_name")
    private val KEY_QUIET_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
    private val KEY_QUIET_START = intPreferencesKey("quiet_start_minutes")
    private val KEY_QUIET_END = intPreferencesKey("quiet_end_minutes")
    private val KEY_DATE_ONLY_MINUTES = intPreferencesKey("date_only_reminder_minutes")
    private val KEY_LOCK_SCREEN_PRIVATE = booleanPreferencesKey("lock_screen_private")

    fun observe(context: Context): Flow<ReminderSettings> =
        context.applicationContext.reminderDataStore.data.map { prefs -> toSettings(prefs) }

    suspend fun get(context: Context): ReminderSettings =
        toSettings(context.applicationContext.reminderDataStore.data.first())

    suspend fun selectBuiltInSound(context: Context): ReminderSettings {
        var updated = ReminderSettings()
        context.applicationContext.reminderDataStore.edit { prefs ->
            val nextVersion = (prefs[KEY_CHANNEL_VERSION] ?: 1) + 1
            prefs[KEY_CHANNEL_VERSION] = nextVersion
            prefs[KEY_USE_CUSTOM_SOUND] = false
            prefs.remove(KEY_CUSTOM_SOUND_FILE)
            prefs.remove(KEY_CUSTOM_SOUND_NAME)
            updated = toSettings(prefs)
        }
        return updated
    }

    suspend fun selectCustomSound(
        context: Context,
        fileName: String,
        displayName: String,
    ): ReminderSettings {
        var updated = ReminderSettings()
        context.applicationContext.reminderDataStore.edit { prefs ->
            val nextVersion = (prefs[KEY_CHANNEL_VERSION] ?: 1) + 1
            prefs[KEY_CHANNEL_VERSION] = nextVersion
            prefs[KEY_USE_CUSTOM_SOUND] = true
            prefs[KEY_CUSTOM_SOUND_FILE] = fileName
            prefs[KEY_CUSTOM_SOUND_NAME] = displayName
            updated = toSettings(prefs)
        }
        return updated
    }

    suspend fun updateQuietHours(
        context: Context,
        enabled: Boolean,
        startMinutes: Int,
        endMinutes: Int,
    ) {
        context.applicationContext.reminderDataStore.edit { prefs ->
            prefs[KEY_QUIET_ENABLED] = enabled
            prefs[KEY_QUIET_START] = startMinutes.coerceIn(0, 1439)
            prefs[KEY_QUIET_END] = endMinutes.coerceIn(0, 1439)
        }
    }

    suspend fun updateLockScreenPrivate(context: Context, isPrivate: Boolean) {
        context.applicationContext.reminderDataStore.edit { prefs ->
            prefs[KEY_LOCK_SCREEN_PRIVATE] = isPrivate
        }
    }

    private fun toSettings(prefs: Preferences): ReminderSettings = ReminderSettings(
        soundChannelVersion = prefs[KEY_CHANNEL_VERSION] ?: 1,
        useCustomSound = prefs[KEY_USE_CUSTOM_SOUND] ?: false,
        customSoundFileName = prefs[KEY_CUSTOM_SOUND_FILE],
        customSoundDisplayName = prefs[KEY_CUSTOM_SOUND_NAME],
        quietHoursEnabled = prefs[KEY_QUIET_ENABLED] ?: false,
        quietStartMinutes = prefs[KEY_QUIET_START] ?: (22 * 60),
        quietEndMinutes = prefs[KEY_QUIET_END] ?: (7 * 60),
        dateOnlyReminderMinutes = prefs[KEY_DATE_ONLY_MINUTES] ?: (9 * 60),
        lockScreenPrivate = prefs[KEY_LOCK_SCREEN_PRIVATE] ?: true,
    )
}

package com.smlist.app.ui.settings

import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.smlist.app.R
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.prefs.ReminderPreferences
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.data.prefs.ThemeMode
import com.smlist.app.domain.BackupParseResult
import com.smlist.app.domain.QuietHoursEvaluator
import com.smlist.app.domain.TaskJsonBackup
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.security.AppLockHelper
import com.smlist.app.ui.logo.SmMarkTile
import com.smlist.app.widget.SmsListWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: ReminderSettings,
    onBack: () -> Unit,
    onOpenRemindersSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bannerMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val resultMessage = withContext(Dispatchers.IO) {
                runCatching {
                    val db = SmsListDatabase.getInstance(context.applicationContext)
                    val json = TaskJsonBackup.exportFromDatabase(db)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not open file for writing.")
                    "Exported tasks offline to JSON."
                }.getOrElse { "Export failed: could not write file." }
            }
            bannerMessage = resultMessage
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val resultMessage = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(Charsets.UTF_8)
                    } ?: return@withContext "Import failed: could not read selected file."

                    when (val parsed = TaskJsonBackup.parseFromJson(text)) {
                        is BackupParseResult.Failure -> "Error: ${parsed.reason}"
                        is BackupParseResult.Success -> {
                            val db = SmsListDatabase.getInstance(context.applicationContext)
                            val summary = TaskJsonBackup.importIntoDatabase(db, parsed.payload)
                            val freshSettings = ReminderPreferences.get(context.applicationContext)
                            ReminderAlarmScheduler.reconcileAllFutureAlarms(
                                context = context.applicationContext,
                                db = db,
                                settings = freshSettings,
                                recalculateWallClock = true,
                            )
                            SmsListWidgetUpdater.refreshAllSuspend(context.applicationContext)
                            "Imported ${summary.tasksCount} tasks and ${summary.categoriesCount} categories."
                        }
                    }
                }.getOrElse { "Import failed: could not read the selected file." }
            }
            bannerMessage = resultMessage
        }
    }

    fun pickDateOnlyReminderTime() {
        TimePickerDialog(
            context,
            { _, hour, minute ->
                scope.launch {
                    val mins = hour * 60 + minute
                    ReminderPreferences.updateDateOnlyReminderMinutes(context, mins)
                    val db = SmsListDatabase.getInstance(context.applicationContext)
                    val updated = ReminderPreferences.get(context.applicationContext)
                    ReminderAlarmScheduler.reconcileAllFutureAlarms(
                        context = context.applicationContext,
                        db = db,
                        settings = updated,
                        recalculateWallClock = true,
                    )
                    bannerMessage = "Date-only reminder default updated to ${QuietHoursEvaluator.formatMinutesOfDay(mins)}."
                }
            },
            settings.dateOnlyReminderMinutes / 60,
            settings.dateOnlyReminderMinutes % 60,
            false,
        ).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_back), color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text = stringResource(R.string.settings_title),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (bannerMessage != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = bannerMessage!!,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // 1. Appearance (Light / Dark / Follow device)
            SettingsCard(title = stringResource(R.string.settings_appearance)) {
                Text(
                    text = stringResource(R.string.settings_appearance_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeOptionButton(
                        label = stringResource(R.string.theme_system),
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { scope.launch { ReminderPreferences.updateThemeMode(context, ThemeMode.SYSTEM) } },
                    )
                    ThemeOptionButton(
                        label = stringResource(R.string.theme_light),
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { scope.launch { ReminderPreferences.updateThemeMode(context, ThemeMode.LIGHT) } },
                    )
                    ThemeOptionButton(
                        label = stringResource(R.string.theme_dark),
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { scope.launch { ReminderPreferences.updateThemeMode(context, ThemeMode.DARK) } },
                    )
                }
            }

            // 2. Reminders, sound, quiet hours & date-only default time
            SettingsCard(title = stringResource(R.string.reminders_setup_title)) {
                Text(
                    text = "Permissions, exact timing, custom tone, quiet hours, and Samsung battery steps.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenRemindersSetup,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_open_reminders_setup)) }

                    OutlinedButton(
                        onClick = { pickDateOnlyReminderTime() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Date-only time: ${QuietHoursEvaluator.formatMinutesOfDay(settings.dateOnlyReminderMinutes)}",
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // 3. Privacy & App Lock (D7 / S10)
            SettingsCard(title = stringResource(R.string.settings_privacy_lock)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_app_lock_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_app_lock_desc),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    Switch(
                        checked = settings.appLockEnabled,
                        modifier = Modifier.semantics { contentDescription = "App lock" },
                        onCheckedChange = { enable ->
                            if (!enable) {
                                scope.launch { ReminderPreferences.updateAppLockEnabled(context, false) }
                                bannerMessage = "App lock turned off."
                            } else {
                                if (!AppLockHelper.canAuthenticate(context)) {
                                    bannerMessage = "Set a phone PIN, pattern, or biometric lock in Android Settings first."
                                } else {
                                    val activity = context as? FragmentActivity
                                    if (activity != null) {
                                        AppLockHelper.authenticate(
                                            activity = activity,
                                            title = "Enable Sms List app lock",
                                            subtitle = "Confirm your fingerprint, face, or device PIN",
                                            onSuccess = {
                                                scope.launch {
                                                    ReminderPreferences.updateAppLockEnabled(context, true)
                                                    bannerMessage = "App lock enabled."
                                                }
                                            },
                                            onError = { msg -> bannerMessage = "Could not enable app lock: $msg" },
                                        )
                                    }
                                }
                            }
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_hide_recents_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.settings_hide_recents_desc),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    Switch(
                        checked = settings.hideInRecents,
                        modifier = Modifier.semantics { contentDescription = "Hide in recent apps" },
                        onCheckedChange = { enabled ->
                            scope.launch { ReminderPreferences.updateHideInRecents(context, enabled) }
                        },
                    )
                }
            }

            // 4. Offline Export & Import (D5)
            SettingsCard(title = stringResource(R.string.settings_data_transfer)) {
                Text(
                    text = stringResource(R.string.settings_data_transfer_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            exportLauncher.launch("sms-list-backup-${LocalDate.now()}.json")
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_export_json)) }

                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_import_json),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun AppLockGateScreen(
    onUnlockClick: () -> Unit,
    errorMessage: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SmMarkTile(size = 80.dp)
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.app_lock_gate_title),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.app_lock_gate_subtitle),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 14.sp,
        )
        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onUnlockClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.action_unlock), fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun ThemeOptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { this.selected = true },
        ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { this.selected = false },
        ) { Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp) }
    }
}

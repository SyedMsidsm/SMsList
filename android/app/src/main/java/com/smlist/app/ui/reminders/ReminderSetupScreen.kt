package com.smlist.app.ui.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.smlist.app.R
import com.smlist.app.data.prefs.ReminderPreferences
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.domain.QuietHoursEvaluator
import com.smlist.app.reminders.AudioImportResult
import com.smlist.app.reminders.CustomAudioImporter
import com.smlist.app.reminders.ReminderNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderSetupScreen(
    settings: ReminderSettings,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var refreshTick by remember { mutableStateOf(0) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val status = remember(settings, refreshTick) {
        ReminderNotificationHelper.readStatus(context, settings)
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        refreshTick++
        statusBanner = if (granted) {
            "Notification permission granted."
        } else {
            "Notifications are off. You can still use tasks normally and enable notifications in system Settings anytime."
        }
    }

    // S7: Native picker accepting audio/* (plus fallback validation if user picks a broken or non-audio file).
    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                CustomAudioImporter.importAndValidate(context, uri)
            }
            when (result) {
                is AudioImportResult.Success -> {
                    val updated = ReminderPreferences.selectCustomSound(
                        context = context,
                        fileName = result.fileName,
                        displayName = result.displayName,
                    )
                    ReminderNotificationHelper.ensureChannels(context, updated)
                    refreshTick++
                    statusBanner = "Custom sound saved locally (${result.displayName}). Tap Test reminder to hear it."
                }
                is AudioImportResult.Failure -> {
                    val fallback = ReminderPreferences.selectBuiltInSound(context)
                    ReminderNotificationHelper.ensureChannels(context, fallback)
                    refreshTick++
                    statusBanner = result.reason
                }
            }
        }
    }

    fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        runCatching { context.startActivity(intent) }.onFailure { openAppSettings() }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
            )
            runCatching { context.startActivity(intent) }.onFailure { openAppSettings() }
        } else {
            openAppSettings()
        }
    }

    fun openActiveChannelSettings() {
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(
                Settings.EXTRA_CHANNEL_ID,
                ReminderNotificationHelper.soundingChannelId(settings.soundChannelVersion),
            )
        }
        runCatching { context.startActivity(intent) }.onFailure { openNotificationSettings() }
    }

    fun pickQuietTime(isStart: Boolean) {
        val current = if (isStart) settings.quietStartMinutes else settings.quietEndMinutes
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val newMinutes = hour * 60 + minute
                scope.launch {
                    ReminderPreferences.updateQuietHours(
                        context = context,
                        enabled = settings.quietHoursEnabled,
                        startMinutes = if (isStart) newMinutes else settings.quietStartMinutes,
                        endMinutes = if (isStart) settings.quietEndMinutes else newMinutes,
                    )
                    refreshTick++
                }
            },
            current / 60,
            current % 60,
            false,
        ).show()
    }

    val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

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
                text = stringResource(R.string.reminders_setup_title),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp,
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
            if (statusBanner != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = statusBanner!!,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // 1. Notification permission (distinct state)
            StatusSectionCard(
                title = "1. Notification permission",
                stateText = if (status.notificationsAllowed) {
                    "Allowed"
                } else {
                    "Off — reminders cannot appear (tasks still work normally)"
                },
                detail = if (status.activeChannelBlockedOrSilent && status.notificationsAllowed) {
                    "Warning: The active reminder channel is muted or disabled in Android system settings."
                } else {
                    null
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!status.notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(
                            onClick = { notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Allow notifications") }
                    }
                    OutlinedButton(
                        onClick = { openNotificationSettings() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("System settings", color = MaterialTheme.colorScheme.onSurface) }
                }
            }

            // 2. Precise timing (distinct state, D4)
            StatusSectionCard(
                title = "2. Precise timing (Alarms & reminders)",
                stateText = if (status.exactAlarmsAllowed) {
                    "Exact (uses Android AlarmClock)"
                } else {
                    "Approximate — exact-alarm access is off"
                },
                detail = if (status.exactAlarmsAllowed) {
                    "Reminders fire on time and show an alarm icon in the status bar."
                } else {
                    "Reminders are scheduled approximately until Alarms & reminders access is enabled."
                },
            ) {
                OutlinedButton(
                    onClick = { openExactAlarmSettings() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = if (status.exactAlarmsAllowed) "Check alarm access" else "Allow exact alarms",
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // 3. Sound configuration & Test reminder (distinct state, Block 6 + S7)
            StatusSectionCard(
                title = "3. Reminder sound",
                stateText = if (settings.useCustomSound && settings.customSoundDisplayName != null) {
                    "Custom: ${settings.customSoundDisplayName}"
                } else {
                    "Built-in Sms List chime"
                },
                detail = status.soundFallbackMessage
                    ?: "Channel v${settings.soundChannelVersion}. Custom audio is copied locally (max 10 MB) so it keeps playing even if the original file moves.",
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            statusBanner = ReminderNotificationHelper.postTestReminder(context, settings)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Test reminder") }

                    OutlinedButton(
                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Choose audio", color = MaterialTheme.colorScheme.onSurface) }

                    if (settings.useCustomSound) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val updated = ReminderPreferences.selectBuiltInSound(context)
                                    ReminderNotificationHelper.ensureChannels(context, updated)
                                    refreshTick++
                                    statusBanner = "Switched back to the built-in Sms List chime."
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Use built-in", color = MaterialTheme.colorScheme.onSurface) }
                    }

                    OutlinedButton(
                        onClick = { openActiveChannelSettings() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Channel settings", color = MaterialTheme.colorScheme.onSurface) }
                }
            }

            // 4. Quiet hours (Block 6)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "4. Quiet hours",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (status.inQuietHoursNow) {
                                    "Active right now — reminders arrive silently"
                                } else if (settings.quietHoursEnabled) {
                                    "Enabled (${QuietHoursEvaluator.formatMinutesOfDay(settings.quietStartMinutes)} – ${QuietHoursEvaluator.formatMinutesOfDay(settings.quietEndMinutes)})"
                                } else {
                                    "Off"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                        Switch(
                            checked = settings.quietHoursEnabled,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    ReminderPreferences.updateQuietHours(
                                        context = context,
                                        enabled = checked,
                                        startMinutes = settings.quietStartMinutes,
                                        endMinutes = settings.quietEndMinutes,
                                    )
                                    refreshTick++
                                }
                            },
                        )
                    }
                    Text(
                        text = "Silences reminder sound and vibration (including snoozes) using a silent channel. No catch-up sound burst plays when quiet hours end.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { pickQuietTime(isStart = true) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "Start: ${QuietHoursEvaluator.formatMinutesOfDay(settings.quietStartMinutes)}",
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        OutlinedButton(
                            onClick = { pickQuietTime(isStart = false) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "End: ${QuietHoursEvaluator.formatMinutesOfDay(settings.quietEndMinutes)}",
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // 5. Lock-screen privacy (S5 / D6)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "5. Lock-screen privacy",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (settings.lockScreenPrivate) {
                                "On — lock screen shows \"Task reminder\" until unlocked"
                            } else {
                                "Off — task titles can show on lock screen"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Switch(
                        checked = settings.lockScreenPrivate,
                        onCheckedChange = { checked ->
                            scope.launch {
                                ReminderPreferences.updateLockScreenPrivate(context, checked)
                                refreshTick++
                            }
                        },
                    )
                }
            }

            // 6. Battery optimisation guide (tailored for Samsung Galaxy One UI)
            StatusSectionCard(
                title = "6. Battery & background reliability",
                stateText = if (status.batteryOptimizationIgnored) {
                    "Unrestricted (recommended)"
                } else {
                    "Optimized — background alarms may be delayed"
                },
                detail = if (isSamsung) {
                    "Samsung Galaxy (One UI) steps:\n" +
                        "1. Tap Open app battery settings below → Battery → select Unrestricted.\n" +
                        "2. Open Phone Settings → Battery → Background usage limits → Never auto sleeping apps → add Sms List."
                } else {
                    "To prevent ${Build.MANUFACTURER} battery saver from delaying reminders, open App Info → Battery and set Sms List to Unrestricted."
                },
            ) {
                OutlinedButton(
                    onClick = { openAppSettings() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Open app battery settings", color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StatusSectionCard(
    title: String,
    stateText: String,
    detail: String?,
    actions: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stateText,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
            actions()
        }
    }
}

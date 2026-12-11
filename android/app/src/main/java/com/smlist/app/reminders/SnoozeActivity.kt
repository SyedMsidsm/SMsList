package com.smlist.app.reminders

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.domain.SnoozeCalculator
import com.smlist.app.domain.SnoozePlanResult
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.ui.theme.SmsListTheme
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * S3: Non-exported Snooze picker launched from notification "Snooze..." or Task Details.
 * Supports 5/10/30/60 min presets, custom minutes, and custom future date/time.
 * Never moves the task's deadline; warns clearly if snoozed past the deadline.
 */
class SnoozeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val taskId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID)
        val occurrenceId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID)
        val reminderId = intent.getStringExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID)

        if (taskId == null || occurrenceId == null) {
            finish()
            return
        }

        val db = SmsListDatabase.getInstance(applicationContext)

        setContent {
            SmsListTheme {
                SnoozePickerScreen(
                    db = db,
                    taskId = taskId,
                    occurrenceId = occurrenceId,
                    reminderId = reminderId,
                    onDone = { finish() },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnoozePickerScreen(
    db: SmsListDatabase,
    taskId: String,
    occurrenceId: String,
    reminderId: String?,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var task by remember { mutableStateOf<TaskEntity?>(null) }
    var occurrence by remember { mutableStateOf<TaskOccurrenceEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }

    var selectedPresetMinutes by remember { mutableStateOf<Int?>(10) }
    var customMinutesText by remember { mutableStateOf("") }
    var customDateTime by remember { mutableStateOf<LocalDateTime?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(taskId, occurrenceId) {
        task = db.taskDao().getById(taskId)
        occurrence = db.occurrenceDao().getById(occurrenceId)
        loaded = true
    }

    if (loaded && (task == null || occurrence == null)) {
        LaunchedEffect(Unit) { onDone() }
        return
    }

    val effectiveDeadlineDate = occurrence?.deadlineLocalDate ?: task?.deadlineLocalDate
    val effectiveDeadlineTime = occurrence?.deadlineLocalTime ?: task?.deadlineLocalTime
    val nowMs = System.currentTimeMillis()

    val previewPlan: SnoozePlanResult? = when {
        customDateTime != null -> SnoozeCalculator.byCustomDateTime(
            targetLocalDateTime = customDateTime!!,
            nowEpochMs = nowMs,
            deadlineLocalDate = effectiveDeadlineDate,
            deadlineLocalTime = effectiveDeadlineTime,
        )
        customMinutesText.isNotBlank() -> {
            val mins = customMinutesText.toIntOrNull() ?: -1
            SnoozeCalculator.byDuration(
                minutes = mins,
                nowEpochMs = nowMs,
                deadlineLocalDate = effectiveDeadlineDate,
                deadlineLocalTime = effectiveDeadlineTime,
            )
        }
        selectedPresetMinutes != null -> SnoozeCalculator.byDuration(
            minutes = selectedPresetMinutes!!,
            nowEpochMs = nowMs,
            deadlineLocalDate = effectiveDeadlineDate,
            deadlineLocalTime = effectiveDeadlineTime,
        )
        else -> null
    }

    fun applySnooze() {
        val plan = previewPlan
        if (plan == null) {
            errorMessage = "Choose a snooze duration or pick a future date and time."
            return
        }
        if (plan is SnoozePlanResult.Invalid) {
            errorMessage = plan.message
            return
        }
        val valid = plan as SnoozePlanResult.Valid
        scope.launch {
            val now = System.currentTimeMillis()
            val existing = reminderId?.let { db.reminderDao().getById(it) }
            val saved: ReminderEntity = if (existing != null && existing.occurrenceId == occurrenceId) {
                existing.copy(
                    triggerAtEpochMs = valid.snoozedUntilEpochMs,
                    snoozedUntilEpochMs = valid.snoozedUntilEpochMs,
                    deliveryState = ReminderDeliveryState.SNOOZED,
                    updatedAtEpochMs = now,
                ).also { db.reminderDao().update(it) }
            } else {
                ReminderEntity(
                    occurrenceId = occurrenceId,
                    anchorType = ReminderAnchorType.CUSTOM,
                    triggerAtEpochMs = valid.snoozedUntilEpochMs,
                    snoozedUntilEpochMs = valid.snoozedUntilEpochMs,
                    deliveryState = ReminderDeliveryState.SNOOZED,
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                ).also { db.reminderDao().insert(it) }
            }

            if (reminderId != null) {
                ReminderNotificationHelper.cancelNotification(context, reminderId)
            }
            val precision = ReminderAlarmScheduler.schedule(context, saved)
            val untilText = SnoozeCalculator.formatSnoozedUntil(valid.snoozedUntilEpochMs)
            val suffix = if (precision == ScheduledPrecision.APPROXIMATE) " (approximate)" else ""
            Toast.makeText(context, "Snoozed until $untilText$suffix", Toast.LENGTH_LONG).show()
            onDone()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.snooze_title),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
        )
        task?.let { t ->
            Text(
                text = t.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            )
            val dl = TaskScheduleValidator.formatDeadline(effectiveDeadlineDate, effectiveDeadlineTime)
            if (dl != null) {
                Text(
                    text = "Deadline stays unchanged: $dl",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Error: $errorMessage",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        Text(
            text = "Presets",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SnoozeCalculator.PRESET_MINUTES.forEach { mins ->
                val label = if (mins == 60) "1 hour" else "$mins min"
                val isSelected = selectedPresetMinutes == mins && customMinutesText.isBlank() && customDateTime == null
                if (isSelected) {
                    Button(
                        onClick = {
                            selectedPresetMinutes = mins
                            customMinutesText = ""
                            customDateTime = null
                            errorMessage = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(label) }
                } else {
                    OutlinedButton(
                        onClick = {
                            selectedPresetMinutes = mins
                            customMinutesText = ""
                            customDateTime = null
                            errorMessage = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(label, color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }

        OutlinedTextField(
            value = customMinutesText,
            onValueChange = {
                customMinutesText = it.filter { ch -> ch.isDigit() }
                if (customMinutesText.isNotBlank()) {
                    selectedPresetMinutes = null
                    customDateTime = null
                }
                errorMessage = null
            },
            label = { Text("Custom duration (minutes)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedButton(
            onClick = {
                val init = customDateTime ?: LocalDateTime.now().plusMinutes(15).withSecond(0).withNano(0)
                DatePickerDialog(
                    context,
                    { _, y, m, d ->
                        val date = LocalDate.of(y, m + 1, d)
                        TimePickerDialog(
                            context,
                            { _, h, min ->
                                customDateTime = LocalDateTime.of(date, LocalTime.of(h, min))
                                selectedPresetMinutes = null
                                customMinutesText = ""
                                errorMessage = null
                            },
                            init.hour,
                            init.minute,
                            false,
                        ).show()
                    },
                    init.year,
                    init.monthValue - 1,
                    init.dayOfMonth,
                ).show()
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = "Pick custom date & time",
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (previewPlan is SnoozePlanResult.Valid) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (previewPlan.isAfterDeadline) 2.dp else 1.dp,
                    color = if (previewPlan.isAfterDeadline) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Snoozed until: ${SnoozeCalculator.formatSnoozedUntil(previewPlan.snoozedUntilEpochMs)}",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (previewPlan.isAfterDeadline) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Warning: This snooze time is after the task's deadline. The deadline will not move.",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onDone,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface)
            }
            Button(
                onClick = { applySnooze() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_snooze_confirm))
            }
        }
    }
}

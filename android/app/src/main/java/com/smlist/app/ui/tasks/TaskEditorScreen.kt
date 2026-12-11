package com.smlist.app.ui.tasks

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.data.model.ReminderAnchorType
import com.smlist.app.data.model.RepeatRuleType
import com.smlist.app.domain.ConflictDetector
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.domain.ValidationResult
import com.smlist.app.reminders.ReminderNotificationHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ReminderDraft(
    val anchorType: ReminderAnchorType,
    val offsetMinutes: Int = 0,
    val customLocalDateTime: String? = null,
)

data class TaskDraft(
    val title: String,
    val notes: String,
    val categoryId: String?,
    val importance: Importance,
    val estimatedMinutes: Int?,
    val startLocalDateTime: String?,
    val deadlineLocalDate: String?,
    val deadlineLocalTime: String?,
    val repeatRuleType: RepeatRuleType? = null,
    val weekdaysMask: Int = 0,
    val intervalDays: Int? = null,
    val repeatEndDateIso: String? = null,
    val reminders: List<ReminderDraft> = emptyList(),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    existingTask: TaskEntity?,
    existingSeries: RecurringSeriesEntity? = null,
    existingReminders: List<ReminderEntity> = emptyList(),
    initialTitle: String = "",
    categories: List<CategoryEntity>,
    onCreateCategory: (String, onCreated: (String) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onSave: (TaskDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var title by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.title ?: initialTitle)
    }
    var notes by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.notes ?: "")
    }
    var categoryId by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.categoryId)
    }
    var importanceName by rememberSaveable(existingTask?.id) {
        mutableStateOf((existingTask?.importance ?: Importance.MEDIUM).name)
    }
    var estimateText by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.estimatedMinutes?.toString() ?: "")
    }
    var startLocalDateTime by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.startLocalDateTime)
    }
    var deadlineLocalDate by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.deadlineLocalDate)
    }
    var deadlineLocalTime by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingTask?.deadlineLocalTime)
    }
    var repeatTypeName by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingSeries?.ruleType?.name)
    }
    var weekdaysMask by rememberSaveable(existingTask?.id) {
        mutableStateOf(
            existingSeries?.weekdaysMask
                ?: RecurrenceEngine.weekdayBit(LocalDate.now().dayOfWeek),
        )
    }
    var intervalDaysText by rememberSaveable(existingTask?.id) {
        mutableStateOf((existingSeries?.intervalDays ?: 2).toString())
    }
    var repeatEndDateIso by rememberSaveable(existingTask?.id) {
        mutableStateOf(existingSeries?.endDateIso)
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var reminderNotice by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewCategoryDialog by rememberSaveable { mutableStateOf(false) }
    var reminders by androidx.compose.runtime.remember(existingTask?.id, existingReminders) {
        mutableStateOf(
            existingReminders.map {
                ReminderDraft(
                    anchorType = it.anchorType,
                    offsetMinutes = it.offsetMinutes,
                    customLocalDateTime = it.customLocalDateTime,
                )
            },
        )
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        reminderNotice = if (granted) {
            null
        } else {
            "Notifications are off — your reminder is saved, and you can enable notifications anytime in Reminders setup."
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (!ReminderNotificationHelper.hasNotificationPermission(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                reminderNotice = "Notifications are currently disabled in system settings."
            }
        }
    }

    fun addReminder(draft: ReminderDraft) {
        val check = ReminderPlanner.computeTrigger(
            anchorType = draft.anchorType,
            offsetMinutes = draft.offsetMinutes,
            customLocalDateTime = draft.customLocalDateTime,
            startLocalDateTime = startLocalDateTime,
            deadlineLocalDate = deadlineLocalDate,
            deadlineLocalTime = deadlineLocalTime,
        )
        if (check is ReminderPlanResult.Invalid) {
            errorMessage = check.message
            return
        }
        errorMessage = null
        if (draft !in reminders) {
            reminders = reminders + draft
        }
        requestNotificationPermissionIfNeeded()
    }

    val importance = Importance.valueOf(importanceName)
    val repeatRuleType = repeatTypeName?.let { RepeatRuleType.valueOf(it) }

    val fitWarning = ConflictDetector.checkEstimateFit(
        title = title.trim(),
        startLocalDateTime = startLocalDateTime,
        deadlineLocalDate = deadlineLocalDate,
        deadlineLocalTime = deadlineLocalTime,
        estimatedMinutes = estimateText.trim().toIntOrNull(),
    )

    fun parseEstimateOrError(): Pair<Int?, String?> {
        val trimmed = estimateText.trim()
        if (trimmed.isEmpty()) return null to null
        val parsed = trimmed.toIntOrNull()
        if (parsed == null || parsed <= 0) {
            return null to "Estimated duration must be a whole number of minutes greater than 0."
        }
        return parsed to null
    }

    fun attemptSave() {
        val (estimateMinutes, estimateError) = parseEstimateOrError()
        if (estimateError != null) {
            errorMessage = estimateError
            return
        }
        val parsedInterval = if (repeatRuleType == RepeatRuleType.EVERY_N_DAYS) {
            val n = intervalDaysText.trim().toIntOrNull()
            if (n == null || n < 2) {
                errorMessage = "Repeat interval must be at least 2 days."
                return
            }
            n
        } else {
            null
        }
        if (repeatRuleType == RepeatRuleType.WEEKDAYS && weekdaysMask == 0) {
            errorMessage = "Select at least one weekday for the repeat schedule."
            return
        }

        // Validate every configured reminder still has its required start/deadline anchor.
        for (rem in reminders) {
            val check = ReminderPlanner.computeTrigger(
                anchorType = rem.anchorType,
                offsetMinutes = rem.offsetMinutes,
                customLocalDateTime = rem.customLocalDateTime,
                startLocalDateTime = startLocalDateTime,
                deadlineLocalDate = deadlineLocalDate,
                deadlineLocalTime = deadlineLocalTime,
            )
            if (check is ReminderPlanResult.Invalid) {
                errorMessage = check.message
                return
            }
        }

        when (
            val result = TaskScheduleValidator.validate(
                title = title,
                estimatedMinutes = estimateMinutes,
                startLocalDateTime = startLocalDateTime,
                deadlineLocalDate = deadlineLocalDate,
                deadlineLocalTime = deadlineLocalTime,
            )
        ) {
            is ValidationResult.Invalid -> {
                errorMessage = result.message
            }
            ValidationResult.Valid -> {
                errorMessage = null
                onSave(
                    TaskDraft(
                        title = title.trim(),
                        notes = notes.trim(),
                        categoryId = categoryId,
                        importance = importance,
                        estimatedMinutes = estimateMinutes,
                        startLocalDateTime = startLocalDateTime,
                        deadlineLocalDate = deadlineLocalDate,
                        deadlineLocalTime = deadlineLocalTime,
                        repeatRuleType = repeatRuleType,
                        weekdaysMask = if (repeatRuleType == RepeatRuleType.WEEKDAYS) weekdaysMask else 0,
                        intervalDays = parsedInterval,
                        repeatEndDateIso = if (repeatRuleType != null) repeatEndDateIso else null,
                        reminders = reminders,
                    ),
                )
            }
        }
    }

    fun pickStartDateTime() {
        val initial = startLocalDateTime?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
            ?: LocalDateTime.now().withSecond(0).withNano(0)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val pickedDate = LocalDate.of(year, month + 1, dayOfMonth)
                TimePickerDialog(
                    context,
                    { _, hourOfDay, minute ->
                        startLocalDateTime = LocalDateTime.of(
                            pickedDate,
                            LocalTime.of(hourOfDay, minute),
                        ).toString()
                        errorMessage = null
                    },
                    initial.hour,
                    initial.minute,
                    false,
                ).show()
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
        ).show()
    }

    fun pickDeadlineDate() {
        val initial = deadlineLocalDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                deadlineLocalDate = LocalDate.of(year, month + 1, dayOfMonth).toString()
                errorMessage = null
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
        ).show()
    }

    fun pickDeadlineTime() {
        val initial = deadlineLocalTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            ?: LocalTime.of(18, 0)
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                if (deadlineLocalDate == null) {
                    deadlineLocalDate = LocalDate.now().toString()
                }
                deadlineLocalTime = LocalTime.of(hourOfDay, minute).toString()
                errorMessage = null
            },
            initial.hour,
            initial.minute,
            false,
        ).show()
    }

    fun pickRepeatEndDate() {
        val initial = repeatEndDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now().plusMonths(1)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                repeatEndDateIso = LocalDate.of(year, month + 1, dayOfMonth).toString()
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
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
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                )
            }
            Text(
                text = stringResource(
                    if (existingTask == null) R.string.editor_title_new else R.string.editor_title_edit,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Button(
                onClick = { attemptSave() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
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
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            if (fitWarning != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Schedule warning: $fitWarning",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorMessage = null
                },
                label = { Text(stringResource(R.string.label_title)) },
                placeholder = { Text(stringResource(R.string.task_title_hint)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.label_notes)) },
                placeholder = { Text(stringResource(R.string.notes_hint)) },
                minLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel(stringResource(R.string.label_importance))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Importance.entries.forEach { option ->
                    MonochromeChoiceButton(
                        label = option.displayLabel(),
                        selected = importance == option,
                        onClick = { importanceName = option.name },
                    )
                }
            }

            SectionLabel(stringResource(R.string.label_category))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonochromeChoiceButton(
                    label = stringResource(R.string.category_uncategorized),
                    selected = categoryId == null,
                    onClick = { categoryId = null },
                )
                categories.forEach { cat ->
                    MonochromeChoiceButton(
                        label = cat.name,
                        selected = categoryId == cat.id,
                        onClick = { categoryId = cat.id },
                    )
                }
                OutlinedButton(
                    onClick = { showNewCategoryDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_new_category),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
            }

            SectionLabel(stringResource(R.string.label_estimate))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 45, 60).forEach { mins ->
                    MonochromeChoiceButton(
                        label = "${mins}m",
                        selected = estimateText.trim() == mins.toString(),
                        onClick = {
                            estimateText = mins.toString()
                            errorMessage = null
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = estimateText,
                    onValueChange = {
                        estimateText = it.filter { ch -> ch.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.estimate_minutes_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                if (estimateText.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            estimateText = ""
                            errorMessage = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            SchedulePickerCard(
                label = stringResource(R.string.label_start),
                value = TaskScheduleValidator.formatStart(startLocalDateTime)
                    ?: stringResource(R.string.value_not_set),
                helperNote = null,
                primaryActionLabel = stringResource(R.string.action_pick_date_time),
                onPrimaryAction = { pickStartDateTime() },
                secondaryActionLabel = null,
                onSecondaryAction = null,
                showClear = startLocalDateTime != null,
                onClear = {
                    startLocalDateTime = null
                    errorMessage = null
                },
            )

            SchedulePickerCard(
                label = stringResource(R.string.label_deadline),
                value = TaskScheduleValidator.formatDeadline(deadlineLocalDate, deadlineLocalTime)
                    ?: stringResource(R.string.value_not_set),
                helperNote = if (deadlineLocalDate != null && deadlineLocalTime == null) {
                    stringResource(R.string.date_only_reminder_note)
                } else {
                    null
                },
                primaryActionLabel = stringResource(R.string.action_pick_date),
                onPrimaryAction = { pickDeadlineDate() },
                secondaryActionLabel = stringResource(R.string.action_pick_time),
                onSecondaryAction = { pickDeadlineTime() },
                showClear = deadlineLocalDate != null || deadlineLocalTime != null,
                onClear = {
                    deadlineLocalDate = null
                    deadlineLocalTime = null
                    errorMessage = null
                },
            )

            // Repeat schedule (Block 4, D9 approved: daily, weekdays, weekly, monthly, every N days, end date)
            SectionLabel(stringResource(R.string.label_repeat))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MonochromeChoiceButton(
                    label = stringResource(R.string.repeat_none),
                    selected = repeatRuleType == null,
                    onClick = { repeatTypeName = null },
                )
                MonochromeChoiceButton(
                    label = "Daily",
                    selected = repeatRuleType == RepeatRuleType.DAILY,
                    onClick = { repeatTypeName = RepeatRuleType.DAILY.name },
                )
                MonochromeChoiceButton(
                    label = "Weekdays",
                    selected = repeatRuleType == RepeatRuleType.WEEKDAYS,
                    onClick = { repeatTypeName = RepeatRuleType.WEEKDAYS.name },
                )
                MonochromeChoiceButton(
                    label = "Weekly",
                    selected = repeatRuleType == RepeatRuleType.WEEKLY,
                    onClick = { repeatTypeName = RepeatRuleType.WEEKLY.name },
                )
                MonochromeChoiceButton(
                    label = "Monthly",
                    selected = repeatRuleType == RepeatRuleType.MONTHLY,
                    onClick = { repeatTypeName = RepeatRuleType.MONTHLY.name },
                )
                MonochromeChoiceButton(
                    label = "Every N days",
                    selected = repeatRuleType == RepeatRuleType.EVERY_N_DAYS,
                    onClick = { repeatTypeName = RepeatRuleType.EVERY_N_DAYS.name },
                )
            }

            if (repeatRuleType == RepeatRuleType.WEEKDAYS) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        DayOfWeek.MONDAY to "Mon",
                        DayOfWeek.TUESDAY to "Tue",
                        DayOfWeek.WEDNESDAY to "Wed",
                        DayOfWeek.THURSDAY to "Thu",
                        DayOfWeek.FRIDAY to "Fri",
                        DayOfWeek.SATURDAY to "Sat",
                        DayOfWeek.SUNDAY to "Sun",
                    ).forEach { (dow, label) ->
                        MonochromeChoiceButton(
                            label = label,
                            selected = RecurrenceEngine.isWeekdaySelected(weekdaysMask, dow),
                            onClick = {
                                weekdaysMask = RecurrenceEngine.toggleWeekday(weekdaysMask, dow)
                                errorMessage = null
                            },
                        )
                    }
                }
            }

            if (repeatRuleType == RepeatRuleType.EVERY_N_DAYS) {
                OutlinedTextField(
                    value = intervalDaysText,
                    onValueChange = {
                        intervalDaysText = it.filter { ch -> ch.isDigit() }
                        errorMessage = null
                    },
                    label = { Text(stringResource(R.string.repeat_interval_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (repeatRuleType != null) {
                SchedulePickerCard(
                    label = stringResource(R.string.label_repeat_end_date),
                    value = TaskScheduleValidator.formatDeadline(repeatEndDateIso, null)
                        ?: stringResource(R.string.repeat_no_end),
                    helperNote = null,
                    primaryActionLabel = stringResource(R.string.action_pick_date),
                    onPrimaryAction = { pickRepeatEndDate() },
                    secondaryActionLabel = null,
                    onSecondaryAction = null,
                    showClear = repeatEndDateIso != null,
                    onClear = { repeatEndDateIso = null },
                )
            }

            // Reminders (Block 5)
            SectionLabel(stringResource(R.string.label_reminders))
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
                    if (reminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.value_no_reminders),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    } else {
                        reminders.forEachIndexed { idx, rem ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = ReminderPlanner.describeRule(
                                        rem.anchorType,
                                        rem.offsetMinutes,
                                        rem.customLocalDateTime,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(
                                    onClick = { reminders = reminders.filterIndexed { i, _ -> i != idx } },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Remove", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
                                }
                            }
                        }
                        if (!ReminderNotificationHelper.canScheduleExactAlarms(context)) {
                            Text(
                                text = "Timing is approximate until Alarms & reminders access is enabled in Reminders setup.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                    }

                    if (reminderNotice != null) {
                        Text(
                            text = reminderNotice!!,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { addReminder(ReminderDraft(ReminderAnchorType.DEADLINE, 0)) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("At deadline", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) }

                        OutlinedButton(
                            onClick = { addReminder(ReminderDraft(ReminderAnchorType.DEADLINE, 15)) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("15m before due", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) }

                        OutlinedButton(
                            onClick = { addReminder(ReminderDraft(ReminderAnchorType.START, 0)) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("At start", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) }

                        OutlinedButton(
                            onClick = {
                                val init = LocalDateTime.now().plusMinutes(2).withSecond(0).withNano(0)
                                DatePickerDialog(
                                    context,
                                    { _, year, month, day ->
                                        val pickedDate = LocalDate.of(year, month + 1, day)
                                        TimePickerDialog(
                                            context,
                                            { _, hour, minute ->
                                                val custom = LocalDateTime.of(
                                                    pickedDate,
                                                    LocalTime.of(hour, minute),
                                                ).toString()
                                                addReminder(
                                                    ReminderDraft(
                                                        anchorType = ReminderAnchorType.CUSTOM,
                                                        offsetMinutes = 0,
                                                        customLocalDateTime = custom,
                                                    ),
                                                )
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
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("Custom time", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showNewCategoryDialog) {
        var newCatName by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.new_category_dialog_title)) },
            text = {
                OutlinedTextField(
                    value = newCatName,
                    onValueChange = { newCatName = it },
                    placeholder = { Text(stringResource(R.string.new_category_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newCatName.isNotBlank(),
                    onClick = {
                        val trimmed = newCatName.trim()
                        showNewCategoryDialog = false
                        onCreateCategory(trimmed) { createdId ->
                            categoryId = createdId
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_save),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
    )
}

@Composable
private fun MonochromeChoiceButton(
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
        ) {
            Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .semantics { this.selected = false },
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchedulePickerCard(
    label: String,
    value: String,
    helperNote: String?,
    primaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String?,
    onSecondaryAction: (() -> Unit)?,
    showClear: Boolean,
    onClear: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            )
            if (helperNote != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = helperNote,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = primaryActionLabel,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = onSecondaryAction,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = secondaryActionLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                        )
                    }
                }
                if (showClear) {
                    OutlinedButton(
                        onClick = onClear,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_clear),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

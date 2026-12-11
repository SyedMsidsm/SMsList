package com.smlist.app.ui.tasks

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.domain.NextTaskOrderer
import com.smlist.app.domain.NoteSegment
import com.smlist.app.domain.ReminderPlanner
import com.smlist.app.domain.SafeLinkParser
import com.smlist.app.domain.SnoozeCalculator
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.reminders.ReminderNotificationHelper
import com.smlist.app.reminders.SnoozeActivity
import java.time.LocalDateTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDetailsScreen(
    task: TaskEntity?,
    categoryName: String?,
    repeatLabel: String? = null,
    activeOccurrenceId: String? = null,
    reminders: List<ReminderEntity> = emptyList(),
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onTogglePin: (Boolean) -> Unit,
    onDeleteOccurrence: ((String) -> Unit)? = null,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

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
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_back),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                )
            }
            if (task != null) {
                Button(
                    onClick = onEdit,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_edit),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (task == null) {
            Text(
                text = stringResource(R.string.task_not_found),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp,
            )
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = task.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (task.isPinned) {
                            MetaTag(text = "Pinned")
                        }
                        if (repeatLabel != null) {
                            MetaTag(text = repeatLabel)
                        }
                        MetaTag(text = "Importance: ${task.importance.displayLabel()}")
                        MetaTag(text = categoryName ?: stringResource(R.string.category_uncategorized))
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    val isFutureStart = NextTaskOrderer.isFutureStart(task, LocalDateTime.now())
                    OutlinedButton(
                        onClick = { onTogglePin(!task.isPinned) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (task.isPinned) R.string.action_unpin else R.string.action_pin_do_first,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (task.isPinned && isFutureStart) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.pin_future_start_note),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DetailRow(
                        label = stringResource(R.string.label_start),
                        value = TaskScheduleValidator.formatStart(task.startLocalDateTime)
                            ?: stringResource(R.string.value_not_set),
                    )
                    DetailRow(
                        label = stringResource(R.string.label_deadline),
                        value = TaskScheduleValidator.formatDeadline(
                            task.deadlineLocalDate,
                            task.deadlineLocalTime,
                        ) ?: stringResource(R.string.value_not_set),
                    )
                    DetailRow(
                        label = stringResource(R.string.label_estimate),
                        value = TaskScheduleValidator.formatEstimate(task.estimatedMinutes)
                            ?: stringResource(R.string.value_unknown),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.label_notes),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (task.notes.isBlank()) {
                        Text(
                            text = stringResource(R.string.value_no_notes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                        )
                    } else {
                        SafeLinksText(
                            notes = task.notes,
                            onOpenSafeUrl = { url ->
                                // S6 belt-and-suspenders check before launching ACTION_VIEW.
                                if (SafeLinkParser.isAllowedUrl(url)) {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        context.startActivity(intent)
                                    } catch (_: ActivityNotFoundException) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.link_no_app_found),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            },
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.label_reminders),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    val activeReminders = reminders.filter {
                        it.deliveryState == ReminderDeliveryState.PENDING ||
                            it.deliveryState == ReminderDeliveryState.SNOOZED
                    }
                    if (activeReminders.isEmpty()) {
                        Text(
                            text = stringResource(R.string.value_no_reminders),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    } else {
                        val isExact = ReminderNotificationHelper.canScheduleExactAlarms(context)
                        activeReminders.forEach { rem ->
                            val label = if (rem.snoozedUntilEpochMs != null) {
                                "Snoozed until ${SnoozeCalculator.formatSnoozedUntil(rem.snoozedUntilEpochMs)}"
                            } else {
                                ReminderPlanner.describeRule(
                                    rem.anchorType,
                                    rem.offsetMinutes,
                                    rem.customLocalDateTime,
                                )
                            }
                            Text(
                                text = if (isExact) label else "$label (approximate)",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        if (activeOccurrenceId != null) {
                            OutlinedButton(
                                onClick = {
                                    val firstRem = activeReminders.first()
                                    val intent = Intent(context, SnoozeActivity::class.java).apply {
                                        putExtra(ReminderNotificationHelper.EXTRA_TASK_ID, task.id)
                                        putExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID, activeOccurrenceId)
                                        putExtra(ReminderNotificationHelper.EXTRA_REMINDER_ID, firstRem.id)
                                    }
                                    context.startActivity(intent)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_snooze),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showDeleteConfirm = true },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_delete_task),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDeleteConfirm) {
        val isRecurring = task?.seriesId != null
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    stringResource(
                        if (isRecurring) R.string.delete_recurring_title else R.string.delete_dialog_title,
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(
                            if (isRecurring) R.string.delete_recurring_message else R.string.delete_dialog_message,
                        ),
                    )
                    if (isRecurring && activeOccurrenceId != null && onDeleteOccurrence != null) {
                        OutlinedButton(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteOccurrence(activeOccurrenceId)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_delete_occurrence_only),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                            )
                        }
                    }
                    if (isRecurring) {
                        Button(
                            onClick = {
                                showDeleteConfirm = false
                                onDelete()
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_delete_whole_series),
                                fontSize = 14.sp,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (!isRecurring) {
                    TextButton(
                        onClick = {
                            showDeleteConfirm = false
                            onDelete()
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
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
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            lineHeight = 20.sp,
        )
    }
}

@Composable
private fun SafeLinksText(
    notes: String,
    onOpenSafeUrl: (String) -> Unit,
) {
    val segments = remember(notes) { SafeLinkParser.parse(notes) }
    val linkColor = MaterialTheme.colorScheme.onSurface

    val annotated = remember(segments, linkColor) {
        buildAnnotatedString {
            segments.forEach { segment ->
                when (segment) {
                    is NoteSegment.Plain -> append(segment.text)
                    is NoteSegment.SafeLink -> {
                        val link = LinkAnnotation.Clickable(
                            tag = "safe_link",
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = TextDecoration.Underline,
                                ),
                            ),
                            linkInteractionListener = { onOpenSafeUrl(segment.url) },
                        )
                        withLink(link) {
                            append(segment.text)
                        }
                    }
                }
            }
        }
    }

    Text(
        text = annotated,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    )
}

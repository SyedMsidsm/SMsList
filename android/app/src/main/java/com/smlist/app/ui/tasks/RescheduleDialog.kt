package com.smlist.app.ui.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.domain.RescheduleCalculator
import com.smlist.app.domain.ReschedulePreview
import com.smlist.app.domain.TaskScheduleValidator
import java.time.LocalDate
import java.time.LocalTime

data class RescheduleTarget(
    val title: String,
    val taskId: String,
    val occurrenceId: String?,
    val originalStartLocalDateTime: String?,
    val originalDeadlineLocalDate: String?,
    val originalDeadlineLocalTime: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RescheduleDialog(
    target: RescheduleTarget,
    onDismiss: () -> Unit,
    onConfirm: (ReschedulePreview) -> Unit,
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    var newDateIso by rememberSaveable(target.taskId, target.occurrenceId) {
        mutableStateOf(today.plusDays(1).toString())
    }
    var newTimeIso by rememberSaveable(target.taskId, target.occurrenceId) {
        mutableStateOf(target.originalDeadlineLocalTime)
    }

    val newDate = runCatching { LocalDate.parse(newDateIso) }.getOrDefault(today.plusDays(1))
    val newTime = newTimeIso?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    val preview = remember(target, newDate, newTime) {
        RescheduleCalculator.preview(
            originalStartLocalDateTime = target.originalStartLocalDateTime,
            originalDeadlineLocalDate = target.originalDeadlineLocalDate,
            originalDeadlineLocalTime = target.originalDeadlineLocalTime,
            newDeadlineLocalDate = newDate,
            newDeadlineLocalTime = newTime,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = "Reschedule \"${target.title}\"",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { newDateIso = today.toString() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Today", color = MaterialTheme.colorScheme.onSurface)
                    }
                    OutlinedButton(
                        onClick = { newDateIso = today.plusDays(1).toString() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Tomorrow", color = MaterialTheme.colorScheme.onSurface)
                    }
                    OutlinedButton(
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    newDateIso = LocalDate.of(year, month + 1, day).toString()
                                },
                                newDate.year,
                                newDate.monthValue - 1,
                                newDate.dayOfMonth,
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_pick_date),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val init = newTime ?: LocalTime.of(18, 0)
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    newTimeIso = LocalTime.of(hour, minute).toString()
                                },
                                init.hour,
                                init.minute,
                                false,
                            ).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_pick_time),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                // SPEC.md: Always show BOTH resulting start and deadline times before confirmation.
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Resulting schedule",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (preview.newStartLocalDateTime != null) {
                            Text(
                                text = "New start: ${TaskScheduleValidator.formatStart(preview.newStartLocalDateTime)}",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = "New deadline: ${
                                TaskScheduleValidator.formatDeadline(
                                    preview.newDeadlineLocalDate,
                                    preview.newDeadlineLocalTime,
                                )
                            }",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(preview) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_confirm_reschedule))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

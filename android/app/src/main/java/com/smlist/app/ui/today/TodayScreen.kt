package com.smlist.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.domain.OrderedTask
import com.smlist.app.domain.OverdueSeriesGroup
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.domain.TodayProjection
import com.smlist.app.ui.logo.SmMarkTile
import com.smlist.app.ui.tasks.MetaTag
import com.smlist.app.ui.tasks.RescheduleTarget
import com.smlist.app.ui.tasks.displayLabel
import com.smlist.app.ui.theme.SmsListColors
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    tasks: List<TaskEntity>,
    seriesById: Map<String, RecurringSeriesEntity>,
    occurrences: List<TaskOccurrenceEntity>,
    categoriesById: Map<String, CategoryEntity>,
    now: LocalDateTime,
    onTaskClick: (String) -> Unit,
    onPinTask: (String) -> Unit,
    onUnpinTask: (String) -> Unit,
    onCompleteItem: (taskId: String, occurrenceId: String?) -> Unit,
    onDeleteOccurrence: (occurrenceId: String) -> Unit = {},
    onRescheduleRequest: (RescheduleTarget) -> Unit,
    onOpenRemindersSetup: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pendingDeleteOccurrence by remember { mutableStateOf<Pair<String, String>?>(null) }
    val fullView = remember(tasks, seriesById, occurrences, now) {
        TodayProjection.build(tasks, seriesById, occurrences, now)
    }
    val plan = fullView.plan
    val dateHeader = remember(now.toLocalDate()) {
        now.toLocalDate().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    }
    val hasOverdue = fullView.overdueSeriesGroups.isNotEmpty() || fullView.overdueSingleTasks.isNotEmpty()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmMarkTile(size = 36.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = dateHeader,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        Text(
                            text = stringResource(R.string.nav_today),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 28.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenRemindersSetup,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
            }
        }

        if (plan.recommended == null && plan.upcoming.isEmpty() && !hasOverdue) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.today_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        plan.recommended?.let { hero ->
            val occId = fullView.todayOccurrenceIdByTaskId[hero.task.id]
            item(key = "hero_${hero.task.id}_${occId.orEmpty()}") {
                DoThisNextHeroCard(
                    ordered = hero,
                    categoryName = hero.task.categoryId?.let { categoriesById[it]?.name },
                    repeatLabel = hero.task.seriesId?.let { seriesById[it] }?.let { RecurrenceEngine.describeSeries(it) },
                    onViewTask = { onTaskClick(hero.task.id) },
                    onDone = { onCompleteItem(hero.task.id, occId) },
                    onUnpin = { onUnpinTask(hero.task.id) },
                )
            }
        }

        if (hasOverdue) {
            item(key = "overdue_header") {
                Text(
                    text = stringResource(R.string.today_overdue_section),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            items(fullView.overdueSeriesGroups, key = { "overdue_series_${it.series.id}" }) { group ->
                OverdueSeriesCard(
                    group = group,
                    onTaskClick = { onTaskClick(group.task.id) },
                    onCompleteOccurrence = { occId -> onCompleteItem(group.task.id, occId) },
                    onDeleteOccurrenceRequest = { occId, dateLabel ->
                        pendingDeleteOccurrence = occId to "${group.task.title} ($dateLabel)"
                    },
                    onRescheduleOccurrence = { occ ->
                        onRescheduleRequest(
                            RescheduleTarget(
                                title = group.task.title,
                                taskId = group.task.id,
                                occurrenceId = occ.id,
                                originalStartLocalDateTime = occ.startLocalDateTime,
                                originalDeadlineLocalDate = occ.deadlineLocalDate ?: occ.occurrenceDateIso,
                                originalDeadlineLocalTime = occ.deadlineLocalTime,
                            ),
                        )
                    },
                )
            }

            items(fullView.overdueSingleTasks, key = { "overdue_single_${it.id}" }) { task ->
                OverdueSingleTaskCard(
                    task = task,
                    onClick = { onTaskClick(task.id) },
                    onDone = { onCompleteItem(task.id, null) },
                    onReschedule = {
                        onRescheduleRequest(
                            RescheduleTarget(
                                title = task.title,
                                taskId = task.id,
                                occurrenceId = null,
                                originalStartLocalDateTime = task.startLocalDateTime,
                                originalDeadlineLocalDate = task.deadlineLocalDate,
                                originalDeadlineLocalTime = task.deadlineLocalTime,
                            ),
                        )
                    },
                )
            }
        }

        if (plan.restReady.isNotEmpty()) {
            item(key = "rest_header") {
                Text(
                    text = stringResource(R.string.today_rest_ready),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(plan.restReady, key = { "ready_${it.task.id}" }) { ordered ->
                val occId = fullView.todayOccurrenceIdByTaskId[ordered.task.id]
                ReadyTaskCard(
                    ordered = ordered,
                    categoryName = ordered.task.categoryId?.let { categoriesById[it]?.name },
                    repeatLabel = ordered.task.seriesId?.let { seriesById[it] }?.let { RecurrenceEngine.describeSeries(it) },
                    onClick = { onTaskClick(ordered.task.id) },
                    onDone = { onCompleteItem(ordered.task.id, occId) },
                    onPin = { onPinTask(ordered.task.id) },
                )
            }
        }

        if (plan.upcoming.isNotEmpty()) {
            item(key = "upcoming_header") {
                Text(
                    text = stringResource(R.string.today_upcoming),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(plan.upcoming, key = { "upcoming_${it.id}" }) { task ->
                UpcomingTaskCard(
                    task = task,
                    categoryName = task.categoryId?.let { categoriesById[it]?.name },
                    onClick = { onTaskClick(task.id) },
                )
            }
        }
    }

    pendingDeleteOccurrence?.let { (occId, label) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteOccurrence = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete $label?") },
            text = { Text(stringResource(R.string.delete_missed_occurrence_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteOccurrence = null
                        onDeleteOccurrence(occId)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.action_delete_occurrence_only),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteOccurrence = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverdueSeriesCard(
    group: OverdueSeriesGroup,
    onTaskClick: () -> Unit,
    onCompleteOccurrence: (String) -> Unit,
    onDeleteOccurrenceRequest: (occurrenceId: String, dateLabel: String) -> Unit,
    onRescheduleOccurrence: (TaskOccurrenceEntity) -> Unit,
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onTaskClick),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.task.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${RecurrenceEngine.describeSeries(group.series)} · ${group.missedOccurrences.size} missed ${
                            if (group.missedOccurrences.size == 1) "day" else "days"
                        } (not completed)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            group.missedOccurrences.forEachIndexed { index, occ ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
                val dateLabel = runCatching { LocalDate.parse(occ.occurrenceDateIso).format(dateFmt) }
                    .getOrDefault(occ.occurrenceDateIso)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Missed · $dateLabel",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { onCompleteOccurrence(occ.id) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.action_done), fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { onRescheduleOccurrence(occ) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_reschedule),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                            )
                        }
                        OutlinedButton(
                            onClick = { onDeleteOccurrenceRequest(occ.id, dateLabel) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_delete),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverdueSingleTaskCard(
    task: TaskEntity,
    onClick: () -> Unit,
    onDone: () -> Unit,
    onReschedule: () -> Unit,
) {
    val dueText = TaskScheduleValidator.formatDeadline(task.deadlineLocalDate, task.deadlineLocalTime)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = task.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (dueText != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Overdue · was due $dueText",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Mark ${task.title} done" },
                ) {
                    Text(stringResource(R.string.action_done), fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onReschedule,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_reschedule),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoThisNextHeroCard(
    ordered: OrderedTask,
    categoryName: String?,
    repeatLabel: String?,
    onViewTask: () -> Unit,
    onDone: () -> Unit,
    onUnpin: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background == SmsListColors.DarkBackground
    val heroBg = if (isDark) SmsListColors.DarkSurface else Color(0xFF252525)
    val heroFg = if (isDark) SmsListColors.Paper else SmsListColors.White
    val heroMuted = if (isDark) SmsListColors.DarkSecondaryText else Color(0xFFD0D0D0)
    val heroChipBg = if (isDark) SmsListColors.DarkSurfaceVariant else Color(0xFF3A3A3A)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = heroBg,
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.today_do_this_next),
                    color = heroMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
                if (ordered.task.isPinned) {
                    HeroTag(text = "PINNED", bg = heroChipBg, fg = heroFg)
                }
                if (ordered.isOverdue) {
                    HeroTag(text = "OVERDUE", bg = heroChipBg, fg = heroFg)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = ordered.task.title,
                color = heroFg,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = ordered.reason,
                color = heroMuted,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HeroTag(text = ordered.task.importance.displayLabel(), bg = heroChipBg, fg = heroFg)
                if (repeatLabel != null) {
                    HeroTag(text = repeatLabel, bg = heroChipBg, fg = heroFg)
                }
                if (categoryName != null) {
                    HeroTag(text = categoryName, bg = heroChipBg, fg = heroFg)
                }
                TaskScheduleValidator.formatEstimate(ordered.task.estimatedMinutes)?.let { est ->
                    HeroTag(text = est, bg = heroChipBg, fg = heroFg)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = heroFg,
                        contentColor = heroBg,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Mark ${ordered.task.title} done" },
                ) {
                    Text(
                        text = stringResource(R.string.action_done),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedButton(
                    onClick = onViewTask,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, heroMuted),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_view_task),
                        color = heroFg,
                        fontSize = 14.sp,
                    )
                }
                if (ordered.task.isPinned) {
                    OutlinedButton(
                        onClick = onUnpin,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, heroMuted),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_unpin),
                            color = heroFg,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTag(text: String, bg: Color, fg: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyTaskCard(
    ordered: OrderedTask,
    categoryName: String?,
    repeatLabel: String?,
    onClick: () -> Unit,
    onDone: () -> Unit,
    onPin: () -> Unit,
) {
    val task = ordered.task
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = task.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = ordered.reason,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetaTag(text = task.importance.displayLabel())
                if (repeatLabel != null) {
                    MetaTag(text = repeatLabel)
                }
                if (ordered.isOverdue) {
                    MetaTag(text = "Overdue")
                }
                if (categoryName != null) {
                    MetaTag(text = categoryName)
                }
                TaskScheduleValidator.formatEstimate(task.estimatedMinutes)?.let { est ->
                    MetaTag(text = est)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onDone,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Mark ${task.title} done" },
                ) {
                    Text(stringResource(R.string.action_done), fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = onPin,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_pin_do_first),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpcomingTaskCard(
    task: TaskEntity,
    categoryName: String?,
    onClick: () -> Unit,
) {
    val startText = TaskScheduleValidator.formatStart(task.startLocalDateTime)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = task.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            )
            if (startText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Starts $startText",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetaTag(text = task.importance.displayLabel())
                if (task.isPinned) {
                    MetaTag(text = "Pinned · starts later")
                }
                if (categoryName != null) {
                    MetaTag(text = categoryName)
                }
            }
        }
    }
}

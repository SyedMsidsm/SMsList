package com.smlist.app.ui.today

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.domain.NextTaskOrderer
import com.smlist.app.domain.OrderedTask
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.ui.logo.SmMarkTile
import com.smlist.app.ui.tasks.MetaTag
import com.smlist.app.ui.tasks.displayLabel
import com.smlist.app.ui.theme.SmsListColors
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(
    tasks: List<TaskEntity>,
    categoriesById: Map<String, CategoryEntity>,
    onTaskClick: (String) -> Unit,
    onPinTask: (String) -> Unit,
    onUnpinTask: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = LocalDateTime.now()
        }
    }

    val plan = remember(tasks, now) { NextTaskOrderer.buildPlan(tasks, now) }
    val dateHeader = remember(now.toLocalDate()) {
        now.toLocalDate().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
    ) {
        item(key = "header") {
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
        }

        if (plan.recommended == null && plan.upcoming.isEmpty()) {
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
            item(key = "hero_${hero.task.id}") {
                DoThisNextHeroCard(
                    ordered = hero,
                    categoryName = hero.task.categoryId?.let { categoriesById[it]?.name },
                    onViewTask = { onTaskClick(hero.task.id) },
                    onUnpin = { onUnpinTask(hero.task.id) },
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
                ReadyTaskCard(
                    ordered = ordered,
                    categoryName = ordered.task.categoryId?.let { categoriesById[it]?.name },
                    onClick = { onTaskClick(ordered.task.id) },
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoThisNextHeroCard(
    ordered: OrderedTask,
    categoryName: String?,
    onViewTask: () -> Unit,
    onUnpin: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    // docs/DESIGN.md: Hero surface #252525 in light mode, elevated dark surface in dark mode.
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
                    onClick = onViewTask,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = heroFg,
                        contentColor = heroBg,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_view_task),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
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
    onClick: () -> Unit,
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

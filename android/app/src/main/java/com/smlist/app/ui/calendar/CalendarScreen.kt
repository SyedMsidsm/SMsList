package com.smlist.app.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.domain.AgendaItem
import com.smlist.app.domain.ConflictDetector
import com.smlist.app.domain.PlannedWorkItem
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.domain.TodayProjection
import com.smlist.app.ui.logo.SmMarkTile
import com.smlist.app.ui.tasks.MetaTag
import com.smlist.app.ui.tasks.displayLabel
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarScreen(
    tasks: List<TaskEntity>,
    seriesById: Map<String, RecurringSeriesEntity>,
    occurrences: List<TaskOccurrenceEntity>,
    categoriesById: Map<String, CategoryEntity>,
    onTaskClick: (String) -> Unit,
    onCompleteItem: (taskId: String, occurrenceId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { LocalDate.now() }
    var selectedDateIso by rememberSaveable { mutableStateOf(today.toString()) }
    var displayedYear by rememberSaveable { mutableStateOf(today.year) }
    var displayedMonth by rememberSaveable { mutableStateOf(today.monthValue) }

    val selectedDate = runCatching { LocalDate.parse(selectedDateIso) }.getOrDefault(today)
    val yearMonth = YearMonth.of(displayedYear, displayedMonth)

    val monthCounts = remember(displayedYear, displayedMonth, tasks, occurrences) {
        TodayProjection.scheduledDatesInMonth(displayedYear, displayedMonth, tasks, occurrences)
    }
    val dayAgenda = remember(selectedDate, tasks, occurrences) {
        TodayProjection.agendaForDate(selectedDate, tasks, occurrences)
    }
    val dayConflicts = remember(dayAgenda) {
        ConflictDetector.findConflicts(
            dayAgenda.map { item ->
                PlannedWorkItem(
                    id = item.key,
                    title = item.task.title,
                    startLocalDateTime = item.startLocalDateTime,
                    deadlineLocalDate = item.deadlineLocalDate,
                    deadlineLocalTime = item.deadlineLocalTime,
                    estimatedMinutes = item.task.estimatedMinutes,
                )
            },
        )
    }

    val monthLabel = remember(yearMonth) {
        yearMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    }
    val selectedDayLabel = remember(selectedDate) {
        selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    }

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
                    Text(
                        text = stringResource(R.string.nav_calendar),
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                OutlinedButton(
                    onClick = {
                        selectedDateIso = today.toString()
                        displayedYear = today.year
                        displayedMonth = today.monthValue
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.nav_today),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
            }
        }

        item(key = "month_grid") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val prevMonthCd = stringResource(R.string.cd_prev_month)
                        val nextMonthCd = stringResource(R.string.cd_next_month)
                        OutlinedButton(
                            onClick = {
                                val prev = yearMonth.minusMonths(1)
                                displayedYear = prev.year
                                displayedMonth = prev.monthValue
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = prevMonthCd },
                        ) {
                            Text("<", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                        }
                        Text(
                            text = monthLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        OutlinedButton(
                            onClick = {
                                val next = yearMonth.plusMonths(1)
                                displayedYear = next.year
                                displayedMonth = next.monthValue
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = nextMonthCd },
                        ) {
                            Text(">", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                            Text(
                                text = label,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val firstDayOffset = yearMonth.atDay(1).dayOfWeek.value - 1 // Mon=0..Sun=6
                    val totalDays = yearMonth.lengthOfMonth()
                    val totalCells = ((firstDayOffset + totalDays + 6) / 7) * 7

                    for (week in 0 until totalCells / 7) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            for (dow in 0..6) {
                                val cellIdx = week * 7 + dow
                                val dayNum = cellIdx - firstDayOffset + 1
                                if (dayNum in 1..totalDays) {
                                    val date = yearMonth.atDay(dayNum)
                                    val isSelected = date == selectedDate
                                    val isToday = date == today
                                    val count = monthCounts[date] ?: 0
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = if (isToday && !isSelected) {
                                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface)
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .semantics {
                                                selected = isSelected
                                                contentDescription = "$dayNum $monthLabel, $count scheduled"
                                            }
                                            .clickable(role = Role.Button) {
                                                selectedDateIso = date.toString()
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = dayNum.toString(),
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isSelected || isToday) {
                                                        FontWeight.SemiBold
                                                    } else {
                                                        FontWeight.Normal
                                                    },
                                                )
                                                if (count > 0) {
                                                    Text(
                                                        text = "•",
                                                        color = if (isSelected) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        fontSize = 10.sp,
                                                        lineHeight = 10.sp,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "agenda_header") {
            Text(
                text = "$selectedDayLabel · ${dayAgenda.size} ${if (dayAgenda.size == 1) "item" else "items"}",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (dayConflicts.isNotEmpty()) {
            item(key = "conflicts") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.onBackground),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.conflict_warning_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        dayConflicts.forEach { warning ->
                            Text(
                                text = "• $warning",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
            }
        }

        if (dayAgenda.isEmpty()) {
            item(key = "agenda_empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.calendar_day_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        } else {
            items(dayAgenda, key = { it.key }) { item ->
                AgendaCard(
                    item = item,
                    categoryName = item.task.categoryId?.let { categoriesById[it]?.name },
                    repeatLabel = item.task.seriesId?.let { seriesById[it] }?.let { RecurrenceEngine.describeSeries(it) },
                    onClick = { onTaskClick(item.task.id) },
                    onDone = { onCompleteItem(item.task.id, item.occurrenceId) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AgendaCard(
    item: AgendaItem,
    categoryName: String?,
    repeatLabel: String?,
    onClick: () -> Unit,
    onDone: () -> Unit,
) {
    val startText = TaskScheduleValidator.formatStart(item.startLocalDateTime)
    val deadlineText = TaskScheduleValidator.formatDeadline(item.deadlineLocalDate, item.deadlineLocalTime)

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
                text = item.task.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            )
            if (startText != null || deadlineText != null) {
                Spacer(modifier = Modifier.height(6.dp))
                if (startText != null) {
                    Text(
                        text = "Start: $startText",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
                if (deadlineText != null) {
                    Text(
                        text = "Due: $deadlineText",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetaTag(text = item.task.importance.displayLabel())
                if (repeatLabel != null) {
                    MetaTag(text = repeatLabel)
                }
                if (categoryName != null) {
                    MetaTag(text = categoryName)
                }
                TaskScheduleValidator.formatEstimate(item.task.estimatedMinutes)?.let { est ->
                    MetaTag(text = est)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_done), fontSize = 14.sp)
            }
        }
    }
}

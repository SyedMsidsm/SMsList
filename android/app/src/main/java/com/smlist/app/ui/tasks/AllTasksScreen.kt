package com.smlist.app.ui.tasks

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smlist.app.R
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.model.Importance
import com.smlist.app.domain.CategoryFilter
import com.smlist.app.domain.TaskFilter
import com.smlist.app.domain.TaskScheduleValidator
import com.smlist.app.ui.logo.SmMarkTile

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllTasksScreen(
    tasks: List<TaskEntity>,
    categories: List<CategoryEntity>,
    categoriesById: Map<String, CategoryEntity>,
    onTaskClick: (String) -> Unit,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedImportanceName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCategoryKey by rememberSaveable { mutableStateOf("ALL") }

    val selectedImportance = selectedImportanceName?.let { Importance.valueOf(it) }
    val categoryFilter = when (selectedCategoryKey) {
        "ALL" -> CategoryFilter.All
        "UNCATEGORIZED" -> CategoryFilter.Uncategorized
        else -> if (categoriesById.containsKey(selectedCategoryKey)) {
            CategoryFilter.Specific(selectedCategoryKey)
        } else {
            CategoryFilter.All
        }
    }

    val filteredTasks = remember(tasks, query, selectedImportance, categoryFilter) {
        TaskFilter.apply(
            tasks = tasks,
            query = query,
            importance = selectedImportance,
            categoryFilter = categoryFilter,
        )
    }
    val hasActiveFilter = query.isNotBlank() || selectedImportance != null || categoryFilter != CategoryFilter.All

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                            text = stringResource(R.string.all_tasks_title),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 28.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasActiveFilter) {
                                "${filteredTasks.size} of ${tasks.size} tasks"
                            } else {
                                "${tasks.size} ${if (tasks.size == 1) "task" else "tasks"}"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenCategories,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.categories_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
            }
        }

        item(key = "search") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.search_tasks_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                if (query.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { query = "" },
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
        }

        item(key = "importance_filters") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipButton(
                    label = stringResource(R.string.filter_all_importance),
                    selected = selectedImportance == null,
                    onClick = { selectedImportanceName = null },
                )
                Importance.entries.forEach { imp ->
                    FilterChipButton(
                        label = imp.displayLabel(),
                        selected = selectedImportance == imp,
                        onClick = { selectedImportanceName = imp.name },
                    )
                }
            }
        }

        item(key = "category_filters") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChipButton(
                    label = stringResource(R.string.filter_all_categories),
                    selected = categoryFilter == CategoryFilter.All,
                    onClick = { selectedCategoryKey = "ALL" },
                )
                FilterChipButton(
                    label = stringResource(R.string.category_uncategorized),
                    selected = categoryFilter == CategoryFilter.Uncategorized,
                    onClick = { selectedCategoryKey = "UNCATEGORIZED" },
                )
                categories.forEach { cat ->
                    FilterChipButton(
                        label = cat.name,
                        selected = categoryFilter == CategoryFilter.Specific(cat.id),
                        onClick = { selectedCategoryKey = cat.id },
                    )
                }
            }
        }

        if (filteredTasks.isEmpty()) {
            item(key = "empty") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = stringResource(
                                if (hasActiveFilter) R.string.all_tasks_no_matches else R.string.all_tasks_empty,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                        )
                        if (hasActiveFilter) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    query = ""
                                    selectedImportanceName = null
                                    selectedCategoryKey = "ALL"
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_reset_filters),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                TaskRowCard(
                    task = task,
                    categoryName = task.categoryId?.let { categoriesById[it]?.name },
                    onClick = { onTaskClick(task.id) },
                )
            }
        }
    }
}

@Composable
private fun FilterChipButton(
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
            Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
            Text(text = label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskRowCard(
    task: TaskEntity,
    categoryName: String?,
    onClick: () -> Unit,
) {
    val deadlineText = TaskScheduleValidator.formatDeadline(task.deadlineLocalDate, task.deadlineLocalTime)
    val startText = TaskScheduleValidator.formatStart(task.startLocalDateTime)
    val estimateText = TaskScheduleValidator.formatEstimate(task.estimatedMinutes)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = task.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (task.isPinned) {
                    MetaTag(text = "Pinned")
                }
                MetaTag(text = task.importance.displayLabel())
                MetaTag(text = categoryName ?: stringResource(R.string.category_uncategorized))
                if (estimateText != null) {
                    MetaTag(text = estimateText)
                }
            }

            if (deadlineText != null || startText != null) {
                Spacer(modifier = Modifier.height(8.dp))
                if (startText != null) {
                    Text(
                        text = "Start: $startText",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
                if (deadlineText != null) {
                    Text(
                        text = "Due: $deadlineText",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MetaTag(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickCaptureSheet(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onMoreDetails: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by rememberSaveable { mutableStateOf("") }

    fun trySave() {
        val trimmed = title.trim()
        if (trimmed.isNotEmpty()) {
            onSave(trimmed)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.quick_capture_title),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text(stringResource(R.string.task_title_hint)) },
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { trySave() }),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { onMoreDetails(title.trim()) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.quick_capture_more_details),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                    )
                }
                Button(
                    onClick = { trySave() },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = stringResource(R.string.action_save),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

internal fun Importance.displayLabel(): String = when (this) {
    Importance.HIGH -> "High"
    Importance.MEDIUM -> "Medium"
    Importance.LOW -> "Low"
}

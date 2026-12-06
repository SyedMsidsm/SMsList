package com.smlist.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.newStableId
import com.smlist.app.ui.categories.CategoriesScreen
import com.smlist.app.ui.logo.SmOpeningScreen
import com.smlist.app.ui.tasks.AllTasksScreen
import com.smlist.app.ui.tasks.QuickCaptureSheet
import com.smlist.app.ui.tasks.TaskDetailsScreen
import com.smlist.app.ui.tasks.TaskEditorScreen
import com.smlist.app.ui.theme.SmsListTheme
import com.smlist.app.ui.today.TodayScreen
import kotlinx.coroutines.launch

private enum class MainTab {
    TODAY,
    TASKS,
}

private enum class OverlayScreen {
    NONE,
    DETAILS,
    EDITOR,
    CATEGORIES,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val shouldPlayOpening = savedInstanceState == null && !hasPlayedOpeningThisLaunch
        hasPlayedOpeningThisLaunch = true
        val db = SmsListDatabase.getInstance(applicationContext)

        setContent {
            SmsListTheme {
                var showOpening by rememberSaveable { mutableStateOf(shouldPlayOpening) }
                var activeTabName by rememberSaveable { mutableStateOf(MainTab.TODAY.name) }
                var overlayName by rememberSaveable { mutableStateOf(OverlayScreen.NONE.name) }
                var selectedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
                var editorDraftTitle by rememberSaveable { mutableStateOf("") }
                var editorReturnToDetails by rememberSaveable { mutableStateOf(false) }
                var showQuickCapture by rememberSaveable { mutableStateOf(false) }

                val activeTab = MainTab.valueOf(activeTabName)
                val overlay = OverlayScreen.valueOf(overlayName)
                val tasks by remember { db.taskDao().observeActiveTasks() }.collectAsState(initial = emptyList())
                val categories by remember { db.categoryDao().observeAll() }.collectAsState(initial = emptyList())
                val categoriesById = remember(categories) { categories.associateBy { it.id } }
                val scope = rememberCoroutineScope()

                BackHandler(enabled = !showOpening && (overlay != OverlayScreen.NONE || activeTab != MainTab.TODAY)) {
                    when (overlay) {
                        OverlayScreen.EDITOR -> {
                            overlayName = if (editorReturnToDetails && selectedTaskId != null) {
                                OverlayScreen.DETAILS.name
                            } else {
                                OverlayScreen.NONE.name
                            }
                        }
                        OverlayScreen.DETAILS -> {
                            selectedTaskId = null
                            overlayName = OverlayScreen.NONE.name
                        }
                        OverlayScreen.CATEGORIES -> {
                            overlayName = OverlayScreen.NONE.name
                        }
                        OverlayScreen.NONE -> {
                            activeTabName = MainTab.TODAY.name
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    if (showOpening) {
                        SmOpeningScreen(onFinished = { showOpening = false })
                    } else {
                        when (overlay) {
                            OverlayScreen.NONE -> {
                                val addTaskLabel = stringResource(R.string.cd_add_task)
                                Scaffold(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .safeDrawingPadding(),
                                    containerColor = MaterialTheme.colorScheme.background,
                                    floatingActionButton = {
                                        FloatingActionButton(
                                            onClick = { showQuickCapture = true },
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .size(56.dp)
                                                .semantics { contentDescription = addTaskLabel },
                                        ) {
                                            Text(text = "+", fontSize = 28.sp)
                                        }
                                    },
                                    bottomBar = {
                                        MonochromeBottomBar(
                                            activeTab = activeTab,
                                            onSelectTab = { activeTabName = it.name },
                                        )
                                    },
                                ) { innerPadding ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(innerPadding),
                                    ) {
                                        when (activeTab) {
                                            MainTab.TODAY -> {
                                                TodayScreen(
                                                    tasks = tasks,
                                                    categoriesById = categoriesById,
                                                    onTaskClick = { taskId ->
                                                        selectedTaskId = taskId
                                                        overlayName = OverlayScreen.DETAILS.name
                                                    },
                                                    onPinTask = { taskId ->
                                                        scope.launch {
                                                            db.taskDao().pinExclusively(
                                                                taskId = taskId,
                                                                nowEpochMs = System.currentTimeMillis(),
                                                            )
                                                        }
                                                    },
                                                    onUnpinTask = { taskId ->
                                                        scope.launch {
                                                            db.taskDao().setPinned(
                                                                id = taskId,
                                                                pinned = false,
                                                                updatedAtEpochMs = System.currentTimeMillis(),
                                                            )
                                                        }
                                                    },
                                                )
                                            }

                                            MainTab.TASKS -> {
                                                AllTasksScreen(
                                                    tasks = tasks,
                                                    categories = categories,
                                                    categoriesById = categoriesById,
                                                    onTaskClick = { taskId ->
                                                        selectedTaskId = taskId
                                                        overlayName = OverlayScreen.DETAILS.name
                                                    },
                                                    onOpenCategories = {
                                                        overlayName = OverlayScreen.CATEGORIES.name
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OverlayScreen.DETAILS -> {
                                val task = tasks.find { it.id == selectedTaskId }
                                TaskDetailsScreen(
                                    task = task,
                                    categoryName = task?.categoryId?.let { categoriesById[it]?.name },
                                    onBack = {
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                    },
                                    onEdit = {
                                        editorDraftTitle = ""
                                        editorReturnToDetails = true
                                        overlayName = OverlayScreen.EDITOR.name
                                    },
                                    onTogglePin = { pin ->
                                        val id = selectedTaskId ?: return@TaskDetailsScreen
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            if (pin) {
                                                db.taskDao().pinExclusively(id, now)
                                            } else {
                                                db.taskDao().setPinned(id, false, now)
                                            }
                                        }
                                    },
                                    onDelete = {
                                        val idToDelete = selectedTaskId
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                        if (idToDelete != null) {
                                            scope.launch { db.taskDao().hardDelete(idToDelete) }
                                        }
                                    },
                                )
                            }

                            OverlayScreen.EDITOR -> {
                                val existing = if (editorReturnToDetails) {
                                    tasks.find { it.id == selectedTaskId }
                                } else {
                                    null
                                }
                                TaskEditorScreen(
                                    existingTask = existing,
                                    initialTitle = editorDraftTitle,
                                    categories = categories,
                                    onCreateCategory = { name, onCreated ->
                                        scope.launch {
                                            val existingCat = categories.find {
                                                it.name.equals(name, ignoreCase = true)
                                            }
                                            if (existingCat != null) {
                                                onCreated(existingCat.id)
                                            } else {
                                                val now = System.currentTimeMillis()
                                                val newId = newStableId()
                                                db.categoryDao().insert(
                                                    CategoryEntity(
                                                        id = newId,
                                                        name = name,
                                                        createdAtEpochMs = now,
                                                        updatedAtEpochMs = now,
                                                    ),
                                                )
                                                onCreated(newId)
                                            }
                                        }
                                    },
                                    onCancel = {
                                        overlayName = if (editorReturnToDetails && selectedTaskId != null) {
                                            OverlayScreen.DETAILS.name
                                        } else {
                                            OverlayScreen.NONE.name
                                        }
                                    },
                                    onSave = { draft ->
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            if (existing != null) {
                                                db.taskDao().update(
                                                    existing.copy(
                                                        title = draft.title,
                                                        notes = draft.notes,
                                                        categoryId = draft.categoryId,
                                                        importance = draft.importance,
                                                        estimatedMinutes = draft.estimatedMinutes,
                                                        startLocalDateTime = draft.startLocalDateTime,
                                                        deadlineLocalDate = draft.deadlineLocalDate,
                                                        deadlineLocalTime = draft.deadlineLocalTime,
                                                        updatedAtEpochMs = now,
                                                    ),
                                                )
                                                selectedTaskId = null
                                                overlayName = OverlayScreen.NONE.name
                                            } else {
                                                val newId = newStableId()
                                                db.taskDao().insert(
                                                    TaskEntity(
                                                        id = newId,
                                                        title = draft.title,
                                                        notes = draft.notes,
                                                        categoryId = draft.categoryId,
                                                        importance = draft.importance,
                                                        estimatedMinutes = draft.estimatedMinutes,
                                                        startLocalDateTime = draft.startLocalDateTime,
                                                        deadlineLocalDate = draft.deadlineLocalDate,
                                                        deadlineLocalTime = draft.deadlineLocalTime,
                                                        createdAtEpochMs = now,
                                                        updatedAtEpochMs = now,
                                                    ),
                                                )
                                                selectedTaskId = newId
                                                overlayName = OverlayScreen.NONE.name
                                            }
                                        }
                                    },
                                )
                            }

                            OverlayScreen.CATEGORIES -> {
                                CategoriesScreen(
                                    categories = categories,
                                    tasks = tasks,
                                    onBack = { overlayName = OverlayScreen.NONE.name },
                                    onCreateCategory = { name ->
                                        scope.launch {
                                            val now = System.currentTimeMillis()
                                            db.categoryDao().insert(
                                                CategoryEntity(
                                                    name = name,
                                                    createdAtEpochMs = now,
                                                    updatedAtEpochMs = now,
                                                ),
                                            )
                                        }
                                    },
                                    onDeleteCategory = { catId ->
                                        scope.launch { db.categoryDao().deleteById(catId) }
                                    },
                                )
                            }
                        }

                        if (showQuickCapture) {
                            QuickCaptureSheet(
                                onDismiss = { showQuickCapture = false },
                                onSave = { title ->
                                    showQuickCapture = false
                                    scope.launch {
                                        val now = System.currentTimeMillis()
                                        db.taskDao().insert(
                                            TaskEntity(
                                                title = title,
                                                createdAtEpochMs = now,
                                                updatedAtEpochMs = now,
                                            ),
                                        )
                                    }
                                },
                                onMoreDetails = { draftTitle ->
                                    showQuickCapture = false
                                    selectedTaskId = null
                                    editorDraftTitle = draftTitle
                                    editorReturnToDetails = false
                                    overlayName = OverlayScreen.EDITOR.name
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        // Cold-start-only gate: never replay the opening animation on rotation or resume.
        private var hasPlayedOpeningThisLaunch: Boolean = false
    }
}

@Composable
private fun MonochromeBottomBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        androidx.compose.foundation.layout.Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NavTabButton(
                    label = stringResource(R.string.nav_today),
                    selected = activeTab == MainTab.TODAY,
                    onClick = { onSelectTab(MainTab.TODAY) },
                    modifier = Modifier.weight(1f),
                )
                NavTabButton(
                    label = stringResource(R.string.nav_tasks),
                    selected = activeTab == MainTab.TASKS,
                    onClick = { onSelectTab(MainTab.TASKS) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun NavTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = modifier
                .heightIn(min = 48.dp)
                .semantics { this.selected = true },
        ) {
            Text(text = label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier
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

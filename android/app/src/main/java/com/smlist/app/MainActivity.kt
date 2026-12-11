package com.smlist.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.newStableId
import com.smlist.app.ui.logo.SmOpeningScreen
import com.smlist.app.ui.tasks.AllTasksScreen
import com.smlist.app.ui.tasks.TaskDetailsScreen
import com.smlist.app.ui.tasks.TaskEditorScreen
import com.smlist.app.ui.theme.SmsListTheme
import kotlinx.coroutines.launch

private enum class ActiveScreen {
    ALL_TASKS,
    DETAILS,
    EDITOR,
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
                var screenName by rememberSaveable { mutableStateOf(ActiveScreen.ALL_TASKS.name) }
                var selectedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
                var editorDraftTitle by rememberSaveable { mutableStateOf("") }
                var editorReturnToDetails by rememberSaveable { mutableStateOf(false) }

                val screen = ActiveScreen.valueOf(screenName)
                val tasks by remember { db.taskDao().observeActiveTasks() }.collectAsState(initial = emptyList())
                val categories by remember { db.categoryDao().observeAll() }.collectAsState(initial = emptyList())
                val categoriesById = remember(categories) { categories.associateBy { it.id } }
                val scope = rememberCoroutineScope()

                BackHandler(enabled = !showOpening && screen != ActiveScreen.ALL_TASKS) {
                    when (screen) {
                        ActiveScreen.EDITOR -> {
                            screenName = if (editorReturnToDetails && selectedTaskId != null) {
                                ActiveScreen.DETAILS.name
                            } else {
                                ActiveScreen.ALL_TASKS.name
                            }
                        }
                        ActiveScreen.DETAILS -> {
                            selectedTaskId = null
                            screenName = ActiveScreen.ALL_TASKS.name
                        }
                        ActiveScreen.ALL_TASKS -> Unit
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
                        when (screen) {
                            ActiveScreen.ALL_TASKS -> {
                                AllTasksScreen(
                                    tasks = tasks,
                                    categoriesById = categoriesById,
                                    onTaskClick = { taskId ->
                                        selectedTaskId = taskId
                                        screenName = ActiveScreen.DETAILS.name
                                    },
                                    onQuickSave = { title ->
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
                                    onOpenFullEditor = { draftTitle ->
                                        selectedTaskId = null
                                        editorDraftTitle = draftTitle
                                        editorReturnToDetails = false
                                        screenName = ActiveScreen.EDITOR.name
                                    },
                                )
                            }

                            ActiveScreen.DETAILS -> {
                                val task = tasks.find { it.id == selectedTaskId }
                                TaskDetailsScreen(
                                    task = task,
                                    categoryName = task?.categoryId?.let { categoriesById[it]?.name },
                                    onBack = {
                                        selectedTaskId = null
                                        screenName = ActiveScreen.ALL_TASKS.name
                                    },
                                    onEdit = {
                                        editorDraftTitle = ""
                                        editorReturnToDetails = true
                                        screenName = ActiveScreen.EDITOR.name
                                    },
                                    onDelete = {
                                        val idToDelete = selectedTaskId
                                        selectedTaskId = null
                                        screenName = ActiveScreen.ALL_TASKS.name
                                        if (idToDelete != null) {
                                            scope.launch { db.taskDao().hardDelete(idToDelete) }
                                        }
                                    },
                                )
                            }

                            ActiveScreen.EDITOR -> {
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
                                        screenName = if (editorReturnToDetails && selectedTaskId != null) {
                                            ActiveScreen.DETAILS.name
                                        } else {
                                            ActiveScreen.ALL_TASKS.name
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
                                                screenName = ActiveScreen.DETAILS.name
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
                                                screenName = ActiveScreen.ALL_TASKS.name
                                            }
                                        }
                                    },
                                )
                            }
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

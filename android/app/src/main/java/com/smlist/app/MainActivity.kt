package com.smlist.app

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.smlist.app.data.db.CategoryEntity
import com.smlist.app.data.db.RecurringSeriesEntity
import com.smlist.app.data.db.ReminderEntity
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.data.db.TaskEntity
import com.smlist.app.data.db.TaskOccurrenceEntity
import com.smlist.app.data.db.newStableId
import com.smlist.app.data.model.ReminderDeliveryState
import com.smlist.app.data.prefs.ReminderPreferences
import com.smlist.app.data.prefs.ReminderSettings
import com.smlist.app.data.prefs.ThemeMode
import com.smlist.app.domain.CompletedEntry
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.reminders.ReminderNotificationHelper
import com.smlist.app.security.AppLockHelper
import com.smlist.app.ui.calendar.CalendarScreen
import com.smlist.app.ui.categories.CategoriesScreen
import com.smlist.app.ui.logo.SmOpeningScreen
import com.smlist.app.ui.progress.ProgressScreen
import com.smlist.app.ui.reminders.ReminderSetupScreen
import com.smlist.app.ui.settings.AppLockGateScreen
import com.smlist.app.ui.settings.SettingsScreen
import com.smlist.app.ui.tasks.AllTasksScreen
import com.smlist.app.ui.tasks.QuickCaptureSheet
import com.smlist.app.ui.tasks.RescheduleDialog
import com.smlist.app.ui.tasks.RescheduleTarget
import com.smlist.app.ui.tasks.TaskDetailsScreen
import com.smlist.app.ui.tasks.TaskEditorScreen
import com.smlist.app.ui.theme.SmsListTheme
import com.smlist.app.ui.today.TodayScreen
import com.smlist.app.widget.SmsListWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private enum class MainTab {
    TODAY,
    TASKS,
    CALENDAR,
    PROGRESS,
}

private enum class OverlayScreen {
    NONE,
    DETAILS,
    EDITOR,
    CATEGORIES,
    SETTINGS,
    REMINDER_SETUP,
}

class MainActivity : FragmentActivity() {
    private val deepLinkTaskId = mutableStateOf<String?>(null)
    private val deepLinkQuickCapture = mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID)?.let {
            deepLinkTaskId.value = it
        }
        if (intent.getBooleanExtra(SmsListWidgetUpdater.EXTRA_OPEN_QUICK_CAPTURE, false)) {
            deepLinkQuickCapture.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        intent?.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID)?.let {
            deepLinkTaskId.value = it
        }
        if (intent?.getBooleanExtra(SmsListWidgetUpdater.EXTRA_OPEN_QUICK_CAPTURE, false) == true) {
            deepLinkQuickCapture.value = true
        }

        val isColdStart = savedInstanceState == null && !hasPlayedOpeningThisLaunch
        val shouldPlayOpening = isColdStart && deepLinkTaskId.value == null && !deepLinkQuickCapture.value
        hasPlayedOpeningThisLaunch = true
        val db = SmsListDatabase.getInstance(applicationContext)

        setContent {
            val reminderSettings by remember { ReminderPreferences.observe(applicationContext) }
                .collectAsState(initial = ReminderSettings())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (reminderSettings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
                if (reminderSettings.hideInRecents) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            var isUnlocked by remember { mutableStateOf(false) }
            var lockError by remember { mutableStateOf<String?>(null) }

            fun triggerAppUnlock() {
                AppLockHelper.authenticate(
                    activity = this@MainActivity,
                    title = "Unlock Sms List",
                    subtitle = "Confirm fingerprint, face, or device PIN",
                    onSuccess = {
                        lockError = null
                        isUnlocked = true
                    },
                    onError = { msg -> lockError = msg },
                )
            }

            LaunchedEffect(reminderSettings.appLockEnabled, isUnlocked) {
                if (reminderSettings.appLockEnabled && !isUnlocked && AppLockHelper.canAuthenticate(applicationContext)) {
                    triggerAppUnlock()
                }
            }

            SmsListTheme(darkTheme = darkTheme) {
                var showOpening by rememberSaveable { mutableStateOf(shouldPlayOpening) }
                var activeTabName by rememberSaveable { mutableStateOf(MainTab.TODAY.name) }
                var overlayName by rememberSaveable { mutableStateOf(OverlayScreen.NONE.name) }
                var selectedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
                var editorDraftTitle by rememberSaveable { mutableStateOf("") }
                var editorReturnToDetails by rememberSaveable { mutableStateOf(false) }
                var showQuickCapture by rememberSaveable { mutableStateOf(false) }
                var rescheduleTarget by remember { mutableStateOf<RescheduleTarget?>(null) }
                val snackbarHostState = remember { SnackbarHostState() }

                val pendingDeepLink by deepLinkTaskId
                LaunchedEffect(pendingDeepLink) {
                    if (pendingDeepLink != null) {
                        selectedTaskId = pendingDeepLink
                        overlayName = OverlayScreen.DETAILS.name
                        showOpening = false
                        deepLinkTaskId.value = null
                    }
                }
                val pendingQuickCapture by deepLinkQuickCapture
                LaunchedEffect(pendingQuickCapture) {
                    if (pendingQuickCapture) {
                        overlayName = OverlayScreen.NONE.name
                        showOpening = false
                        showQuickCapture = true
                        deepLinkQuickCapture.value = false
                    }
                }

                // Block 7 two-step delete crash recovery: finish erasing any pending soft-deleted rows on cold launch.
                LaunchedEffect(Unit) {
                    if (isColdStart) {
                        ReminderAlarmScheduler.purgePendingDeletedOnLaunch(applicationContext, db)
                    }
                }

                var now by remember { mutableStateOf(LocalDateTime.now()) }

                val lifecycleOwner = LocalLifecycleOwner.current
                val scope = rememberCoroutineScope()
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                now = LocalDateTime.now()
                                scope.launch {
                                    val settings = ReminderPreferences.get(applicationContext)
                                    ReminderNotificationHelper.ensureChannels(applicationContext, settings)
                                    ReminderAlarmScheduler.reconcileAllFutureAlarms(
                                        context = applicationContext,
                                        db = db,
                                        settings = settings,
                                        recalculateWallClock = false,
                                    )
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                isUnlocked = false
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(30_000L)
                        now = LocalDateTime.now()
                    }
                }

                val activeTab = MainTab.valueOf(activeTabName)
                val overlay = OverlayScreen.valueOf(overlayName)
                val tasks by remember { db.taskDao().observeActiveTasks() }.collectAsState(initial = emptyList())
                val categories by remember { db.categoryDao().observeAll() }.collectAsState(initial = emptyList())
                val seriesList by remember { db.recurringSeriesDao().observeAll() }.collectAsState(initial = emptyList())
                val occurrences by remember { db.occurrenceDao().observeAllActive() }.collectAsState(initial = emptyList())
                val allReminders by remember { db.reminderDao().observeAll() }.collectAsState(initial = emptyList())

                val categoriesById = remember(categories) { categories.associateBy { it.id } }
                val seriesById = remember(seriesList) { seriesList.associateBy { it.id } }
                val remindersByOccurrence = remember(allReminders) { allReminders.groupBy { it.occurrenceId } }
                val undoLabel = stringResource(R.string.action_undo)

                // Keep all home-screen widgets in sync whenever tasks or occurrences change.
                LaunchedEffect(tasks, occurrences) {
                    SmsListWidgetUpdater.refreshAllSuspend(applicationContext)
                }

                suspend fun showUndoSnackbar(message: String): SnackbarResult {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val timeoutMs = recommendedUndoTimeoutMs(applicationContext)
                    val dismissJob = scope.launch {
                        delay(timeoutMs)
                        snackbarHostState.currentSnackbarData?.dismiss()
                    }
                    return try {
                        snackbarHostState.showSnackbar(
                            message = message,
                            actionLabel = undoLabel,
                            duration = SnackbarDuration.Indefinite,
                        )
                    } finally {
                        dismissJob.cancel()
                    }
                }

                // Materialize missing recurring occurrences whenever tasks, series, or the local date changes.
                LaunchedEffect(tasks, seriesList, now.toLocalDate()) {
                    val today = now.toLocalDate()
                    val nowMs = System.currentTimeMillis()
                    tasks.filter { it.seriesId != null && it.deletedAtEpochMs == null && it.completedAtEpochMs == null }
                        .forEach { task ->
                            val series = seriesById[task.seriesId] ?: return@forEach
                            val existingDates = db.occurrenceDao().getAllForSeries(series.id)
                                .map { it.occurrenceDateIso }
                                .toSet()
                            val missing = RecurrenceEngine.materializeMissingOccurrences(
                                task = task,
                                series = series,
                                existingDateIsos = existingDates,
                                today = today,
                                nowEpochMs = nowMs,
                            )
                            if (missing.isNotEmpty()) {
                                db.occurrenceDao().insertAllIgnore(missing)
                            }
                        }
                }

                fun completeItemWithUndo(taskId: String, occurrenceId: String?) {
                    scope.launch {
                        val task = db.taskDao().getById(taskId) ?: return@launch
                        val nowMs = System.currentTimeMillis()
                        val wasPinned = task.isPinned
                        val cancelledReminderIds = mutableListOf<String>()

                        if (occurrenceId != null) {
                            val occ = db.occurrenceDao().getById(occurrenceId) ?: return@launch
                            if (occ.completedAtEpochMs != null) return@launch
                            db.occurrenceDao().markCompleted(occurrenceId, nowMs, nowMs)
                            cancelledReminderIds += ReminderAlarmScheduler.cancelAllForOccurrence(
                                applicationContext,
                                db,
                                occurrenceId,
                                nowMs,
                            )
                        } else {
                            if (task.completedAtEpochMs != null) return@launch
                            db.taskDao().markCompleted(taskId, nowMs, nowMs)
                            db.occurrenceDao().getPrimarySingleOccurrence(taskId)?.let { singleOcc ->
                                db.occurrenceDao().markCompleted(singleOcc.id, nowMs, nowMs)
                                cancelledReminderIds += ReminderAlarmScheduler.cancelAllForOccurrence(
                                    applicationContext,
                                    db,
                                    singleOcc.id,
                                    nowMs,
                                )
                            }
                        }

                        val result = showUndoSnackbar("Completed \"${task.title}\"")
                        if (result == SnackbarResult.ActionPerformed) {
                            val restoreNow = System.currentTimeMillis()
                            if (occurrenceId != null) {
                                db.occurrenceDao().markCompleted(occurrenceId, null, restoreNow)
                            } else {
                                db.taskDao().restoreCompletionState(taskId, null, wasPinned, restoreNow)
                                db.occurrenceDao().getPrimarySingleOccurrence(taskId)?.let { singleOcc ->
                                    db.occurrenceDao().markCompleted(singleOcc.id, null, restoreNow)
                                }
                            }
                            // SPEC.md: Restore future reminders only, never replay already-delivered sounds.
                            ReminderAlarmScheduler.restoreFutureRemindersByIds(
                                context = applicationContext,
                                db = db,
                                reminderIds = cancelledReminderIds,
                                nowMs = restoreNow,
                            )
                        }
                    }
                }

                fun reopenCompletedEntry(entry: CompletedEntry) {
                    scope.launch {
                        val nowMs = System.currentTimeMillis()
                        if (entry.occurrenceId != null) {
                            db.occurrenceDao().markCompleted(entry.occurrenceId, null, nowMs)
                        } else {
                            db.taskDao().restoreCompletionState(entry.taskId, null, false, nowMs)
                            db.occurrenceDao().getPrimarySingleOccurrence(entry.taskId)?.let { singleOcc ->
                                db.occurrenceDao().markCompleted(singleOcc.id, null, nowMs)
                            }
                        }
                    }
                }

                // Two-step crash-safe delete: step 1 soft-deletes & cancels alarms immediately;
                // step 2 hard-erases after the Undo window ends (or on next cold launch if process dies).
                fun deleteTaskWithUndo(taskId: String) {
                    scope.launch {
                        val task = db.taskDao().getById(taskId) ?: return@launch
                        val nowMs = System.currentTimeMillis()
                        val wasPinned = task.isPinned
                        val cancelledReminderIds = mutableListOf<String>()

                        db.taskDao().markDeleted(taskId, nowMs, nowMs)
                        db.occurrenceDao().getForTask(taskId).forEach { occ ->
                            cancelledReminderIds += ReminderAlarmScheduler.cancelAllForOccurrence(
                                applicationContext,
                                db,
                                occ.id,
                                nowMs,
                            )
                        }

                        val result = showUndoSnackbar("Deleted \"${task.title}\"")
                        if (result == SnackbarResult.ActionPerformed) {
                            val restoreNow = System.currentTimeMillis()
                            db.taskDao().markDeleted(taskId, null, restoreNow)
                            if (wasPinned) {
                                db.taskDao().pinExclusively(taskId, restoreNow)
                            }
                            ReminderAlarmScheduler.restoreFutureRemindersByIds(
                                context = applicationContext,
                                db = db,
                                reminderIds = cancelledReminderIds,
                                nowMs = restoreNow,
                            )
                        } else {
                            db.taskDao().hardDelete(taskId)
                            db.recurringSeriesDao().deleteOrphanedSeries()
                        }
                    }
                }

                fun deleteOccurrenceWithUndo(occId: String, title: String) {
                    scope.launch {
                        val nowMs = System.currentTimeMillis()
                        val cancelledReminderIds = ReminderAlarmScheduler.cancelAllForOccurrence(
                            applicationContext,
                            db,
                            occId,
                            nowMs,
                        )
                        db.occurrenceDao().markDeleted(occId, nowMs, nowMs)

                        val result = showUndoSnackbar("Deleted occurrence of \"$title\"")
                        if (result == SnackbarResult.ActionPerformed) {
                            val restoreNow = System.currentTimeMillis()
                            db.occurrenceDao().markDeleted(occId, null, restoreNow)
                            ReminderAlarmScheduler.restoreFutureRemindersByIds(
                                context = applicationContext,
                                db = db,
                                reminderIds = cancelledReminderIds,
                                nowMs = restoreNow,
                            )
                        }
                    }
                }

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
                        OverlayScreen.CATEGORIES, OverlayScreen.SETTINGS -> {
                            overlayName = OverlayScreen.NONE.name
                        }
                        OverlayScreen.REMINDER_SETUP -> {
                            overlayName = OverlayScreen.SETTINGS.name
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
                    if (reminderSettings.appLockEnabled && !isUnlocked) {
                        AppLockGateScreen(
                            onUnlockClick = { triggerAppUnlock() },
                            errorMessage = lockError,
                        )
                    } else if (showOpening) {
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
                                        if (activeTab != MainTab.PROGRESS) {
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
                                                    seriesById = seriesById,
                                                    occurrences = occurrences,
                                                    categoriesById = categoriesById,
                                                    now = now,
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
                                                    onCompleteItem = { tId, occId -> completeItemWithUndo(tId, occId) },
                                                    onDeleteOccurrence = { occId ->
                                                        val occ = occurrences.find { it.id == occId }
                                                        val title = occ?.let { o -> tasks.find { it.id == o.taskId }?.title }
                                                            ?: "task"
                                                        deleteOccurrenceWithUndo(occId, title)
                                                    },
                                                    onRescheduleRequest = { target -> rescheduleTarget = target },
                                                    onOpenRemindersSetup = {
                                                        overlayName = OverlayScreen.SETTINGS.name
                                                    },
                                                )
                                            }

                                            MainTab.TASKS -> {
                                                AllTasksScreen(
                                                    tasks = tasks.filter { it.completedAtEpochMs == null },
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

                                            MainTab.CALENDAR -> {
                                                CalendarScreen(
                                                    tasks = tasks,
                                                    seriesById = seriesById,
                                                    occurrences = occurrences,
                                                    categoriesById = categoriesById,
                                                    onTaskClick = { taskId ->
                                                        selectedTaskId = taskId
                                                        overlayName = OverlayScreen.DETAILS.name
                                                    },
                                                    onCompleteItem = { tId, occId -> completeItemWithUndo(tId, occId) },
                                                )
                                            }

                                            MainTab.PROGRESS -> {
                                                ProgressScreen(
                                                    tasks = tasks,
                                                    occurrences = occurrences,
                                                    categoriesById = categoriesById,
                                                    today = now.toLocalDate(),
                                                    onReopen = { entry -> reopenCompletedEntry(entry) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            OverlayScreen.DETAILS -> {
                                val task = tasks.find { it.id == selectedTaskId }
                                val repeatLabel = task?.seriesId?.let { seriesById[it] }
                                    ?.let { RecurrenceEngine.describeSeries(it) }
                                val todayIso = now.toLocalDate().toString()
                                val activeOccId = task?.let { t ->
                                    occurrences
                                        .filter {
                                            it.taskId == t.id &&
                                                it.deletedAtEpochMs == null &&
                                                it.completedAtEpochMs == null
                                        }
                                        .sortedBy { it.occurrenceDateIso }
                                        .let { list ->
                                            list.firstOrNull { it.occurrenceDateIso == todayIso } ?: list.firstOrNull()
                                        }
                                        ?.id
                                }
                                val taskReminders = activeOccId?.let { remindersByOccurrence[it] }.orEmpty()

                                TaskDetailsScreen(
                                    task = task,
                                    categoryName = task?.categoryId?.let { categoriesById[it]?.name },
                                    repeatLabel = repeatLabel,
                                    activeOccurrenceId = activeOccId,
                                    reminders = taskReminders,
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
                                            val nowMs = System.currentTimeMillis()
                                            if (pin) {
                                                db.taskDao().pinExclusively(id, nowMs)
                                            } else {
                                                db.taskDao().setPinned(id, false, nowMs)
                                            }
                                        }
                                    },
                                    onDeleteOccurrence = { occId ->
                                        val title = task?.title ?: "task"
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                        deleteOccurrenceWithUndo(occId, title)
                                    },
                                    onDelete = {
                                        val idToDelete = selectedTaskId
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                        if (idToDelete != null) {
                                            deleteTaskWithUndo(idToDelete)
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
                                val existingSeries = existing?.seriesId?.let { seriesById[it] }
                                val existingOccId = existing?.let { t ->
                                    occurrences
                                        .filter { it.taskId == t.id && it.deletedAtEpochMs == null && it.completedAtEpochMs == null }
                                        .minByOrNull { it.occurrenceDateIso }
                                        ?.id
                                }
                                val existingReminders = existingOccId?.let { remindersByOccurrence[it] }
                                    .orEmpty()
                                    .filter {
                                        it.deliveryState == ReminderDeliveryState.PENDING ||
                                            it.deliveryState == ReminderDeliveryState.SNOOZED
                                    }

                                TaskEditorScreen(
                                    existingTask = existing,
                                    existingSeries = existingSeries,
                                    existingReminders = existingReminders,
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
                                                val nowMs = System.currentTimeMillis()
                                                val newId = newStableId()
                                                db.categoryDao().insert(
                                                    CategoryEntity(
                                                        id = newId,
                                                        name = name,
                                                        createdAtEpochMs = nowMs,
                                                        updatedAtEpochMs = nowMs,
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
                                            val nowMs = System.currentTimeMillis()
                                            val today = LocalDate.now()

                                            val finalSeriesId: String? = when {
                                                draft.repeatRuleType == null -> {
                                                    if (existingSeries != null) {
                                                        db.occurrenceDao().deleteFutureUnfinishedForSeries(
                                                            existingSeries.id,
                                                            today.toString(),
                                                        )
                                                        db.recurringSeriesDao().deleteById(existingSeries.id)
                                                    }
                                                    null
                                                }
                                                existingSeries != null -> {
                                                    val updatedSeries = existingSeries.copy(
                                                        ruleType = draft.repeatRuleType,
                                                        weekdaysMask = draft.weekdaysMask,
                                                        intervalDays = draft.intervalDays,
                                                        endDateIso = draft.repeatEndDateIso,
                                                        updatedAtEpochMs = nowMs,
                                                    )
                                                    db.recurringSeriesDao().update(updatedSeries)
                                                    db.occurrenceDao().deleteFutureUnfinishedForSeries(
                                                        existingSeries.id,
                                                        today.toString(),
                                                    )
                                                    existingSeries.id
                                                }
                                                else -> {
                                                    val newSeriesId = newStableId()
                                                    db.recurringSeriesDao().insert(
                                                        RecurringSeriesEntity(
                                                            id = newSeriesId,
                                                            ruleType = draft.repeatRuleType,
                                                            weekdaysMask = draft.weekdaysMask,
                                                            intervalDays = draft.intervalDays,
                                                            endDateIso = draft.repeatEndDateIso,
                                                            createdAtEpochMs = nowMs,
                                                            updatedAtEpochMs = nowMs,
                                                        ),
                                                    )
                                                    newSeriesId
                                                }
                                            }

                                            val savedTask: TaskEntity = if (existing != null) {
                                                existing.copy(
                                                    title = draft.title,
                                                    notes = draft.notes,
                                                    categoryId = draft.categoryId,
                                                    importance = draft.importance,
                                                    estimatedMinutes = draft.estimatedMinutes,
                                                    startLocalDateTime = draft.startLocalDateTime,
                                                    deadlineLocalDate = draft.deadlineLocalDate,
                                                    deadlineLocalTime = draft.deadlineLocalTime,
                                                    seriesId = finalSeriesId,
                                                    updatedAtEpochMs = nowMs,
                                                ).also { db.taskDao().update(it) }
                                            } else {
                                                TaskEntity(
                                                    id = newStableId(),
                                                    title = draft.title,
                                                    notes = draft.notes,
                                                    categoryId = draft.categoryId,
                                                    importance = draft.importance,
                                                    estimatedMinutes = draft.estimatedMinutes,
                                                    startLocalDateTime = draft.startLocalDateTime,
                                                    deadlineLocalDate = draft.deadlineLocalDate,
                                                    deadlineLocalTime = draft.deadlineLocalTime,
                                                    seriesId = finalSeriesId,
                                                    createdAtEpochMs = nowMs,
                                                    updatedAtEpochMs = nowMs,
                                                ).also { db.taskDao().insert(it) }
                                            }

                                            var targetOcc: TaskOccurrenceEntity? = null
                                            if (finalSeriesId != null) {
                                                val series = db.recurringSeriesDao().getById(finalSeriesId)
                                                if (series != null) {
                                                    val existingDates = db.occurrenceDao().getAllForSeries(series.id)
                                                        .map { it.occurrenceDateIso }
                                                        .toSet()
                                                    val missing = RecurrenceEngine.materializeMissingOccurrences(
                                                        task = savedTask,
                                                        series = series,
                                                        existingDateIsos = existingDates,
                                                        today = today,
                                                        nowEpochMs = nowMs,
                                                    )
                                                    if (missing.isNotEmpty()) {
                                                        db.occurrenceDao().insertAllIgnore(missing)
                                                    }
                                                    val allForSeries = db.occurrenceDao().getAllForSeries(series.id)
                                                        .filter { it.deletedAtEpochMs == null && it.completedAtEpochMs == null }
                                                    targetOcc = allForSeries.firstOrNull { it.occurrenceDateIso >= today.toString() }
                                                        ?: allForSeries.firstOrNull()
                                                }
                                            } else {
                                                val existingSingle = db.occurrenceDao().getPrimarySingleOccurrence(savedTask.id)
                                                val occDate = savedTask.deadlineLocalDate
                                                    ?: savedTask.startLocalDateTime?.take(10)
                                                    ?: today.toString()
                                                if (existingSingle != null) {
                                                    targetOcc = existingSingle.copy(
                                                        occurrenceDateIso = occDate,
                                                        startLocalDateTime = savedTask.startLocalDateTime,
                                                        deadlineLocalDate = savedTask.deadlineLocalDate,
                                                        deadlineLocalTime = savedTask.deadlineLocalTime,
                                                        updatedAtEpochMs = nowMs,
                                                    ).also { db.occurrenceDao().update(it) }
                                                } else if (draft.reminders.isNotEmpty()) {
                                                    targetOcc = TaskOccurrenceEntity(
                                                        taskId = savedTask.id,
                                                        seriesId = null,
                                                        occurrenceDateIso = occDate,
                                                        startLocalDateTime = savedTask.startLocalDateTime,
                                                        deadlineLocalDate = savedTask.deadlineLocalDate,
                                                        deadlineLocalTime = savedTask.deadlineLocalTime,
                                                        createdAtEpochMs = nowMs,
                                                        updatedAtEpochMs = nowMs,
                                                    ).also { db.occurrenceDao().insert(it) }
                                                }
                                            }

                                            if (targetOcc != null) {
                                                val oldReminders = db.reminderDao().getForOccurrence(targetOcc.id)
                                                oldReminders.forEach { old ->
                                                    ReminderAlarmScheduler.cancel(applicationContext, old.id, targetOcc.id)
                                                }
                                                db.reminderDao().deleteForOccurrence(targetOcc.id)

                                                val settings = ReminderPreferences.get(applicationContext)
                                                ReminderNotificationHelper.ensureChannels(applicationContext, settings)
                                                val dateOnlyTime = LocalTime.of(
                                                    (settings.dateOnlyReminderMinutes / 60).coerceIn(0, 23),
                                                    (settings.dateOnlyReminderMinutes % 60).coerceIn(0, 59),
                                                )

                                                draft.reminders.forEach { remDraft ->
                                                    val planned = ReminderPlanner.computeTrigger(
                                                        anchorType = remDraft.anchorType,
                                                        offsetMinutes = remDraft.offsetMinutes,
                                                        customLocalDateTime = remDraft.customLocalDateTime,
                                                        startLocalDateTime = targetOcc.startLocalDateTime ?: savedTask.startLocalDateTime,
                                                        deadlineLocalDate = targetOcc.deadlineLocalDate ?: savedTask.deadlineLocalDate,
                                                        deadlineLocalTime = targetOcc.deadlineLocalTime ?: savedTask.deadlineLocalTime,
                                                        dateOnlyDefaultTime = dateOnlyTime,
                                                    )
                                                    if (planned is ReminderPlanResult.Planned) {
                                                        val entity = ReminderEntity(
                                                            occurrenceId = targetOcc.id,
                                                            anchorType = remDraft.anchorType,
                                                            offsetMinutes = remDraft.offsetMinutes,
                                                            customLocalDateTime = remDraft.customLocalDateTime,
                                                            triggerAtEpochMs = planned.triggerAtEpochMs,
                                                            deliveryState = ReminderDeliveryState.PENDING,
                                                            createdAtEpochMs = nowMs,
                                                            updatedAtEpochMs = nowMs,
                                                        )
                                                        db.reminderDao().insert(entity)
                                                        ReminderAlarmScheduler.schedule(applicationContext, entity)
                                                    }
                                                }
                                            }

                                            selectedTaskId = null
                                            overlayName = OverlayScreen.NONE.name
                                        }
                                    },
                                )
                            }

                            OverlayScreen.CATEGORIES -> {
                                CategoriesScreen(
                                    categories = categories,
                                    tasks = tasks.filter { it.completedAtEpochMs == null },
                                    onBack = { overlayName = OverlayScreen.NONE.name },
                                    onCreateCategory = { name ->
                                        scope.launch {
                                            val nowMs = System.currentTimeMillis()
                                            db.categoryDao().insert(
                                                CategoryEntity(
                                                    name = name,
                                                    createdAtEpochMs = nowMs,
                                                    updatedAtEpochMs = nowMs,
                                                ),
                                            )
                                        }
                                    },
                                    onDeleteCategory = { catId ->
                                        scope.launch { db.categoryDao().deleteById(catId) }
                                    },
                                )
                            }

                            OverlayScreen.SETTINGS -> {
                                SettingsScreen(
                                    settings = reminderSettings,
                                    onBack = { overlayName = OverlayScreen.NONE.name },
                                    onOpenRemindersSetup = {
                                        overlayName = OverlayScreen.REMINDER_SETUP.name
                                    },
                                )
                            }

                            OverlayScreen.REMINDER_SETUP -> {
                                ReminderSetupScreen(
                                    settings = reminderSettings,
                                    onBack = { overlayName = OverlayScreen.SETTINGS.name },
                                )
                            }
                        }

                        if (showQuickCapture) {
                            QuickCaptureSheet(
                                onDismiss = { showQuickCapture = false },
                                onSave = { title ->
                                    showQuickCapture = false
                                    scope.launch {
                                        val nowMs = System.currentTimeMillis()
                                        db.taskDao().insert(
                                            TaskEntity(
                                                title = title,
                                                createdAtEpochMs = nowMs,
                                                updatedAtEpochMs = nowMs,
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

                        rescheduleTarget?.let { target ->
                            RescheduleDialog(
                                target = target,
                                onDismiss = { rescheduleTarget = null },
                                onConfirm = { preview ->
                                    rescheduleTarget = null
                                    scope.launch {
                                        val nowMs = System.currentTimeMillis()
                                        if (target.occurrenceId != null) {
                                            val occ = db.occurrenceDao().getById(target.occurrenceId)
                                            if (occ != null) {
                                                db.occurrenceDao().update(
                                                    occ.copy(
                                                        startLocalDateTime = preview.newStartLocalDateTime,
                                                        deadlineLocalDate = preview.newDeadlineLocalDate,
                                                        deadlineLocalTime = preview.newDeadlineLocalTime,
                                                        updatedAtEpochMs = nowMs,
                                                    ),
                                                )
                                            }
                                        } else {
                                            val t = db.taskDao().getById(target.taskId)
                                            if (t != null) {
                                                db.taskDao().update(
                                                    t.copy(
                                                        startLocalDateTime = preview.newStartLocalDateTime,
                                                        deadlineLocalDate = preview.newDeadlineLocalDate,
                                                        deadlineLocalTime = preview.newDeadlineLocalTime,
                                                        updatedAtEpochMs = nowMs,
                                                    ),
                                                )
                                            }
                                        }
                                        val settings = ReminderPreferences.get(applicationContext)
                                        ReminderAlarmScheduler.reconcileAllFutureAlarms(
                                            context = applicationContext,
                                            db = db,
                                            settings = settings,
                                            recalculateWallClock = true,
                                        )
                                    }
                                },
                            )
                        }

                        // Monochrome Undo snackbar overlaid above bottom navigation so it survives screen changes.
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .safeDrawingPadding()
                                .padding(horizontal = 16.dp, vertical = 80.dp),
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                actionColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(14.dp),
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
        private const val UNDO_BASE_TIMEOUT_MS = 9_000

        /** SPEC.md: 9-second Undo baseline that respects Android accessibility timeout recommendations. */
        private fun recommendedUndoTimeoutMs(context: Context): Long {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && am != null) {
                am.getRecommendedTimeoutMillis(
                    UNDO_BASE_TIMEOUT_MS,
                    AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
                ).toLong().coerceAtLeast(UNDO_BASE_TIMEOUT_MS.toLong())
            } else {
                UNDO_BASE_TIMEOUT_MS.toLong()
            }
        }
    }
}

@Composable
private fun MonochromeBottomBar(
    activeTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                NavTabButton(
                    label = stringResource(R.string.nav_calendar),
                    selected = activeTab == MainTab.CALENDAR,
                    onClick = { onSelectTab(MainTab.CALENDAR) },
                    modifier = Modifier.weight(1f),
                )
                NavTabButton(
                    label = stringResource(R.string.nav_progress),
                    selected = activeTab == MainTab.PROGRESS,
                    onClick = { onSelectTab(MainTab.PROGRESS) },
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = modifier
                .heightIn(min = 48.dp)
                .semantics {
                    this.selected = true
                    contentDescription = label
                },
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = modifier
                .heightIn(min = 48.dp)
                .semantics {
                    this.selected = false
                    contentDescription = label
                },
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

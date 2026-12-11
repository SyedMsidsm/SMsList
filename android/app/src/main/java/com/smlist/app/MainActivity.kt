package com.smlist.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import com.smlist.app.domain.RecurrenceEngine
import com.smlist.app.domain.ReminderPlanResult
import com.smlist.app.domain.ReminderPlanner
import com.smlist.app.reminders.ReminderAlarmScheduler
import com.smlist.app.reminders.ReminderNotificationHelper
import com.smlist.app.ui.calendar.CalendarScreen
import com.smlist.app.ui.categories.CategoriesScreen
import com.smlist.app.ui.logo.SmOpeningScreen
import com.smlist.app.ui.reminders.ReminderSetupScreen
import com.smlist.app.ui.tasks.AllTasksScreen
import com.smlist.app.ui.tasks.QuickCaptureSheet
import com.smlist.app.ui.tasks.RescheduleDialog
import com.smlist.app.ui.tasks.RescheduleTarget
import com.smlist.app.ui.tasks.TaskDetailsScreen
import com.smlist.app.ui.tasks.TaskEditorScreen
import com.smlist.app.ui.theme.SmsListTheme
import com.smlist.app.ui.today.TodayScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private enum class MainTab {
    TODAY,
    TASKS,
    CALENDAR,
}

private enum class OverlayScreen {
    NONE,
    DETAILS,
    EDITOR,
    CATEGORIES,
    REMINDER_SETUP,
}

class MainActivity : ComponentActivity() {
    private val deepLinkTaskId = mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID)?.let {
            deepLinkTaskId.value = it
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        intent?.getStringExtra(ReminderNotificationHelper.EXTRA_TASK_ID)?.let {
            deepLinkTaskId.value = it
        }

        val shouldPlayOpening = savedInstanceState == null && !hasPlayedOpeningThisLaunch && deepLinkTaskId.value == null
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
                var rescheduleTarget by remember { mutableStateOf<RescheduleTarget?>(null) }

                val pendingDeepLink by deepLinkTaskId
                LaunchedEffect(pendingDeepLink) {
                    if (pendingDeepLink != null) {
                        selectedTaskId = pendingDeepLink
                        overlayName = OverlayScreen.DETAILS.name
                        showOpening = false
                        deepLinkTaskId.value = null
                    }
                }

                var now by remember { mutableStateOf(LocalDateTime.now()) }
                val reminderSettings by remember { ReminderPreferences.observe(applicationContext) }
                    .collectAsState(initial = ReminderSettings())

                val lifecycleOwner = LocalLifecycleOwner.current
                val scope = rememberCoroutineScope()
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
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

                fun completeItem(taskId: String, occurrenceId: String?) {
                    scope.launch {
                        val nowMs = System.currentTimeMillis()
                        if (occurrenceId != null) {
                            db.occurrenceDao().markCompleted(
                                id = occurrenceId,
                                completedAtEpochMs = nowMs,
                                updatedAtEpochMs = nowMs,
                            )
                            ReminderAlarmScheduler.cancelAllForOccurrence(applicationContext, db, occurrenceId, nowMs)
                        } else {
                            db.taskDao().markCompleted(
                                id = taskId,
                                completedAtEpochMs = nowMs,
                                updatedAtEpochMs = nowMs,
                            )
                            db.occurrenceDao().getPrimarySingleOccurrence(taskId)?.let { singleOcc ->
                                db.occurrenceDao().markCompleted(singleOcc.id, nowMs, nowMs)
                                ReminderAlarmScheduler.cancelAllForOccurrence(applicationContext, db, singleOcc.id, nowMs)
                            }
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
                        OverlayScreen.CATEGORIES, OverlayScreen.REMINDER_SETUP -> {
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
                                                    onCompleteItem = { tId, occId -> completeItem(tId, occId) },
                                                    onDeleteOccurrence = { occId ->
                                                        scope.launch {
                                                            val nowMs = System.currentTimeMillis()
                                                            ReminderAlarmScheduler.cancelAllForOccurrence(
                                                                applicationContext,
                                                                db,
                                                                occId,
                                                                nowMs,
                                                            )
                                                            db.occurrenceDao().markDeleted(occId, nowMs, nowMs)
                                                        }
                                                    },
                                                    onRescheduleRequest = { target -> rescheduleTarget = target },
                                                    onOpenRemindersSetup = {
                                                        overlayName = OverlayScreen.REMINDER_SETUP.name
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
                                                    onCompleteItem = { tId, occId -> completeItem(tId, occId) },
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
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                        scope.launch {
                                            val nowMs = System.currentTimeMillis()
                                            ReminderAlarmScheduler.cancelAllForOccurrence(
                                                applicationContext,
                                                db,
                                                occId,
                                                nowMs,
                                            )
                                            db.occurrenceDao().markDeleted(occId, nowMs, nowMs)
                                        }
                                    },
                                    onDelete = {
                                        val idToDelete = selectedTaskId
                                        val seriesToDelete = task?.seriesId
                                        selectedTaskId = null
                                        overlayName = OverlayScreen.NONE.name
                                        scope.launch {
                                            val nowMs = System.currentTimeMillis()
                                            if (idToDelete != null) {
                                                occurrences.filter { it.taskId == idToDelete }.forEach { occ ->
                                                    ReminderAlarmScheduler.cancelAllForOccurrence(
                                                        applicationContext,
                                                        db,
                                                        occ.id,
                                                        nowMs,
                                                    )
                                                }
                                                db.taskDao().hardDelete(idToDelete)
                                            }
                                            if (seriesToDelete != null) {
                                                db.recurringSeriesDao().deleteById(seriesToDelete)
                                            }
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

                                            // Replace obsolete reminders for this occurrence and schedule new ones.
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

                            OverlayScreen.REMINDER_SETUP -> {
                                ReminderSetupScreen(
                                    settings = reminderSettings,
                                    onBack = { overlayName = OverlayScreen.NONE.name },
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
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                fontSize = 13.sp,
            )
        }
    }
}

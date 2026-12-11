package com.smlist.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.smlist.app.MainActivity
import com.smlist.app.R
import com.smlist.app.data.db.SmsListDatabase
import com.smlist.app.domain.WidgetSizeClass
import com.smlist.app.domain.WidgetSnapshot
import com.smlist.app.domain.WidgetSnapshotBuilder
import com.smlist.app.domain.WidgetTaskItem
import com.smlist.app.reminders.ReminderNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

object SmsListWidgetUpdater {
    const val EXTRA_OPEN_QUICK_CAPTURE = "com.smlist.app.extra.OPEN_QUICK_CAPTURE"
    const val ACTION_WIDGET_DONE = "com.smlist.app.action.WIDGET_DONE"

    fun refreshAllAsync(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            refreshAllSuspend(appContext)
        }
    }

    suspend fun refreshAllSuspend(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val db = SmsListDatabase.getInstance(appContext)

        val tasks = db.taskDao().getAllActiveTasks()
        val seriesById = db.recurringSeriesDao().getAll().associateBy { it.id }
        val occurrences = db.occurrenceDao().getAllActive()
        val snapshot = WidgetSnapshotBuilder.build(
            tasks = tasks,
            seriesById = seriesById,
            occurrences = occurrences,
            now = LocalDateTime.now(),
        )

        val providers = listOf(
            CompactWidgetProvider::class.java to WidgetSizeClass.COMPACT,
            WideWidgetProvider::class.java to WidgetSizeClass.WIDE,
            ExpandedWidgetProvider::class.java to WidgetSizeClass.EXPANDED,
        )

        providers.forEach { (providerClass, defaultSize) ->
            val ids = manager.getAppWidgetIds(ComponentName(appContext, providerClass))
            ids.forEach { widgetId ->
                updateSingleWidget(appContext, manager, widgetId, defaultSize, snapshot)
            }
        }
    }

    suspend fun updateWidgetsForProvider(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
        defaultSize: WidgetSizeClass,
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val db = SmsListDatabase.getInstance(appContext)
        val tasks = db.taskDao().getAllActiveTasks()
        val seriesById = db.recurringSeriesDao().getAll().associateBy { it.id }
        val occurrences = db.occurrenceDao().getAllActive()
        val snapshot = WidgetSnapshotBuilder.build(
            tasks = tasks,
            seriesById = seriesById,
            occurrences = occurrences,
            now = LocalDateTime.now(),
        )
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(appContext, manager, widgetId, defaultSize, snapshot)
        }
    }

    private fun updateSingleWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        defaultSize: WidgetSizeClass,
        snapshot: WidgetSnapshot,
    ) {
        val options = manager.getAppWidgetOptions(widgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val sizeClass = WidgetSnapshotBuilder.resolveSizeClass(minW, minH, defaultSize)

        val views = when (sizeClass) {
            WidgetSizeClass.COMPACT -> buildCompactViews(context, snapshot)
            WidgetSizeClass.WIDE -> buildWideViews(context, snapshot)
            WidgetSizeClass.EXPANDED -> buildExpandedViews(context, snapshot)
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun buildCompactViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_compact)
        when (snapshot) {
            is WidgetSnapshot.Ready -> {
                views.setTextViewText(R.id.widget_kicker, kickerFor(context, snapshot.hero))
                views.setTextViewText(R.id.widget_title, snapshot.hero.title)
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.action_done))
                views.setOnClickPendingIntent(R.id.widget_title, openTaskPendingIntent(context, snapshot.hero.taskId))
                views.setOnClickPendingIntent(
                    R.id.widget_primary_action,
                    donePendingIntent(context, snapshot.hero.taskId, snapshot.hero.occurrenceId),
                )
            }
            is WidgetSnapshot.UpcomingOnly -> {
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.widget_upcoming_kicker))
                views.setTextViewText(R.id.widget_title, "${snapshot.title} · ${snapshot.startsText}")
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_add_task))
                views.setOnClickPendingIntent(R.id.widget_title, openTaskPendingIntent(context, snapshot.taskId))
                views.setOnClickPendingIntent(R.id.widget_primary_action, quickAddPendingIntent(context))
            }
            WidgetSnapshot.Empty -> {
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_add_task))
                views.setOnClickPendingIntent(R.id.widget_title, openAppPendingIntent(context))
                views.setOnClickPendingIntent(R.id.widget_primary_action, quickAddPendingIntent(context))
            }
        }
        return views
    }

    private fun buildWideViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_wide)
        views.setOnClickPendingIntent(R.id.widget_quick_add, quickAddPendingIntent(context))

        when (snapshot) {
            is WidgetSnapshot.Ready -> {
                views.setTextViewText(R.id.widget_kicker, kickerFor(context, snapshot.hero))
                views.setTextViewText(R.id.widget_title, snapshot.hero.title)
                views.setTextViewText(R.id.widget_subtitle, snapshot.hero.subtitle)
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.action_done))
                views.setViewVisibility(R.id.widget_primary_action, View.VISIBLE)
                views.setOnClickPendingIntent(
                    R.id.widget_text_container,
                    openTaskPendingIntent(context, snapshot.hero.taskId),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_primary_action,
                    donePendingIntent(context, snapshot.hero.taskId, snapshot.hero.occurrenceId),
                )
            }
            is WidgetSnapshot.UpcomingOnly -> {
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.widget_upcoming_kicker))
                views.setTextViewText(R.id.widget_title, snapshot.title)
                views.setTextViewText(R.id.widget_subtitle, snapshot.startsText)
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_open_short))
                views.setViewVisibility(R.id.widget_primary_action, View.VISIBLE)
                views.setOnClickPendingIntent(
                    R.id.widget_text_container,
                    openTaskPendingIntent(context, snapshot.taskId),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_primary_action,
                    openTaskPendingIntent(context, snapshot.taskId),
                )
            }
            WidgetSnapshot.Empty -> {
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.widget_empty_subtitle))
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_add_task))
                views.setViewVisibility(R.id.widget_primary_action, View.VISIBLE)
                views.setOnClickPendingIntent(R.id.widget_text_container, openAppPendingIntent(context))
                views.setOnClickPendingIntent(R.id.widget_primary_action, quickAddPendingIntent(context))
            }
        }
        return views
    }

    private fun buildExpandedViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_expanded)
        views.setOnClickPendingIntent(R.id.widget_quick_add, quickAddPendingIntent(context))
        views.setOnClickPendingIntent(R.id.widget_open_app, openAppPendingIntent(context))

        when (snapshot) {
            is WidgetSnapshot.Ready -> {
                val countLabel = "${snapshot.totalReadyCount} ready"
                views.setTextViewText(R.id.widget_header_title, "Today · $countLabel")
                views.setTextViewText(R.id.widget_kicker, kickerFor(context, snapshot.hero))
                views.setTextViewText(R.id.widget_title, snapshot.hero.title)
                views.setTextViewText(R.id.widget_subtitle, snapshot.hero.subtitle)
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.action_done))
                views.setOnClickPendingIntent(
                    R.id.widget_title,
                    openTaskPendingIntent(context, snapshot.hero.taskId),
                )
                views.setOnClickPendingIntent(
                    R.id.widget_primary_action,
                    donePendingIntent(context, snapshot.hero.taskId, snapshot.hero.occurrenceId),
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && snapshot.rest.isNotEmpty()) {
                    views.setViewVisibility(R.id.widget_task_list, View.VISIBLE)
                    val builder = RemoteViews.RemoteCollectionItems.Builder()
                    snapshot.rest.forEachIndexed { idx, item ->
                        val row = RemoteViews(context.packageName, R.layout.widget_list_row)
                        row.setTextViewText(R.id.widget_row_title, item.title)
                        row.setTextViewText(R.id.widget_row_subtitle, item.subtitle)
                        row.setOnClickResponse(
                            R.id.widget_row_text_area,
                            RemoteViews.RemoteResponse.fromPendingIntent(
                                openTaskPendingIntent(context, item.taskId),
                            ),
                        )
                        row.setOnClickResponse(
                            R.id.widget_row_done,
                            RemoteViews.RemoteResponse.fromPendingIntent(
                                donePendingIntent(context, item.taskId, item.occurrenceId),
                            ),
                        )
                        builder.addItem(idx.toLong(), row)
                    }
                    views.setRemoteAdapter(R.id.widget_task_list, builder.setHasStableIds(true).build())
                } else {
                    views.setViewVisibility(R.id.widget_task_list, View.GONE)
                }
            }

            is WidgetSnapshot.UpcomingOnly -> {
                views.setTextViewText(R.id.widget_header_title, context.getString(R.string.nav_today))
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.widget_upcoming_kicker))
                views.setTextViewText(R.id.widget_title, snapshot.title)
                views.setTextViewText(R.id.widget_subtitle, snapshot.startsText)
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_add_task))
                views.setOnClickPendingIntent(R.id.widget_title, openTaskPendingIntent(context, snapshot.taskId))
                views.setOnClickPendingIntent(R.id.widget_primary_action, quickAddPendingIntent(context))
                views.setViewVisibility(R.id.widget_task_list, View.GONE)
            }

            WidgetSnapshot.Empty -> {
                views.setTextViewText(R.id.widget_header_title, context.getString(R.string.nav_today))
                views.setTextViewText(R.id.widget_kicker, context.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_empty_title))
                views.setTextViewText(R.id.widget_subtitle, context.getString(R.string.widget_empty_subtitle))
                views.setTextViewText(R.id.widget_primary_action, context.getString(R.string.widget_add_task))
                views.setOnClickPendingIntent(R.id.widget_title, openAppPendingIntent(context))
                views.setOnClickPendingIntent(R.id.widget_primary_action, quickAddPendingIntent(context))
                views.setViewVisibility(R.id.widget_task_list, View.GONE)
            }
        }
        return views
    }

    private fun kickerFor(context: Context, item: WidgetTaskItem): String = when {
        item.isPinned -> "PINNED · DO THIS NEXT"
        item.isOverdue -> "OVERDUE · DO THIS NEXT"
        else -> context.getString(R.string.today_do_this_next)
    }

    // Security S3: Every widget PendingIntent uses FLAG_IMMUTABLE and an explicit component.
    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            10_001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun quickAddPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_QUICK_CAPTURE, true)
        }
        return PendingIntent.getActivity(
            context,
            10_002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openTaskPendingIntent(context: Context, taskId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderNotificationHelper.EXTRA_TASK_ID, taskId)
        }
        val reqCode = 20_000 + (taskId.hashCode() and 0x00FFFFFF)
        return PendingIntent.getActivity(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun donePendingIntent(context: Context, taskId: String, occurrenceId: String?): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = ACTION_WIDGET_DONE
            putExtra(ReminderNotificationHelper.EXTRA_TASK_ID, taskId)
            if (occurrenceId != null) {
                putExtra(ReminderNotificationHelper.EXTRA_OCCURRENCE_ID, occurrenceId)
            }
        }
        val key = occurrenceId ?: taskId
        val reqCode = 40_000 + (key.hashCode() and 0x00FFFFFF)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

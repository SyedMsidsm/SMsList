package com.smlist.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.smlist.app.domain.WidgetSizeClass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

abstract class BaseSmsListWidgetProvider(
    private val defaultSize: WidgetSizeClass,
) : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SmsListWidgetUpdater.updateWidgetsForProvider(
                    context = context,
                    manager = appWidgetManager,
                    appWidgetIds = appWidgetIds,
                    defaultSize = defaultSize,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                SmsListWidgetUpdater.updateWidgetsForProvider(
                    context = context,
                    manager = appWidgetManager,
                    appWidgetIds = intArrayOf(appWidgetId),
                    defaultSize = defaultSize,
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class CompactWidgetProvider : BaseSmsListWidgetProvider(WidgetSizeClass.COMPACT)

class WideWidgetProvider : BaseSmsListWidgetProvider(WidgetSizeClass.WIDE)

class ExpandedWidgetProvider : BaseSmsListWidgetProvider(WidgetSizeClass.EXPANDED)

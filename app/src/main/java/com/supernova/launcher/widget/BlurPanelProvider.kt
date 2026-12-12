package com.supernova.launcher.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.supernova.launcher.R

// Resizable live-blurred glass panel widget. On One UI devices with
// SamsungBlur support, WidgetController applies hardware window blur directly
// to its host view; other devices show a soft translucent glass tint.
class BlurPanelProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_blur_panel)
        for (id in appWidgetIds) {
            manager.updateAppWidget(id, views)
        }
    }
}

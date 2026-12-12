package com.supernova.launcher.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import android.view.View
import android.widget.RemoteViews
import com.supernova.launcher.R
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

// Nebula: the Calendar widget: today's date over the coming week's events
// (CalendarWidgetService lists them). It follows the calendar through
// CalendarWidgetJob, turns the day over at midnight with an alarm, and
// without calendar access shows a line that asks for it
// (CalendarPermissionActivity).
class CalendarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it) }
        manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widgetCalendarList)
        CalendarWidgetJob.schedule(context)
        scheduleMidnight(context)
    }

    override fun onEnabled(context: Context) {
        CalendarWidgetJob.schedule(context)
        scheduleMidnight(context)
    }

    override fun onDisabled(context: Context) {
        CalendarWidgetJob.cancel(context)
        context.getSystemService(AlarmManager::class.java)?.cancel(midnightIntent(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_MIDNIGHT || intent.action in REFRESH_ON) refreshAll(context)
    }

    companion object {

        private const val ACTION_MIDNIGHT = "com.jwlei.nebula.widget.CALENDAR_MIDNIGHT"
        private val REFRESH_ON =
            setOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED)
        private const val REQUEST_HEADER = 10
        private const val REQUEST_EVENT = 11
        private const val REQUEST_PERMISSION = 12
        private const val REQUEST_MIDNIGHT = 13

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, CalendarWidgetProvider::class.java))

        // Every Calendar widget redrawn and its list read again: the
        // calendar changed, access was granted, or the day turned over.
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = ids(context)
            if (ids.isEmpty()) return
            ids.forEach { update(context, manager, it) }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widgetCalendarList)
            scheduleMidnight(context)
        }

        private fun update(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_calendar)
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMd")
            views.setCharSequence(R.id.widgetCalendarDate, "setFormat12Hour", pattern)
            views.setCharSequence(R.id.widgetCalendarDate, "setFormat24Hour", pattern)
            val header = WidgetIntents.calendarToday(context, REQUEST_HEADER)
            views.setOnClickPendingIntent(R.id.widgetCalendarHeader, header)

            val granted = CalendarEvents.granted(context)
            views.setViewVisibility(R.id.widgetCalendarPermission, if (granted) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.widgetCalendarList, if (granted) View.VISIBLE else View.GONE)
            if (granted) {
                // A distinct data uri per widget, or the host would share one
                // list between them.
                val service = Intent(context, CalendarWidgetService::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                service.data = Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME))
                views.setRemoteAdapter(R.id.widgetCalendarList, service)
                views.setEmptyView(R.id.widgetCalendarList, R.id.widgetCalendarEmpty)
                views.setPendingIntentTemplate(R.id.widgetCalendarList, eventTemplate(context))
            } else {
                views.setViewVisibility(R.id.widgetCalendarEmpty, View.GONE)
                val ask = Intent(context, CalendarPermissionActivity::class.java)
                val askTap = WidgetIntents.activity(context, REQUEST_PERMISSION, ask)
                views.setOnClickPendingIntent(R.id.widgetCalendarPermission, askTap)
            }
            manager.updateAppWidget(appWidgetId, views)
        }

        // Each event row fills in its own event (CalendarWidgetService).
        private fun eventTemplate(context: Context): PendingIntent {
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            return PendingIntent.getActivity(
                context, REQUEST_EVENT,
                Intent(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable
            )
        }

        private fun midnightIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, REQUEST_MIDNIGHT,
            Intent(context, CalendarWidgetProvider::class.java).setAction(ACTION_MIDNIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // A minute past midnight, give or take: "Today" and "Tomorrow" move
        // on. An inexact alarm needs no permission.
        private fun scheduleMidnight(context: Context) {
            val zone = ZoneId.systemDefault()
            val next = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).plusMinutes(1).toInstant().toEpochMilli()
            context.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC, next, midnightIntent(context))
        }
    }
}

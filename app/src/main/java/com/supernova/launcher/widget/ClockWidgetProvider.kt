package com.supernova.launcher.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.RemoteViews
import com.supernova.launcher.R
import java.util.Locale

// Nebula: the Clock widget: the time, the date, and the next alarm when one
// is set. The time and date are TextClocks, which the host keeps ticking;
// this only sets the date's pattern for the language, the alarm line, the
// text sizes for the widget's size and the taps. A tap on the time opens the
// clock app's alarms, one on the date the calendar.
class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        options: Bundle
    ) = update(context, manager, appWidgetId)

    // The next alarm changed, or the clock, its zone or the language: every
    // Clock widget again. (These broadcasts may reach a manifest receiver.)
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ON) updateAll(context)
    }

    companion object {

        private val REFRESH_ON = setOf(
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED
        )

        // The time's size in sp for a widget this many dp tall and wide: it
        // fills about half the height, and four digits fit the width.
        private const val TIME_OF_HEIGHT = 0.5f
        private const val TIME_OF_WIDTH = 0.28f
        private const val TIME_MIN_SP = 28f
        private const val TIME_MAX_SP = 96f
        private const val DATE_OF_TIME = 0.28f
        private const val DATE_MIN_SP = 12f

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))
                .forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_clock)
            val datePattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
            views.setCharSequence(R.id.widgetClockDate, "setFormat12Hour", datePattern)
            views.setCharSequence(R.id.widgetClockDate, "setFormat24Hour", datePattern)

            val options = manager.getAppWidgetOptions(appWidgetId)
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).takeIf { it > 0 } ?: DEFAULT_DP
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: DEFAULT_DP
            val time = minOf(height * TIME_OF_HEIGHT, width * TIME_OF_WIDTH).coerceIn(TIME_MIN_SP, TIME_MAX_SP)
            views.setTextViewTextSize(R.id.widgetClockTime, TypedValue.COMPLEX_UNIT_SP, time)
            views.setTextViewTextSize(
                R.id.widgetClockDate, TypedValue.COMPLEX_UNIT_SP, (time * DATE_OF_TIME).coerceAtLeast(DATE_MIN_SP)
            )

            val alarm = nextAlarm(context)
            views.setTextViewText(R.id.widgetClockAlarm, alarm.orEmpty())
            val alarmShown = if (alarm == null) android.view.View.GONE else android.view.View.VISIBLE
            views.setViewVisibility(R.id.widgetClockAlarm, alarmShown)
            views.setTextViewCompoundDrawablesRelative(R.id.widgetClockAlarm, R.drawable.ic_widget_alarm, 0, 0, 0)

            val alarms = WidgetIntents.activity(context, REQUEST_ALARMS, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            views.setOnClickPendingIntent(R.id.widgetClockTime, alarms)
            views.setOnClickPendingIntent(R.id.widgetClockAlarm, WidgetIntents.nextAlarm(context, REQUEST_NEXT_ALARM))
            views.setOnClickPendingIntent(R.id.widgetClockDate, WidgetIntents.calendarToday(context, REQUEST_CALENDAR))
            manager.updateAppWidget(appWidgetId, views)
        }

        // "Wed 07:30" for the next alarm the system knows of, in the
        // phone's 12 or 24 hour clock; null with none set.
        private fun nextAlarm(context: Context): String? {
            val next = context.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return null
            val skeleton = if (DateFormat.is24HourFormat(context)) "EEEHHmm" else "EEEhmma"
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
            return DateFormat.format(pattern, next.triggerTime).toString()
        }

        private const val DEFAULT_DP = 110
        private const val REQUEST_ALARMS = 0
        private const val REQUEST_NEXT_ALARM = 1
        private const val REQUEST_CALENDAR = 2
    }
}

// Nebula: the taps the Clock and Calendar widgets hand the host, as
// PendingIntents that open another app.
internal object WidgetIntents {

    fun activity(context: Context, request: Int, intent: Intent): PendingIntent =
        PendingIntent.getActivity(
            context, request, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    // The calendar app on today's date.
    fun calendarToday(context: Context, request: Int): PendingIntent {
        val uri = android.provider.CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time").appendPath(System.currentTimeMillis().toString()).build()
        return activity(context, request, Intent(Intent.ACTION_VIEW, uri))
    }

    // What the next alarm's own app set to open (the clock), else the
    // alarms list.
    fun nextAlarm(context: Context, request: Int): PendingIntent =
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent
            ?: activity(context, request, Intent(AlarmClock.ACTION_SHOW_ALARMS))
}

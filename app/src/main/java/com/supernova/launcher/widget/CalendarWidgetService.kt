package com.supernova.launcher.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.supernova.launcher.R

// Nebula: the rows of the Calendar widget's list, read on the host's binder
// thread (onDataSetChanged may block). A tap opens the event in the
// calendar app.
class CalendarWidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val context: Context) : RemoteViewsFactory {

        private var events: List<CalendarEvents.Event> = emptyList()

        override fun onCreate() = Unit

        override fun onDataSetChanged() {
            events = CalendarEvents.upcoming(context)
        }

        override fun onDestroy() {
            events = emptyList()
        }

        override fun getCount(): Int = events.size

        override fun getViewAt(position: Int): RemoteViews {
            val event = events.getOrNull(position) ?: return loadingView()
            return RemoteViews(context.packageName, R.layout.widget_calendar_event).apply {
                val title = event.title.ifBlank { context.getString(R.string.widget_event_untitled) }
                setTextViewText(R.id.widgetEventTitle, title)
                setTextViewText(R.id.widgetEventWhen, CalendarEvents.describe(context, event))
                setInt(R.id.widgetEventColor, "setColorFilter", event.color or OPAQUE)
                val open = Intent()
                    .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.beginMs)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.endMs)
                setOnClickFillInIntent(R.id.widgetEventRoot, open)
            }
        }

        override fun getLoadingView(): RemoteViews = loadingView()

        private fun loadingView() = RemoteViews(context.packageName, R.layout.widget_calendar_event)

        override fun getViewTypeCount(): Int = 1

        // An instance of a repeating event is its event at its start.
        override fun getItemId(position: Int): Long =
            events.getOrNull(position)?.let { java.util.Objects.hash(it.eventId, it.beginMs).toLong() } ?: 0L

        override fun hasStableIds(): Boolean = true
    }

    private companion object {
        const val OPAQUE = 0xFF000000.toInt()
    }
}

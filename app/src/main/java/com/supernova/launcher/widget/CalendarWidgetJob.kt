package com.supernova.launcher.widget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.provider.CalendarContract
import com.supernova.launcher.runLogged

// Nebula: wakes the Calendar widget when the calendar changes (an event
// added, a sync), through the system's watch on the calendar's content,
// which runs even while Nebula doesn't. A job watches once, so each run
// sets the next.
class CalendarWidgetJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        CalendarWidgetProvider.refreshAll(this)
        schedule(this)
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        // Nebula's only job; any number of its own would do.
        private const val JOB_ID = 0x4E42
        private const val SETTLE_MS = 2_000L
        private const val MAX_WAIT_MS = 15_000L

        fun schedule(context: Context) {
            if (!CalendarEvents.granted(context)) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, CalendarWidgetJob::class.java))
                .addTriggerContentUri(
                    JobInfo.TriggerContentUri(
                        CalendarContract.CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS
                    )
                )
                .setTriggerContentUpdateDelay(SETTLE_MS)
                .setTriggerContentMaxDelay(MAX_WAIT_MS)
                .build()
            runLogged("watch the calendar for the widget") {
                context.getSystemService(JobScheduler::class.java)?.schedule(job)
            }
        }

        fun cancel(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID)
        }
    }
}

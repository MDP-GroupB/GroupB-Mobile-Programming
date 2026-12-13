package com.groupb.scpd.data.reminder

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.groupb.scpd.domain.reminder.PlannedReminder
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderRules
import java.util.concurrent.TimeUnit

/** Books and removes reminder jobs on the phone. An interface, so tests can use a fake. */
interface ReminderScheduler {
    /** Removes every reminder job, then books exactly these. */
    fun replaceAll(reminders: List<PlannedReminder>, lead: ReminderLead, nowMillis: Long)
    /** Removes every reminder job (reminders off, or signed out). */
    fun cancelAll()
}

/**
 * Uses WorkManager (Concurrency and Services lecture): the jobs are stored in a database,
 * so they still run after the app is closed or the phone restarts. Each event has one
 * unique job ("reminder-<eventId>"), and all of them share a tag so they can be removed together.
 */
class WorkManagerReminderScheduler(private val workManager: WorkManager) : ReminderScheduler {

    override fun replaceAll(reminders: List<PlannedReminder>, lead: ReminderLead, nowMillis: Long) {
        // Removing everything first also drops reminders for bookings that were cancelled
        workManager.cancelAllWorkByTag(TAG)
        reminders.forEach { reminder ->
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(ReminderRules.delayMillis(reminder, nowMillis), TimeUnit.MILLISECONDS)
                .setInputData(
                    workDataOf(
                        ReminderWorker.KEY_EVENT_ID to reminder.eventId,
                        ReminderWorker.KEY_TITLE to reminder.title,
                        ReminderWorker.KEY_VENUE to reminder.venue,
                        ReminderWorker.KEY_LEAD to lead.name,
                    )
                )
                .addTag(TAG)
                .build()
            workManager.enqueueUniqueWork("reminder-${reminder.eventId}", ExistingWorkPolicy.REPLACE, request)
        }
    }

    override fun cancelAll() {
        workManager.cancelAllWorkByTag(TAG)
    }

    companion object {
        const val TAG = "event-reminder"
    }
}
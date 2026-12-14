package com.groupb.scpd.domain.reminder

import com.groupb.scpd.domain.booking.BookedEvent

/** When a reminder arrives before the event: the two choices Part 1 promised (S13). */
enum class ReminderLead(val millis: Long, val label: String, val phrase: String) {
    ONE_HOUR(60 * 60 * 1000L, "1 hour before", "in 1 hour"),
    ONE_DAY(24 * 60 * 60 * 1000L, "1 day before", "in 1 day"),
}

/**
 * The student's Notification settings. Off by default: reminders start only when the student turns them on.
 * `promptSeen` is true once the student answered the one-time "Never miss an event" prompt on Home,
 * or made any choice in Notification settings, so the prompt is never shown again.
 */
data class ReminderSettings(
    val enabled: Boolean = false,
    val lead: ReminderLead = ReminderLead.ONE_HOUR,
    val promptSeen: Boolean = false,
)

/** One reminder to schedule: which booked event, and when to show it. */
data class PlannedReminder(
    val eventId: String,
    val title: String,
    val venue: String,
    val startMillis: Long,
    val remindAtMillis: Long,
)

/**
 * Decides which reminders a student should get. Plain Kotlin with the clock passed in,
 * so unit tests can check every case without a phone or real time.
 */
object ReminderRules {

    /**
     * One reminder per confirmed booking, at the event start minus the chosen lead time.
     * Nothing when reminders are off. An event whose reminder time has already passed gets none:
     * showing it straight away would repeat it every time the reminders are refreshed.
     */
    fun plan(bookings: List<BookedEvent>, settings: ReminderSettings, nowMillis: Long): List<PlannedReminder> {
        if (!settings.enabled) return emptyList()
        return bookings
            .filter { it.startMillis > 0L }   // 0 means the start time is unknown
            .filter { !it.eventCancelled }     // no reminder for an event the office cancelled
            .map { PlannedReminder(it.id, it.title, it.venue, it.startMillis, it.startMillis - settings.lead.millis) }
            .filter { it.remindAtMillis > nowMillis }
    }

    /** How long WorkManager should wait before showing the reminder. */
    fun delayMillis(reminder: PlannedReminder, nowMillis: Long): Long =
        (reminder.remindAtMillis - nowMillis).coerceAtLeast(0L)

    /** Notification title, e.g. "Intro to Robotics starts in 1 hour". */
    fun title(eventTitle: String, lead: ReminderLead): String = "$eventTitle starts ${lead.phrase}"

    /**
     * Notification text. Only the venue and what to do next: no student details,
     * because a notification can be read on the lock screen (lecture: no personal information).
     */
    fun text(venue: String): String {
        val place = venue.trim().ifEmpty { "the venue" }
        return "At $place. Tap to open My bookings and your attendance pass."
    }
}
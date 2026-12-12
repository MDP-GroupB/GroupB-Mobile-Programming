package com.groupb.scpd.data.reminder

import com.groupb.scpd.domain.booking.BookedEvent
import com.groupb.scpd.domain.reminder.ReminderRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/**
 * Keeps the reminder jobs on the phone in step with the student's bookings and settings (S13):
 * a new booking gets a reminder, a cancelled one loses it, and turning reminders off removes them all.
 * The clock and the booking list are passed in, so unit tests can use fakes.
 */
class ReminderSync(
    private val loadBookings: suspend () -> List<BookedEvent>,
    private val settings: ReminderSettingsRepository,
    private val scheduler: ReminderScheduler,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** Makes the reminder jobs match the confirmed bookings. Safe to call often (Home, settings changes). */
    suspend fun refresh() {
        val current = settings.settings.first()
        if (!current.enabled) {
            scheduler.cancelAll()
            return
        }
        val bookings = try {
            loadBookings()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return   // offline or signed out: keep the reminders already booked rather than losing them
        }
        val time = now()
        scheduler.replaceAll(ReminderRules.plan(bookings, current, time), current.lead, time)
    }

    /**
     * On sign-out: removes every reminder job, so the next person on this phone gets none of them.
     * The settings stay saved under this account, so they come back when the same student signs in again.
     */
    fun onSignOut() {
        scheduler.cancelAll()
    }
}
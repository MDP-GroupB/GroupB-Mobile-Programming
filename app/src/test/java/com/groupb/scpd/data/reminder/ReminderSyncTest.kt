package com.groupb.scpd.data.reminder

import com.groupb.scpd.domain.booking.BookedEvent
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderSettings
import com.groupb.scpd.testutil.FakeReminderScheduler
import com.groupb.scpd.testutil.FakeReminderSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ReminderSyncTest {

    private val hour = 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private val workshop = BookedEvent("e1", "Intro to Robotics", "BB80", now + 48 * hour)
    private val soon = BookedEvent("e2", "Chess Night", "TCR1", now + 3 * hour)

    private val settings = FakeReminderSettingsRepository()
    private val scheduler = FakeReminderScheduler()
    private var bookings = listOf(workshop, soon)
    private var offline = false

    private val sync = ReminderSync(
        loadBookings = { if (offline) throw IOException("offline") else bookings },
        settings = settings,
        scheduler = scheduler,
        now = { now },
    )

    @Test fun `reminders off removes every reminder`() = runTest {
        sync.refresh()
        assertTrue(scheduler.booked.isEmpty())
        assertEquals(1, scheduler.calls)   // cancelAll was called
    }

    @Test fun `reminders on books one per booking at the chosen time`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true, lead = ReminderLead.ONE_HOUR)
        sync.refresh()
        assertEquals(listOf("e1", "e2"), scheduler.booked.map { it.eventId })
        assertEquals(ReminderLead.ONE_HOUR, scheduler.lead)
    }

    @Test fun `changing to 1 day drops events whose reminder time has passed`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true, lead = ReminderLead.ONE_DAY)
        sync.refresh()
        assertEquals(listOf("e1"), scheduler.booked.map { it.eventId })   // Chess Night is in 3 hours
        assertEquals(ReminderLead.ONE_DAY, scheduler.lead)
    }

    @Test fun `a cancelled booking loses its reminder on the next refresh`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true)
        sync.refresh()
        bookings = listOf(workshop)   // Chess Night cancelled
        sync.refresh()
        assertEquals(listOf("e1"), scheduler.booked.map { it.eventId })
    }

    @Test fun `offline keeps the reminders already booked`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true)
        sync.refresh()
        offline = true
        sync.refresh()
        assertEquals(listOf("e1", "e2"), scheduler.booked.map { it.eventId })
        assertEquals(1, scheduler.calls)   // the offline refresh changed nothing
    }

    @Test fun `sign-out removes reminders but keeps the account's settings`() = runTest {
        val mine = ReminderSettings(enabled = true, lead = ReminderLead.ONE_DAY)
        settings.settings.value = mine
        sync.refresh()
        sync.onSignOut()
        assertTrue(scheduler.booked.isEmpty())
        assertEquals(mine, settings.settings.value)   // back when the same student signs in again
    }
}
package com.groupb.scpd.domain.reminder

import com.groupb.scpd.domain.booking.BookedEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRulesTest {

    private val hour = 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private val workshop = BookedEvent("e1", "Intro to Robotics", "BB80", startMillis = now + 3 * 24 * hour)

    private val hourBefore = ReminderSettings(enabled = true, lead = ReminderLead.ONE_HOUR)
    private val dayBefore = ReminderSettings(enabled = true, lead = ReminderLead.ONE_DAY)

    @Test fun `reminders off gives no reminders`() {
        assertTrue(ReminderRules.plan(listOf(workshop), ReminderSettings(enabled = false), now).isEmpty())
    }

    @Test fun `1 hour before is the start minus one hour`() {
        val reminder = ReminderRules.plan(listOf(workshop), hourBefore, now).single()
        assertEquals("e1", reminder.eventId)
        assertEquals(workshop.startMillis - hour, reminder.remindAtMillis)
    }

    @Test fun `1 day before is the start minus 24 hours`() {
        val reminder = ReminderRules.plan(listOf(workshop), dayBefore, now).single()
        assertEquals(workshop.startMillis - 24 * hour, reminder.remindAtMillis)
    }

    @Test fun `a reminder time that has already passed is skipped`() {
        val inThreeHours = workshop.copy(id = "e2", startMillis = now + 3 * hour)
        val started = workshop.copy(id = "e3", startMillis = now - hour)
        // 1 day before: e2's reminder time is already over, e3 has started
        assertEquals(listOf("e1"), ReminderRules.plan(listOf(workshop, inThreeHours, started), dayBefore, now).map { it.eventId })
        // 1 hour before: e2 still gets one
        assertEquals(listOf("e1", "e2"), ReminderRules.plan(listOf(workshop, inThreeHours, started), hourBefore, now).map { it.eventId })
    }

    @Test fun `an unknown start time gets no reminder`() {
        assertTrue(ReminderRules.plan(listOf(workshop.copy(startMillis = 0L)), hourBefore, now).isEmpty())
    }

    @Test fun `delay is the time left until the reminder`() {
        val reminder = ReminderRules.plan(listOf(workshop), hourBefore, now).single()
        assertEquals(3 * 24 * hour - hour, ReminderRules.delayMillis(reminder, now))
        assertEquals(0L, ReminderRules.delayMillis(reminder, reminder.remindAtMillis + 5))   // never negative
    }

    @Test fun `notification text names the event, the lead time and the venue`() {
        assertEquals("Intro to Robotics starts in 1 hour", ReminderRules.title("Intro to Robotics", ReminderLead.ONE_HOUR))
        assertEquals("Intro to Robotics starts in 1 day", ReminderRules.title("Intro to Robotics", ReminderLead.ONE_DAY))
        assertEquals("At BB80. Tap to open My bookings and your attendance pass.", ReminderRules.text("BB80"))
        assertEquals("At the venue. Tap to open My bookings and your attendance pass.", ReminderRules.text(" "))
    }

    @Test fun `a cancelled event gets no reminder`() {
        val cancelled = workshop.copy(id = "e9", eventCancelled = true)
        assertEquals(listOf("e1"), ReminderRules.plan(listOf(workshop, cancelled), hourBefore, now).map { it.eventId })
    }
}
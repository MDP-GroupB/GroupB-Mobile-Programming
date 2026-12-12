package com.groupb.scpd.data.pass

import com.groupb.scpd.domain.booking.Booking
import org.junit.Assert.assertEquals
import org.junit.Test

class PassPrioritizationTest {

    private fun booking(id: String, startMillis: Long, endMillis: Long) = ActivePassBooking(
        eventId = id,
        booking = Booking(
            userId = "stu_1",
            eventTitle = id,
            eventStart = startMillis,
            eventEnd = endMillis
        )
    )

    @Test
    fun `open check-in event is prioritized ahead of earlier still-running event whose check-in closed`() {
        val minute = 60_000L
        val tenAm = 1_800_000_000_000L
        // Event 1: 10:00 - 11:10 (check-in closed at 10:30, still running at 11:06)
        val event1 = booking("evt_1", tenAm, tenAm + 70 * minute)
        // Event 2: 11:15 - 12:15 (check-in opens at 11:05, live at 11:06)
        val event2 = booking("evt_2", tenAm + 75 * minute, tenAm + 135 * minute)
        // Event 3: 14:00 - 15:00 (upcoming)
        val event3 = booking("evt_3", tenAm + 240 * minute, tenAm + 300 * minute)

        val now1106 = tenAm + 66 * minute
        val ordered = PassRepository.prioritizeBookings(listOf(event3, event1, event2), now1106)

        assertEquals(listOf("evt_2", "evt_3", "evt_1"), ordered.map { it.eventId })
    }

    @Test
    fun `upcoming events are ordered soonest first ahead of closed events`() {
        val minute = 60_000L
        val now = 1_800_000_000_000L
        val past = booking("past", now - 60 * minute, now - 10 * minute)
        val later = booking("later", now + 180 * minute, now + 240 * minute)
        val sooner = booking("sooner", now + 60 * minute, now + 120 * minute)

        val ordered = PassRepository.prioritizeBookings(listOf(past, later, sooner), now)
        assertEquals(listOf("sooner", "later", "past"), ordered.map { it.eventId })
    }
}

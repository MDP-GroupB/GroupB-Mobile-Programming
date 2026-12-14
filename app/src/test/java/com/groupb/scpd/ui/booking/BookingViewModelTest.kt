package com.groupb.scpd.ui.booking

import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.domain.booking.BookedEvent
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BookingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeBookingRepository : BookingRepository {
        var bookingResult: Result<Unit> = Result.success(Unit)
        var bookCalls = 0
        var bookings: List<BookedEvent> = emptyList()

        override fun approvedEvents(): Flow<List<Event>> =
            flowOf(emptyList())

        override suspend fun myBookings(): List<BookedEvent> =
            bookings

        override suspend fun bookEvent(
            eventId: String,
            studentName: String,
            maskedId: String
        ): Result<Unit> {
            bookCalls++
            return bookingResult
        }

        override suspend fun cancelBooking(
            eventId: String
        ): Result<Unit> = Result.success(Unit)
    }

    @Test
    fun bookingSuccessShowsConfirmation() = runTest {
        val repo = FakeBookingRepository()
        val vm = BookingViewModel(repo)

        vm.bookEvent("event1", "Student", "203***11")

        assertEquals("Booking confirmed.", vm.state.value.bookingMessage)
        assertFalse(vm.state.value.isBooking)
        assertEquals(1, repo.bookCalls)
    }

    // The Book button turns into a green "Booked" button after a successful booking.
    @Test
    fun bookingSuccessMarksEventBooked() = runTest {
        val vm = BookingViewModel(FakeBookingRepository())

        vm.bookEvent("event1", "Student", "203***11")

        assertTrue("event1" in vm.state.value.bookedEventIds)
    }

    // Already booked (e.g. on another phone) also counts as booked.
    @Test
    fun alreadyBookedMarksEventBooked() = runTest {
        val repo = FakeBookingRepository()
        repo.bookingResult = Result.failure(IllegalStateException("You have already booked this event"))
        val vm = BookingViewModel(repo)

        vm.bookEvent("event1", "Student", "203***11")

        assertTrue("event1" in vm.state.value.bookedEventIds)
    }

    // A failed booking (full) must not show "Booked".
    @Test
    fun failedBookingDoesNotMarkBooked() = runTest {
        val repo = FakeBookingRepository()
        repo.bookingResult = Result.failure(IllegalStateException("This event is fully booked"))
        val vm = BookingViewModel(repo)

        vm.bookEvent("event1", "Student", "203***11")

        assertFalse("event1" in vm.state.value.bookedEventIds)
    }

    // Opening details loads existing bookings; a cancel in My bookings removes "Booked" on return.
    @Test
    fun refreshLoadsBookedEventsAndDropsCancelled() = runTest {
        val repo = FakeBookingRepository()
        repo.bookings = listOf(BookedEvent("event1", "Robotics", "F1A15", 0L))
        val vm = BookingViewModel(repo)

        vm.refreshBooked()
        assertEquals(setOf("event1"), vm.state.value.bookedEventIds)

        repo.bookings = emptyList()
        vm.refreshBooked()
        assertTrue(vm.state.value.bookedEventIds.isEmpty())
    }

    @Test
    fun refreshBookedIgnoresCancelledEvents() = runTest {
        val repo = FakeBookingRepository()
        repo.bookings = listOf(
            BookedEvent("event1", "Robotics", "F1A15", 0L, eventCancelled = false),
            BookedEvent("event2", "Cancelled Talk", "BB80", 0L, eventCancelled = true)
        )
        val vm = BookingViewModel(repo)

        vm.refreshBooked()

        assertEquals(setOf("event1"), vm.state.value.bookedEventIds)
    }

    @Test
    fun refreshBookedClearsConfirmationMessageWhenBookingCancelled() = runTest {
        val repo = FakeBookingRepository()
        val vm = BookingViewModel(repo)

        vm.bookEvent("event1", "Student", "203***11")
        assertEquals("Booking confirmed.", vm.state.value.bookingMessage)
        assertTrue("event1" in vm.state.value.bookedEventIds)

        repo.bookings = emptyList()
        vm.refreshBooked()

        assertNull(vm.state.value.bookingMessage)
        assertFalse("event1" in vm.state.value.bookedEventIds)
    }

    @Test
    fun refreshBookedKeepsConfirmationMessageWhileStillBooked() = runTest {
        val repo = FakeBookingRepository()
        val vm = BookingViewModel(repo)

        vm.bookEvent("event1", "Student", "203***11")
        repo.bookings = listOf(BookedEvent("event1", "Robotics", "F1A15", 0L))
        vm.refreshBooked()

        assertEquals("Booking confirmed.", vm.state.value.bookingMessage)
        assertTrue("event1" in vm.state.value.bookedEventIds)
    }

    @Test
    fun fullEventShowsCorrectMessage() = runTest {
        val repo = FakeBookingRepository()
        repo.bookingResult = Result.failure(
            IllegalStateException("This event is fully booked")
        )

        val vm = BookingViewModel(repo)
        vm.bookEvent("event1", "Student", "203***11")

        assertEquals("Event full", vm.state.value.bookingMessage)
        assertFalse(vm.state.value.isBooking)
    }

    @Test
    fun timeClashShowsEventName() = runTest {
        val repo = FakeBookingRepository()
        repo.bookingResult = Result.failure(
            IllegalStateException(
                "This clashes with Intro to Robotics Workshop."
            )
        )

        val vm = BookingViewModel(repo)
        vm.bookEvent("event2", "Student", "203***11")

        assertEquals(
            "This clashes with Intro to Robotics Workshop.",
            vm.state.value.bookingMessage
        )
        assertFalse(vm.state.value.isBooking)
    }
}

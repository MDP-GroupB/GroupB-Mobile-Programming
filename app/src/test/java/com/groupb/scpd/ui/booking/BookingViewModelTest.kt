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
import org.junit.Rule
import org.junit.Test

class BookingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeBookingRepository : BookingRepository {
        var bookingResult: Result<Unit> = Result.success(Unit)
        var bookCalls = 0

        override fun approvedEvents(): Flow<List<Event>> =
            flowOf(emptyList())

        override suspend fun myBookings(): List<BookedEvent> =
            emptyList()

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

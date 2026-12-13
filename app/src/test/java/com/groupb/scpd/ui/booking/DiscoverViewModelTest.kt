package com.groupb.scpd.ui.booking

import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.domain.booking.BookedEvent
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeDiscoverBookingRepository : BookingRepository {
    val eventsFlow = MutableStateFlow<List<Event>>(emptyList())

    override fun approvedEvents(): Flow<List<Event>> = eventsFlow

    override suspend fun myBookings(): List<BookedEvent> = emptyList()

    override suspend fun bookEvent(
        eventId: String,
        studentName: String,
        maskedId: String
    ): Result<Unit> = Result.success(Unit)

    override suspend fun cancelBooking(eventId: String): Result<Unit> = Result.success(Unit)
}

class DiscoverViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val roboticsEvent = Event(
        id = "e1",
        clubId = "robotics-club",
        clubName = "Robotics Club",
        title = "Intro to Robotics Workshop",
        status = "approved"
    )
    private val chessEvent = Event(
        id = "e2",
        clubId = "chess-club",
        clubName = "Chess Club",
        title = "Blitz Tournament",
        status = "approved"
    )
    private val aiEvent = Event(
        id = "e3",
        clubId = "ai-society",
        clubName = "AI Society",
        title = "Prompt Engineering Night",
        status = "approved"
    )

    @Test
    fun `exposes sorted clubs list and filters by search query`() = runTest {
        val repo = FakeDiscoverBookingRepository().apply {
            eventsFlow.value = listOf(roboticsEvent, chessEvent, aiEvent)
        }
        val vm = DiscoverViewModel(repo)

        assertFalse(vm.state.value.isLoading)
        assertEquals(
            listOf(DiscoverUiState.ALL_CLUBS, "AI Society", "Chess Club", "Robotics Club"),
            vm.state.value.clubs
        )

        // Matches event title case-insensitively
        vm.onSearchQueryChange("blitz")
        assertEquals(listOf(chessEvent), vm.state.value.filteredEvents)

        // Matches club name case-insensitively
        vm.onSearchQueryChange("robotics")
        assertEquals(listOf(roboticsEvent), vm.state.value.filteredEvents)
    }

    @Test
    fun `filters by selected club and preserves search and club across live event updates`() = runTest {
        val repo = FakeDiscoverBookingRepository().apply {
            eventsFlow.value = listOf(roboticsEvent, chessEvent, aiEvent)
        }
        val vm = DiscoverViewModel(repo)

        vm.onClubSelected("Chess Club")
        assertEquals(listOf(chessEvent), vm.state.value.filteredEvents)

        // Live capacity update arrives from Firestore; filter selection stays intact
        val updatedChess = chessEvent.copy(bookedCount = 5)
        repo.eventsFlow.value = listOf(roboticsEvent, updatedChess, aiEvent)
        assertEquals("Chess Club", vm.state.value.selectedClub)
        assertEquals(listOf(updatedChess), vm.state.value.filteredEvents)

        // Selecting "All clubs" shows everything again
        vm.onClubSelected(DiscoverUiState.ALL_CLUBS)
        assertEquals(3, vm.state.value.filteredEvents.size)
    }

    @Test
    fun `lists events soonest first and clear filters resets search and club`() = runTest {
        val later = roboticsEvent.copy(startTimeMillis = 3_000L)
        val soonest = chessEvent.copy(startTimeMillis = 1_000L)
        val middle = aiEvent.copy(startTimeMillis = 2_000L)
        val repo = FakeDiscoverBookingRepository().apply {
            eventsFlow.value = listOf(later, soonest, middle)
        }
        val vm = DiscoverViewModel(repo)

        // S2: soonest first
        assertEquals(listOf(soonest, middle, later), vm.state.value.filteredEvents)
        assertFalse(vm.state.value.hasActiveFilters)

        // A search that matches nothing turns on "Clear filters"
        vm.onSearchQueryChange("no such event")
        vm.onClubSelected("Chess Club")
        assertTrue(vm.state.value.filteredEvents.isEmpty())
        assertTrue(vm.state.value.hasActiveFilters)

        // Clear filters brings every event back
        vm.clearFilters()
        assertEquals("", vm.state.value.searchQuery)
        assertEquals(DiscoverUiState.ALL_CLUBS, vm.state.value.selectedClub)
        assertEquals(3, vm.state.value.filteredEvents.size)
    }
}

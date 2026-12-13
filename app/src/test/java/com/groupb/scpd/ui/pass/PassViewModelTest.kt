package com.groupb.scpd.ui.pass

import com.groupb.scpd.data.pass.ActivePassBooking
import com.groupb.scpd.data.pass.PassRepository
import com.groupb.scpd.data.pass.PassSeedStore
import com.groupb.scpd.domain.booking.Booking
import com.groupb.scpd.domain.pass.CodeGenerator
import com.groupb.scpd.domain.pass.PassWindowState
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakePassRepository : PassRepository {
    var uid: String? = "stu_1"
    var bookings: List<ActivePassBooking> = emptyList()
    var failLoad = false

    override fun currentUid(): String? = uid

    override suspend fun loadActiveBookings(uid: String, nowMillis: Long): List<ActivePassBooking> {
        if (failLoad) error("offline")
        return PassRepository.prioritizeBookings(bookings, nowMillis)
    }
}

private class FakePassSeedStore : PassSeedStore {
    private val seeds = mutableMapOf<Pair<String, String>, String>()

    override fun saveSeed(uid: String, eventId: String, seed: String) {
        seeds[uid to eventId] = seed
    }

    override fun getSeed(uid: String, eventId: String): String? = seeds[uid to eventId]

    override fun hasSeed(uid: String, eventId: String): Boolean = (uid to eventId) in seeds

    override fun removeSeed(uid: String, eventId: String) {
        seeds.remove(uid to eventId)
    }
}

class PassViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val eventStart = 1_800_000_600_000L
    private val opensAt = eventStart - 10 * 60_000L
    private val closesAt = eventStart + 30 * 60_000L
    private val seed = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"

    private fun booking(id: String, title: String, startMillis: Long) = ActivePassBooking(
        eventId = id,
        booking = Booking(
            userId = "stu_1",
            studentName = "Student One",
            maskedId = "203***11",
            eventTitle = title,
            eventStart = startMillis,
            eventEnd = startMillis + 60 * 60_000L,
        ),
    )

    @Test
    fun `empty bookings or signed-out user emits NoBooking`() = runTest {
        val repo = FakePassRepository()
        val store = FakePassSeedStore()

        val vm = PassViewModel(repo, store, clockMillis = { opensAt + 5_000L }, autoTick = false)
        vm.start()
        assertEquals(PassUiState.NoBooking, vm.state.value)

        repo.uid = null
        vm.load()
        assertEquals(PassUiState.NoBooking, vm.state.value)
    }

    @Test
    fun `before check-in window does not expose QR payload, then opens and closes on tick`() = runTest {
        val repo = FakePassRepository().apply {
            bookings = listOf(booking("evt_1", "Robotics Workshop", eventStart))
        }
        val store = FakePassSeedStore().apply {
            saveSeed("stu_1", "evt_1", seed)
        }
        var now = opensAt - 60_000L
        val vm = PassViewModel(repo, store, clockMillis = { now }, autoTick = false)

        vm.start()
        val before = vm.state.value as PassUiState.Loaded
        assertTrue(before.seedAvailable)
        assertEquals(PassWindowState.BeforeWindow(opensAt), before.windowState)
        assertEquals("", before.currentPayload)

        // Advance into slot 2 (45s after check-in opens)
        now = opensAt + 45_000L
        vm.refreshTick()
        val open = vm.state.value as PassUiState.Loaded
        assertTrue(open.windowState is PassWindowState.Open)
        assertEquals(2, (open.windowState as PassWindowState.Open).slot)
        assertEquals(CodeGenerator.buildQrPayload(seed, "evt_1", "stu_1", 2), open.currentPayload)

        // Advance past check-in close
        now = closesAt
        vm.refreshTick()
        val closed = vm.state.value as PassUiState.Loaded
        assertEquals(PassWindowState.Closed(closesAt), closed.windowState)
        assertEquals("", closed.currentPayload)
    }

    @Test
    fun `switching between multiple booked events updates seed availability and payload`() = runTest {
        val repo = FakePassRepository().apply {
            bookings = listOf(
                booking("evt_1", "Workshop 1", eventStart),
                booking("evt_2", "Workshop 2", eventStart + 2 * 60 * 60_000L),
            )
        }
        val store = FakePassSeedStore().apply {
            saveSeed("stu_1", "evt_1", seed)
            // evt_2 intentionally has no seed on this device
        }
        val vm = PassViewModel(repo, store, clockMillis = { opensAt + 5_000L }, autoTick = false)

        vm.start()
        val first = vm.state.value as PassUiState.Loaded
        assertEquals("evt_1", first.selectedEventId)
        assertTrue(first.seedAvailable)
        assertTrue(first.currentPayload.isNotEmpty())

        vm.selectEvent("evt_2")
        val second = vm.state.value as PassUiState.Loaded
        assertEquals("evt_2", second.selectedEventId)
        assertFalse(second.seedAvailable)
        assertEquals("", second.currentPayload)
    }
}

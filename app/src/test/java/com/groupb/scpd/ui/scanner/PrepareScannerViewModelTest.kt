package com.groupb.scpd.ui.scanner

import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.CachedEvent
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import com.groupb.scpd.domain.checkin.ScannerEventPreview

private class FakeScannerRepository : ScannerRepository {
    var shouldFail = false
    var bookingsToReturn = 5
    var cachedEventToReturn: CachedEvent? = null
    private val counts = mutableMapOf<String, MutableStateFlow<Int>>()

    override suspend fun lookupEvent(eventId: String): ScannerEventPreview? = null

    override suspend fun downloadAndCacheBookings(eventId: String): Int {
        if (shouldFail) throw IOException("No network connection")
        counts.getOrPut(eventId) { MutableStateFlow(0) }.value = bookingsToReturn
        return bookingsToReturn
    }

    override fun observeCachedBookingCount(eventId: String): Flow<Int> {
        return counts.getOrPut(eventId) { MutableStateFlow(0) }
    }

    override suspend fun getCachedEvent(eventId: String): CachedEvent? = cachedEventToReturn
    override suspend fun getCachedBookings(eventId: String): List<CachedBookingForCheck> = emptyList()
    override suspend fun getRecordedUserIds(eventId: String): Set<String> = emptySet()
    override suspend fun savePendingAttendance(record: PendingAttendance): Boolean = true
    override fun observePendingAttendance(eventId: String): Flow<List<PendingAttendance>> =
        MutableStateFlow(emptyList())
    override fun currentScannerUid(): String = ""
    override suspend fun uploadPendingAttendance(): Int = 0
}

class PrepareScannerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `prepareScanner downloads bookings and updates cachedCount`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { bookingsToReturn = 12 }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.prepareScanner()

        val state = viewModel.uiState.value
        assertEquals(12, state.cachedCount)
        assertNull(state.errorMessage)
        assertNotNull(state.statusMessage)
    }

    @Test
    fun `prepareScanner shows offline message when repository throws IOException`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { shouldFail = true }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.prepareScanner()

        val state = viewModel.uiState.value
        assertEquals(PrepareScannerViewModel.MSG_OFFLINE, state.errorMessage)
        assertNull(state.statusMessage)
    }

    @Test
    fun `prepareScanner rejects blank eventId`() = runTest {
        val viewModel = PrepareScannerViewModel(FakeScannerRepository())

        viewModel.onEventIdChanged("   ")
        viewModel.prepareScanner()

        assertNotNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `prepareScanner before cutoff marks list outdated and schedules post-cutoff sync`() = runTest {
        val eventStart = 1_800_000_000_000L
        val beforeCutoff = eventStart - 30 * 60_000L // T-30 min
        val fakeRepo = FakeScannerRepository().apply {
            bookingsToReturn = 8
            cachedEventToReturn = CachedEvent(
                eventId = "evt_001",
                title = "AI Workshop",
                startTimeMillis = eventStart,
                endTimeMillis = eventStart + 3_600_000L,
                points = 2,
                updatedAtMillis = beforeCutoff
            )
        }
        var scheduledFor: Pair<String, Long>? = null
        val viewModel = PrepareScannerViewModel(
            repository = fakeRepo,
            schedulePostCutoffSync = { id, start -> scheduledFor = id to start },
            clockMillis = { beforeCutoff }
        )

        viewModel.onEventIdChanged("evt_001")
        viewModel.prepareScanner()

        val state = viewModel.uiState.value
        assertEquals(beforeCutoff, state.lastUpdatedAtMillis)
        assertTrue(state.isOutdated)
        assertTrue(state.postCutoffSyncScheduled)
        assertEquals("evt_001" to eventStart, scheduledFor)
    }

    @Test
    fun `prepareScanner after cutoff marks list up-to-date and does not report scheduled sync`() = runTest {
        val eventStart = 1_800_000_000_000L
        val afterCutoff = eventStart - 10 * 60_000L // T-10 min
        val fakeRepo = FakeScannerRepository().apply {
            bookingsToReturn = 8
            cachedEventToReturn = CachedEvent(
                eventId = "evt_001",
                title = "AI Workshop",
                startTimeMillis = eventStart,
                endTimeMillis = eventStart + 3_600_000L,
                points = 2,
                updatedAtMillis = afterCutoff
            )
        }
        val viewModel = PrepareScannerViewModel(
            repository = fakeRepo,
            clockMillis = { afterCutoff }
        )

        viewModel.onEventIdChanged("evt_001")
        viewModel.prepareScanner()

        val state = viewModel.uiState.value
        assertEquals(afterCutoff, state.lastUpdatedAtMillis)
        assertFalse(state.isOutdated)
        assertFalse(state.postCutoffSyncScheduled)
    }


}
package com.groupb.scpd.ui.scanner

import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.CachedEvent
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.domain.checkin.ScannerEventPreview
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

private class FakeScannerRepository : ScannerRepository {
    var shouldFailLookup = false
    var shouldFailDownload = false
    var eventPreviewToReturn: ScannerEventPreview? = ScannerEventPreview(
        eventId = "evt_001",
        title = "AI Workshop",
        clubName = "Robotics Club",
        startTimeMillis = 1_800_000_000_000L,
        endTimeMillis = 1_800_003_600_000L
    )
    var bookingsToReturn = 5
    var downloadCalls = 0
    var cachedEventToReturn: CachedEvent? = null
    private val counts = mutableMapOf<String, MutableStateFlow<Int>>()

    fun seedCachedRoster(eventId: String, count: Int, event: CachedEvent) {
        cachedEventToReturn = event
        counts.getOrPut(eventId) { MutableStateFlow(0) }.value = count
    }

    override suspend fun lookupEvent(eventId: String): ScannerEventPreview? {
        if (shouldFailLookup) throw IOException("No network connection")
        return eventPreviewToReturn?.takeIf { it.eventId == eventId }
    }

    override suspend fun downloadAndCacheBookings(eventId: String): Int {
        downloadCalls++
        if (shouldFailDownload) throw IOException("No network connection")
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
    fun `findEvent shows preview card without downloading roster yet`() = runTest {
        val fakeRepo = FakeScannerRepository()
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.findEvent()

        val state = viewModel.uiState.value
        assertEquals("AI Workshop", state.foundEvent?.title)
        assertEquals("Robotics Club", state.foundEvent?.clubName)
        assertFalse(state.isConfirmed)
        assertFalse(state.hasSavedRoster)
        assertEquals(0, fakeRepo.downloadCalls)
        assertNull(state.errorMessage)
    }

    @Test
    fun `typing an already-cached event ID unlocks Proceed to Scanner offline without Find Event`() = runTest {
        val eventStart = 1_800_000_000_000L
        val afterCutoff = eventStart - 10 * 60_000L
        val fakeRepo = FakeScannerRepository().apply {
            shouldFailLookup = true
            seedCachedRoster(
                eventId = "test-event-1",
                count = 4,
                event = CachedEvent(
                    eventId = "test-event-1",
                    title = "Intro to Robotics Workshop",
                    startTimeMillis = eventStart,
                    endTimeMillis = eventStart + 3_600_000L,
                    points = 2,
                    updatedAtMillis = afterCutoff
                )
            )
        }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("test-event-1")

        val state = viewModel.uiState.value
        assertTrue(state.hasSavedRoster)
        assertEquals(4, state.cachedCount)
        assertEquals("Intro to Robotics Workshop", state.cachedEventTitle)
        assertEquals(afterCutoff, state.lastUpdatedAtMillis)
        assertFalse(state.isOutdated)
    }

    @Test
    fun `refreshCachedRoster updates an already-cached event without needing Find Event`() = runTest {
        val eventStart = 1_800_000_000_000L
        val fakeRepo = FakeScannerRepository().apply {
            bookingsToReturn = 9
            seedCachedRoster(
                eventId = "test-event-1",
                count = 4,
                event = CachedEvent(
                    eventId = "test-event-1",
                    title = "Intro to Robotics Workshop",
                    startTimeMillis = eventStart,
                    endTimeMillis = eventStart + 3_600_000L,
                    points = 2,
                    updatedAtMillis = eventStart - 30 * 60_000L
                )
            )
        }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("test-event-1")
        viewModel.refreshCachedRoster()

        val state = viewModel.uiState.value
        assertEquals(1, fakeRepo.downloadCalls)
        assertEquals(9, state.cachedCount)
        assertTrue(state.isConfirmed)
    }

    @Test
    fun `findEvent shows not found message for unknown eventId`() = runTest {
        val fakeRepo = FakeScannerRepository()
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("wrong_id")
        viewModel.findEvent()

        val state = viewModel.uiState.value
        assertNull(state.foundEvent)
        assertEquals(PrepareScannerViewModel.MSG_EVENT_NOT_FOUND, state.errorMessage)
    }

    @Test
    fun `findEvent rejects blank eventId`() = runTest {
        val viewModel = PrepareScannerViewModel(FakeScannerRepository())

        viewModel.onEventIdChanged("   ")
        viewModel.findEvent()

        assertEquals(PrepareScannerViewModel.MSG_EMPTY_EVENT_ID, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `findEvent shows offline message when lookup throws IOException`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { shouldFailLookup = true }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.findEvent()

        assertEquals(PrepareScannerViewModel.MSG_OFFLINE, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `confirmAndDownloadRoster downloads bookings, confirms event, and updates cachedCount`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { bookingsToReturn = 12 }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.findEvent()
        viewModel.confirmAndDownloadRoster()

        val state = viewModel.uiState.value
        assertTrue(state.isConfirmed)
        assertTrue(state.hasSavedRoster)
        assertEquals(12, state.cachedCount)
        assertNull(state.errorMessage)
        assertNotNull(state.statusMessage)
    }

    @Test
    fun `confirmAndDownloadRoster shows offline message when download throws IOException`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { shouldFailDownload = true }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.findEvent()
        viewModel.confirmAndDownloadRoster()

        val state = viewModel.uiState.value
        assertFalse(state.isConfirmed)
        assertEquals(PrepareScannerViewModel.MSG_OFFLINE, state.errorMessage)
        assertNull(state.statusMessage)
    }

    @Test
    fun `editing eventId clears previous preview, confirmation, and saved roster`() = runTest {
        val fakeRepo = FakeScannerRepository().apply { bookingsToReturn = 8 }
        val viewModel = PrepareScannerViewModel(fakeRepo)

        viewModel.onEventIdChanged("evt_001")
        viewModel.findEvent()
        viewModel.confirmAndDownloadRoster()
        assertTrue(viewModel.uiState.value.isConfirmed)

        viewModel.onEventIdChanged("evt_002")

        val state = viewModel.uiState.value
        assertNull(state.foundEvent)
        assertFalse(state.isConfirmed)
        assertFalse(state.hasSavedRoster)
    }

    @Test
    fun `confirmAndDownloadRoster before cutoff marks list outdated and schedules post-cutoff sync`() = runTest {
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
        viewModel.findEvent()
        viewModel.confirmAndDownloadRoster()

        val state = viewModel.uiState.value
        assertTrue(state.isConfirmed)
        assertEquals(beforeCutoff, state.lastUpdatedAtMillis)
        assertTrue(state.isOutdated)
        assertTrue(state.postCutoffSyncScheduled)
        assertEquals("evt_001" to eventStart, scheduledFor)
    }

    @Test
    fun `confirmAndDownloadRoster after cutoff marks list up-to-date and does not report scheduled sync`() = runTest {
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
        viewModel.findEvent()
        viewModel.confirmAndDownloadRoster()

        val state = viewModel.uiState.value
        assertTrue(state.isConfirmed)
        assertEquals(afterCutoff, state.lastUpdatedAtMillis)
        assertFalse(state.isOutdated)
        assertFalse(state.postCutoffSyncScheduled)
    }
}
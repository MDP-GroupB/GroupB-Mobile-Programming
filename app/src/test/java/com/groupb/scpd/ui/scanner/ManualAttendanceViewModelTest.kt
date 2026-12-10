package com.groupb.scpd.ui.scanner

import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.CachedEvent
import com.groupb.scpd.domain.checkin.CheckInWindow
import com.groupb.scpd.domain.checkin.ManualAttendanceProblem
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.domain.checkin.ScannerEventPreview
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeManualAttendanceRepository : ScannerRepository {
    var cachedEvent: CachedEvent? = null
    val bookings = mutableListOf<CachedBookingForCheck>()
    val savedAttendance = MutableStateFlow<List<PendingAttendance>>(emptyList())

    override suspend fun lookupEvent(eventId: String): ScannerEventPreview? = null
    override suspend fun downloadAndCacheBookings(eventId: String): Int = bookings.size
    override fun observeCachedBookingCount(eventId: String): Flow<Int> = MutableStateFlow(bookings.size)
    override suspend fun getCachedEvent(eventId: String): CachedEvent? = cachedEvent
    override suspend fun getCachedBookings(eventId: String): List<CachedBookingForCheck> = bookings
    override suspend fun getRecordedUserIds(eventId: String): Set<String> =
        savedAttendance.value.map { it.userId }.toSet()

    override suspend fun savePendingAttendance(record: PendingAttendance): Boolean {
        if (savedAttendance.value.any { it.eventId == record.eventId && it.userId == record.userId }) {
            return false
        }
        savedAttendance.value = savedAttendance.value + record
        return true
    }

    override fun observePendingAttendance(eventId: String): Flow<List<PendingAttendance>> = savedAttendance
    override fun currentScannerUid(): String = "committee_uid_1"
    override suspend fun uploadPendingAttendance(): Int = 0
}

class ManualAttendanceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val eventId = "test-event-1"
    private val eventStartMillis = 1_800_000_600_000L
    private val insideWindowMillis = CheckInWindow.opensAtMillis(eventStartMillis) + 60_000L

    private val student1 = CachedBookingForCheck(
        eventId = eventId,
        userId = "stu_001",
        studentName = "Ali Ahmad",
        maskedId = "203***11",
        slotHashes = emptyList()
    )
    private val student2 = CachedBookingForCheck(
        eventId = eventId,
        userId = "stu_002",
        studentName = "Zara Lim",
        maskedId = "203***99",
        slotHashes = emptyList()
    )

    private fun setupRepo(): FakeManualAttendanceRepository = FakeManualAttendanceRepository().apply {
        cachedEvent = CachedEvent(
            eventId = eventId,
            title = "Intro to Robotics Workshop",
            startTimeMillis = eventStartMillis,
            endTimeMillis = eventStartMillis + 7_200_000L,
            points = 2,
            updatedAtMillis = insideWindowMillis
        )
        bookings += listOf(student2, student1)
    }

    @Test
    fun `idCheckMethod starts empty so committee member must explicitly verify ID`() = runTest {
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = setupRepo(),
            clockMillis = { insideWindowMillis }
        )

        assertEquals("", vm.uiState.value.idCheckMethod)
    }

    @Test
    fun `submitting valid manual request saves manual record in Room, resets fields, and enqueues upload`() = runTest {
        val repo = setupRepo()
        var uploadCalls = 0
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { insideWindowMillis },
            enqueueUpload = { uploadCalls++ }
        )

        vm.onSelectStudent(student1)
        vm.onReasonChanged("Phone battery died")
        vm.onIdCheckMethodChanged("Student card checked")
        vm.submitManualRequest()

        assertEquals(1, repo.savedAttendance.value.size)
        val saved = repo.savedAttendance.value.single()
        assertEquals("manual", saved.method)
        assertNull(saved.slot)
        assertNull(saved.code)
        assertEquals("Phone battery died", saved.reason)
        assertEquals("Student card checked", saved.idCheckMethod)
        assertEquals("PENDING", saved.syncState)
        assertEquals("committee_uid_1", saved.scannedByUid)
        assertEquals(2, saved.points)
        assertEquals(1, uploadCalls)

        val state = vm.uiState.value
        assertNull(state.selectedStudent)
        assertEquals("", state.reason)
        assertEquals("", state.idCheckMethod)
        assertNotNull(state.submittedMessage)
        assertNull(state.errorMessage)
        assertTrue(student1.userId in state.alreadyRecordedUserIds)
    }

    @Test
    fun `submitting without an ID check method shows validation error and does not save`() = runTest {
        val repo = setupRepo()
        var uploadCalls = 0
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { insideWindowMillis },
            enqueueUpload = { uploadCalls++ }
        )

        vm.onSelectStudent(student1)
        vm.onReasonChanged("Phone battery died")
        vm.submitManualRequest()

        assertEquals(ManualAttendanceProblem.MISSING_ID_CHECK.message, vm.uiState.value.errorMessage)
        assertTrue(repo.savedAttendance.value.isEmpty())
        assertEquals(0, uploadCalls)
    }

    @Test
    fun `submitting without a reason shows validation error and does not save`() = runTest {
        val repo = setupRepo()
        var uploadCalls = 0
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { insideWindowMillis },
            enqueueUpload = { uploadCalls++ }
        )

        vm.onSelectStudent(student1)
        vm.onReasonChanged("   ")
        vm.onIdCheckMethodChanged("Student card checked")
        vm.submitManualRequest()

        assertEquals(ManualAttendanceProblem.MISSING_REASON.message, vm.uiState.value.errorMessage)
        assertTrue(repo.savedAttendance.value.isEmpty())
        assertEquals(0, uploadCalls)
    }

    @Test
    fun `submitting outside check-in window is refused`() = runTest {
        val repo = setupRepo()
        val afterClose = CheckInWindow.closesAtMillis(eventStartMillis) + 5_000L
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { afterClose }
        )

        vm.onSelectStudent(student1)
        vm.onReasonChanged("Phone battery died")
        vm.onIdCheckMethodChanged("Student card checked")
        vm.submitManualRequest()

        assertEquals(ManualAttendanceProblem.OUTSIDE_WINDOW.message, vm.uiState.value.errorMessage)
        assertTrue(repo.savedAttendance.value.isEmpty())
    }

    @Test
    fun `submitting for an already-recorded student is refused`() = runTest {
        val repo = setupRepo()
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { insideWindowMillis }
        )

        vm.onSelectStudent(student1)
        vm.onReasonChanged("Phone battery died")
        vm.onIdCheckMethodChanged("Student card checked")
        vm.submitManualRequest()

        vm.onSelectStudent(student1)
        vm.onReasonChanged("Tried again")
        vm.onIdCheckMethodChanged("Student card checked")
        vm.submitManualRequest()

        assertEquals(ManualAttendanceProblem.ALREADY_RECORDED.message, vm.uiState.value.errorMessage)
        assertEquals(1, repo.savedAttendance.value.size)
    }

    @Test
    fun `search query filters offline roster by name or masked ID`() = runTest {
        val repo = setupRepo()
        val vm = ManualAttendanceViewModel(
            eventId = eventId,
            repository = repo,
            clockMillis = { insideWindowMillis }
        )

        vm.onSearchQueryChanged("zara")
        assertEquals(listOf(student2), vm.uiState.value.filteredRoster)

        vm.onSearchQueryChanged("***11")
        assertEquals(listOf(student1), vm.uiState.value.filteredRoster)
    }
}
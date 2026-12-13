package com.groupb.scpd.ui.pass

import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import com.groupb.scpd.data.pass.ReviewRequestItem
import com.groupb.scpd.data.pass.StudentAttendanceOverview
import com.groupb.scpd.domain.pass.AttendanceRecordItem
import com.groupb.scpd.domain.pass.PointsHistoryEntry
import com.groupb.scpd.domain.pass.PointsSummary
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.io.IOException

internal class FakeAttendanceAndPointsRepository : AttendanceAndPointsRepository {
    var uid: String? = "stu_1"
    var overviewToReturn = StudentAttendanceOverview(
        records = emptyList(),
        pointsSummary = PointsSummary(totalPoints = 0, history = emptyList()),
    )
    var reviewsToReturn: List<ReviewRequestItem> = emptyList()
    var loadError: Exception? = null
    var saveError: Exception? = null
    val confirmed = mutableListOf<Pair<String, String>>()
    val rejected = mutableListOf<Triple<String, String, String>>()
    var onBeforeSave: (suspend () -> Unit)? = null

    override fun currentUid(): String? = uid

    override suspend fun loadStudentOverview(uid: String, nowMillis: Long): StudentAttendanceOverview {
        loadError?.let { throw it }
        return overviewToReturn
    }

    override suspend fun loadPendingReviews(reviewerUid: String): List<ReviewRequestItem> {
        loadError?.let { throw it }
        return reviewsToReturn
    }

    override suspend fun confirmReview(documentPath: String, reviewerUid: String) {
        onBeforeSave?.invoke()
        saveError?.let { throw it }
        confirmed += documentPath to reviewerUid
        reviewsToReturn = reviewsToReturn.filterNot { it.documentPath == documentPath }
    }

    override suspend fun rejectReview(documentPath: String, reviewerUid: String, reason: String) {
        onBeforeSave?.invoke()
        saveError?.let { throw it }
        rejected += Triple(documentPath, reviewerUid, reason)
        reviewsToReturn = reviewsToReturn.filterNot { it.documentPath == documentPath }
    }
}

class PointsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `loads attendance overview and points summary for signed-in student`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply {
            overviewToReturn = StudentAttendanceOverview(
                records = listOf(
                    AttendanceRecordItem(
                        id = "r1",
                        eventId = "e1",
                        eventTitle = "Robotics Workshop",
                        eventEnd = 1_000L,
                        points = 2,
                        rawStatus = "verified",
                    ),
                ),
                pointsSummary = PointsSummary(
                    totalPoints = 2,
                    history = listOf(
                        PointsHistoryEntry(
                            recordId = "r1",
                            eventTitle = "Robotics Workshop",
                            pointsDelta = 2,
                            isReversal = false,
                            detailText = "Verified attendance",
                            timestampMillis = 900L,
                        ),
                    ),
                ),
            )
        }

        val vm = PointsViewModel(repo, clockMillis = { 2_000L })
        vm.start()

        val state = vm.state.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(2, state.overview?.pointsSummary?.totalPoints)
        assertEquals("Robotics Workshop", state.overview?.records?.single()?.eventTitle)
    }

    @Test
    fun `shows sign-in error when currentUid is null`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply { uid = null }
        val vm = PointsViewModel(repo)
        vm.start()

        assertFalse(vm.state.value.isLoading)
        assertEquals(PointsViewModel.MSG_SIGN_IN_FIRST, vm.state.value.errorMessage)
        assertNull(vm.state.value.overview)
    }

    @Test
    fun `shows connection error when loading overview fails`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply {
            loadError = IOException("offline")
        }
        val vm = PointsViewModel(repo)
        vm.start()

        assertFalse(vm.state.value.isLoading)
        assertEquals(PointsViewModel.MSG_LOAD_FAILED, vm.state.value.errorMessage)
    }
}

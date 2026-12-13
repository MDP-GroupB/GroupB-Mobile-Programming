package com.groupb.scpd.ui.pass

import com.groupb.scpd.data.pass.ReviewRequestItem
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ReviewerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sampleItem = ReviewRequestItem(
        documentPath = "events/evt_1/attendance/stu_1",
        recordId = "stu_1",
        eventId = "evt_1",
        eventTitle = "Robotics Workshop",
        studentUid = "stu_1",
        studentName = "Student One",
        maskedId = "203***11",
        rawStatus = "needs_review",
        note = "Phone battery died",
        submittedAtMillis = 1_000L,
    )

    @Test
    fun `start loads pending review requests for signed-in reviewer`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply {
            uid = "reviewer_1"
            reviewsToReturn = listOf(sampleItem)
        }
        val vm = ReviewerViewModel(repo)
        vm.start()

        assertFalse(vm.state.value.isLoading)
        assertEquals(listOf(sampleItem), vm.state.value.requests)
    }

    @Test
    fun `confirm guards against double taps while write is in flight`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeAttendanceAndPointsRepository().apply {
            uid = "reviewer_1"
            reviewsToReturn = listOf(sampleItem)
            onBeforeSave = { gate.await() }
        }
        val vm = ReviewerViewModel(repo)
        vm.start()

        vm.confirm(sampleItem)
        assertTrue(sampleItem.documentPath in vm.state.value.processingPaths)

        // Second tap while in flight must be ignored
        vm.confirm(sampleItem)
        gate.complete(Unit)

        assertEquals(1, repo.confirmed.size)
        assertEquals(sampleItem.documentPath to "reviewer_1", repo.confirmed.single())
        assertTrue(vm.state.value.processingPaths.isEmpty())
        assertTrue(vm.state.value.requests.isEmpty())
        assertEquals("Confirmed Student One", vm.state.value.statusMessage)
    }

    @Test
    fun `reject requires non-blank reason and signed-in reviewer`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply {
            uid = "reviewer_1"
            reviewsToReturn = listOf(sampleItem)
        }
        val vm = ReviewerViewModel(repo)
        vm.start()

        // Blank reason does nothing
        vm.reject(sampleItem, "   ")
        assertTrue(repo.rejected.isEmpty())

        // Null UID refuses without falling back to a hardcoded string
        repo.uid = null
        vm.reject(sampleItem, "Not on roster")
        assertTrue(repo.rejected.isEmpty())
        assertEquals(ReviewerViewModel.MSG_SIGN_IN_FIRST, vm.state.value.statusMessage)

        // Valid signed-in rejection succeeds
        repo.uid = "reviewer_1"
        vm.reject(sampleItem, "Could not verify ID")
        assertEquals(
            Triple(sampleItem.documentPath, "reviewer_1", "Could not verify ID"),
            repo.rejected.single(),
        )
        assertEquals("Rejected Student One", vm.state.value.statusMessage)
    }

    @Test
    fun `failed save shows error and clears processingPaths`() = runTest {
        val repo = FakeAttendanceAndPointsRepository().apply {
            uid = "reviewer_1"
            reviewsToReturn = listOf(sampleItem)
            saveError = IOException("offline")
        }
        val vm = ReviewerViewModel(repo)
        vm.start()

        vm.confirm(sampleItem)
        assertEquals(ReviewerViewModel.MSG_SAVE_FAILED, vm.state.value.statusMessage)
        assertTrue(vm.state.value.processingPaths.isEmpty())
    }
}

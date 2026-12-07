package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManageEventsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()

    private val repo = FakeProposalRepository()
    private lateinit var store: ProposalDraftStore

    @Before fun setUp() {
        store = ProposalDraftStore(tempFolder.root, mainDispatcherRule.dispatcher)
    }

    private val pending = ProposalSummary("e1", "Intro to Robotics Workshop", ProposalStatus.PENDING)

    @Test fun `shows the club's proposals`() = runTest {
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        assertFalse(vm.state.value.loading)
        assertEquals(listOf("e1"), vm.state.value.proposals.map { it.id })
    }

    @Test fun `includes forms kept only on this phone`() = runTest {
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        val row = vm.state.value.proposals.single()
        assertEquals("Arduino Night", row.title)
        assertTrue(row.onThisPhoneOnly)
    }

    @Test fun `updates live when the office decides`() = runTest {
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        repo.clubList.value = listOf(pending.copy(status = ProposalStatus.APPROVED, points = 2))
        assertEquals(ProposalStatus.APPROVED, vm.state.value.proposals.single().status)
    }

    // New: deleting a draft that only exists on this phone.
    @Test fun `deleting a phone-only draft removes it from the list`() = runTest {
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        vm.deleteDraft(vm.state.value.proposals.single())
        assertTrue(vm.state.value.proposals.isEmpty())
        assertTrue(repo.deleted.isEmpty())   // it was never online, so Firestore is not asked
    }

    // New: deleting a draft that was saved online.
    @Test fun `deleting an online draft also deletes it in Firestore`() = runTest {
        repo.clubList.value = listOf(ProposalSummary("e2", "Drone Workshop", ProposalStatus.DRAFT))
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        vm.deleteDraft(vm.state.value.proposals.single())
        assertEquals(listOf("e2"), repo.deleted)
        assertTrue(vm.state.value.proposals.isEmpty())
    }

    @Test fun `offline still shows the forms saved on this phone`() = runTest {
        repo.offline = true
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store)
        vm.start("robotics-club")
        assertEquals(ManageEventsViewModel.MSG_OFFLINE, vm.state.value.message)
        assertEquals("Arduino Night", vm.state.value.proposals.single().title)
    }
}
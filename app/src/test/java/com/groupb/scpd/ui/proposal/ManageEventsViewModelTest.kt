package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.domain.proposal.EpfBlock
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManageEventsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    @get:Rule val tempFolder = TemporaryFolder()

    private val repo = FakeProposalRepository()
    private val exporter = FakeEpfPdfExporter()
    private lateinit var store: ProposalDraftStore

    @Before fun setUp() {
        store = ProposalDraftStore(tempFolder.root, mainDispatcherRule.dispatcher)
    }

    private val pending = ProposalSummary("e1", "Intro to Robotics Workshop", ProposalStatus.PENDING)

    @Test fun `shows the club's proposals`() = runTest {
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        assertFalse(vm.state.value.loading)
        assertEquals(listOf("e1"), vm.state.value.proposals.map { it.id })
    }

    @Test fun `includes forms kept only on this phone`() = runTest {
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        val row = vm.state.value.proposals.single()
        assertEquals("Arduino Night", row.title)
        assertTrue(row.onThisPhoneOnly)
    }

    @Test fun `updates live when the office decides`() = runTest {
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        repo.clubList.value = listOf(pending.copy(status = ProposalStatus.APPROVED, points = 2))
        assertEquals(ProposalStatus.APPROVED, vm.state.value.proposals.single().status)
    }

    // New: deleting a draft that only exists on this phone.
    @Test fun `deleting a phone-only draft removes it from the list`() = runTest {
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.deleteDraft(vm.state.value.proposals.single())
        assertTrue(vm.state.value.proposals.isEmpty())
        assertTrue(repo.deleted.isEmpty())   // it was never online, so Firestore is not asked
    }

    // New: deleting a draft that was saved online.
    @Test fun `deleting an online draft also deletes it in Firestore`() = runTest {
        repo.clubList.value = listOf(ProposalSummary("e2", "Drone Workshop", ProposalStatus.DRAFT))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.deleteDraft(vm.state.value.proposals.single())
        assertEquals(listOf("e2"), repo.deleted)
        assertTrue(vm.state.value.proposals.isEmpty())
    }

    @Test fun `offline still shows the forms saved on this phone`() = runTest {
        repo.offline = true
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        assertEquals(ManageEventsViewModel.MSG_OFFLINE, vm.state.value.message)
        assertEquals("Arduino Night", vm.state.value.proposals.single().title)
    }

    // Export as PDF

    private val target = "content://test/EPF-intro.pdf"

    /** The value of one "label: value" line in the exported blocks. */
    private fun exportedField(label: String) =
        exporter.exported.single().first.filterIsInstance<EpfBlock.Field>().first { it.label == label }.value

    @Test fun `exports a submitted proposal from Firestore with the club and status`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(pending, target)

        val (blocks, savedTo) = exporter.exported.single()
        assertEquals(target, savedTo)
        assertEquals("Robotics Club · Pending approval", (blocks.first() as EpfBlock.Title).subtitle)
        assertEquals("Intro to Robotics Workshop", exportedField("Event title"))
        assertEquals(ManageEventsViewModel.MSG_PDF_SAVED, vm.state.value.exportMessage)
        assertFalse(vm.state.value.exporting)
    }

    @Test fun `a draft exports the newest copy saved on this phone`() = runTest {
        val draft = ProposalSummary("e2", "Drone Workshop", ProposalStatus.DRAFT)
        repo.saved["e2"] = ProposalDraft(title = "Drone Workshop")
        store.save("e2", ProposalDraft(title = "Drone Workshop (edited)"))
        repo.clubList.value = listOf(draft)
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(draft, target)
        assertEquals("Drone Workshop (edited)", exportedField("Event title"))
    }

    @Test fun `offline the club id is used in the title`() = runTest {
        store.save("p9", ProposalDraft(title = "Arduino Night"))
        repo.offline = true
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(vm.state.value.proposals.single(), target)
        assertEquals("robotics-club · Draft", (exporter.exported.single().first.first() as EpfBlock.Title).subtitle)
        assertEquals(ManageEventsViewModel.MSG_PDF_SAVED, vm.state.value.exportMessage)
    }

    @Test fun `a file that cannot be written shows an error`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")
        exporter.fail = true
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(pending, target)
        assertEquals(ManageEventsViewModel.MSG_PDF_FAILED, vm.state.value.exportMessage)
        assertFalse(vm.state.value.exporting)
    }

    @Test fun `a missing proposal is not exported`() = runTest {
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(pending, target)   // nothing saved for e1
        assertTrue(exporter.exported.isEmpty())
        assertEquals(ManageEventsViewModel.MSG_PDF_NOT_FOUND, vm.state.value.exportMessage)
    }

    @Test fun `no export message before the first export`() = runTest {
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        assertNull(vm.state.value.exportMessage)
    }
}
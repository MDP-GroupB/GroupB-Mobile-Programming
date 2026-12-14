package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.InMemoryApprovedNoticeStore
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
        store.save("robotics-club", "p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        val row = vm.state.value.proposals.single()
        assertEquals("Arduino Night", row.title)
        assertTrue(row.onThisPhoneOnly)
    }

    @Test fun `another club never sees phone-only drafts saved by a different club`() = runTest {
        store.save("robotics-club", "p9", ProposalDraft(title = "Robotics Secret Draft"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("chess-club")
        assertTrue(vm.state.value.proposals.isEmpty())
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
        store.save("robotics-club", "p9", ProposalDraft(title = "Arduino Night"))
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
        store.save("robotics-club", "p9", ProposalDraft(title = "Arduino Night"))
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        assertEquals(ManageEventsViewModel.MSG_OFFLINE, vm.state.value.message)
        assertEquals("Arduino Night", vm.state.value.proposals.single().title)
    }

    // Export as PDF (approved proposals only)

    private val target = "content://test/EPF-intro.pdf"
    private val approved = ProposalSummary("e1", "Intro to Robotics Workshop", ProposalStatus.APPROVED, points = 2)

    /** The value of one "label: value" line in the exported blocks. */
    private fun exportedField(label: String) =
        exporter.exported.single().first.filterIsInstance<EpfBlock.Field>().first { it.label == label }.value

    @Test fun `exports an approved proposal from Firestore with the club, status and approved points`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")
        repo.clubList.value = listOf(approved)
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(approved, target)

        val (blocks, savedTo) = exporter.exported.single()
        assertEquals(target, savedTo)
        assertEquals("Robotics Club · Approved", (blocks.first() as EpfBlock.Title).subtitle)
        assertEquals("Intro to Robotics Workshop", exportedField("Event title"))
        assertEquals("2", exportedField("Approved points"))
        assertEquals(ManageEventsViewModel.MSG_PDF_SAVED, vm.state.value.exportMessage)
        assertFalse(vm.state.value.exporting)
        assertTrue(exporter.discarded.isEmpty())   // a saved PDF is kept
    }

    @Test fun `drafts, pending and rejected proposals are not exported`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        listOf(ProposalStatus.DRAFT, ProposalStatus.PENDING, ProposalStatus.REJECTED).forEach { status ->
            vm.exportPdf(approved.copy(status = status), target)
        }
        assertTrue(exporter.exported.isEmpty())
        assertNull(vm.state.value.exportMessage)
    }

    @Test fun `offline the club id is used in the title`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")   // Firestore's copy on the phone
        repo.offline = true
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(approved, target)
        assertEquals("robotics-club · Approved", (exporter.exported.single().first.first() as EpfBlock.Title).subtitle)
        assertEquals(ManageEventsViewModel.MSG_PDF_SAVED, vm.state.value.exportMessage)
    }

    @Test fun `a file that cannot be written shows an error`() = runTest {
        repo.saved["e1"] = ProposalDraft(title = "Intro to Robotics Workshop")
        exporter.fail = true
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(approved, target)
        assertEquals(ManageEventsViewModel.MSG_PDF_FAILED, vm.state.value.exportMessage)
        assertFalse(vm.state.value.exporting)
        assertEquals(listOf(target), exporter.discarded)   // no empty file left behind
    }

    @Test fun `a missing proposal is not exported`() = runTest {
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        vm.exportPdf(approved, target)   // nothing saved for e1
        assertTrue(exporter.exported.isEmpty())
        assertEquals(ManageEventsViewModel.MSG_PDF_NOT_FOUND, vm.state.value.exportMessage)
        assertEquals(listOf(target), exporter.discarded)
    }

    @Test fun `no export message before the first export`() = runTest {
        val vm = ManageEventsViewModel(repo, store, exporter)
        vm.start("robotics-club")
        assertNull(vm.state.value.exportMessage)
    }

    // "Event approved" pop-up with the event ID

    @Test fun `a new approval pops up once with the event`() = runTest {
        val notices = InMemoryApprovedNoticeStore()
        val approved = ProposalSummary("aB3x9KqL", "Intro to Robotics Workshop", ProposalStatus.APPROVED, points = 2)
        repo.clubList.value = listOf(approved)
        val vm = ManageEventsViewModel(repo, store, exporter, notices)
        vm.start("robotics-club")
        assertEquals("aB3x9KqL", vm.state.value.newlyApproved?.id)

        vm.dismissApproved(approved)
        assertNull(vm.state.value.newlyApproved)

        // Opening Manage events again: no second pop-up for the same event
        val again = ManageEventsViewModel(repo, store, exporter, notices)
        again.start("robotics-club")
        assertNull(again.state.value.newlyApproved)
    }

    @Test fun `pending and draft proposals never pop up`() = runTest {
        repo.clubList.value = listOf(pending)
        val vm = ManageEventsViewModel(repo, store, exporter, InMemoryApprovedNoticeStore())
        vm.start("robotics-club")
        assertNull(vm.state.value.newlyApproved)
    }
}
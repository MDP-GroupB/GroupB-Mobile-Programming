package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.domain.proposal.CommitteeRow
import com.groupb.scpd.domain.proposal.EpfDetails
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.FormSection
import com.groupb.scpd.domain.proposal.ItineraryRow
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalProblem
import com.groupb.scpd.domain.proposal.TimelineRow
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
import kotlinx.coroutines.test.advanceUntilIdle
import java.io.IOException

class ProposalFormViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()   // runs viewModelScope at once (Testing lecture)
    @get:Rule val tempFolder = TemporaryFolder()             // a fresh folder for the phone copy

    private val fixedNow = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val repo = FakeProposalRepository()
    private lateinit var store: ProposalDraftStore

    @Before fun setUp() {
        store = ProposalDraftStore(tempFolder.root, mainDispatcherRule.dispatcher)
    }

    private fun newViewModel() = ProposalFormViewModel(
        repository = repo,
        draftStore = store,
        currentUserId = { "manager-uid" },
        now = { fixedNow },
    )

    // The Robotics Club test event, complete.
    private val complete = ProposalDraft(
        title = "Intro to Robotics Workshop",
        eventType = EventType.ON_CAMPUS,
        eventScale = EventScale.MINOR,
        targetAttendees = 30,
        pricePerStudent = 0.0,
        startMillis = fixedNow + 50 * hour,
        endMillis = fixedNow + 52 * hour,
        venue = "BB80",
        backupVenue1 = "TCR1",
        backupVenue2 = "F1A03",
        hasSafas = false,
        safasReason = "Small on-campus workshop for club members only.",
        objectives = "Teach beginners to build and program a simple line-following robot.",
        description = "A hands-on workshop where students assemble a small robot.",
        requestedPoints = 2,
        details = EpfDetails(
            committee = listOf(
                CommitteeRow(
                    "Organising Chairperson",
                    "Club President",
                    "0123456789",
                    "20366666"
                )
            ),
            timeline = listOf(TimelineRow("20 November 2026", "EPF submission", "SA Office")),
            itinerary = listOf(
                ItineraryRow(
                    "25 Nov 2026 1800",
                    "Robot building",
                    "",
                    "BB80",
                    "Organising Chairperson"
                )
            ),
        ),
    )

    @Test fun `a new proposal starts empty on the first page`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        val state = vm.state.value
        assertEquals("proposal1", state.proposalId)
        assertEquals(ProposalDraft(), state.draft)
        assertEquals(FormSection.SUMMARY, state.section)
        assertFalse(state.loading)
    }

    @Test fun `every change is autosaved on the phone`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { it.copy(title = "Intro to Robotics Workshop") }
        advanceUntilIdle()
        assertEquals("Intro to Robotics Workshop", store.load("robotics-club", "proposal1")?.title)
    }

    @Test fun `reopening the form brings the answers back`() = runTest {
        val first = newViewModel()
        first.start("robotics-club", null)
        first.edit { it.copy(venue = "BB80") }
        advanceUntilIdle()

        val reopened = newViewModel()
        reopened.start("robotics-club", "proposal1")
        assertEquals("BB80", reopened.state.value.draft.venue)
    }

    @Test fun `flushAutosave saves pending edits immediately without waiting for debounce`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { it.copy(title = "Saved Right Before Back") }
        // Do not advance virtual time past AUTOSAVE_DELAY_MS; flush directly as when tapping Back.
        vm.flushAutosave()
        assertEquals("Saved Right Before Back", store.load("robotics-club", "proposal1")?.title)
    }

    @Test fun `next and back move between pages`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.next()
        assertEquals(FormSection.SAFAS, vm.state.value.section)
        vm.back()
        assertEquals(FormSection.SUMMARY, vm.state.value.section)
    }

    @Test fun `a missing answer jumps to its page and nothing is sent`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { complete.copy(hasSafas = null) }
        vm.submit()
        assertEquals(ProposalProblem.MISSING_SAFAS, vm.state.value.problem)
        assertEquals(FormSection.SAFAS, vm.state.value.section)
        assertTrue(repo.submitted.isEmpty())
    }

    @Test fun `a complete proposal is submitted and the phone copy is cleared`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { complete }
        vm.submit()
        assertTrue(vm.state.value.submitted)
        assertEquals(listOf("proposal1"), repo.submitted)
        assertNull(store.load("robotics-club", "proposal1"))
    }

    @Test fun `submitting offline keeps the answers and says so`() = runTest {
        repo.offline = true
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { complete }
        vm.submit()
        advanceUntilIdle()
        assertEquals(ProposalFormViewModel.MSG_OFFLINE, vm.state.value.message)
        assertFalse(vm.state.value.submitted)
        assertEquals(complete, store.load("robotics-club", "proposal1"))
    }

    @Test fun `only the first save records the owner`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.saveDraft()
        vm.saveDraft()
        assertEquals(listOf(true, false), repo.firstSaves)
    }

    @Test fun `fixing a highlighted answer removes its red mark`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.submit()
        assertTrue(ProposalProblem.MISSING_TITLE in vm.state.value.problems)
        vm.edit { it.copy(title = "Intro to Robotics Workshop") }
        assertFalse(ProposalProblem.MISSING_TITLE in vm.state.value.problems)
        assertTrue(ProposalProblem.MISSING_VENUE in vm.state.value.problems)
    }

    @Test fun `fast typing saves only the last answer`() = runTest {
        val vm = newViewModel()
        vm.start("robotics-club", null)
        vm.edit { it.copy(title = "I") }
        vm.edit { it.copy(title = "In") }
        vm.edit { it.copy(title = "Intro") }
        advanceUntilIdle()
        assertEquals("Intro", store.load("robotics-club", "proposal1")?.title)
    }

    @Test fun `opening an existing proposal offline without a phone copy shows an error and retry recovers`() = runTest {
        repo.saved["e1"] = complete
        repo.loadError = IOException("No connection")

        val vm = newViewModel()
        vm.start("robotics-club", "e1")

        assertEquals(ProposalFormViewModel.MSG_LOAD_OFFLINE, vm.state.value.loadError)
        // Edits/autosave must not write a blank draft over the online proposal while load failed.
        vm.edit { it.copy(title = "Overwrite") }
        advanceUntilIdle()
        assertNull(store.load("robotics-club", "e1"))

        repo.loadError = null
        vm.retry()

        assertNull(vm.state.value.loadError)
        assertEquals(complete, vm.state.value.draft)
    }

    @Test fun `reopening an existing online proposal offline with a phone copy preserves firstSave false on submit`() = runTest {
        repo.saved["e1"] = complete
        store.save("robotics-club", "e1", complete.copy(title = "Edited Offline"))
        repo.loadError = IOException("No connection")

        val vm = newViewModel()
        vm.start("robotics-club", "e1")
        assertNull(vm.state.value.loadError)
        assertEquals("Edited Offline", vm.state.value.draft.title)

        repo.loadError = null
        vm.submit()
        advanceUntilIdle()

        assertTrue(vm.state.value.submitted)
        assertEquals(listOf(false), repo.firstSaves)
    }

    @Test fun `reopening a phone-only draft offline resolves firstSave true when submitted online`() = runTest {
        store.save("robotics-club", "p1", complete)
        repo.loadError = IOException("No connection")

        val vm = newViewModel()
        vm.start("robotics-club", "p1")
        assertNull(vm.state.value.loadError)

        repo.loadError = null
        vm.submit()
        advanceUntilIdle()

        assertTrue(vm.state.value.submitted)
        assertEquals(listOf(true), repo.firstSaves)
    }
}
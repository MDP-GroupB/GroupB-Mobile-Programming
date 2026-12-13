package com.groupb.scpd.data.proposal

import com.groupb.scpd.domain.proposal.BudgetRow
import com.groupb.scpd.domain.proposal.CommitteeRow
import com.groupb.scpd.domain.proposal.EpfDetails
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.ProposalDraft
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProposalDraftStoreTest {

    // A fresh empty folder for each test, deleted afterwards.
    @get:Rule val tempFolder = TemporaryFolder()

    private val draft = ProposalDraft(
        title = "Intro to Robotics Workshop",
        eventType = EventType.ON_CAMPUS,
        eventScale = EventScale.MINOR,
        targetAttendees = 30,
        venue = "BB80",
        hasSafas = false,
        safasReason = "Small on-campus workshop for club members only.",
    )

    private val club = "robotics-club"

    @Test fun `saved draft can be read back`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        store.save(club, "event1", draft)
        assertEquals(draft, store.load(club, "event1"))
    }

    @Test fun `no saved draft returns null`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        assertNull(store.load(club, "missing"))
    }

    @Test fun `saving again replaces the old draft`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        store.save(club, "event1", draft)
        store.save(club, "event1", draft.copy(title = "Robotics Workshop 2"))
        assertEquals("Robotics Workshop 2", store.load(club, "event1")?.title)
    }

    @Test fun `clear deletes the draft`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        store.save(club, "event1", draft)
        store.clear(club, "event1")
        assertNull(store.load(club, "event1"))
    }

    @Test fun `savedIds lists unfinished drafts for that club only`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        store.save(club, "event1", draft)
        store.save(club, "event2", draft)
        store.save("chess-club", "event3", draft)
        assertEquals(setOf("event1", "event2"), store.savedIds(club).toSet())
        assertEquals(setOf("event3"), store.savedIds("chess-club").toSet())
        assertNull(store.load("chess-club", "event1"))
    }

    @Test fun `a damaged file returns null instead of crashing`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        val dir = File(tempFolder.root, club).apply { mkdirs() }
        File(dir, "proposal_bad.json").writeText("{ not json")
        assertNull(store.load(club, "bad"))
    }

    @Test fun `EPF sections survive saving on the phone`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        val withDetails = draft.copy(
            details = EpfDetails(
                committee = listOf(
                    CommitteeRow(
                        "Organising Chairperson",
                        "Club President",
                        "0123456789",
                        "20366666"
                    )
                ),
                expenses = listOf(BudgetRow("Pizza", "120")),
            ),
        )
        store.save(club, "event1", withDetails)
        assertEquals(withDetails, store.load(club, "event1"))
    }

    @Test fun `a draft saved before the EPF sections existed still opens`() = runTest {
        val store = ProposalDraftStore(tempFolder.root, StandardTestDispatcher(testScheduler))
        val dir = File(tempFolder.root, club).apply { mkdirs() }
        File(dir, "proposal_old.json").writeText("""{"title":"Old draft"}""")
        val loaded = store.load(club, "old")
        assertEquals("Old draft", loaded?.title)
        assertEquals(EpfDetails(), loaded?.details)
    }
}
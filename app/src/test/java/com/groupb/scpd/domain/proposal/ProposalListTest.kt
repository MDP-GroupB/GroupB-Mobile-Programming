package com.groupb.scpd.domain.proposal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProposalListTest {

    private fun row(id: String, status: ProposalStatus, start: Long? = null) =
        ProposalSummary(id = id, title = id, status = status, startMillis = start)

    @Test fun `a form kept only on this phone is added as a draft`() {
        val list = ProposalList.build(emptyList(), mapOf("p1" to ProposalDraft(title = "Robotics Night")))
        assertEquals(1, list.size)
        assertEquals("Robotics Night", list[0].title)
        assertEquals(ProposalStatus.DRAFT, list[0].status)
        assertTrue(list[0].onThisPhoneOnly)
    }

    @Test fun `a draft already saved online is not listed twice`() {
        val list = ProposalList.build(listOf(row("p1", ProposalStatus.DRAFT)), mapOf("p1" to ProposalDraft()))
        assertEquals(1, list.size)
    }

    @Test fun `an untitled form gets a placeholder title`() =
        assertEquals(ProposalList.UNTITLED, ProposalList.build(emptyList(), mapOf("p1" to ProposalDraft()))[0].title)

    @Test fun `proposals needing action come first`() {
        val list = ProposalList.build(
            listOf(row("a", ProposalStatus.APPROVED), row("p", ProposalStatus.PENDING), row("r", ProposalStatus.REJECTED)),
            emptyMap(),
        )
        assertEquals(listOf("r", "p", "a"), list.map { it.id })
    }

    @Test fun `same status is sorted by start time`() {
        val list = ProposalList.build(listOf(row("late", ProposalStatus.PENDING, 200), row("early", ProposalStatus.PENDING, 100)), emptyMap())
        assertEquals(listOf("early", "late"), list.map { it.id })
    }

    @Test fun `only drafts and rejected proposals can be edited`() {
        assertTrue(row("d", ProposalStatus.DRAFT).canEdit)
        assertTrue(row("r", ProposalStatus.REJECTED).canEdit)
        assertTrue(!row("p", ProposalStatus.PENDING).canEdit)
        assertTrue(!row("a", ProposalStatus.APPROVED).canEdit)
    }
}
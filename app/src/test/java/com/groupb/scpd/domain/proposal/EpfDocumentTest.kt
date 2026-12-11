package com.groupb.scpd.domain.proposal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class EpfDocumentTest {

    private val utc = ZoneOffset.UTC
    private val start = 1795615200000L   // 25 Nov 2026, 14:00 UTC
    private val end = 1795622400000L     // 25 Nov 2026, 16:00 UTC

    private val full = ProposalDraft(
        title = "Intro to Robotics Workshop",
        eventType = EventType.ON_CAMPUS,
        eventScale = EventScale.MINOR,
        targetAttendees = 40,
        pricePerStudent = 0.0,
        startMillis = start,
        endMillis = end,
        venue = "Lab 2",
        backupVenue1 = "Hall A",
        backupVenue2 = "Room 5B",
        hasSafas = true,
        objectives = "Teach basic robotics",
        description = "A hands-on workshop",
        requestedPoints = 2,
        details = EpfDetails(
            committee = listOf(CommitteeRow("Organising Chairperson", "Student One", "012-3456789", "20312345")),
            timeline = listOf(TimelineRow("22 October 2026", "Book venue", "Logistics")),
            itinerary = listOf(ItineraryRow("25 Nov 2026 1400", "Welcome", "Opening talk", "Lab 2", "Student One")),
            income = emptyList(),
            expenses = listOf(BudgetRow("Robot kits", "2860"), BudgetRow("Snacks", "RM 567")),
        ),
    )

    private fun build(draft: ProposalDraft = full) =
        EpfDocument.build(draft, "Robotics Club", ProposalStatus.APPROVED, utc)

    private fun field(blocks: List<EpfBlock>, label: String) =
        blocks.filterIsInstance<EpfBlock.Field>().first { it.label == label }.value

    @Test fun `sections come in EPF order`() {
        val headings = build().filterIsInstance<EpfBlock.Heading>().map { it.text.substringBefore(' ') }
        assertEquals(listOf("1.0", "2.0", "2.1", "3.0", "3.1", "5.0", "6.0"), headings)
    }

    @Test fun `title shows the club and status`() {
        val title = build().first() as EpfBlock.Title
        assertEquals(EpfDocument.TITLE, title.text)
        assertEquals("Robotics Club · Approved", title.subtitle)
    }

    @Test fun `summary values are written the way the form shows them`() {
        val blocks = build()
        assertEquals("On campus", field(blocks, "Event type"))
        assertEquals("RM 0.00", field(blocks, "Price per student"))
        assertEquals("25 Nov 2026, 2:00 PM", field(blocks, "Starting date and time"))
        assertEquals("25 Nov 2026, 4:00 PM", field(blocks, "Ending date and time"))
        assertEquals("Yes", field(blocks, "SAFAS"))
        // The reason is only asked for when there is no SAFAS
        assertFalse(blocks.any { it is EpfBlock.Field && it.label == "Reason for no SAFAS" })
    }

    @Test fun `empty fields say Not provided and empty tables say None added`() {
        val blocks = build(ProposalDraft())
        assertEquals(EpfDocument.NOT_PROVIDED, field(blocks, "Event title"))
        assertEquals(EpfDocument.NOT_PROVIDED, field(blocks, "Starting date and time"))
        assertEquals(EpfDocument.NOT_PROVIDED, field(blocks, "SAFAS"))
        // committee, timeline, itinerary, income, expenses
        assertEquals(5, blocks.count { it == EpfBlock.Note(EpfDocument.NONE_ADDED) })
        assertTrue(blocks.none { it is EpfBlock.Table })
    }

    @Test fun `committee rows appear in the table`() {
        val table = build().filterIsInstance<EpfBlock.Table>().first()
        assertEquals(listOf("Role", "Name", "Contact no.", "Student ID"), table.headers)
        assertEquals(listOf("Organising Chairperson", "Student One", "012-3456789", "20312345"), table.rows.single())
    }

    @Test fun `budget totals and loss use the same sums as the form`() {
        val blocks = build()
        assertEquals("RM 0.00", field(blocks, "Total income"))
        assertEquals("RM 3,427.00", field(blocks, "Total expenses"))
        assertEquals("-RM 3,427.00", field(blocks, "Profit / (loss)"))
        val expenses = blocks.filterIsInstance<EpfBlock.Table>().last()
        assertEquals(listOf("Snacks", "RM 567.00"), expenses.rows[1])
    }

    @Test fun `no SAFAS shows the reason`() {
        val blocks = build(full.copy(hasSafas = false, safasReason = "Small event"))
        assertEquals("No", field(blocks, "SAFAS"))
        assertEquals("Small event", field(blocks, "Reason for no SAFAS"))
    }

    @Test fun `file names are safe and never empty`() {
        assertEquals("EPF-intro-to-robotics-workshop.pdf", EpfDocument.fileName("Intro to Robotics Workshop"))
        assertEquals("EPF-c-club-night.pdf", EpfDocument.fileName("  C++ Club: Night! "))
        assertEquals("EPF-untitled.pdf", EpfDocument.fileName(""))
    }

    @Test fun `approved shows the approved points and rejected shows the reason`() {
        val approved = EpfDocument.build(full, "Robotics Club", ProposalStatus.APPROVED, utc, approvedPoints = 2)
        assertEquals("2", field(approved, "Approved points"))

        val rejected = EpfDocument.build(full, "Robotics Club", ProposalStatus.REJECTED, utc, reviewNote = "Venue clash")
        assertEquals("Venue clash", field(rejected, "Reason for rejection"))
        assertFalse(rejected.any { it is EpfBlock.Field && it.label == "Approved points" })
    }

    @Test fun `drafts and pending proposals have no decision lines`() {
        listOf(ProposalStatus.DRAFT, ProposalStatus.PENDING).forEach { status ->
            val blocks = EpfDocument.build(full, "Robotics Club", status, utc, approvedPoints = 2, reviewNote = "x")
            assertFalse(blocks.any { it is EpfBlock.Field && (it.label == "Approved points" || it.label == "Reason for rejection") })
        }
    }
}
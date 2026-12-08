package com.groupb.scpd.data.proposal

import com.groupb.scpd.domain.proposal.CommitteeRow
import com.groupb.scpd.domain.proposal.EpfDetails
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.TimelineRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date

class ProposalMapperTest {

    private val start = 1_800_180_000_000L          // a fixed start time
    private val minute = 60_000L

    private val draft = ProposalDraft(
        title = "Intro to Robotics Workshop",
        eventType = EventType.ON_CAMPUS,
        eventScale = EventScale.MINOR,
        targetAttendees = 30,
        pricePerStudent = 0.0,
        startMillis = start,
        endMillis = start + 120 * minute,
        venue = "BB80",
        backupVenue1 = "TCR1",
        backupVenue2 = "F1A03",
        hasSafas = false,
        safasReason = "Small on-campus workshop for club members only.",
        objectives = "Teach beginners to build a simple robot.",
        description = "A hands-on robotics workshop.",
        requestedPoints = 2,
    )

    @Test fun `choices are saved as lowercase codes`() {
        val fields = ProposalMapper.formFields(draft)
        assertEquals("on_campus", fields["eventType"])
        assertEquals("minor", fields["eventScale"])
    }

    @Test fun `target attendees is saved as capacity`() =
        assertEquals(30, ProposalMapper.formFields(draft)["capacity"])

    @Test fun `cut-off and check-in times are worked out`() {
        val fields = ProposalMapper.formFields(draft)
        assertEquals(Date(start - 15 * minute), fields["bookingCutoff"])
        assertEquals(Date(start - 10 * minute), fields["checkinOpens"])
        assertEquals(Date(start + 30 * minute), fields["checkinCloses"])
    }

    @Test fun `an empty draft saves nulls instead of crashing`() {
        val fields = ProposalMapper.formFields(ProposalDraft())
        assertNull(fields["startTime"])
        assertNull(fields["bookingCutoff"])
        assertNull(fields["eventScale"])
    }

    @Test fun `saved fields turn back into the same form`() =
        assertEquals(draft, ProposalMapper.toDraft
            (ProposalMapper.formFields(draft)))

    @Test fun `creation fields start with no bookings`() =
        assertEquals(0, ProposalMapper.creationFields
            ("robotics-club", "Robotics Club", "uid1")["bookedCount"])

    @Test fun `a saved event becomes a list row with status, reason and points`() {
        val row = ProposalMapper.toSummary(
            "event1",
            mapOf("title" to "Intro to Robotics Workshop", "status" to "rejected", "reviewNote" to "Venue too small.", "points" to 2L),
        )
        assertEquals(ProposalStatus.REJECTED, row.status)
        assertEquals("Venue too small.", row.reviewNote)
        assertEquals(2, row.points)
    }

    @Test
    fun `committee and timeline survive saving and loading the private part`() {
        val details = EpfDetails(
            committee = listOf(
                CommitteeRow(
                    "Organising Chairperson",
                    " Student One ",
                    "0123456789",
                    "20311111"
                )
            ),
            timeline = listOf(TimelineRow("22 October 2026", "EPF Submission", "SA Office")),
        )
        val back = ProposalMapper.toDetails(ProposalMapper.detailsFields(details))
        assertEquals("Student One", back.committee.single().name)   // trimmed
        assertEquals("EPF Submission", back.timeline.single().task)
    }

    @Test
    fun `a missing private part loads as empty`() {
        assertEquals(EpfDetails(), ProposalMapper.toDetails(null))
    }
}
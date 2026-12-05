package com.groupb.scpd.ui.proposal

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalProblem
import com.groupb.scpd.domain.proposal.ProposalProblem.*
import com.groupb.scpd.domain.proposal.ProposalRules

/** How a page asks for a change: "take the form and give back a changed copy". */
typealias Edit = ((ProposalDraft) -> ProposalDraft) -> Unit

/** The message to show under a question, if any of its problems is in the list. */
private fun List<ProposalProblem>.messageFor(vararg mine: ProposalProblem): String? =
    firstOrNull { it in mine }?.message

/** Summary of event proposal, plus the s-CPD points. */
@Composable
fun SummarySection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    FormTextField(
        "Event title", draft.title, { v -> onEdit { it.copy(title = v) } },
        error = problems.messageFor(MISSING_TITLE, TITLE_TOO_LONG),
    )
    DropdownField(
        "Event type", EventType.entries, draft.eventType, { it.label },
        error = problems.messageFor(MISSING_EVENT_TYPE),
    ) { v -> onEdit { it.copy(eventType = v) } }
    DropdownField(
        "Event scale", EventScale.entries, draft.eventScale, { it.label },
        error = problems.messageFor(MISSING_EVENT_SCALE),
    ) { v -> onEdit { it.copy(eventScale = v) } }
    NumberField(
        "Target no. of attendees", draft.targetAttendees, allowDecimal = false,
        error = problems.messageFor(BAD_ATTENDEES),
    ) { t -> onEdit { it.copy(targetAttendees = t.toIntOrNull()) } }
    NumberField(
        "Participation price per student (RM)", draft.pricePerStudent, allowDecimal = true,
        error = problems.messageFor(BAD_PRICE),
    ) { t -> onEdit { it.copy(pricePerStudent = t.toDoubleOrNull()) } }
    DateTimeField(
        "Starting date and time", draft.startMillis,
        error = problems.messageFor(MISSING_START, START_IN_PAST),
    ) { v -> onEdit { it.copy(startMillis = v) } }
    DateTimeField(
        "Ending date and time", draft.endMillis,
        error = problems.messageFor(MISSING_END, END_BEFORE_START),
    ) { v -> onEdit { it.copy(endMillis = v) } }
    draft.startMillis?.let { start ->
        val times = ProposalRules.eventTimes(start)
        Text(
            "Booking closes ${formatTime(times.bookingCutoffMillis)} · " +
                    "Check-in ${formatTime(times.checkinOpensMillis)} – ${formatTime(times.checkinClosesMillis)}",
            style = MaterialTheme.typography.bodySmall,
        )
    }
    FormTextField(
        "Venue", draft.venue, { v -> onEdit { it.copy(venue = v) } },
        error = problems.messageFor(MISSING_VENUE),
    )
    // Only the backup box that is still empty turns red.
    FormTextField(
        "Backup venue 1", draft.backupVenue1, { v -> onEdit { it.copy(backupVenue1 = v) } },
        error = if (draft.backupVenue1.isBlank()) problems.messageFor(MISSING_BACKUP_VENUES) else null,
    )
    FormTextField(
        "Backup venue 2", draft.backupVenue2, { v -> onEdit { it.copy(backupVenue2 = v) } },
        error = if (draft.backupVenue2.isBlank()) problems.messageFor(MISSING_BACKUP_VENUES) else null,
    )
    NumberField(
        "s-CPD points requested", draft.requestedPoints, allowDecimal = false,
        error = problems.messageFor(BAD_POINTS),
    ) { t -> onEdit { it.copy(requestedPoints = t.toIntOrNull()) } }
}

/** Event SAFAS. The reason box only appears when the answer is No. */
@Composable
fun SafasSection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    ChoiceGroup(
        "Will there be SAFAS?", listOf(true, false), draft.hasSafas, { if (it) "Yes" else "No" },
        error = problems.messageFor(MISSING_SAFAS),
    ) { v -> onEdit { it.copy(hasSafas = v) } }
    if (draft.hasSafas == false) {
        FormTextField(
            "If \"No\", why?", draft.safasReason, { v -> onEdit { it.copy(safasReason = v) } },
            singleLine = false,
            error = problems.messageFor(MISSING_SAFAS_REASON),
        )
    }
}

/** Objectives and description, with live word counts. */
@Composable
fun ObjectivesSection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    FormTextField(
        "Objectives", draft.objectives, { v -> onEdit { it.copy(objectives = v) } }, singleLine = false,
        placeholder = "What should the event achieve?",
        supporting = "${ProposalRules.wordCount(draft.objectives)} words (must be under ${ProposalRules.OBJECTIVES_WORD_LIMIT})",
        error = problems.messageFor(MISSING_OBJECTIVES, OBJECTIVES_TOO_LONG),
    )
    FormTextField(
        "Description", draft.description, { v -> onEdit { it.copy(description = v) } }, singleLine = false,
        placeholder = "What will happen at the event, and who is it for?",
        supporting = "${ProposalRules.wordCount(draft.description)} words (must be under ${ProposalRules.DESCRIPTION_WORD_LIMIT})",
        error = problems.messageFor(MISSING_DESCRIPTION, DESCRIPTION_TOO_LONG),
    )
}
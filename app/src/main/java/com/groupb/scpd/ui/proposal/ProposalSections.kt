package com.groupb.scpd.ui.proposal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.groupb.scpd.domain.proposal.Budget
import com.groupb.scpd.domain.proposal.BudgetRow
import com.groupb.scpd.domain.proposal.CommitteeRow
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.ItineraryRow
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalProblem
import com.groupb.scpd.domain.proposal.ProposalProblem.*
import com.groupb.scpd.domain.proposal.ProposalRules
import com.groupb.scpd.domain.proposal.TimelineRow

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
        maxLength = ProposalRules.TITLE_MAX,   // 100: the same limit the Submit check and the Firestore rules use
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

/** EPF 3.0: the event team committee. Saved in the private document, never shown to students. */
@Composable
fun CommitteeSection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    Text(
        "List the organising committee. Contact numbers and student IDs are only seen by your club's " +
                "event manager, president, vice-president and the s-CPD office.",
        style = MaterialTheme.typography.bodySmall,
    )
    EditableTable(
        rowName = "Committee member",
        rows = draft.details.committee,
        columns = committeeColumns,
        newRow = { CommitteeRow() },
        addLabel = "+ Add committee member",
        error = problems.messageFor(MISSING_COMMITTEE, INCOMPLETE_COMMITTEE),
    ) { rows -> onEdit { it.copy(details = it.details.copy(committee = rows)) } }
}

private val committeeColumns: List<TableColumn<CommitteeRow>> = listOf(
    TableColumn("Title / role", { it.role }, { r, v -> r.copy(role = v) }, placeholder = "e.g. Organising Chairperson"),
    TableColumn("Name", { it.name }, { r, v -> r.copy(name = v) }, placeholder = "Full name as on student card"),
    TableColumn("Contact no.", { it.contactNo }, { r, v -> r.copy(contactNo = v) }, KeyboardType.Phone, placeholder = "e.g. 0123456789"),
    TableColumn("Student ID", { it.studentId }, { r, v -> r.copy(studentId = v) }, KeyboardType.Number, placeholder = "e.g. 20123455"),
)

/** EPF 3.1: the project timeline: key milestones, deadlines and who is responsible. */
@Composable
fun TimelineSection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    Text(
        "Add the key milestones and deadlines from planning to the event day. " +
                "A deadline can be one date (22 Oct 2026) or a range (27 May – 1 Jun 2026).",
        style = MaterialTheme.typography.bodySmall,
    )
    EditableTable(
        rowName = "Milestone",
        rows = draft.details.timeline,
        columns = timelineColumns,
        newRow = { TimelineRow() },
        addLabel = "+ Add milestone",
        error = problems.messageFor(MISSING_TIMELINE, INCOMPLETE_TIMELINE),
    ) { rows -> onEdit { it.copy(details = it.details.copy(timeline = rows)) } }
}

private val timelineColumns: List<TableColumn<TimelineRow>> = listOf(
    TableColumn("Projected deadline", { it.deadline }, { r, v -> r.copy(deadline = v) }, placeholder = "e.g. 22 October 2026"),
    TableColumn("Task", { it.task }, { r, v -> r.copy(task = v) }, placeholder = "e.g. EPF submission"),
    TableColumn("Dept", { it.dept }, { r, v -> r.copy(dept = v) }, required = false, placeholder = "e.g. SA Office or Organising Chairperson"),
)

/** EPF 5.0: event details and itinerary, in time order. */
@Composable
fun ItinerarySection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    Text(
        "List each activity in time order. Use the 24-hour clock, e.g. 14 Nov 2026 0700.",
        style = MaterialTheme.typography.bodySmall,
    )
    EditableTable(
        rowName = "Activity",
        rows = draft.details.itinerary,
        columns = itineraryColumns,
        newRow = { ItineraryRow() },
        addLabel = "+ Add activity",
        error = problems.messageFor(MISSING_ITINERARY, INCOMPLETE_ITINERARY),
    ) { rows -> onEdit { it.copy(details = it.details.copy(itinerary = rows)) } }
}

private val itineraryColumns: List<TableColumn<ItineraryRow>> = listOf(
    TableColumn("Date & time (24-hr)", { it.dateTime }, { r, v -> r.copy(dateTime = v) }, placeholder = "e.g. 14 Nov 2026 0700"),
    TableColumn("Activity / task", { it.activity }, { r, v -> r.copy(activity = v) }, placeholder = "e.g. Robot building"),
    TableColumn("Details", { it.details }, { r, v -> r.copy(details = v) }, required = false, placeholder = "What happens", multiLine = true),
    TableColumn("Venue", { it.venue }, { r, v -> r.copy(venue = v) }, placeholder = "e.g. BB80"),
    TableColumn("Person in charge", { it.pic }, { r, v -> r.copy(pic = v) }, placeholder = "e.g. Chairperson"),
)

/** EPF 6.0: tentative budget. Totals and profit or loss are worked out as the manager types. */
@Composable
fun BudgetSection(draft: ProposalDraft, problems: List<ProposalProblem>, onEdit: Edit) {
    val d = draft.details
    val error = problems.messageFor(INCOMPLETE_BUDGET)
    Text(
        "Add each expected income and expense in RM. Leave a list empty if there is none.",
        style = MaterialTheme.typography.bodySmall,
    )

    FieldLabel("Estimated income")
    EditableTable(
        rowName = "Income",
        rows = d.income,
        columns = budgetColumns,
        newRow = { BudgetRow() },
        addLabel = "+ Add income",
        // Show the message only under the list that has an incomplete line.
        error = error?.takeIf { d.income.any { !Budget.isComplete(it) } },
    ) { rows -> onEdit { it.copy(details = it.details.copy(income = rows)) } }

    FieldLabel("Estimated expenses")
    EditableTable(
        rowName = "Expense",
        rows = d.expenses,
        columns = budgetColumns,
        newRow = { BudgetRow() },
        addLabel = "+ Add expense",
        error = error?.takeIf { d.expenses.any { !Budget.isComplete(it) } },
    ) { rows -> onEdit { it.copy(details = it.details.copy(expenses = rows)) } }

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TotalLine("Total income", Budget.total(d.income))
            TotalLine("Total expenses", Budget.total(d.expenses))
            TotalLine("Budgeted profit / loss", Budget.profitOrLoss(d), bold = true)
        }
    }
}

private val budgetColumns: List<TableColumn<BudgetRow>> = listOf(
    TableColumn("Description", { it.description }, { r, v -> r.copy(description = v) }, placeholder = "e.g. Registration fees"),
    TableColumn(
        "Amount (RM)", { it.amount }, { r, v -> r.copy(amount = v) }, KeyboardType.Decimal,
        placeholder = "e.g. 2860", valid = { Budget.amount(it) != null },
    ),
)

/** One line of the totals card. A loss is shown in red. */
@Composable
private fun TotalLine(label: String, value: Double, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else null)
        Text(
            Budget.formatRm(value),
            fontWeight = if (bold) FontWeight.Bold else null,
            color = if (value < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}
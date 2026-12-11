package com.groupb.scpd.domain.proposal

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One piece of the exported EPF. The PDF writer (step 42c) only draws these blocks,
 * so everything the PDF says is decided here, in plain Kotlin that unit tests can check.
 */
sealed interface EpfBlock {
    data class Title(val text: String, val subtitle: String) : EpfBlock
    data class Heading(val text: String) : EpfBlock
    data class Field(val label: String, val value: String) : EpfBlock
    data class Paragraph(val text: String) : EpfBlock
    /** A table with column headers; `weights` are the relative column widths. */
    data class Table(val headers: List<String>, val rows: List<List<String>>, val weights: List<Float>) : EpfBlock
    data class Note(val text: String) : EpfBlock
}

/** Turns a proposal into the sections of the paper Event Proposal Form (1.0 to 3.1, 5.0, 6.0). */
object EpfDocument {
    const val TITLE = "Event Proposal Form (EPF)"
    const val NOT_PROVIDED = "Not provided"
    const val NONE_ADDED = "None added"
    const val NOT_COVERED = "Sections 4.0 and 7.0 to 11.0 of the paper EPF are not part of this app."

    private val dateTime = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

    /**
     * Every block of the PDF, in form order.
     * `approvedPoints` and `reviewNote` are the s-CPD office's decision, shown under the title
     * the same way the Manage events card shows them (approved: points; rejected: the reason).
     * `zone` is the time zone for the dates; tests pass a fixed one so they give the same result anywhere.
     */
    fun build(
        draft: ProposalDraft,
        clubName: String,
        status: ProposalStatus,
        zone: ZoneId = ZoneId.systemDefault(),
        approvedPoints: Int? = null,
        reviewNote: String? = null,
    ): List<EpfBlock> = buildList {
        fun date(millis: Long?) = millis?.let { Instant.ofEpochMilli(it).atZone(zone).format(dateTime) } ?: NOT_PROVIDED
        fun text(value: String) = value.trim().ifEmpty { NOT_PROVIDED }

        add(EpfBlock.Title(TITLE, "$clubName · ${status.label}"))

        // The office's decision, only for the statuses that have one
        when (status) {
            ProposalStatus.APPROVED ->
                add(EpfBlock.Field("Approved points", approvedPoints?.toString() ?: NOT_PROVIDED))
            ProposalStatus.REJECTED ->
                add(EpfBlock.Field("Reason for rejection", reviewNote?.let(::text) ?: NOT_PROVIDED))
            else -> Unit
        }

        // 1.0 Summary of event proposal
        add(EpfBlock.Heading("1.0 Summary of event proposal"))
        add(EpfBlock.Field("Event title", text(draft.title)))
        add(EpfBlock.Field("Event type", draft.eventType?.label ?: NOT_PROVIDED))
        add(EpfBlock.Field("Event scale", draft.eventScale?.label ?: NOT_PROVIDED))
        add(EpfBlock.Field("Target attendees", draft.targetAttendees?.toString() ?: NOT_PROVIDED))
        add(EpfBlock.Field("Price per student", draft.pricePerStudent?.let(Budget::formatRm) ?: NOT_PROVIDED))
        add(EpfBlock.Field("Starting date and time", date(draft.startMillis)))
        add(EpfBlock.Field("Ending date and time", date(draft.endMillis)))
        add(EpfBlock.Field("Venue", text(draft.venue)))
        add(EpfBlock.Field("Backup venue 1", text(draft.backupVenue1)))
        add(EpfBlock.Field("Backup venue 2", text(draft.backupVenue2)))
        add(EpfBlock.Field("s-CPD points requested", draft.requestedPoints?.toString() ?: NOT_PROVIDED))

        // Event SAFAS (part of 1.0 on the paper form)
        add(EpfBlock.Field("SAFAS", when (draft.hasSafas) { true -> "Yes"; false -> "No"; null -> NOT_PROVIDED }))
        if (draft.hasSafas == false) add(EpfBlock.Field("Reason for no SAFAS", text(draft.safasReason)))

        // 2.0 and 2.1
        add(EpfBlock.Heading("2.0 Objectives"))
        add(EpfBlock.Paragraph(text(draft.objectives)))
        add(EpfBlock.Heading("2.1 Description of event"))
        add(EpfBlock.Paragraph(text(draft.description)))

        val d = draft.details

        add(EpfBlock.Heading("3.0 Event team committee"))
        addTable(
            listOf("Role", "Name", "Contact no.", "Student ID"),
            d.committee.map { listOf(it.role, it.name, it.contactNo, it.studentId) },
            listOf(3f, 3f, 2f, 2f),
        )

        add(EpfBlock.Heading("3.1 Project timeline"))
        addTable(
            listOf("Deadline", "Task", "Dept."),
            d.timeline.map { listOf(it.deadline, it.task, it.dept) },
            listOf(2f, 5f, 2f),
        )

        add(EpfBlock.Heading("5.0 Event details and itinerary"))
        addTable(
            listOf("Date and time", "Activity", "Details", "Venue", "PIC"),
            d.itinerary.map { listOf(it.dateTime, it.activity, it.details, it.venue, it.pic) },
            listOf(2f, 2f, 3f, 2f, 2f),
        )

        // 6.0 with the same sums as the form's Budget page
        add(EpfBlock.Heading("6.0 Tentative budget"))
        add(EpfBlock.Paragraph("Income"))
        addTable(listOf("Description", "Amount"), d.income.map { listOf(it.description, money(it.amount)) }, listOf(4f, 1.5f))
        add(EpfBlock.Field("Total income", Budget.formatRm(Budget.total(d.income))))
        add(EpfBlock.Paragraph("Expenses"))
        addTable(listOf("Description", "Amount"), d.expenses.map { listOf(it.description, money(it.amount)) }, listOf(4f, 1.5f))
        add(EpfBlock.Field("Total expenses", Budget.formatRm(Budget.total(d.expenses))))
        add(EpfBlock.Field("Profit / (loss)", Budget.formatRm(Budget.profitOrLoss(d))))

        add(EpfBlock.Note(NOT_COVERED))
    }

    /** A table, or "None added" when the section has no rows. Blank cells are left blank, as on paper. */
    private fun MutableList<EpfBlock>.addTable(headers: List<String>, rows: List<List<String>>, weights: List<Float>) {
        if (rows.isEmpty()) add(EpfBlock.Note(NONE_ADDED))
        else add(EpfBlock.Table(headers, rows.map { row -> row.map { it.trim() } }, weights))
    }

    /** "2860" becomes "RM 2,860.00"; text that is not a number is shown as typed. */
    private fun money(typed: String): String = Budget.amount(typed)?.let(Budget::formatRm) ?: typed.trim()

    /** A safe file name, e.g. "EPF-intro-to-robotics-workshop.pdf". */
    fun fileName(title: String): String {
        val slug = title.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .trimEnd('-')
            .ifEmpty { "untitled" }
        return "EPF-$slug.pdf"
    }
}
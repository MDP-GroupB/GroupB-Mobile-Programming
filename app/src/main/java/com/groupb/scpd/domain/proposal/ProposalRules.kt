package com.groupb.scpd.domain.proposal

import kotlinx.serialization.Serializable

/** EPF 1.0 Event Type: the two allowed answers. `code` is what we save in Firestore; `label` is what the user sees. */
enum class EventType(val code: String, val label: String) {
    ON_CAMPUS("on_campus", "On campus"),
    OFF_CAMPUS("off_campus", "Off campus"),
}

/** EPF 1.0: event scale. `code` is the value stored in Firestore. */
enum class EventScale(val code: String, val label: String) {
    MINOR("minor", "Minor event (open to CS members only)"),
    MAJOR("major", "Major event (open to CS members and non-members)"),
    HIGH_RISK("high_risk", "High risk event (open to CS members, non-members, public)"),
    COLLABORATION("collaboration", "Internal / external collaboration"),
    CSR("csr", "CSR"),
}

/**
 * The core of the Event Proposal Form,
 * plus the s-CPD points the club requests.
 * Times are milliseconds since 1970, the same as Areas B and D use.
 * Empty fields are null, so a draft can be saved half-finished.
 */
@Serializable   // lets ProposalDraftStore save the form as JSON on the phone
data class ProposalDraft(
    // 1.0 Summary of event proposal
    val title: String = "",
    val eventType: EventType? = null,
    val eventScale: EventScale? = null,
    val targetAttendees: Int? = null,      // also the booking capacity in the app
    val pricePerStudent: Double? = null,   // RM, 0 if free
    val startMillis: Long? = null,
    val endMillis: Long? = null,
    val venue: String = "",
    val backupVenue1: String = "",
    val backupVenue2: String = "",
    // Event SAFAS
    val hasSafas: Boolean? = null,
    val safasReason: String = "",          // required only when have SAFAS is false
    // Objectives + Description of event
    val objectives: String = "",
    val description: String = "",
    // s-CPD
    val requestedPoints: Int? = null,
    // EPF sections after 2.1, saved in the private document (steps 37 onwards)
    val details: EpfDetails = EpfDetails(),
)

/** The three times every event stores. The Security Rules check these exact values. */
data class EventTimes(
    val bookingCutoffMillis: Long,   // 15 min before start: last moment to book or cancel
    val checkinOpensMillis: Long,    // 10 min before start
    val checkinClosesMillis: Long,   // 30 min after start
)

/** The pages of the proposal form, one per EPF section. More are added in later steps. */
enum class FormSection(val title: String) {
    SUMMARY("Summary of event proposal"),
    SAFAS("Event SAFAS"),
    OBJECTIVES("Objectives and Description"),
    COMMITTEE("Event team committee"),          // EPF 3.0
    TIMELINE("Project timeline"),               // EPF 3.1
    ITINERARY("Event details & itinerary"),     // EPF 5.0
    BUDGET("Tentative budget"),                 // EPF 6.0
}

/** Each thing that can stop a submission: the page it is on, and the message the manager sees (C1). */
enum class ProposalProblem(val section: FormSection, val message: String) {
    MISSING_TITLE(FormSection.SUMMARY, "Enter the event title."),
    TITLE_TOO_LONG(FormSection.SUMMARY, "Keep the title to ${ProposalRules.TITLE_MAX} characters or fewer."),
    MISSING_EVENT_TYPE(FormSection.SUMMARY, "Choose on campus or off campus."),
    MISSING_EVENT_SCALE(FormSection.SUMMARY, "Choose the event scale."),
    BAD_ATTENDEES(FormSection.SUMMARY, "Enter the target number of attendees (at least 1)."),
    BAD_PRICE(FormSection.SUMMARY, "Enter the participation price per student (0 if free)."),
    MISSING_START(FormSection.SUMMARY, "Choose the starting date and time."),
    START_IN_PAST(FormSection.SUMMARY, "The starting time must be in the future."),
    MISSING_END(FormSection.SUMMARY, "Choose the ending date and time."),
    END_BEFORE_START(FormSection.SUMMARY, "The ending time must be after the starting time."),
    MISSING_VENUE(FormSection.SUMMARY, "Enter the venue."),
    MISSING_BACKUP_VENUES(FormSection.SUMMARY, "Enter two backup venues."),
    BAD_POINTS(FormSection.SUMMARY, "Enter the s-CPD points you are requesting (0 or more)."),
    MISSING_SAFAS(FormSection.SAFAS, "Choose whether there will be SAFAS."),
    MISSING_SAFAS_REASON(FormSection.SAFAS, "Explain why there will be no SAFAS."),
    MISSING_OBJECTIVES(FormSection.OBJECTIVES, "Enter the objectives."),
    OBJECTIVES_TOO_LONG(FormSection.OBJECTIVES, "Objectives must be under ${ProposalRules.OBJECTIVES_WORD_LIMIT} words."),
    MISSING_DESCRIPTION(FormSection.OBJECTIVES, "Enter the description."),
    DESCRIPTION_TOO_LONG(FormSection.OBJECTIVES, "Description must be under ${ProposalRules.DESCRIPTION_WORD_LIMIT} words."),
    MISSING_COMMITTEE(FormSection.COMMITTEE, "Add at least one committee member."),
    INCOMPLETE_COMMITTEE(FormSection.COMMITTEE, "Fill in the role, name, contact number and student ID of every committee member."),
    MISSING_TIMELINE(FormSection.TIMELINE, "Add at least one milestone to the timeline."),
    INCOMPLETE_TIMELINE(FormSection.TIMELINE, "Fill in the deadline and task of every milestone."),
    MISSING_ITINERARY(FormSection.ITINERARY, "Add at least one activity to the itinerary."),
    INCOMPLETE_ITINERARY(FormSection.ITINERARY, "Fill in the date and time, activity, venue and person in charge of every activity."),
    INCOMPLETE_BUDGET(FormSection.BUDGET, "Give every budget line a description and an amount in RM (0 or more)."),
}

object ProposalRules {
    const val TITLE_MAX = 100
    const val OBJECTIVES_WORD_LIMIT = 20      // Objectives: fewer than 20 words
    const val DESCRIPTION_WORD_LIMIT = 100    // Description: fewer than 100 words
    private const val MINUTE = 60_000L

    /** Counts words, ignoring extra spaces and new lines. */
    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }

    /** Works out the cut-off and check-in window from the start time. */
    fun eventTimes(startMillis: Long) = EventTimes(
        bookingCutoffMillis = startMillis - 15 * MINUTE,
        checkinOpensMillis = startMillis - 10 * MINUTE,
        checkinClosesMillis = startMillis + 30 * MINUTE,
    )

    /**
     * Every problem in the proposal, in form order, so the screen can mark each question in red.
     * An empty list means it is ready to submit. A draft can be saved without passing this check.
     */
    fun allProblems(d: ProposalDraft, nowMillis: Long): List<ProposalProblem> = buildList {
        when {
            d.title.isBlank() -> add(ProposalProblem.MISSING_TITLE)
            d.title.trim().length > TITLE_MAX -> add(ProposalProblem.TITLE_TOO_LONG)
        }
        if (d.eventType == null) add(ProposalProblem.MISSING_EVENT_TYPE)
        if (d.eventScale == null) add(ProposalProblem.MISSING_EVENT_SCALE)
        if (d.targetAttendees == null || d.targetAttendees < 1) add(ProposalProblem.BAD_ATTENDEES)
        if (d.pricePerStudent == null || d.pricePerStudent < 0) add(ProposalProblem.BAD_PRICE)
        when {
            d.startMillis == null -> add(ProposalProblem.MISSING_START)
            d.startMillis <= nowMillis -> add(ProposalProblem.START_IN_PAST)
        }
        when {
            d.endMillis == null -> add(ProposalProblem.MISSING_END)
            d.startMillis != null && d.endMillis <= d.startMillis -> add(ProposalProblem.END_BEFORE_START)
        }
        if (d.venue.isBlank()) add(ProposalProblem.MISSING_VENUE)
        if (d.backupVenue1.isBlank() || d.backupVenue2.isBlank()) add(ProposalProblem.MISSING_BACKUP_VENUES)
        if (d.requestedPoints == null || d.requestedPoints < 0) add(ProposalProblem.BAD_POINTS)
        when {
            d.hasSafas == null -> add(ProposalProblem.MISSING_SAFAS)
            d.hasSafas == false && d.safasReason.isBlank() -> add(ProposalProblem.MISSING_SAFAS_REASON)
        }
        when {
            d.objectives.isBlank() -> add(ProposalProblem.MISSING_OBJECTIVES)
            wordCount(d.objectives) >= OBJECTIVES_WORD_LIMIT -> add(ProposalProblem.OBJECTIVES_TOO_LONG)
        }
        when {
            d.description.isBlank() -> add(ProposalProblem.MISSING_DESCRIPTION)
            wordCount(d.description) >= DESCRIPTION_WORD_LIMIT -> add(ProposalProblem.DESCRIPTION_TOO_LONG)
        }

        // EPF 3.0: at least one member, every box filled in.
        val committee = d.details.committee
        when {
            committee.isEmpty() -> add(ProposalProblem.MISSING_COMMITTEE)
            committee.any { it.role.isBlank() || it.name.isBlank() || it.contactNo.isBlank() || it.studentId.isBlank() } ->
                add(ProposalProblem.INCOMPLETE_COMMITTEE)
        }

        // EPF 3.1: at least one milestone with a deadline and a task. Dept may be empty, as on the paper form.
        val timeline = d.details.timeline
        when {
            timeline.isEmpty() -> add(ProposalProblem.MISSING_TIMELINE)
            timeline.any { it.deadline.isBlank() || it.task.isBlank() } -> add(ProposalProblem.INCOMPLETE_TIMELINE)
        }

        // EPF 5.0: at least one activity. Details may be empty; everything else is required.
        val itinerary = d.details.itinerary
        when {
            itinerary.isEmpty() -> add(ProposalProblem.MISSING_ITINERARY)
            itinerary.any { it.dateTime.isBlank() || it.activity.isBlank() || it.venue.isBlank() || it.pic.isBlank() } ->
                add(ProposalProblem.INCOMPLETE_ITINERARY)
        }
        // EPF 6.0: either list may be empty (a free event has no income), but every line must be complete.
        if ((d.details.income + d.details.expenses).any { !Budget.isComplete(it) }) add(ProposalProblem.INCOMPLETE_BUDGET)
    }

    /** The first problem only, or null when the proposal is ready. */
    fun problemBeforeSubmit(d: ProposalDraft, nowMillis: Long): ProposalProblem? =
        allProblems(d, nowMillis).firstOrNull()
}
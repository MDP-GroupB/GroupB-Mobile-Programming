package com.groupb.scpd.domain.proposal

import kotlinx.serialization.Serializable

/** EPF 3.0: one row of the event team committee table. */
@Serializable
data class CommitteeRow(
    val role: String = "",        // e.g. "Organising Chairperson"
    val name: String = "",
    val contactNo: String = "",
    val studentId: String = "",
)

/** EPF 3.1: one row of the project timeline. */
@Serializable
data class TimelineRow(
    val deadline: String = "",    // e.g. "22 October 2026" or "May-June 2026", as on the paper form
    val task: String = "",
    val dept: String = "",
)

/** EPF 5.0: one activity in the event itinerary. */
@Serializable
data class ItineraryRow(
    val dateTime: String = "",    // e.g. "14 Nov 2026 0700" (24-hour clock, as on the paper form)
    val activity: String = "",
    val details: String = "",
    val venue: String = "",
    val pic: String = "",         // person in charge
)

/** EPF 6.0: one line of the tentative budget (income or expense). */
@Serializable
data class BudgetRow(
    val description: String = "",
    val amount: String = "",      // RM, kept as typed (e.g. "2860" or "RM 130.50"); Budget reads it as a number
)

/**
 * The EPF sections after 2.1. They hold personal data (contact numbers, full student IDs),
 * so they are saved in the private document events/{id}/private/epf, which students can never read.
 * More sections are added in later steps.
 */
@Serializable
data class EpfDetails(
    val committee: List<CommitteeRow> = emptyList(),
    val timeline: List<TimelineRow> = emptyList(),
    val itinerary: List<ItineraryRow> = emptyList(),
    val income: List<BudgetRow> = emptyList(),
    val expenses: List<BudgetRow> = emptyList(),
)
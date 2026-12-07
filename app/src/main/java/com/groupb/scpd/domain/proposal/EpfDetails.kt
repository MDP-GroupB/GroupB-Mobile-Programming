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

/**
 * The EPF sections after 2.1. They hold personal data (contact numbers, full student IDs),
 * so they are saved in the private document events/{id}/private/epf, which students can never read.
 * More sections are added in later steps.
 */
@Serializable
data class EpfDetails(
    val committee: List<CommitteeRow> = emptyList(),
    val timeline: List<TimelineRow> = emptyList(),
)
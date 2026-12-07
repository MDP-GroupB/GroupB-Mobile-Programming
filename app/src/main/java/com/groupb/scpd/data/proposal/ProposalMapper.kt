package com.groupb.scpd.data.proposal

import com.groupb.scpd.domain.proposal.BudgetRow
import com.groupb.scpd.domain.proposal.CommitteeRow
import com.groupb.scpd.domain.proposal.EpfDetails
import com.groupb.scpd.domain.proposal.EventScale
import com.groupb.scpd.domain.proposal.EventType
import com.groupb.scpd.domain.proposal.ItineraryRow
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalList
import com.groupb.scpd.domain.proposal.ProposalRules
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import com.groupb.scpd.domain.proposal.TimelineRow
import java.util.Date

/**
 * Converts between the proposal form and the fields saved on events/{id} (see the Firestore schema).
 * Plain Kotlin with no Firebase classes, so it can be unit-tested.
 * Times are saved as Date, which Firestore stores as a timestamp.
 */
object ProposalMapper {

    /** The form's own fields. Saved on every draft save and on submit. Empty answers are saved as null. */
    fun formFields(d: ProposalDraft): Map<String, Any?> {
        val times = d.startMillis?.let { ProposalRules.eventTimes(it) }
        return mapOf(
            "title" to d.title.trim(),
            "eventType" to d.eventType?.code,
            "eventScale" to d.eventScale?.code,
            "capacity" to d.targetAttendees,           // target attendees = booking capacity
            "pricePerStudent" to d.pricePerStudent,
            "startTime" to d.startMillis?.let { Date(it) },
            "endTime" to d.endMillis?.let { Date(it) },
            "bookingCutoff" to times?.let { Date(it.bookingCutoffMillis) },
            "checkinOpens" to times?.let { Date(it.checkinOpensMillis) },
            "checkinCloses" to times?.let { Date(it.checkinClosesMillis) },
            "venue" to d.venue.trim(),
            "backupVenues" to listOf(d.backupVenue1.trim(), d.backupVenue2.trim()),
            "hasSafas" to d.hasSafas,
            "safasReason" to d.safasReason.trim(),
            "objectives" to d.objectives.trim(),
            "description" to d.description.trim(),
            "requestedPoints" to d.requestedPoints,
        )
    }

    /** Fields set only once, on the first save. The repository adds createdAt (server time). */
    fun creationFields(clubId: String, clubName: String, managerUid: String): Map<String, Any?> = mapOf(
        "clubId" to clubId,
        "clubName" to clubName,
        "createdBy" to managerUid,
        "bookedCount" to 0,
    )

    /** Turns a saved event back into the form, to continue a draft or fix a rejected proposal. */
    fun toDraft(data: Map<String, Any?>): ProposalDraft {
        val backups = (data["backupVenues"] as? List<*>)?.map { it as? String ?: "" }.orEmpty()
        return ProposalDraft(
            title = data["title"] as? String ?: "",
            eventType = EventType.entries.find { it.code == data["eventType"] },
            eventScale = EventScale.entries.find { it.code == data["eventScale"] },
            targetAttendees = (data["capacity"] as? Number)?.toInt(),
            pricePerStudent = (data["pricePerStudent"] as? Number)?.toDouble(),
            startMillis = (data["startTime"] as? Date)?.time,
            endMillis = (data["endTime"] as? Date)?.time,
            venue = data["venue"] as? String ?: "",
            backupVenue1 = backups.getOrElse(0) { "" },
            backupVenue2 = backups.getOrElse(1) { "" },
            hasSafas = data["hasSafas"] as? Boolean,
            safasReason = data["safasReason"] as? String ?: "",
            objectives = data["objectives"] as? String ?: "",
            description = data["description"] as? String ?: "",
            requestedPoints = (data["requestedPoints"] as? Number)?.toInt(),
        )
    }

    /** Turns a saved event into one row of the Manage events list (C2). */
    fun toSummary(id: String, data: Map<String, Any?>): ProposalSummary = ProposalSummary(
        id = id,
        title = (data["title"] as? String).orEmpty().ifBlank { ProposalList.UNTITLED },
        status = ProposalStatus.fromCode(data["status"] as? String),
        startMillis = (data["startTime"] as? Date)?.time,
        reviewNote = data["reviewNote"] as? String,
        points = (data["points"] as? Number)?.toInt(),
        requestedPoints = (data["requestedPoints"] as? Number)?.toInt(),
    )

    /** The EPF sections kept in the private document events/{id}/private/epf. */
    fun detailsFields(d: EpfDetails): Map<String, Any?> = mapOf(
        "committee" to d.committee.map {
            mapOf("role" to it.role.trim(), "name" to it.name.trim(), "contactNo" to it.contactNo.trim(), "studentId" to it.studentId.trim())
        },
        "timeline" to d.timeline.map {
            mapOf("deadline" to it.deadline.trim(), "task" to it.task.trim(), "dept" to it.dept.trim())
        },
        "itinerary" to d.itinerary.map {
            mapOf(
                "dateTime" to it.dateTime.trim(), "activity" to it.activity.trim(), "details" to it.details.trim(),
                "venue" to it.venue.trim(), "pic" to it.pic.trim(),
            )
        },
        "income" to d.income.map { mapOf("description" to it.description.trim(), "amount" to it.amount.trim()) },
        "expenses" to d.expenses.map { mapOf("description" to it.description.trim(), "amount" to it.amount.trim()) },
    )

    /** Turns the private document back into the form. A missing document means nothing filled in yet. */
    fun toDetails(data: Map<String, Any?>?): EpfDetails {
        if (data == null) return EpfDetails()
        return EpfDetails(
            committee = rows(data["committee"]).map {
                CommitteeRow(it.text("role"), it.text("name"), it.text("contactNo"), it.text("studentId"))
            },
            timeline = rows(data["timeline"]).map {
                TimelineRow(it.text("deadline"), it.text("task"), it.text("dept"))
            },
            itinerary = rows(data["itinerary"]).map {
                ItineraryRow(
                    it.text("dateTime"),
                    it.text("activity"),
                    it.text("details"),
                    it.text("venue"),
                    it.text("pic")
                )
            },
            income = rows(data["income"]).map {
                BudgetRow(
                    it.text("description"),
                    it.text("amount")
                )
            },
            expenses = rows(data["expenses"]).map { BudgetRow(it.text("description"), it.text("amount")) },
        )
    }

    private fun rows(value: Any?): List<Map<*, *>> = (value as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()
    private fun Map<*, *>.text(key: String): String = this[key] as? String ?: ""
}
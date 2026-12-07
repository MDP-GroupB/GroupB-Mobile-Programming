package com.groupb.scpd.domain.proposal

/**
 * A proposal's status (see the Firestore schema). `code` is what Firestore stores.
 * The order here is the order of the Manage events list: the ones needing action come first.
 */
enum class ProposalStatus(val code: String, val label: String) {
    DRAFT("draft", "Draft"),
    REJECTED("rejected", "Rejected"),
    PENDING("pending", "Pending approval"),
    APPROVED("approved", "Approved"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        /** Unknown or missing codes count as a draft. */
        fun fromCode(code: String?): ProposalStatus = entries.find { it.code == code } ?: DRAFT
    }
}

/** One row of the Manage events list (C2). */
data class ProposalSummary(
    val id: String,
    val title: String,
    val status: ProposalStatus,
    val startMillis: Long? = null,
    val reviewNote: String? = null,     // the office's reason, shown when rejected
    val points: Int? = null,            // approved points
    val requestedPoints: Int? = null,
    val onThisPhoneOnly: Boolean = false, // started on this phone but never saved online
) {
    /** Drafts can be continued; rejected proposals can be fixed and resubmitted. Others are locked (R1). */
    val canEdit: Boolean get() = status == ProposalStatus.DRAFT || status == ProposalStatus.REJECTED
}

object ProposalList {
    const val UNTITLED = "Untitled proposal"

    /**
     * Joins the club's proposals from Firestore with unfinished forms kept only on this phone,
     * then sorts them: most urgent status first, then by start time.
     */
    fun build(online: List<ProposalSummary>, onPhone: Map<String, ProposalDraft>): List<ProposalSummary> {
        val onlineIds = online.map { it.id }.toSet()
        val phoneOnly = onPhone
            .filterKeys { it !in onlineIds }
            .map { (id, draft) ->
                ProposalSummary(
                    id = id,
                    title = draft.title.ifBlank { UNTITLED },
                    status = ProposalStatus.DRAFT,
                    startMillis = draft.startMillis,
                    requestedPoints = draft.requestedPoints,
                    onThisPhoneOnly = true,
                )
            }
        return (online + phoneOnly).sortedWith(
            compareBy<ProposalSummary>({ it.status.ordinal }, { it.startMillis ?: Long.MAX_VALUE }),
        )
    }
}
package com.groupb.scpd.domain.pass

enum class AttendanceStatusDisplay(val label: String) {
    PENDING("Pending"),
    NEEDS_REVIEW("Needs review"),
    VERIFIED("Verified"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatusDisplay = when (raw?.trim()?.lowercase()) {
            "verified" -> VERIFIED
            "needs_review" -> NEEDS_REVIEW
            "rejected" -> REJECTED
            else -> PENDING
        }
    }
}

data class AttendanceRecordItem(
    val id: String,
    val eventId: String,
    val eventTitle: String,
    val eventEnd: Long,
    val points: Int,
    val rawStatus: String,
    val rejectReason: String? = null,
    val timestampMillis: Long = 0L
)

data class PointReversalItem(
    val id: String,
    val eventId: String,
    val eventTitle: String = "",
    val points: Int,
    val reason: String? = null,
    val timestampMillis: Long = 0L
)

data class PointsHistoryEntry(
    val recordId: String,
    val eventTitle: String,
    val pointsDelta: Int,
    val isReversal: Boolean,
    val detailText: String,
    val timestampMillis: Long
)

data class PointsSummary(
    val totalPoints: Int,
    val history: List<PointsHistoryEntry>
)

object PointsAndStatusCalculator {

    fun calculatePoints(
        records: List<AttendanceRecordItem>,
        nowMillis: Long,
        reversals: List<PointReversalItem> = emptyList()
    ): PointsSummary {
        var total = 0
        val history = mutableListOf<PointsHistoryEntry>()
        val eventTitleById = records
            .associate { it.eventId to it.eventTitle.ifBlank { it.eventId } }

        for (record in records) {
            val status = AttendanceStatusDisplay.fromRaw(record.rawStatus)
            val isEnded = record.eventEnd in 1..nowMillis
            val points = record.points.coerceAtLeast(0)

            if (status == AttendanceStatusDisplay.VERIFIED && isEnded && points > 0) {
                total += points
                history += PointsHistoryEntry(
                    recordId = record.id,
                    eventTitle = record.eventTitle.ifBlank { record.eventId },
                    pointsDelta = points,
                    isReversal = false,
                    detailText = "Verified attendance",
                    timestampMillis = record.timestampMillis
                )
            }
        }

        for (reversal in reversals) {
            val revPoints = reversal.points.coerceAtLeast(0)
            if (revPoints > 0) {
                total -= revPoints
                history += PointsHistoryEntry(
                    recordId = reversal.id,
                    eventTitle = reversal.eventTitle.ifBlank {
                        eventTitleById[reversal.eventId] ?: reversal.eventId
                    },
                    pointsDelta = -revPoints,
                    isReversal = true,
                    detailText = reversal.reason?.takeIf { it.isNotBlank() } ?: "Points reversed",
                    timestampMillis = reversal.timestampMillis
                )
            }
        }

        return PointsSummary(
            totalPoints = total,
            history = history.sortedByDescending { it.timestampMillis }
        )
    }
}
package com.groupb.scpd.domain.pass

enum class AttendanceStatusDisplay(val label: String) {
    PENDING("Pending"),
    NEEDS_REVIEW("Needs review"),
    VERIFIED("Verified"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatusDisplay = when (raw?.trim()?.lowercase()) {
            "verified", "approved", "validated" -> VERIFIED
            "needs_review", "needs review", "late" -> NEEDS_REVIEW
            "rejected", "denied" -> REJECTED
            else -> PENDING
        }
    }
}

data class AttendanceRecordItem(
    val id: String,
    val eventId: String,
    val eventTitle: String,
    val eventEndMillis: Long,
    val eventPoints: Int,
    val rawStatus: String,
    val rejectReason: String? = null,
    val isReversed: Boolean = false,
    val reversalReason: String? = null,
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
        nowMillis: Long
    ): PointsSummary {
        var total = 0
        val history = mutableListOf<PointsHistoryEntry>()

        for (record in records) {
            val status = AttendanceStatusDisplay.fromRaw(record.rawStatus)
            val isEnded = record.eventEndMillis in 1..nowMillis
            val points = record.eventPoints.coerceAtLeast(0)

            if (status == AttendanceStatusDisplay.VERIFIED && isEnded && points > 0) {
                total += points
                history += PointsHistoryEntry(
                    recordId = record.id,
                    eventTitle = record.eventTitle,
                    pointsDelta = points,
                    isReversal = false,
                    detailText = "Verified attendance",
                    timestampMillis = record.timestampMillis
                )

                if (record.isReversed) {
                    total -= points
                    history += PointsHistoryEntry(
                        recordId = "${record.id}_rev",
                        eventTitle = record.eventTitle,
                        pointsDelta = -points,
                        isReversal = true,
                        detailText = record.reversalReason?.takeIf { it.isNotBlank() }
                            ?: "Points reversed",
                        timestampMillis = record.timestampMillis
                    )
                }
            }
        }

        return PointsSummary(
            totalPoints = total,
            history = history.sortedByDescending { it.timestampMillis }
        )
    }
}
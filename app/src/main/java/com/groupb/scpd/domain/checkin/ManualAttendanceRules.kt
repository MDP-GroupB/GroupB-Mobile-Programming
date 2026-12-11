package com.groupb.scpd.domain.checkin

enum class ManualAttendanceProblem(val message: String) {
    NO_STUDENT_SELECTED("Select a booked student from the roster."),
    ALREADY_RECORDED("This student already has an attendance record for this event."),
    OUTSIDE_WINDOW("Manual check-in is only allowed during the check-in window (T-10 to T+30 min)."),
    MISSING_REASON("Enter a reason for manual check-in."),
    MISSING_ID_CHECK("Select or enter how the student's ID was verified.")
}

/**
 * Pure Kotlin validation and roster search rules for C9 manual attendance requests.
 * Matches Area A's Firestore attendance rules (confirmed booking, check-in window,
 * non-empty reason and idCheckMethod, no duplicate record).
 */
object ManualAttendanceRules {

    val PRESET_REASONS: List<String> = listOf(
        "Phone battery died",
        "Pass unavailable on device",
        "QR code could not be scanned"
    )

    val PRESET_ID_CHECK_METHODS: List<String> = listOf(
        "Student card checked",
        "IC / Passport checked",
        "Verified by committee"
    )

    fun validate(
        selectedUserId: String?,
        alreadyRecordedUserIds: Set<String>,
        reason: String,
        idCheckMethod: String,
        eventStartMillis: Long,
        nowMillis: Long
    ): ManualAttendanceProblem? {
        val uid = selectedUserId?.trim().orEmpty()
        if (uid.isEmpty()) return ManualAttendanceProblem.NO_STUDENT_SELECTED
        if (uid in alreadyRecordedUserIds) return ManualAttendanceProblem.ALREADY_RECORDED

        if (eventStartMillis > 0L) {
            val opens = CheckInWindow.opensAtMillis(eventStartMillis)
            val closes = CheckInWindow.closesAtMillis(eventStartMillis)
            if (nowMillis < opens || nowMillis > closes) {
                return ManualAttendanceProblem.OUTSIDE_WINDOW
            }
        }

        if (reason.trim().isEmpty()) return ManualAttendanceProblem.MISSING_REASON
        if (idCheckMethod.trim().isEmpty()) return ManualAttendanceProblem.MISSING_ID_CHECK
        return null
    }

    /** Filters the cached roster by student name or masked ID (case-insensitive). */
    fun filterRoster(
        bookings: List<CachedBookingForCheck>,
        query: String
    ): List<CachedBookingForCheck> {
        val trimmed = query.trim()
        val sorted = bookings.sortedBy { it.studentName.lowercase() }
        if (trimmed.isEmpty()) return sorted
        return sorted.filter { booking ->
            booking.studentName.contains(trimmed, ignoreCase = true) ||
                    booking.maskedId.contains(trimmed, ignoreCase = true)
        }
    }
}
package com.groupb.scpd.domain.checkin

/** Pure Kotlin domain model for event timing and points used by the scanner. */
data class CachedEvent(
    val eventId: String,
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val points: Int,
    val updatedAtMillis: Long
)

/** Pure Kotlin domain model for an offline-recorded attendance check-in. */
data class PendingAttendance(
    val eventId: String,
    val userId: String,
    val studentName: String,
    val maskedId: String,
    val method: String,          // "qr" or "manual"
    val slot: Int?,              // 0..119 for "qr", null for "manual"
    val code: String?,           // 64-char hex code for "qr", null for "manual"
    val scannedAtMillis: Long,
    val scannedByUid: String,
    val points: Int,
    val eventStartMillis: Long = 0L,
    val eventEndMillis: Long,
    val reason: String? = null,
    val idCheckMethod: String? = null,
    val syncState: String = "PENDING"
)
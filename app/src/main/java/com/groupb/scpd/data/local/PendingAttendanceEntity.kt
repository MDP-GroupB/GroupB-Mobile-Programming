package com.groupb.scpd.data.local

import androidx.room.Entity
import com.groupb.scpd.domain.checkin.PendingAttendance

/**
 * Local Room outbox table holding attendance records scanned offline,
 * queued to be uploaded to events/{eventId}/attendance/{userId}.
 */
@Entity(
    tableName = "pending_attendance",
    primaryKeys = ["eventId", "userId"]
)
data class PendingAttendanceEntity(
    val eventId: String,
    val userId: String,
    val studentName: String,
    val maskedId: String,
    val method: String,
    val slot: Int?,
    val code: String?,
    val scannedAtMillis: Long,
    val scannedByUid: String,
    val points: Int,
    val eventStartMillis: Long = 0L,
    val eventEndMillis: Long,
    val reason: String? = null,
    val idCheckMethod: String? = null,
    val syncState: String = "PENDING"
) {
    fun toDomain(): PendingAttendance = PendingAttendance(
        eventId = eventId,
        userId = userId,
        studentName = studentName,
        maskedId = maskedId,
        method = method,
        slot = slot,
        code = code,
        scannedAtMillis = scannedAtMillis,
        scannedByUid = scannedByUid,
        points = points,
        eventStartMillis = eventStartMillis,
        eventEndMillis = eventEndMillis,
        reason = reason,
        idCheckMethod = idCheckMethod,
        syncState = syncState
    )

    companion object {
        fun fromDomain(record: PendingAttendance): PendingAttendanceEntity =
            PendingAttendanceEntity(
                eventId = record.eventId,
                userId = record.userId,
                studentName = record.studentName,
                maskedId = record.maskedId,
                method = record.method,
                slot = record.slot,
                code = record.code,
                scannedAtMillis = record.scannedAtMillis,
                scannedByUid = record.scannedByUid,
                points = record.points,
                eventStartMillis = record.eventStartMillis,
                eventEndMillis = record.eventEndMillis,
                reason = record.reason,
                idCheckMethod = record.idCheckMethod,
                syncState = record.syncState
            )
    }
}
package com.groupb.scpd.data.pass

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.domain.pass.AttendanceRecordItem
import com.groupb.scpd.domain.pass.PointsAndStatusCalculator
import com.groupb.scpd.domain.pass.PointsSummary
import kotlinx.coroutines.tasks.await

data class StudentAttendanceOverview(
    val records: List<AttendanceRecordItem>,
    val pointsSummary: PointsSummary
)

data class ReviewRequestItem(
    val documentPath: String,
    val recordId: String,
    val eventId: String,
    val eventTitle: String,
    val studentUid: String,
    val studentName: String,
    val maskedId: String,
    val rawStatus: String,
    val note: String,
    val submittedAtMillis: Long
)

class AttendanceAndPointsRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    fun currentUid(): String? = auth.currentUser?.uid

    /** Load all attendance records for the current student and compute verified points (S10 & S11). */
    suspend fun loadStudentOverview(
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): StudentAttendanceOverview {
        val snapshot = firestore.collectionGroup("attendance")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val items = snapshot.documents.map { doc ->
            val eventId = doc.reference.parent.parent?.id
                ?: doc.getString("eventId")
                ?: doc.id

            AttendanceRecordItem(
                id = doc.id,
                eventId = eventId,
                eventTitle = doc.getString("eventTitle")?.takeIf { it.isNotBlank() } ?: eventId,
                eventEndMillis = doc.getLong("eventEnd") ?: doc.getLong("eventEndMillis") ?: 0L,
                eventPoints = (doc.getLong("points") ?: doc.getLong("eventPoints") ?: 0L).toInt(),
                rawStatus = doc.getString("status") ?: "pending",
                rejectReason = doc.getString("rejectReason"),
                isReversed = doc.getBoolean("isReversed") ?: false,
                reversalReason = doc.getString("reversalReason"),
                timestampMillis = doc.getLong("scannedAt")
                    ?: doc.getLong("updatedAt")
                    ?: doc.getLong("createdAt")
                    ?: 0L
            )
        }.sortedByDescending { it.timestampMillis }

        val summary = PointsAndStatusCalculator.calculatePoints(items, nowMillis)
        return StudentAttendanceOverview(records = items, pointsSummary = summary)
    }

    /** Load all attendance records needing review (C10). */
    suspend fun loadPendingReviews(): List<ReviewRequestItem> {
        val snapshot = firestore.collectionGroup("attendance")
            .whereIn("status", listOf("needs_review", "pending"))
            .get()
            .await()

        return snapshot.documents.map { doc ->
            val eventId = doc.reference.parent.parent?.id
                ?: doc.getString("eventId")
                ?: ""
            ReviewRequestItem(
                documentPath = doc.reference.path,
                recordId = doc.id,
                eventId = eventId,
                eventTitle = doc.getString("eventTitle")?.takeIf { it.isNotBlank() } ?: eventId,
                studentUid = doc.getString("userId") ?: doc.id,
                studentName = doc.getString("studentName")?.takeIf { it.isNotBlank() } ?: "Student",
                maskedId = doc.getString("maskedId") ?: "",
                rawStatus = doc.getString("status") ?: "needs_review",
                note = doc.getString("manualReason") ?: doc.getString("note") ?: "",
                submittedAtMillis = doc.getLong("scannedAt") ?: doc.getLong("createdAt") ?: 0L
            )
        }.sortedByDescending { it.submittedAtMillis }
    }

    /** Confirm a review request -> status becomes "verified". */
    suspend fun confirmReview(documentPath: String, reviewerUid: String) {
        firestore.document(documentPath).update(
            mapOf(
                "status" to "verified",
                "reviewedBy" to reviewerUid,
                "reviewedAt" to System.currentTimeMillis(),
                "rejectReason" to null
            )
        ).await()
    }

    /** Reject a review request with a mandatory reason -> status becomes "rejected". */
    suspend fun rejectReview(documentPath: String, reviewerUid: String, reason: String) {
        require(reason.isNotBlank()) { "Rejection reason must not be blank" }
        firestore.document(documentPath).update(
            mapOf(
                "status" to "rejected",
                "reviewedBy" to reviewerUid,
                "reviewedAt" to System.currentTimeMillis(),
                "rejectReason" to reason.trim()
            )
        ).await()
    }
}
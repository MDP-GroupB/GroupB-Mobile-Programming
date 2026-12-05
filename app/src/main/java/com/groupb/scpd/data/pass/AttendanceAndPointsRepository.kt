package com.groupb.scpd.data.pass

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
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

    /** Load all attendance records and pointReversals for the current student (S10 & S11). */
    suspend fun loadStudentOverview(
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): StudentAttendanceOverview {
        val attendanceSnap = firestore.collectionGroup("attendance")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val reversalsSnap = firestore.collection("pointReversals")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val reversalsByAttendanceId = mutableMapOf<String, String>()
        val reversalsByEventId = mutableMapOf<String, String>()
        for (revDoc in reversalsSnap.documents) {
            val reason = revDoc.getString("reason")
                ?: revDoc.getString("reversalReason")
                ?: "Points reversed"
            revDoc.getString("attendanceId")?.takeIf { it.isNotBlank() }?.let {
                reversalsByAttendanceId[it] = reason
            }
            revDoc.getString("eventId")?.takeIf { it.isNotBlank() }?.let {
                reversalsByEventId[it] = reason
            }
        }

        val items = attendanceSnap.documents.map { doc ->
            val eventId = doc.reference.parent.parent?.id
                ?: doc.getString("eventId")
                ?: doc.id

            val reversalReason = reversalsByAttendanceId[doc.id] ?: reversalsByEventId[eventId]
            val isReversed = reversalReason != null

            val eventEndMillis = doc.readMillis("eventEnd")
                .takeIf { it > 0L }
                ?: doc.readMillis("eventEndMillis")

            val timestampMillis = doc.readMillis("scannedAt")
                .takeIf { it > 0L }
                ?: doc.readMillis("updatedAt").takeIf { it > 0L }
                ?: doc.readMillis("createdAt")

            AttendanceRecordItem(
                id = doc.id,
                eventId = eventId,
                eventTitle = doc.getString("eventTitle")?.takeIf { it.isNotBlank() } ?: eventId,
                eventEndMillis = eventEndMillis,
                eventPoints = (doc.getLong("points") ?: doc.getLong("eventPoints") ?: 0L).toInt(),
                rawStatus = doc.getString("status") ?: "pending",
                rejectReason = doc.getString("rejectReason"),
                isReversed = isReversed,
                reversalReason = reversalReason,
                timestampMillis = timestampMillis
            )
        }.sortedByDescending { it.timestampMillis }

        val summary = PointsAndStatusCalculator.calculatePoints(items, nowMillis)
        return StudentAttendanceOverview(records = items, pointsSummary = summary)
    }

    /**
     * Load review requests ONLY for events the reviewer can review:
     * - events where reviewer is manager (managerId / createdBy)
     * - events belonging to clubs where reviewer is an officer or has canReview
     * - events where reviewer is listed in reviewers / reviewerIds
     */
    suspend fun loadPendingReviews(reviewerUid: String): List<ReviewRequestItem> {
        val reviewableEvents = mutableMapOf<String, String>() // eventId -> eventTitle

        // 1. Events directly managed/created by this user
        val byManager = firestore.collection("events")
            .whereEqualTo("managerId", reviewerUid)
            .get()
            .await()
        for (doc in byManager.documents) {
            reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
        }

        val byCreator = firestore.collection("events")
            .whereEqualTo("createdBy", reviewerUid)
            .get()
            .await()
        for (doc in byCreator.documents) {
            reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
        }

        // 2. Events where user is explicitly listed in reviewerIds / reviewers
        val byReviewerList = firestore.collection("events")
            .whereArrayContains("reviewerIds", reviewerUid)
            .get()
            .await()
        for (doc in byReviewerList.documents) {
            reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
        }

        // 3. Clubs where user is an officer or has canReview == true
        val memberDocs = firestore.collectionGroup("members")
            .whereEqualTo("userId", reviewerUid)
            .get()
            .await()
        val eligibleClubIds = memberDocs.documents.mapNotNull { memberDoc ->
            val role = memberDoc.getString("role")?.lowercase()
            val canReview = memberDoc.getBoolean("canReview") ?: false
            if (canReview || role == "officer" || role == "manager" || role == "president") {
                memberDoc.reference.parent.parent?.id
            } else {
                null
            }
        }.distinct()

        for (clubChunk in eligibleClubIds.chunked(10)) {
            val clubEvents = firestore.collection("events")
                .whereIn("clubId", clubChunk)
                .get()
                .await()
            for (doc in clubEvents.documents) {
                reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
            }
        }

        // Also check user profile's reviewableEventIds / officerClubIds if stored on users/{uid}
        val userDoc = firestore.collection("users").document(reviewerUid).get().await()
        val directEventIds = (userDoc.get("reviewableEventIds") as? List<*>)
            ?.filterIsInstance<String>()
            ?.filter { it.isNotBlank() }
            .orEmpty()
        for (idChunk in directEventIds.chunked(10)) {
            val docs = firestore.collection("events")
                .whereIn(FieldPath.documentId(), idChunk)
                .get()
                .await()
            for (doc in docs.documents) {
                reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
            }
        }

        if (reviewableEvents.isEmpty()) return emptyList()

        // Query attendance subcollection per authorized event (allowed by Security Rules)
        val results = mutableListOf<ReviewRequestItem>()
        for ((eventId, eventTitle) in reviewableEvents) {
            val attSnap = firestore.collection("events")
                .document(eventId)
                .collection("attendance")
                .whereIn("status", listOf("needs_review", "pending"))
                .get()
                .await()

            for (doc in attSnap.documents) {
                val submittedAtMillis = doc.readMillis("scannedAt")
                    .takeIf { it > 0L }
                    ?: doc.readMillis("createdAt")

                results += ReviewRequestItem(
                    documentPath = doc.reference.path,
                    recordId = doc.id,
                    eventId = eventId,
                    eventTitle = doc.getString("eventTitle")?.takeIf { it.isNotBlank() } ?: eventTitle,
                    studentUid = doc.getString("userId") ?: doc.id,
                    studentName = doc.getString("studentName")?.takeIf { it.isNotBlank() } ?: "Student",
                    maskedId = doc.getString("maskedId") ?: "",
                    rawStatus = doc.getString("status") ?: "needs_review",
                    note = doc.getString("manualReason") ?: doc.getString("note") ?: "",
                    submittedAtMillis = submittedAtMillis
                )
            }
        }

        return results.sortedByDescending { it.submittedAtMillis }
    }

    /** Confirm a review request -> status becomes "verified". */
    suspend fun confirmReview(documentPath: String, reviewerUid: String) {
        firestore.document(documentPath).update(
            mapOf(
                "status" to "verified",
                "reviewedBy" to reviewerUid,
                "reviewedAt" to Timestamp.now(),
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
                "reviewedAt" to Timestamp.now(),
                "rejectReason" to reason.trim()
            )
        ).await()
    }
}
package com.groupb.scpd.data.pass

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.domain.pass.AttendanceRecordItem
import com.groupb.scpd.domain.pass.PointReversalItem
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

/** Loads student attendance/points and handles reviewer queue actions. Interface for JVM unit tests. */
interface AttendanceAndPointsRepository {
    fun currentUid(): String?

    suspend fun loadStudentOverview(
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): StudentAttendanceOverview

    suspend fun loadPendingReviews(reviewerUid: String): List<ReviewRequestItem>

    suspend fun confirmReview(documentPath: String, reviewerUid: String)

    suspend fun rejectReview(documentPath: String, reviewerUid: String, reason: String)
}

class FirestoreAttendanceAndPointsRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : AttendanceAndPointsRepository {
    override fun currentUid(): String? = auth.currentUser?.uid

    /** Load all attendance records and pointReversals for the current student (S10 & S11). */
    override suspend fun loadStudentOverview(
        uid: String,
        nowMillis: Long
    ): StudentAttendanceOverview {
        val attendanceSnap = firestore.collectionGroup("attendance")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val reversalsSnap = firestore.collection("pointReversals")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val bookingsSnap = firestore.collectionGroup("bookings")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val titleByEventId = mutableMapOf<String, String>()
        for (bookingDoc in bookingsSnap.documents) {
            val bEventId = bookingDoc.reference.parent.parent?.id
                ?: bookingDoc.getString("eventId")
                ?: continue
            val bTitle = bookingDoc.getString("eventTitle")?.trim().orEmpty()
            if (bTitle.isNotEmpty() && !titleByEventId.containsKey(bEventId)) {
                titleByEventId[bEventId] = bTitle
            }
        }

        val eventIdsToResolve = mutableSetOf<String>()
        val rawRecords = attendanceSnap.documents.map { doc ->
            val eventId = doc.reference.parent.parent?.id
                ?: doc.getString("eventId")
                ?: doc.id
            if (!titleByEventId.containsKey(eventId)) {
                eventIdsToResolve.add(eventId)
            }
            val eventEnd = doc.readMillis("eventEnd")
            val timestampMillis = doc.readMillis("scannedAt")
                .takeIf { it > 0L }
                ?: doc.readMillis("updatedAt").takeIf { it > 0L }
                ?: doc.readMillis("createdAt")
            val points = (doc.getLong("points") ?: 0L).toInt()

            Triple(
                eventId,
                doc.getString("eventTitle")?.trim()?.takeIf { it.isNotEmpty() },
                AttendanceRecordItem(
                    id = doc.id,
                    eventId = eventId,
                    eventTitle = eventId,
                    eventEnd = eventEnd,
                    points = points,
                    rawStatus = doc.getString("status") ?: "pending",
                    rejectReason = doc.getString("rejectReason"),
                    timestampMillis = timestampMillis
                )
            )
        }

        val reversals = reversalsSnap.documents.mapNotNull { revDoc ->
            val eventId = revDoc.getString("eventId")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            if (!titleByEventId.containsKey(eventId)) {
                eventIdsToResolve.add(eventId)
            }
            val revPoints = (revDoc.getLong("points") ?: 0L).toInt()
            val revTime = revDoc.readMillis("reversedAt")
                .takeIf { it > 0L }
                ?: revDoc.readMillis("createdAt")
            PointReversalItem(
                id = revDoc.id,
                eventId = eventId,
                points = revPoints,
                reason = revDoc.getString("reason"),
                timestampMillis = revTime
            )
        }

        for (eventId in eventIdsToResolve) {
            if (titleByEventId.containsKey(eventId)) continue
            try {
                val eventDoc = firestore.collection("events").document(eventId).get().await()
                val title = eventDoc.getString("title")?.trim()
                    ?: eventDoc.getString("eventTitle")?.trim()
                if (!title.isNullOrEmpty()) {
                    titleByEventId[eventId] = title
                }
            } catch (_: Exception) {
                // Keep fallback title if event lookup fails
            }
        }

        val items = rawRecords.map { (eventId, docTitle, item) ->
            val resolvedTitle = docTitle
                ?: titleByEventId[eventId]
                ?: eventId
            item.copy(eventTitle = resolvedTitle)
        }.sortedByDescending { it.timestampMillis }

        val resolvedReversals = reversals.map { reversal ->
            reversal.copy(eventTitle = titleByEventId[reversal.eventId] ?: reversal.eventId)
        }

        val summary = PointsAndStatusCalculator.calculatePoints(
            records = items,
            nowMillis = nowMillis,
            reversals = resolvedReversals
        )
        return StudentAttendanceOverview(records = items, pointsSummary = summary)
    }

    /**
     * Load review requests ONLY for approved events the reviewer can review:
     * 1. Event manager: users/{uid}.managedClubId -> events where clubId matches & status == "approved"
     * 2. President / VP: clubs where officerEmails contains user's email -> that club's approved events
     * 3. Team reviewer: collection-group query on team where email == user's email -> filter canReview == true in code
     */
    override suspend fun loadPendingReviews(reviewerUid: String): List<ReviewRequestItem> {
        val reviewableEvents = mutableMapOf<String, String>() // eventId -> eventTitle
        val eligibleClubIds = mutableSetOf<String>()

        val userDoc = firestore.collection("users").document(reviewerUid).get().await()
        val userEmail = (auth.currentUser?.email ?: userDoc.getString("email"))
            ?.trim()
            ?.lowercase()
            .orEmpty()

        // 1. Event manager: users/{uid}.managedClubId
        userDoc.getString("managedClubId")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { eligibleClubIds.add(it) }

        // 2. President / VP: clubs where officerEmails contains the user's email
        if (userEmail.isNotBlank()) {
            val officerClubs = firestore.collection("clubs")
                .whereArrayContains("officerEmails", userEmail)
                .get()
                .await()
            for (clubDoc in officerClubs.documents) {
                eligibleClubIds.add(clubDoc.id)
            }
        }

        // Load approved events for all eligible clubs
        for (clubChunk in eligibleClubIds.toList().chunked(10)) {
            val clubEvents = firestore.collection("events")
                .whereIn("clubId", clubChunk)
                .whereEqualTo("status", "approved")
                .get()
                .await()
            for (doc in clubEvents.documents) {
                reviewableEvents[doc.id] = doc.getString("title")?.takeIf { it.isNotBlank() } ?: doc.id
            }
        }

        // 3. Team reviewer: query collectionGroup("team") by lowercased email only, then filter canReview == true
        if (userEmail.isNotBlank()) {
            val teamSnap = firestore.collectionGroup("team")
                .whereEqualTo("email", userEmail)
                .get()
                .await()

            for (teamDoc in teamSnap.documents) {
                if (teamDoc.getBoolean("canReview") != true) continue

                val parentEventRef = teamDoc.reference.parent.parent ?: continue
                if (reviewableEvents.containsKey(parentEventRef.id)) continue

                val eventDoc = parentEventRef.get().await()
                if (eventDoc.exists() && eventDoc.getString("status") == "approved") {
                    reviewableEvents[eventDoc.id] =
                        eventDoc.getString("title")?.takeIf { it.isNotBlank() } ?: eventDoc.id
                }
            }
        }

        if (reviewableEvents.isEmpty()) return emptyList()

        // Query attendance subcollection per authorized event (only status == "needs_review")
        val results = mutableListOf<ReviewRequestItem>()
        for ((eventId, eventTitle) in reviewableEvents) {
            val attSnap = firestore.collection("events")
                .document(eventId)
                .collection("attendance")
                .whereEqualTo("status", "needs_review")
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
                    note = doc.getString("reason") ?: "",
                    submittedAtMillis = submittedAtMillis
                )
            }
        }

        return results.sortedByDescending { it.submittedAtMillis }
    }

    /** Confirm a review request -> status becomes "verified". */
    override suspend fun confirmReview(documentPath: String, reviewerUid: String) {
        firestore.document(documentPath).update(
            mapOf(
                "status" to "verified",
                "reviewedBy" to reviewerUid,
                "reviewedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /** Reject a review request with a mandatory reason -> status becomes "rejected". */
    override suspend fun rejectReview(documentPath: String, reviewerUid: String, reason: String) {
        require(reason.isNotBlank()) { "Rejection reason must not be blank" }
        firestore.document(documentPath).update(
            mapOf(
                "status" to "rejected",
                "reviewedBy" to reviewerUid,
                "reviewedAt" to FieldValue.serverTimestamp(),
                "rejectReason" to reason.trim()
            )
        ).await()
    }
}
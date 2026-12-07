package com.groupb.scpd.data.pass

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.domain.booking.Booking
import kotlinx.coroutines.tasks.await

data class ActivePassBooking(
    val eventId: String,
    val booking: Booking
)

class PassRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    fun currentUid(): String? = auth.currentUser?.uid

    /**
     * Loads the user's upcoming/active confirmed booking (works offline via Firestore cache).
     * Queries by userId only (no composite index required) and filters confirmed status in code.
     */
    suspend fun loadActiveBooking(uid: String, nowMillis: Long = System.currentTimeMillis()): ActivePassBooking? {
        val snapshot = firestore.collectionGroup("bookings")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val items = snapshot.documents.mapNotNull { doc ->
            val status = doc.getString("status") ?: "confirmed"
            if (!status.equals("confirmed", ignoreCase = true)) return@mapNotNull null

            val eventId = doc.reference.parent.parent?.id ?: doc.id
            val booking = Booking(
                userId = doc.getString("userId") ?: uid,
                studentName = doc.getString("studentName") ?: "",
                maskedId = doc.getString("maskedId") ?: "",
                eventTitle = doc.getString("eventTitle") ?: "",
                eventStart = doc.readMillis("eventStart"),
                eventEnd = doc.readMillis("eventEnd"),
                status = status,
                bookedAt = doc.readNullableMillis("bookedAt"),
                cancelledAt = doc.readNullableMillis("cancelledAt"),
                slotHashes = (doc.get("slotHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            )
            ActivePassBooking(eventId = eventId, booking = booking)
        }

        if (items.isEmpty()) return null

        val upcoming = items
            .filter { it.booking.eventEnd == 0L || it.booking.eventEnd >= nowMillis }
            .minByOrNull { it.booking.eventStart }

        return upcoming ?: items.maxByOrNull { it.booking.eventStart }
    }
}

internal fun DocumentSnapshot.readMillis(field: String): Long {
    return readNullableMillis(field) ?: 0L
}

internal fun DocumentSnapshot.readNullableMillis(field: String): Long? {
    return try {
        getTimestamp(field)?.toDate()?.time
    } catch (_: Exception) {
        getLong(field)
    }
}
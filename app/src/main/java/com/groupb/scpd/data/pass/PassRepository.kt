package com.groupb.scpd.data.pass

import com.google.firebase.auth.FirebaseAuth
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
     * Picks the nearest event that has not ended yet, or the most recent confirmed booking.
     */
    suspend fun loadActiveBooking(uid: String, nowMillis: Long = System.currentTimeMillis()): ActivePassBooking? {
        val snapshot = firestore.collectionGroup("bookings")
            .whereEqualTo("userId", uid)
            .whereEqualTo("status", "confirmed")
            .get()
            .await()

        val items = snapshot.documents.mapNotNull { doc ->
            val booking = doc.toObject(Booking::class.java) ?: return@mapNotNull null
            // Parent of events/{eventId}/bookings/{uid} is the event document
            val eventId = doc.reference.parent.parent?.id ?: doc.id
            ActivePassBooking(eventId = eventId, booking = booking)
        }

        if (items.isEmpty()) return null

        // Prefer upcoming or currently running events (eventEnd >= nowMillis), ordered by earliest start
        val upcoming = items
            .filter { it.booking.eventEnd == 0L || it.booking.eventEnd >= nowMillis }
            .minByOrNull { it.booking.eventStart }

        return upcoming ?: items.maxByOrNull { it.booking.eventStart }
    }
}
package com.groupb.scpd.data.pass

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.domain.booking.Booking
import com.groupb.scpd.domain.checkin.CheckInWindow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class ActivePassBooking(
    val eventId: String,
    val booking: Booking
)

/** Loads confirmed bookings for the student pass screen. Interface so PassViewModel can be unit-tested. */
interface PassRepository {
    fun currentUid(): String?

    suspend fun loadActiveBookings(
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ActivePassBooking>

    suspend fun loadActiveBooking(
        uid: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ActivePassBooking? = loadActiveBookings(uid, nowMillis).firstOrNull()

    companion object {
        /**
         * Orders confirmed bookings so a student with back-to-back events is never stuck
         * viewing a closed check-in pass when their next event's check-in window is already open:
         *  1. Check-in window currently open ([T-10m, T+30m)), earliest start first
         *  2. Upcoming (check-in not yet opened, < T-10m), earliest start first
         *  3. Check-in already closed (>= T+30m), most recent start first
         */
        internal fun prioritizeBookings(
            items: List<ActivePassBooking>,
            nowMillis: Long
        ): List<ActivePassBooking> {
            val openNow = mutableListOf<ActivePassBooking>()
            val upcoming = mutableListOf<ActivePassBooking>()
            val closed = mutableListOf<ActivePassBooking>()

            for (item in items) {
                val start = item.booking.eventStart
                when {
                    start > 0L && CheckInWindow.isOpen(start, nowMillis) -> openNow += item
                    start <= 0L || nowMillis < CheckInWindow.opensAtMillis(start) -> upcoming += item
                    else -> closed += item
                }
            }

            return openNow.sortedBy { it.booking.eventStart } +
                upcoming.sortedBy { it.booking.eventStart } +
                closed.sortedByDescending { it.booking.eventStart }
        }
    }
}

class FirestorePassRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : PassRepository {
    override fun currentUid(): String? = auth.currentUser?.uid

    /**
     * Loads all confirmed bookings for the user (works offline via Firestore cache),
     * ordered so events with a currently open check-in window appear first, followed by
     * upcoming events (soonest first), and finally closed/past events (most recent first).
     */
    override suspend fun loadActiveBookings(
        uid: String,
        nowMillis: Long
    ): List<ActivePassBooking> {
        val snapshot = firestore.collectionGroup("bookings")
            .whereEqualTo("userId", uid)
            .get()
            .await()

        val items = snapshot.documents.mapNotNull { doc ->
            val status = doc.getString("status") ?: "confirmed"
            if (!status.equals("confirmed", ignoreCase = true)) return@mapNotNull null

            val eventId = doc.reference.parent.parent?.id ?: doc.id
            val isEventCancelled = try {
                val eventDoc = firestore.collection("events")
                    .document(eventId)
                    .get()
                    .await()
                eventDoc.exists() &&
                    eventDoc.getString("status").equals("cancelled", ignoreCase = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline without a cached event document: keep the pass available for check-in.
                false
            }
            if (isEventCancelled) return@mapNotNull null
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

        return PassRepository.prioritizeBookings(items, nowMillis)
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
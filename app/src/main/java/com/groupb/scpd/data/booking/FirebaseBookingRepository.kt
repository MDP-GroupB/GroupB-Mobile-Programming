package com.groupb.scpd.data.booking

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException

import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.domain.booking.BookedEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import com.groupb.scpd.domain.booking.BookingRules
import com.groupb.scpd.data.pass.SeedStore
import com.groupb.scpd.domain.pass.PassSeedManager
class FirebaseBookingRepository(
    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth =
        FirebaseAuth.getInstance(),
    private val seedStore: SeedStore
) : BookingRepository {

    override fun approvedEvents(): Flow<List<Event>> = callbackFlow {
        val listener = db.collection("events")
            .whereEqualTo("status", "approved")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }

                val events = snapshot?.documents?.mapNotNull { doc ->
                    val start = doc.getTimestamp("startTime")
                        ?.toDate()?.time
                        ?: return@mapNotNull null

                    val end = doc.getTimestamp("endTime")
                        ?.toDate()?.time
                        ?: return@mapNotNull null

                    Event(
                        id = doc.id,
                        clubId = doc.getString("clubId") ?: "",
                        clubName = doc.getString("clubName") ?: "",
                        title = doc.getString("title") ?: "",
                        description = doc.getString("description") ?: "",
                        venue = doc.getString("venue") ?: "",
                        startTimeMillis = start,
                        endTimeMillis = end,
                        capacity = doc.getLong("capacity")?.toInt() ?: 0,
                        bookedCount = doc.getLong("bookedCount")?.toInt() ?: 0,
                        points = doc.getLong("points")?.toInt(),
                        status = doc.getString("status") ?: "",
                        bookingCutoffMillis = doc.getTimestamp("bookingCutoff")
                            ?.toDate()?.time ?: 0L
                    )
                } ?: emptyList()

                trySend(events)
            }

        awaitClose {
            listener.remove()
        }
    }

    override suspend fun myBookings(): List<BookedEvent> {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in first.")

        val schedule = db.collection("bookingSchedules")
            .document(uid)
            .get()
            .await()

        val entries = (schedule.get("confirmedEvents") as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?: emptyList()

        val loaded = mutableListOf<BookedEvent>()

        for (entry in entries) {
            val eventId = entry["eventId"] as? String
                ?: continue

            val eventDoc = db.collection("events")
                .document(eventId)
                .get()
                .await()

            val fallbackStart =
                (entry["startTimeMillis"] as? Number)
                    ?.toLong() ?: 0L

            loaded.add(
                BookedEvent(
                    id = eventId,
                    title = eventDoc.getString("title") ?: eventId,
                    venue = eventDoc.getString("venue")
                        ?: "Unknown venue",
                    startMillis = eventDoc.getTimestamp("startTime")
                        ?.toDate()?.time ?: fallbackStart,
                    // SQA F05: show the event's own status, not a fixed "Confirmed"
                    eventCancelled = eventDoc.getString("status") == "cancelled"
                )
            )
        }

        return loaded.sortedBy { it.startMillis }
    }

    override suspend fun bookEvent(
        eventId: String,
        studentName: String,
        maskedId: String
    ): Result<Unit> {

        val uid = auth.currentUser?.uid
            ?: return Result.failure(
                IllegalStateException("Please sign in first")
            )

        if (eventId.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Invalid event ID")
            )
        }

        return try {

            val eventRef = db.collection("events")
                .document(eventId)

            val bookingRef = eventRef
                .collection("bookings")
                .document(uid)

            val scheduleRef = db
                .collection("bookingSchedules")
                .document(uid)

            val passMaterial =
                PassSeedManager.createSeedAndHashes(
                    eventId = eventId,
                    uid = uid
                )

            // Save the secret seed BEFORE running the Firestore transaction so that if the process
            // dies right after server commit, the student is never locked out of their pass.
            val previousSeed = seedStore.getSeed(uid, eventId)
            seedStore.saveSeed(
                uid = uid,
                eventId = eventId,
                seed = passMaterial.seed
            )

            try {
                db.runTransaction { transaction ->

                    // Read all documents before writing.
                    val eventDoc = transaction.get(eventRef)
                    val bookingDoc = transaction.get(bookingRef)
                    val scheduleDoc = transaction.get(scheduleRef)

                    check(eventDoc.exists()) {
                        "Event not found"
                    }

                    if (bookingDoc.exists()) {
                        check(
                            bookingDoc.getString("status") == "cancelled" &&
                                    bookingDoc.getString("userId") == uid
                        ) {
                            "You have already booked this event"
                        }
                    }

                    check(eventDoc.getString("status") == "approved") {
                        "Event is not available for booking"
                    }

                    val capacity = eventDoc.getLong("capacity")
                        ?: error("Missing event capacity")

                    val bookedCount = eventDoc.getLong("bookedCount")
                        ?: error("Missing booking count")

                    check(
                        capacity > 0 &&
                                bookedCount >= 0 &&
                                bookedCount < capacity
                    ) {
                        "This event is fully booked"
                    }

                    val start = eventDoc.getTimestamp("startTime")
                        ?: error("Missing event start time")

                    val end = eventDoc.getTimestamp("endTime")
                        ?: error("Missing event end time")

                    val now = System.currentTimeMillis()

                    check(
                        BookingRules.isBookingOpen(
                            currentTimeMillis = now,
                            eventStartMillis = start.toDate().time
                        )
                    ) {
                        "Booking has closed"
                    }


                    // Create an empty schedule for first-time users.
                    // Existing users retain their stored schedule.
                    val schedule = if (scheduleDoc.exists()) {
                        scheduleDoc.toObject(
                            BookingSchedule::class.java
                        ) ?: error("Invalid booking schedule data")
                    } else {
                        BookingSchedule(
                            userId = uid,
                            confirmedEvents = emptyList()
                        )
                    }

                    check(schedule.userId == uid) {
                        "Invalid booking schedule owner"
                    }

                    val startMillis = start.toDate().time
                    val endMillis = end.toDate().time

                    check(startMillis < endMillis) {
                        "Invalid event time"
                    }

                    val hasConflict = BookingRules.hasTimeClash(
                        newEvent = Event(
                            startTimeMillis = startMillis,
                            endTimeMillis = endMillis
                        ),
                        bookedEvents = schedule.confirmedEvents.map { booked ->
                            Event(
                                startTimeMillis = booked.startTimeMillis,
                                endTimeMillis = booked.endTimeMillis
                            )
                        }
                    )



                    if (hasConflict) {
                        val conflictingBooking =
                            schedule.confirmedEvents.firstOrNull { booked ->
                                BookingRules.hasTimeClash(
                                    newEvent = Event(
                                        startTimeMillis = startMillis,
                                        endTimeMillis = endMillis
                                    ),
                                    bookedEvents = listOf(
                                        Event(
                                            startTimeMillis = booked.startTimeMillis,
                                            endTimeMillis = booked.endTimeMillis
                                        )
                                    )
                                )
                            }

                        val conflictingTitle = conflictingBooking?.let { booked ->
                            transaction.get(
                                db.collection("events").document(booked.eventId)
                            ).getString("title")
                        }?.takeIf { it.isNotBlank() } ?: "another event"

                        throw IllegalStateException(
                            "This clashes with $conflictingTitle."
                        )
                    }


                    val bookingData = mapOf(
                        "userId" to uid,
                        "studentName" to studentName,
                        "maskedId" to maskedId,
                        "eventTitle" to (
                                eventDoc.getString("title") ?: ""
                                ),
                        "eventStart" to start,
                        "eventEnd" to end,
                        "status" to "confirmed",
                        "bookedAt" to FieldValue.serverTimestamp(),
                        "cancelledAt" to null,
                        "slotHashes" to passMaterial.slotHashes

                    )

                    // Append the event to the student's schedule.
                    val updatedSchedule = schedule.copy(
                        confirmedEvents =
                            schedule.confirmedEvents + ScheduledEvent(
                                eventId = eventId,
                                startTimeMillis = startMillis,
                                endTimeMillis = endMillis
                            )
                    )

                    // Three writes in one atomic transaction.
                    transaction.set(
                        bookingRef,
                        bookingData
                    )

                    transaction.set(
                        scheduleRef,
                        updatedSchedule
                    )

                    transaction.update(
                        eventRef,
                        "bookedCount",
                        bookedCount + 1
                    )
                }.await()
            } catch (txError: Exception) {
                // Roll back the staged seed on definitive rejections (leaving it intact on ambiguous
                // UNAVAILABLE/DEADLINE_EXCEEDED errors where the server might still have committed).
                val isAmbiguousNetworkError = txError is FirebaseFirestoreException &&
                        (txError.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                                txError.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
                if (!isAmbiguousNetworkError) {
                    if (previousSeed != null) {
                        seedStore.saveSeed(uid = uid, eventId = eventId, seed = previousSeed)
                    } else {
                        seedStore.removeSeed(uid = uid, eventId = eventId)
                    }
                }
                throw txError
            }
            Result.success(Unit)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    override suspend fun cancelBooking(
        eventId: String
    ): Result<Unit> {

        val uid = auth.currentUser?.uid
            ?: return Result.failure(
                IllegalStateException("Please sign in first")
            )

        if (eventId.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Invalid event ID")
            )
        }

        return try {
            val eventRef = db.collection("events")
                .document(eventId)

            val bookingRef = eventRef.collection("bookings")
                .document(uid)

            val scheduleRef = db.collection("bookingSchedules")
                .document(uid)

            db.runTransaction { transaction ->

                // Read all documents before writing.
                val eventDoc = transaction.get(eventRef)
                val bookingDoc = transaction.get(bookingRef)
                val scheduleDoc = transaction.get(scheduleRef)

                check(eventDoc.exists()) {
                    "Event not found"
                }

                check(bookingDoc.exists()) {
                    "Booking not found"
                }

                check(bookingDoc.getString("userId") == uid) {
                    "Invalid booking owner"
                }

                check(bookingDoc.getString("status") == "confirmed") {
                    "Booking is not confirmed"
                }

                val eventStart = eventDoc.getTimestamp("startTime")
                    ?: error("Missing event start time")

                check(
                    BookingRules.isBookingOpen(
                        currentTimeMillis = System.currentTimeMillis(),
                        eventStartMillis = eventStart.toDate().time
                    )
                ) {
                    "Cancellation is closed"
                }


                val bookedCount = eventDoc.getLong("bookedCount")
                    ?: error("Missing booked count")

                check(bookedCount > 0) {
                    "Invalid booked count"
                }

                check(scheduleDoc.exists()) {
                    "Booking schedule not found"
                }

                val schedule = scheduleDoc.toObject(
                    BookingSchedule::class.java
                ) ?: error("Invalid booking schedule")

                check(schedule.userId == uid) {
                    "Invalid schedule owner"
                }

                check(schedule.confirmedEvents.any {
                    it.eventId == eventId
                }) {
                    "Booking is missing from schedule"
                }

                val updatedEvents =
                    schedule.confirmedEvents.filterNot {
                        it.eventId == eventId
                    }

                // All three changes are atomic.
                transaction.update(
                    bookingRef,
                    mapOf(
                        "status" to "cancelled",
                        "cancelledAt" to FieldValue.serverTimestamp()
                    )
                )

                transaction.update(
                    scheduleRef,
                    "confirmedEvents",
                    updatedEvents
                )

                transaction.update(
                    eventRef,
                    "bookedCount",
                    bookedCount - 1
                )
            }.await()

            seedStore.removeSeed(uid = uid, eventId = eventId)
            Result.success(Unit)

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
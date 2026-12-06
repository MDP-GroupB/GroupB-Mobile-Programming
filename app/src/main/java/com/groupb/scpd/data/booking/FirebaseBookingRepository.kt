package com.groupb.scpd.data.booking

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class FirebaseBookingRepository(
    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth =
        FirebaseAuth.getInstance()
) : BookingRepository {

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

                val cutoff = eventDoc.getTimestamp("bookingCutoff")
                    ?: error("Missing booking cutoff")

                val now = System.currentTimeMillis()

                check(now < cutoff.toDate().time) {
                    "Booking has closed"
                }

                val start = eventDoc.getTimestamp("startTime")
                    ?: error("Missing event start time")

                val end = eventDoc.getTimestamp("endTime")
                    ?: error("Missing event end time")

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

                val hasConflict =
                    schedule.confirmedEvents.any { booked ->
                        startMillis < booked.endTimeMillis &&
                                booked.startTimeMillis < endMillis
                    }

                check(!hasConflict) {
                    "You already have a booking at this time"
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
                    "slotHashes" to emptyList<String>()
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

            Result.success(Unit)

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

                val checkinOpensMillis =
                    eventDoc.getTimestamp("checkinOpens")
                        ?.toDate()?.time
                        ?: (eventStart.toDate().time - 10 * 60 * 1000L)

                check(System.currentTimeMillis() < checkinOpensMillis) {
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

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

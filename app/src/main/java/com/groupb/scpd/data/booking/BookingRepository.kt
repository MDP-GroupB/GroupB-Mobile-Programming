package com.groupb.scpd.data.booking

import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.domain.booking.BookedEvent
import kotlinx.coroutines.flow.Flow

interface BookingRepository {

    // Real-time approved events.
    fun approvedEvents(): Flow<List<Event>>

    // Current student's confirmed bookings.
    suspend fun myBookings(): List<BookedEvent>

    suspend fun bookEvent(
        eventId: String,
        studentName: String,
        maskedId: String
    ): Result<Unit>

    suspend fun cancelBooking(
        eventId: String
    ): Result<Unit>
}

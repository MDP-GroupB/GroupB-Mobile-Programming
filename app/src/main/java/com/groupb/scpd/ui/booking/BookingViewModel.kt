package com.groupb.scpd.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.booking.BookingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookingUiState(
    val isBooking: Boolean = false,
    val bookingMessage: String? = null,
    val bookedEventIds: Set<String> = emptySet()   // events this student has a place on
)

class BookingViewModel(
    private val repository: BookingRepository
) : ViewModel() {

    private val _state = MutableStateFlow(BookingUiState())
    val state: StateFlow<BookingUiState> = _state.asStateFlow()

    fun clearMessage() {
        _state.value = _state.value.copy(
            bookingMessage = null
        )
    }

    /** Reloads the student's bookings so Event details can show "Booked" (also after a cancel in My bookings). */
    fun refreshBooked() {
        viewModelScope.launch {
            try {
                val ids = repository.myBookings()
                    .filterNot { it.eventCancelled }
                    .map { it.id }
                    .toSet()
                _state.update { current ->
                    val bookingRemoved = (current.bookedEventIds - ids).isNotEmpty()
                    current.copy(
                        bookedEventIds = ids,
                        bookingMessage = if (bookingRemoved && current.bookingMessage == MSG_BOOKING_CONFIRMED) {
                            null
                        } else {
                            current.bookingMessage
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep what we know; the server still blocks a second booking.
            }
        }
    }

    fun bookEvent(
        eventId: String,
        studentName: String,
        maskedId: String
    ) {
        if (_state.value.isBooking) return

        viewModelScope.launch {
            _state.value = _state.value.copy(isBooking = true, bookingMessage = null)

            try {
                val result = repository.bookEvent(
                    eventId = eventId,
                    studentName = studentName,
                    maskedId = maskedId
                )

                val message = if (result.isSuccess) {
                    MSG_BOOKING_CONFIRMED
                } else {
                    val error = result.exceptionOrNull()
                        ?.message.orEmpty()

                    when {
                        error.contains("fully booked", true) ->
                            "Event full"

                        error.contains("closed", true) ->
                            "Booking closed."

                        error.contains("already booked", true) ->
                            "You have already booked this event."

                        error.startsWith("This clashes with ") ->
                            error

                        error.contains("clash", true) ||
                                error.contains("at this time", true) ->
                            "This clashes with another event."

                        else ->
                            "Can't complete booking. Please try again."
                    }
                }

                val nowBooked = result.isSuccess ||
                        result.exceptionOrNull()?.message.orEmpty().contains("already booked", true)

                _state.value = _state.value.copy(
                    bookingMessage = message,
                    bookedEventIds = if (nowBooked) _state.value.bookedEventIds + eventId
                                     else _state.value.bookedEventIds
                )

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    bookingMessage =
                        "Can't complete booking. Please try again."
                )
            } finally {
                _state.value = _state.value.copy(
                    isBooking = false
                )
            }
        }
    }

    companion object {
        const val MSG_BOOKING_CONFIRMED = "Booking confirmed."
    }
}
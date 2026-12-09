package com.groupb.scpd.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.booking.BookingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class BookingUiState(
    val isBooking: Boolean = false,
    val bookingMessage: String? = null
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

    fun bookEvent(
        eventId: String,
        studentName: String,
        maskedId: String
    ) {
        if (_state.value.isBooking) return

        viewModelScope.launch {
            _state.value = BookingUiState(isBooking = true)

            try {
                val result = repository.bookEvent(
                    eventId = eventId,
                    studentName = studentName,
                    maskedId = maskedId
                )

                val message = if (result.isSuccess) {
                    "Booking confirmed."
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

                _state.value = _state.value.copy(
                    bookingMessage = message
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
}
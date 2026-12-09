package com.groupb.scpd.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.domain.booking.BookedEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class MyBookingsUiState(
    val bookings: List<BookedEvent> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val cancellingId: String? = null,
    val cancellationMessage: String? = null
)

class MyBookingsViewModel(
    private val repository: BookingRepository
) : ViewModel() {

    private val _state = MutableStateFlow(MyBookingsUiState())
    val state: StateFlow<MyBookingsUiState> = _state.asStateFlow()

    init {
        loadBookings()
    }

    fun loadBookings() {
        viewModelScope.launch {
            _state.value = _state.value.copy(
                isLoading = true,
                errorMessage = null
            )

            try {
                val bookings = repository.myBookings()

                _state.value = _state.value.copy(
                    bookings = bookings,
                    isLoading = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage =
                        "Can't load bookings. Please try again."
                )
            }
        }
    }

    fun cancelBooking(eventId: String) {
        if (_state.value.cancellingId != null) return

        viewModelScope.launch {
            _state.value = _state.value.copy(
                cancellingId = eventId,
                cancellationMessage = null
            )

            try {
                val result = repository.cancelBooking(eventId)

                result.fold(
                    onSuccess = {
                        _state.value = _state.value.copy(
                            bookings = _state.value.bookings
                                .filterNot { it.id == eventId },
                            cancellationMessage =
                                "Booking cancelled."
                        )
                    },
                    onFailure = { error ->
                        val message =
                            if (error.message?.contains(
                                    "closed",
                                    ignoreCase = true
                                ) == true
                            ) {
                                "Cancellation has closed."
                            } else {
                                "Can't cancel booking. Please try again."
                            }

                        _state.value = _state.value.copy(
                            cancellationMessage = message
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    cancellationMessage =
                        "Can't cancel booking. Please try again."
                )
            } finally {
                _state.value = _state.value.copy(
                    cancellingId = null
                )
            }
        }
    }
}



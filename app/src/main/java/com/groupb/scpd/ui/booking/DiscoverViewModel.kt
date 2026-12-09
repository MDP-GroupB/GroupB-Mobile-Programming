package com.groupb.scpd.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.domain.booking.Event
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class DiscoverUiState(
    val events: List<Event> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)

class DiscoverViewModel(
    private val repository: BookingRepository
) : ViewModel() {

    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.approvedEvents().collect { events ->
                    _state.value = DiscoverUiState(
                        events = events,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = DiscoverUiState(
                    isLoading = false,
                    errorMessage = "Can't load events. Please try again."
                )
            }
        }
    }
}



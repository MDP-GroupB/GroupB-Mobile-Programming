package com.groupb.scpd.ui.booking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.domain.booking.Event
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val events: List<Event> = emptyList(),
    val searchQuery: String = "",
    val selectedClub: String = ALL_CLUBS,
    val isLoading: Boolean = true,
    val errorMessage: String? = null
) {
    val clubs: List<String>
        get() = listOf(ALL_CLUBS) + events.map { it.clubName }.filter { it.isNotBlank() }.distinct().sorted()

    val filteredEvents: List<Event>
        get() = events.filter { event ->
            val matchesSearch = searchQuery.isBlank() ||
                event.title.contains(searchQuery, ignoreCase = true) ||
                event.clubName.contains(searchQuery, ignoreCase = true)
            val matchesClub = selectedClub == ALL_CLUBS || event.clubName == selectedClub
            matchesSearch && matchesClub
        }.sortedBy { it.startTimeMillis }   // S2: soonest first

    /** True when a search or club filter is on, so the empty state can offer "Clear filters". */
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() || selectedClub != ALL_CLUBS

    companion object {
        const val ALL_CLUBS = "All clubs"
    }
}

class DiscoverViewModel(
    private val repository: BookingRepository
) : ViewModel() {

    private val _state = MutableStateFlow(DiscoverUiState())
    val state: StateFlow<DiscoverUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.approvedEvents().collect { events ->
                    _state.update { current ->
                        val validClubs = events.map { it.clubName }.toSet()
                        val preservedClub = if (current.selectedClub == DiscoverUiState.ALL_CLUBS || current.selectedClub in validClubs) {
                            current.selectedClub
                        } else {
                            DiscoverUiState.ALL_CLUBS
                        }
                        current.copy(
                            events = events,
                            selectedClub = preservedClub,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Can't load events. Please try again."
                    )
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun onClubSelected(club: String) {
        _state.update { it.copy(selectedClub = club) }
    }

    fun clearFilters() {
        _state.update { it.copy(searchQuery = "", selectedClub = DiscoverUiState.ALL_CLUBS) }
    }
}

package com.groupb.scpd.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.RosterSyncRules
import com.groupb.scpd.domain.checkin.ScannerEventPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class PrepareScannerUiState(
    val eventIdInput: String = "",
    val foundEvent: ScannerEventPreview? = null,
    val confirmedEventId: String? = null,
    val cachedEventTitle: String? = null,
    val cachedCount: Int = 0,
    val lastUpdatedAtMillis: Long? = null,
    val isOutdated: Boolean = false,
    val postCutoffSyncScheduled: Boolean = false,
    val isSearching: Boolean = false,
    val isDownloading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val isConfirmed: Boolean
        get() = confirmedEventId != null && confirmedEventId == eventIdInput.trim()

    /** True when this phone already has a downloaded roster for the typed Event ID (works offline). */
    val hasSavedRoster: Boolean
        get() = eventIdInput.isNotBlank() && cachedCount > 0
}

class PrepareScannerViewModel(
    private val repository: ScannerRepository,
    private val schedulePostCutoffSync: (String, Long) -> Unit = { _, _ -> },
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrepareScannerUiState())
    val uiState: StateFlow<PrepareScannerUiState> = _uiState.asStateFlow()

    private var observeCountJob: Job? = null

    fun onEventIdChanged(newEventId: String) {
        observeCountJob?.cancel()
        _uiState.update {
            it.copy(
                eventIdInput = newEventId,
                foundEvent = null,
                confirmedEventId = null,
                cachedEventTitle = null,
                cachedCount = 0,
                lastUpdatedAtMillis = null,
                isOutdated = false,
                statusMessage = null,
                errorMessage = null,
                postCutoffSyncScheduled = false
            )
        }

        val trimmed = newEventId.trim()
        if (trimmed.isEmpty()) return

        observeCountJob = viewModelScope.launch {
            repository.observeCachedBookingCount(trimmed).collect { count ->
                val cachedEvent = repository.getCachedEvent(trimmed)
                val updatedAt = cachedEvent?.updatedAtMillis?.takeIf { it > 0L }
                val outdated = RosterSyncRules.isRosterOutdated(cachedEvent)
                _uiState.update {
                    it.copy(
                        cachedEventTitle = cachedEvent?.title?.takeIf { title -> title.isNotBlank() },
                        cachedCount = count,
                        lastUpdatedAtMillis = updatedAt,
                        isOutdated = outdated
                    )
                }
            }
        }
    }

    /** Looks up event details so the committee member can confirm before downloading. */
    fun findEvent() {
        val eventId = _uiState.value.eventIdInput.trim()
        if (eventId.isEmpty()) {
            _uiState.update { it.copy(errorMessage = MSG_EMPTY_EVENT_ID) }
            return
        }
        if (_uiState.value.isSearching || _uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearching = true,
                    foundEvent = null,
                    confirmedEventId = null,
                    statusMessage = null,
                    errorMessage = null,
                    postCutoffSyncScheduled = false
                )
            }
            try {
                val preview = repository.lookupEvent(eventId)
                if (preview == null) {
                    _uiState.update {
                        it.copy(isSearching = false, errorMessage = MSG_EVENT_NOT_FOUND)
                    }
                } else {
                    _uiState.update {
                        it.copy(isSearching = false, foundEvent = preview)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                _uiState.update { it.copy(isSearching = false, errorMessage = MSG_PERMISSION_DENIED) }
            } catch (_: IOException) {
                _uiState.update { it.copy(isSearching = false, errorMessage = MSG_OFFLINE) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isSearching = false, errorMessage = MSG_LOOKUP_ERROR) }
            }
        }
    }

    /** Called when the committee member taps the event confirmation card. */
    fun confirmAndDownloadRoster() {
        val preview = _uiState.value.foundEvent ?: return
        downloadRoster(preview.eventId)
    }

    /** Refreshes a roster that is already confirmed or already cached on this phone. */
    fun refreshCachedRoster() {
        val state = _uiState.value
        val eventId = state.foundEvent?.eventId
            ?: state.eventIdInput.trim().takeIf { it.isNotEmpty() && state.hasSavedRoster }
            ?: return
        downloadRoster(eventId)
    }

    private fun downloadRoster(eventId: String) {
        if (_uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isDownloading = true, statusMessage = null, errorMessage = null)
            }
            try {
                val count = repository.downloadAndCacheBookings(eventId)
                val cachedEvent = repository.getCachedEvent(eventId)
                val updatedAt = cachedEvent?.updatedAtMillis?.takeIf { it > 0L }
                val outdated = RosterSyncRules.isRosterOutdated(cachedEvent)

                val scheduled = if (cachedEvent != null && cachedEvent.startTimeMillis > 0L) {
                    schedulePostCutoffSync(eventId, cachedEvent.startTimeMillis)
                    RosterSyncRules.postCutoffSyncDelayMillis(
                        cachedEvent.startTimeMillis,
                        clockMillis()
                    ) != null
                } else {
                    false
                }

                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        confirmedEventId = eventId,
                        cachedEventTitle = cachedEvent?.title?.takeIf { title -> title.isNotBlank() }
                            ?: it.foundEvent?.title,
                        cachedCount = count,
                        lastUpdatedAtMillis = updatedAt,
                        isOutdated = outdated,
                        postCutoffSyncScheduled = scheduled,
                        statusMessage = "Ready for offline scanning: $count confirmed booking(s) cached."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                _uiState.update { it.copy(isDownloading = false, errorMessage = MSG_PERMISSION_DENIED) }
            } catch (_: IOException) {
                _uiState.update { it.copy(isDownloading = false, errorMessage = MSG_OFFLINE) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isDownloading = false, errorMessage = MSG_GENERIC_ERROR) }
            }
        }
    }

    companion object {
        const val MSG_EMPTY_EVENT_ID = "Please enter an Event ID first."
        const val MSG_EVENT_NOT_FOUND = "No event found with this ID. Check the code and try again."
        const val MSG_PERMISSION_DENIED = "You're not on this event's team."
        const val MSG_OFFLINE = "No internet connection."
        const val MSG_LOOKUP_ERROR = "Could not look up this event. Please try again."
        const val MSG_GENERIC_ERROR = "Could not download bookings. Please try again."

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                PrepareScannerViewModel(
                    repository = app.container.scannerRepository,
                    schedulePostCutoffSync = app.container.schedulePostCutoffSync
                )
            }
        }
    }
}
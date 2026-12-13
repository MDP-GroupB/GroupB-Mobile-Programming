package com.groupb.scpd.ui.pass

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.pass.ActivePassBooking
import com.groupb.scpd.data.pass.PassRepository
import com.groupb.scpd.data.pass.PassSeedStore
import com.groupb.scpd.domain.pass.CodeGenerator
import com.groupb.scpd.domain.pass.PassSeedManager
import com.groupb.scpd.domain.pass.PassWindowState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Everything the My Pass screen shows. */
sealed interface PassUiState {
    data object Loading : PassUiState
    data object NoBooking : PassUiState
    data class Loaded(
        val uid: String,
        val bookings: List<ActivePassBooking>,
        val selectedEventId: String,
        val seedAvailable: Boolean,
        val windowState: PassWindowState?,
        val currentPayload: String = "",
    ) : PassUiState {
        val selectedBooking: ActivePassBooking
            get() = bookings.firstOrNull { it.eventId == selectedEventId } ?: bookings.first()
    }
}

/**
 * Loads the student's confirmed bookings, resolves the device-local secret seed,
 * gates QR generation on the check-in window, and rotates the 20-second pass token.
 */
class PassViewModel(
    private val repository: PassRepository,
    private val seedStore: PassSeedStore,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val autoTick: Boolean = true,
) : ViewModel() {

    private val _state = MutableStateFlow<PassUiState>(PassUiState.Loading)
    val state: StateFlow<PassUiState> = _state.asStateFlow()

    private var loadedUidOverride: String? = null
    private var hasLoaded = false
    private var currentSeed: String? = null
    private var tickerJob: Job? = null

    fun start(uidOverride: String? = null) {
        if (hasLoaded && loadedUidOverride == uidOverride) return
        loadedUidOverride = uidOverride
        hasLoaded = true
        load(uidOverride)
    }

    fun load(uidOverride: String? = loadedUidOverride) {
        tickerJob?.cancel()
        currentSeed = null
        _state.value = PassUiState.Loading

        viewModelScope.launch {
            val uid = uidOverride ?: repository.currentUid()
            if (uid.isNullOrBlank()) {
                _state.value = PassUiState.NoBooking
                return@launch
            }

            try {
                val bookings = repository.loadActiveBookings(uid, clockMillis())
                if (bookings.isEmpty()) {
                    _state.value = PassUiState.NoBooking
                } else {
                    applySelection(uid = uid, bookings = bookings, eventId = bookings.first().eventId)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = PassUiState.NoBooking
            }
        }
    }

    fun selectEvent(eventId: String) {
        val loaded = _state.value as? PassUiState.Loaded ?: return
        if (loaded.selectedEventId == eventId) return
        if (loaded.bookings.none { it.eventId == eventId }) return
        applySelection(uid = loaded.uid, bookings = loaded.bookings, eventId = eventId)
    }

    /** Recomputes window state and rotating payload for the current clock time. */
    fun refreshTick() {
        val loaded = _state.value as? PassUiState.Loaded ?: return
        val seed = currentSeed ?: return
        val selected = loaded.selectedBooking
        val now = clockMillis()
        val windowState = PassSeedManager.windowState(now, selected.booking.eventStart)
        val payload = if (windowState is PassWindowState.Open) {
            CodeGenerator.buildQrPayload(
                secretSeed = seed,
                eventId = selected.eventId,
                uid = loaded.uid,
                slot = windowState.slot,
            )
        } else {
            ""
        }
        _state.value = loaded.copy(
            windowState = windowState,
            currentPayload = payload,
        )
    }

    private fun applySelection(uid: String, bookings: List<ActivePassBooking>, eventId: String) {
        tickerJob?.cancel()
        val selected = bookings.firstOrNull { it.eventId == eventId } ?: bookings.first()
        val seed = seedStore.getSeed(uid, selected.eventId)
        currentSeed = seed

        if (seed == null) {
            _state.value = PassUiState.Loaded(
                uid = uid,
                bookings = bookings,
                selectedEventId = selected.eventId,
                seedAvailable = false,
                windowState = null,
                currentPayload = "",
            )
            return
        }

        val now = clockMillis()
        val windowState = PassSeedManager.windowState(now, selected.booking.eventStart)
        val payload = if (windowState is PassWindowState.Open) {
            CodeGenerator.buildQrPayload(
                secretSeed = seed,
                eventId = selected.eventId,
                uid = uid,
                slot = windowState.slot,
            )
        } else {
            ""
        }

        _state.value = PassUiState.Loaded(
            uid = uid,
            bookings = bookings,
            selectedEventId = selected.eventId,
            seedAvailable = true,
            windowState = windowState,
            currentPayload = payload,
        )

        if (autoTick) {
            startTicker()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                val millisUntilNextSecond = 1000L - (clockMillis() % 1000L)
                delay(millisUntilNextSecond.coerceIn(50L, 1000L))
                refreshTick()
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                PassViewModel(
                    repository = app.container.passRepository,
                    seedStore = app.container.seedStore,
                )
            }
        }
    }
}

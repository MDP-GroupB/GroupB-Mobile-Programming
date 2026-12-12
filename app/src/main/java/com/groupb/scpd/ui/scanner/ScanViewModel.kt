package com.groupb.scpd.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.domain.checkin.RosterSyncRules
import com.groupb.scpd.domain.checkin.ScanCodeChecker
import com.groupb.scpd.domain.checkin.ScanResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class ScanUiState(
    val eventId: String = "",
    val eventTitle: String = "",
    val lastUpdatedAtMillis: Long? = null,
    val isRosterOutdated: Boolean = false,
    val isRefreshingRoster: Boolean = false,
    val rosterStatusMessage: String? = null,
    val pastedCodeInput: String = "",
    val isVerifying: Boolean = false,
    val lastResult: ScanResult? = null,
    val errorMessage: String? = null,
    val recentScans: List<PendingAttendance> = emptyList()
)

class ScanViewModel(
    private val eventId: String,
    private val repository: ScannerRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val enqueueUpload: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState(eventId = eventId))
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var lastCameraPayload: String? = null
    private var lastCameraHandledAtMillis: Long = 0L

    init {
        viewModelScope.launch {
            loadCachedEventMeta()
        }
        viewModelScope.launch {
            repository.observePendingAttendance(eventId).collect { records ->
                _uiState.update { it.copy(recentScans = records) }
            }
        }
    }

    private suspend fun loadCachedEventMeta() {
        val cachedEvent = repository.getCachedEvent(eventId)
        val updatedAt = cachedEvent?.updatedAtMillis?.takeIf { it > 0L }
        val outdated = RosterSyncRules.isRosterOutdated(cachedEvent)
        _uiState.update {
            it.copy(
                eventTitle = cachedEvent?.title ?: eventId,
                lastUpdatedAtMillis = updatedAt,
                isRosterOutdated = outdated
            )
        }
    }

    fun onCodeInputChanged(newInput: String) {
        _uiState.update {
            it.copy(pastedCodeInput = newInput, errorMessage = null)
        }
    }

    fun syncNow() {
        enqueueUpload()
    }

    fun refreshRoster() {
        if (_uiState.value.isRefreshingRoster) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshingRoster = true,
                    rosterStatusMessage = null,
                    errorMessage = null
                )
            }
            try {
                val count = repository.downloadAndCacheBookings(eventId)
                loadCachedEventMeta()
                _uiState.update {
                    it.copy(
                        isRefreshingRoster = false,
                        rosterStatusMessage = "Roster refreshed ($count confirmed booking(s)).",
                        lastResult = if (it.lastResult is ScanResult.NotFound) null else it.lastResult
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                _uiState.update {
                    it.copy(isRefreshingRoster = false, errorMessage = MSG_PERMISSION_DENIED)
                }
            } catch (_: IOException) {
                _uiState.update {
                    it.copy(isRefreshingRoster = false, errorMessage = MSG_OFFLINE)
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isRefreshingRoster = false, errorMessage = MSG_REFRESH_ERROR)
                }
            }
        }
    }

    fun verifyPastedCode() {
        val rawCode = _uiState.value.pastedCodeInput.trim()
        if (rawCode.isEmpty()) {
            _uiState.update { it.copy(errorMessage = MSG_EMPTY_CODE) }
            return
        }
        verifyRawPayload(rawCode = rawCode, clearPastedInputOnValid = true)
    }

    /**
     * Entry point for live CameraX + ML Kit QR frames.
     * Ignores empty frames, overlapping frames while verifying, and repeated reads
     * of the same QR code within [CAMERA_DEBOUNCE_MS].
     */
    fun onQrScanned(rawCode: String) {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty() || _uiState.value.isVerifying) return

        val now = clockMillis()
        if (trimmed == lastCameraPayload && (now - lastCameraHandledAtMillis) < CAMERA_DEBOUNCE_MS) {
            return
        }
        lastCameraPayload = trimmed
        lastCameraHandledAtMillis = now

        verifyRawPayload(rawCode = trimmed, clearPastedInputOnValid = false)
    }

    private fun verifyRawPayload(rawCode: String, clearPastedInputOnValid: Boolean) {
        if (_uiState.value.isVerifying) return

        _uiState.update {
            it.copy(isVerifying = true, errorMessage = null, rosterStatusMessage = null)
        }

        viewModelScope.launch {
            try {
                val cachedEvent = repository.getCachedEvent(eventId)
                if (cachedEvent == null || cachedEvent.startTimeMillis == 0L) {
                    _uiState.update {
                        it.copy(isVerifying = false, errorMessage = MSG_EVENT_NOT_PREPARED)
                    }
                    return@launch
                }

                val bookingsMap = repository.getCachedBookings(eventId)
                    .associateBy { it.userId }
                val alreadyScanned = repository.getRecordedUserIds(eventId)
                val nowMillis = clockMillis()

                val result = ScanCodeChecker.verifyScan(
                    rawQrString = rawCode,
                    activeEventId = eventId,
                    eventStartMillis = cachedEvent.startTimeMillis,
                    scanTimeMillis = nowMillis,
                    bookingsByUserId = bookingsMap,
                    alreadyScannedUserIds = alreadyScanned
                )

                val finalResult = if (result is ScanResult.Valid) {
                    val inserted = repository.savePendingAttendance(
                        PendingAttendance(
                            eventId = eventId,
                            userId = result.userId,
                            studentName = result.studentName,
                            maskedId = result.maskedId,
                            method = "qr",
                            slot = result.slot,
                            code = result.code,
                            scannedAtMillis = nowMillis,
                            scannedByUid = repository.currentScannerUid(),
                            points = cachedEvent.points,
                            eventStartMillis = cachedEvent.startTimeMillis,
                            eventEndMillis = cachedEvent.endTimeMillis,
                            syncState = "PENDING"
                        )
                    )
                    if (inserted) {
                        enqueueUpload()
                        result
                    } else {
                        ScanResult.AlreadyRecorded(result.studentName, result.maskedId)
                    }
                } else {
                    result
                }

                _uiState.update {
                    it.copy(
                        isVerifying = false,
                        lastResult = finalResult,
                        pastedCodeInput = if (clearPastedInputOnValid && finalResult is ScanResult.Valid) {
                            ""
                        } else {
                            it.pastedCodeInput
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isVerifying = false, errorMessage = MSG_SCAN_ERROR)
                }
            }
        }
    }

    companion object {
        const val CAMERA_DEBOUNCE_MS = 3_000L
        const val MSG_EMPTY_CODE = "Please paste a student pass code first."
        const val MSG_EVENT_NOT_PREPARED = "Event details are missing. Go back and download the roster again."
        const val MSG_SCAN_ERROR = "Could not verify code. Please try again."
        const val MSG_PERMISSION_DENIED = "You're not on this event's team."
        const val MSG_OFFLINE = "No internet connection. Using offline roster."
        const val MSG_REFRESH_ERROR = "Could not refresh roster. Please try again."

        fun provideFactory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ScanViewModel(
                    eventId = eventId,
                    repository = app.container.scannerRepository,
                    enqueueUpload = app.container.enqueueAttendanceUpload
                )
            }
        }
    }
}
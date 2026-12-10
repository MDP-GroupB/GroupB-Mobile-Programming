package com.groupb.scpd.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.ManualAttendanceProblem
import com.groupb.scpd.domain.checkin.ManualAttendanceRules
import com.groupb.scpd.domain.checkin.PendingAttendance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ManualAttendanceUiState(
    val eventId: String = "",
    val eventTitle: String = "",
    val isLoading: Boolean = true,
    val roster: List<CachedBookingForCheck> = emptyList(),
    val alreadyRecordedUserIds: Set<String> = emptySet(),
    val searchQuery: String = "",
    val selectedStudent: CachedBookingForCheck? = null,
    val reason: String = "",
    val idCheckMethod: String = ManualAttendanceRules.PRESET_ID_CHECK_METHODS.first(),
    val isSubmitting: Boolean = false,
    val submittedMessage: String? = null,
    val errorMessage: String? = null
) {
    val filteredRoster: List<CachedBookingForCheck>
        get() = ManualAttendanceRules.filterRoster(roster, searchQuery)
}

class ManualAttendanceViewModel(
    private val eventId: String,
    private val repository: ScannerRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val enqueueUpload: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(ManualAttendanceUiState(eventId = eventId))
    val uiState: StateFlow<ManualAttendanceUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val cachedEvent = repository.getCachedEvent(eventId)
                val bookings = repository.getCachedBookings(eventId)
                val recorded = repository.getRecordedUserIds(eventId)
                _uiState.update {
                    it.copy(
                        eventTitle = cachedEvent?.title ?: eventId,
                        roster = bookings,
                        alreadyRecordedUserIds = recorded,
                        isLoading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = MSG_LOAD_ERROR)
                }
            }
        }

        viewModelScope.launch {
            repository.observePendingAttendance(eventId).collect { records ->
                val recordedIds = records.map { it.userId }.toSet()
                _uiState.update { it.copy(alreadyRecordedUserIds = recordedIds) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(searchQuery = query, errorMessage = null, submittedMessage = null)
        }
    }

    fun onSelectStudent(student: CachedBookingForCheck) {
        _uiState.update {
            it.copy(
                selectedStudent = student,
                errorMessage = null,
                submittedMessage = null
            )
        }
    }

    fun onClearSelection() {
        _uiState.update {
            it.copy(selectedStudent = null, errorMessage = null)
        }
    }

    fun onReasonChanged(reason: String) {
        _uiState.update {
            it.copy(reason = reason, errorMessage = null, submittedMessage = null)
        }
    }

    fun onIdCheckMethodChanged(method: String) {
        _uiState.update {
            it.copy(idCheckMethod = method, errorMessage = null, submittedMessage = null)
        }
    }

    fun submitManualRequest() {
        val current = _uiState.value
        if (current.isSubmitting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(isSubmitting = true, errorMessage = null, submittedMessage = null)
            }
            try {
                val cachedEvent = repository.getCachedEvent(eventId)
                if (cachedEvent == null || cachedEvent.startTimeMillis == 0L) {
                    _uiState.update {
                        it.copy(isSubmitting = false, errorMessage = MSG_EVENT_NOT_PREPARED)
                    }
                    return@launch
                }

                val recordedIds = repository.getRecordedUserIds(eventId)
                val nowMillis = clockMillis()
                val problem = ManualAttendanceRules.validate(
                    selectedUserId = current.selectedStudent?.userId,
                    alreadyRecordedUserIds = recordedIds,
                    reason = current.reason,
                    idCheckMethod = current.idCheckMethod,
                    eventStartMillis = cachedEvent.startTimeMillis,
                    nowMillis = nowMillis
                )
                if (problem != null) {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            alreadyRecordedUserIds = recordedIds,
                            errorMessage = problem.message
                        )
                    }
                    return@launch
                }

                val student = current.selectedStudent!!
                val inserted = repository.savePendingAttendance(
                    PendingAttendance(
                        eventId = eventId,
                        userId = student.userId,
                        studentName = student.studentName,
                        maskedId = student.maskedId,
                        method = "manual",
                        slot = null,
                        code = null,
                        reason = current.reason.trim(),
                        idCheckMethod = current.idCheckMethod.trim(),
                        scannedAtMillis = nowMillis,
                        scannedByUid = repository.currentScannerUid(),
                        points = cachedEvent.points,
                        eventEndMillis = cachedEvent.endTimeMillis,
                        syncState = "PENDING"
                    )
                )

                if (inserted) {
                    enqueueUpload()
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            selectedStudent = null,
                            reason = "",
                            idCheckMethod = ManualAttendanceRules.PRESET_ID_CHECK_METHODS.first(),
                            alreadyRecordedUserIds = recordedIds + student.userId,
                            submittedMessage = "Manual review requested for ${student.studentName} (${student.maskedId})."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            alreadyRecordedUserIds = recordedIds + student.userId,
                            errorMessage = ManualAttendanceProblem.ALREADY_RECORDED.message
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(isSubmitting = false, errorMessage = MSG_SUBMIT_ERROR)
                }
            }
        }
    }

    companion object {
        const val MSG_LOAD_ERROR = "Could not load offline roster. Please try again."
        const val MSG_EVENT_NOT_PREPARED = "Event details are missing. Go back and download the roster again."
        const val MSG_SUBMIT_ERROR = "Could not save manual request. Please try again."

        fun provideFactory(eventId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ManualAttendanceViewModel(
                    eventId = eventId,
                    repository = app.container.scannerRepository,
                    enqueueUpload = app.container.enqueueAttendanceUpload
                )
            }
        }
    }
}
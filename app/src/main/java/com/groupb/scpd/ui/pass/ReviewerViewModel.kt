package com.groupb.scpd.ui.pass

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import com.groupb.scpd.data.pass.ReviewRequestItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Attendance Reviewer queue screen shows. */
data class ReviewerUiState(
    val isLoading: Boolean = true,
    val statusMessage: String? = null,
    val requests: List<ReviewRequestItem> = emptyList(),
    val processingPaths: Set<String> = emptySet(),
)

/**
 * Loads pending attendance review requests for events the signed-in user may review,
 * and handles confirm/reject actions with in-flight double-tap protection.
 */
class ReviewerViewModel(
    private val repository: AttendanceAndPointsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewerUiState())
    val state: StateFlow<ReviewerUiState> = _state.asStateFlow()

    private var hasLoaded = false

    fun start() {
        if (hasLoaded) return
        hasLoaded = true
        refresh()
    }

    fun refresh(clearStatusMessage: Boolean = true) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    statusMessage = if (clearStatusMessage) null else it.statusMessage,
                )
            }
            val reviewerUid = repository.currentUid()
            if (reviewerUid.isNullOrBlank()) {
                _state.update { it.copy(isLoading = false, statusMessage = MSG_SIGN_IN_FIRST) }
                return@launch
            }
            try {
                val items = repository.loadPendingReviews(reviewerUid)
                _state.update { it.copy(isLoading = false, requests = items) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(isLoading = false, statusMessage = MSG_LOAD_FAILED) }
            }
        }
    }

    fun confirm(item: ReviewRequestItem) {
        val reviewerUid = repository.currentUid()
        if (reviewerUid.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = MSG_SIGN_IN_FIRST) }
            return
        }
        if (item.documentPath in _state.value.processingPaths) return

        _state.update { it.copy(processingPaths = it.processingPaths + item.documentPath) }
        viewModelScope.launch {
            try {
                repository.confirmReview(item.documentPath, reviewerUid)
                val updatedRequests = runCatching { repository.loadPendingReviews(reviewerUid) }
                    .getOrElse { _state.value.requests.filterNot { req -> req.documentPath == item.documentPath } }
                _state.update {
                    it.copy(
                        requests = updatedRequests,
                        statusMessage = "Confirmed ${item.studentName}",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(statusMessage = MSG_SAVE_FAILED) }
            } finally {
                _state.update { it.copy(processingPaths = it.processingPaths - item.documentPath) }
            }
        }
    }

    fun reject(item: ReviewRequestItem, reason: String) {
        val trimmedReason = reason.trim()
        if (trimmedReason.isEmpty()) return

        val reviewerUid = repository.currentUid()
        if (reviewerUid.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = MSG_SIGN_IN_FIRST) }
            return
        }
        if (item.documentPath in _state.value.processingPaths) return

        _state.update { it.copy(processingPaths = it.processingPaths + item.documentPath) }
        viewModelScope.launch {
            try {
                repository.rejectReview(item.documentPath, reviewerUid, trimmedReason)
                val updatedRequests = runCatching { repository.loadPendingReviews(reviewerUid) }
                    .getOrElse { _state.value.requests.filterNot { req -> req.documentPath == item.documentPath } }
                _state.update {
                    it.copy(
                        requests = updatedRequests,
                        statusMessage = "Rejected ${item.studentName}",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(statusMessage = MSG_SAVE_FAILED) }
            } finally {
                _state.update { it.copy(processingPaths = it.processingPaths - item.documentPath) }
            }
        }
    }

    companion object {
        const val MSG_SIGN_IN_FIRST = "Please sign in first."
        const val MSG_LOAD_FAILED = "Couldn't load, check your connection."
        const val MSG_SAVE_FAILED = "Couldn't save, try again."

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ReviewerViewModel(repository = app.container.attendanceAndPointsRepository)
            }
        }
    }
}

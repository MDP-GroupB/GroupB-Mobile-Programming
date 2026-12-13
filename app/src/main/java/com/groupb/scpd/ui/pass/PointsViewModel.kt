package com.groupb.scpd.ui.pass

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import com.groupb.scpd.data.pass.StudentAttendanceOverview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the My SCPD Points & Attendance Status screen shows. */
data class PointsUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val overview: StudentAttendanceOverview? = null,
)

/** Loads the student's attendance records, verified points total, and point reversals. */
class PointsViewModel(
    private val repository: AttendanceAndPointsRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _state = MutableStateFlow(PointsUiState())
    val state: StateFlow<PointsUiState> = _state.asStateFlow()

    private var loadedUidOverride: String? = null
    private var hasLoaded = false

    fun start(uidOverride: String? = null) {
        if (hasLoaded && loadedUidOverride == uidOverride) return
        loadedUidOverride = uidOverride
        hasLoaded = true
        refresh(uidOverride)
    }

    fun refresh(uidOverride: String? = loadedUidOverride) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val uid = uidOverride ?: repository.currentUid()
            if (uid.isNullOrBlank()) {
                _state.update { it.copy(isLoading = false, errorMessage = MSG_SIGN_IN_FIRST) }
                return@launch
            }
            try {
                val overview = repository.loadStudentOverview(uid, clockMillis())
                _state.update { it.copy(isLoading = false, overview = overview, errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(isLoading = false, errorMessage = MSG_LOAD_FAILED) }
            }
        }
    }

    companion object {
        const val MSG_SIGN_IN_FIRST = "Please sign in first."
        const val MSG_LOAD_FAILED = "Couldn't load, check your connection."

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                PointsViewModel(repository = app.container.attendanceAndPointsRepository)
            }
        }
    }
}

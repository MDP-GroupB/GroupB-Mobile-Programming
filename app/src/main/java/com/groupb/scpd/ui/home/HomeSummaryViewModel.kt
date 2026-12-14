package com.groupb.scpd.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The numbers on Home. Null means not known yet (still loading, or offline). */
data class HomeSummary(
    val points: Int? = null,
    val activeBookings: Int? = null,
)

/** Loads the points balance and the number of confirmed bookings shown on Home. */
class HomeSummaryViewModel(
    private val pointsRepository: AttendanceAndPointsRepository,
    private val bookingRepository: BookingRepository,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _state = MutableStateFlow(HomeSummary())
    val state: StateFlow<HomeSummary> = _state.asStateFlow()

    /** Called each time Home is shown. A value that fails to load keeps what was there before. */
    fun refresh() {
        viewModelScope.launch {
            val uid = pointsRepository.currentUid() ?: return@launch
            val points = loadOrNull { pointsRepository.loadStudentOverview(uid, clockMillis()).pointsSummary.totalPoints }
            points?.let { value -> _state.update { it.copy(points = value) } }
        }
        viewModelScope.launch {
            val count = loadOrNull { bookingRepository.myBookings().count { !it.eventCancelled } }   // cancelled events don't count
            count?.let { value -> _state.update { it.copy(activeBookings = value) } }
        }
    }

    private suspend fun <T> loadOrNull(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                HomeSummaryViewModel(app.container.attendanceAndPointsRepository, app.container.bookingRepository)
            }
        }
    }
}
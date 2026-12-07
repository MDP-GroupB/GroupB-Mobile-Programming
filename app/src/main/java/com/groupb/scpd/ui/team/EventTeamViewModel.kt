package com.groupb.scpd.ui.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.team.TeamRepository
import com.groupb.scpd.domain.team.DirectoryEntry
import com.groupb.scpd.domain.team.TeamMember
import com.groupb.scpd.domain.team.TeamProblem
import com.groupb.scpd.domain.team.TeamRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** Everything the Event team screen shows. */
data class EventTeamUiState(
    val loading: Boolean = true,
    val members: List<TeamMember> = emptyList(),
    val emailInput: String = "",
    val searching: Boolean = false,
    val found: DirectoryEntry? = null,   // the student to confirm before adding
    val addAsReviewer: Boolean = false,  // the "Can review" tick for the student being added
    val problem: String? = null,         // red message under the email box
    val message: String? = null,         // e.g. "Student One added to the team."
)

/** Manage event team (C3): add committee members by email, set review permission, remove them. */
class EventTeamViewModel(
    private val repository: TeamRepository,
    private val currentUserId: () -> String?,
) : ViewModel() {

    private val _state = MutableStateFlow(EventTeamUiState())
    val state: StateFlow<EventTeamUiState> = _state.asStateFlow()

    private var eventId = ""
    private var started = false

    /** Starts the live team list for this event. */
    fun start(eventId: String) {
        if (started) return
        started = true
        this.eventId = eventId
        viewModelScope.launch {
            repository.members(eventId)
                .catch { _state.update { it.copy(loading = false, message = MSG_LOAD_FAILED) } }
                .collect { members -> _state.update { it.copy(loading = false, members = members) } }
        }
    }

    fun onEmailChange(value: String) =
        _state.update { it.copy(emailInput = value, found = null, problem = null, message = null) }

    /** Checks the email, then looks the student up so the manager can confirm the right person. */
    fun findStudent() {
        val current = _state.value
        if (current.searching) return
        TeamRules.problemWithEmail(current.emailInput, current.members)?.let { problem ->
            _state.update { it.copy(problem = problem.message) }
            return
        }
        val email = TeamRules.normaliseEmail(current.emailInput)
        _state.update { it.copy(searching = true, problem = null, message = null) }
        viewModelScope.launch {
            try {
                val entry = repository.lookUp(email)
                _state.update {
                    if (entry == null) it.copy(searching = false, problem = TeamProblem.NOT_FOUND.message)
                    else it.copy(searching = false, found = entry, addAsReviewer = false)
                }
            } catch (e: IOException) {
                _state.update { it.copy(searching = false, problem = MSG_OFFLINE) }
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, problem = MSG_FAILED) }
            }
        }
    }

    fun onAddAsReviewerChange(value: Boolean) = _state.update { it.copy(addAsReviewer = value) }

    /** Adds the confirmed student to the team. */
    fun confirmAdd() {
        val current = _state.value
        val entry = current.found ?: return
        val uid = currentUserId() ?: return
        repository.add(eventId, entry, current.addAsReviewer, uid)
        _state.update {
            it.copy(emailInput = "", found = null, addAsReviewer = false, message = "${entry.name} added to the team.")
        }
    }

    fun cancelAdd() = _state.update { it.copy(found = null, addAsReviewer = false) }

    fun setCanReview(member: TeamMember, canReview: Boolean) =
        repository.setCanReview(eventId, member.email, canReview)

    fun remove(member: TeamMember) {
        repository.remove(eventId, member.email)
        _state.update { it.copy(message = "${member.name} removed from the team.") }
    }

    companion object {
        const val MSG_OFFLINE = "No internet connection. Connect to look up students."
        const val MSG_FAILED = "Could not look up this student. Please try again."
        const val MSG_LOAD_FAILED = "Could not load the event team. Please try again."

        /** Builds the ViewModel with the repository from the AppContainer. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                EventTeamViewModel(app.container.teamRepository, app.container.currentUserId)
            }
        }
    }
}
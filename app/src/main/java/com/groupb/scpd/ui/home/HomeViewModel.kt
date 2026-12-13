package com.groupb.scpd.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.access.ScanAccessRepository
import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.data.model.isAdmin
import com.groupb.scpd.data.model.isManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Which committee tools Home shows. Both stay hidden until the check says yes. */
data class HomeUiState(
    val canScan: Boolean = false,     // "Committee tools"
    val canReview: Boolean = false,   // "Reviewer queue"
)

/**
 * Decides which tools Home shows (R6), matching the Security Rules:
 * - scan:   the event manager, the club's president/VP, or an invited team member;
 * - review: the event manager, the club's president/VP, or a team member with Can review.
 * The rules enforce the same thing, so hiding buttons is for tidiness, not security.
 */
class HomeViewModel(private val repository: ScanAccessRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var checkedEmail: String? = null
    private var checkJob: Job? = null

    fun start(profile: UserProfile) {
        val email = profile.email.trim().lowercase()   // team IDs and officerEmails are lowercase
        if (email == checkedEmail) return              // already checked successfully for this user
        checkJob?.cancel()
        when {
            profile.isAdmin -> {
                checkedEmail = email
                _state.value = HomeUiState()
            }
            profile.isManager -> {
                checkedEmail = email
                _state.value = HomeUiState(canScan = true, canReview = true)   // no lookup needed
            }
            else -> checkJob = viewModelScope.launch {
                _state.value = try {
                    val result = if (repository.isClubOfficer(email)) {
                        HomeUiState(canScan = true, canReview = true)
                    } else {
                        HomeUiState(
                            canScan = repository.isOnAnyEventTeam(email),
                            canReview = repository.isReviewerOnAnyTeam(email),
                        )
                    }
                    checkedEmail = email   // cache only after a successful lookup so offline starts can retry
                    result
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    HomeUiState()   // offline or refused: keep both buttons hidden and allow retry later
                }
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                HomeViewModel(app.container.scanAccessRepository)
            }
        }
    }
}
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** canScan = show "Committee tools". Hidden until the check says yes. */
data class HomeUiState(val canScan: Boolean = false)

/**
 * Decides which tools Home shows (R6). Scanner access: the event manager, the club's
 * president/VP, or an invited team member. The Security Rules enforce the same thing,
 * so hiding the button is for tidiness, not security.
 */
class HomeViewModel(private val repository: ScanAccessRepository) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private var checkedEmail: String? = null

    fun start(profile: UserProfile) {
        val email = profile.email.trim().lowercase()   // team IDs and officerEmails are lowercase
        if (email == checkedEmail) return              // already checked for this user
        checkedEmail = email
        when {
            profile.isAdmin -> _state.value = HomeUiState(canScan = false)
            profile.isManager -> _state.value = HomeUiState(canScan = true)   // no lookup needed
            else -> viewModelScope.launch {
                val canScan = try {
                    repository.isClubOfficer(email) || repository.isOnAnyEventTeam(email)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false   // offline or refused: keep the button hidden
                }
                _state.value = HomeUiState(canScan = canScan)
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
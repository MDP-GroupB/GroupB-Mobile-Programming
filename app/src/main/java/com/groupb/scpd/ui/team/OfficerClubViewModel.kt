package com.groupb.scpd.ui.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.data.access.ClubEventsRepository
import com.groupb.scpd.data.access.FirestoreClubEventsRepository
import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.data.model.isAdmin
import com.groupb.scpd.data.model.isManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * For the club's president and VP: which club's proposals they may view (read only).
 * Null for everyone else: the event manager already has Manage Events, and committee
 * members and students have no club to view.
 */
class OfficerClubViewModel(private val repository: ClubEventsRepository) : ViewModel() {

    private val _clubId = MutableStateFlow<String?>(null)
    val clubId: StateFlow<String?> = _clubId.asStateFlow()

    fun start(profile: UserProfile) {
        if (profile.isAdmin || profile.isManager) {
            _clubId.value = null
            return
        }
        viewModelScope.launch {
            _clubId.value = try {
                repository.officerClubIds(profile.email.trim().lowercase()).firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _clubId.value   // offline: keep the club already found (e.g. after rotating), otherwise no card
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { OfficerClubViewModel(FirestoreClubEventsRepository()) }
        }
    }
}

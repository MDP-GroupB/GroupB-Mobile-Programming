package com.groupb.scpd.ui.team

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.data.access.ClubEvent
import com.groupb.scpd.data.access.ClubEventsRepository
import com.groupb.scpd.data.access.FirestoreClubEventsRepository
import com.groupb.scpd.data.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The club's approved events with their IDs, shown on Prepare scanner to the club's
 * event manager, president and VP only. Everyone else (a committee member, a student)
 * gets an empty list, so nothing is shown and they type the ID they were sent.
 */
class ClubEventIdsViewModel(private val repository: ClubEventsRepository) : ViewModel() {

    private val _events = MutableStateFlow<List<ClubEvent>>(emptyList())
    val events: StateFlow<List<ClubEvent>> = _events.asStateFlow()

    fun start(profile: UserProfile) {
        viewModelScope.launch {
            _events.value = try {
                // officerEmails are stored in lower case
                repository.approvedEventsOfMyClubs(profile.email.trim().lowercase(), profile.managedClubId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.value   // offline: keep what was already loaded (e.g. after rotating), otherwise still empty
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ClubEventIdsViewModel(FirestoreClubEventsRepository()) }
        }
    }
}
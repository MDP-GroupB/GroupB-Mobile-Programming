package com.groupb.scpd.ui.proposal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalList
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** Everything the Manage events screen shows. */
data class ManageEventsUiState(
    val loading: Boolean = true,
    val proposals: List<ProposalSummary> = emptyList(),
    val message: String? = null,
)

/** Manage events (C2): the club's proposals with their status, plus forms kept only on this phone. */
class ManageEventsViewModel(
    private val repository: ProposalRepository,
    private val draftStore: ProposalDraftStore,
) : ViewModel() {

    private val _state = MutableStateFlow(ManageEventsUiState())
    val state: StateFlow<ManageEventsUiState> = _state.asStateFlow()

    private var listening: Job? = null
    private var clubId = ""

    /**
     * Starts the live list. Called each time the screen is shown,
     * so the form the manager just left on this phone appears straight away.
     */
    fun start(clubId: String) {
        this.clubId = clubId
        listening?.cancel()
        listening = viewModelScope.launch {
            repository.clubProposals(clubId)
                .catch { e ->
                    if (e is IOException) {
                        // Offline: still show the forms saved on this phone, as the message promises.
                        _state.update {
                            it.copy(loading = false, proposals = ProposalList.build(emptyList(), draftsOnPhone()), message = MSG_OFFLINE)
                        }
                    } else {
                        _state.update { it.copy(loading = false, message = MSG_FAILED) }
                    }
                }
                .collect { online ->
                    _state.update {
                        it.copy(loading = false, proposals = ProposalList.build(online, draftsOnPhone()), message = null)
                    }
                }
        }
    }

    /** Deletes a draft: the copy on this phone and, if it was saved online, the Firestore copy. */
    fun deleteDraft(proposal: ProposalSummary) {
        if (proposal.status != ProposalStatus.DRAFT) return   // only drafts can be deleted
        viewModelScope.launch {
            draftStore.clear(proposal.id)
            if (!proposal.onThisPhoneOnly) repository.deleteDraft(proposal.id)
            start(clubId)   // rebuild the list, so a phone-only draft disappears too
        }
    }

    /** Every unfinished form autosaved on this phone, by id. */
    private suspend fun draftsOnPhone(): Map<String, ProposalDraft> =
        draftStore.savedIds().mapNotNull { id -> draftStore.load(id)?.let { id to it } }.toMap()

    companion object {
        const val MSG_OFFLINE = "No internet connection. Showing what was saved on this phone."
        const val MSG_FAILED = "Could not load your club's proposals. Please try again."

        /** Builds the ViewModel with the repository and draft store from the AppContainer. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ManageEventsViewModel(app.container.proposalRepository, app.container.proposalDraftStore)
            }
        }
    }
}
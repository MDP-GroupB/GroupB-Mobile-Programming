package com.groupb.scpd.ui.proposal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.data.proposal.ProposalOwner
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.domain.proposal.FormSection
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalProblem
import com.groupb.scpd.domain.proposal.ProposalRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay

/** Everything the proposal form shows. */
data class ProposalFormUiState(
    val proposalId: String = "",
    val draft: ProposalDraft = ProposalDraft(),
    val section: FormSection = FormSection.SUMMARY,   // the page being shown
    val loading: Boolean = true,
    val submitting: Boolean = false,
    val problems: List<ProposalProblem> = emptyList(), // questions marked in red after Submit
    val message: String? = null,                       // e.g. "Draft saved"
    val submitted: Boolean = false,
) {
    /** The first problem: the page Submit jumps to. */
    val problem: ProposalProblem? get() = problems.firstOrNull()

    /** Pages that still have a question to fix, so their page number gets a red "!". */
    val sectionsWithProblems: Set<FormSection> get() = problems.map { it.section }.toSet()
}

/** The proposal form (C1): one page per EPF section, autosaved on the phone, then saved or submitted. */
class ProposalFormViewModel(
    private val repository: ProposalRepository,
    private val draftStore: ProposalDraftStore,
    private val currentUserId: () -> String?,
    private val now: () -> Long = { System.currentTimeMillis() },   // replaceable, so tests use a fixed time
    private val flushScope: CoroutineScope? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(ProposalFormUiState())
    val state: StateFlow<ProposalFormUiState> = _state.asStateFlow()

    private var started = false
    private var clubId = ""
    private var firstSave = true          // the first save also records owner and creation time
    private var submitAttempted = false   // red marks only appear after the first Submit

    private var autosaveJob: Job? = null   // the one autosave waiting or running
    private var hasPendingAutosave = false

    /** Opens a new proposal (proposalId = null) or continues an existing one. */
    fun start(clubId: String, proposalId: String?) {
        if (started) return   // already open, e.g. after the screen rotates
        started = true
        this.clubId = clubId
        viewModelScope.launch {
            val id = proposalId ?: repository.newProposalId()
            val savedOnline = if (proposalId == null) null else runCatching { repository.load(id) }.getOrNull()
            firstSave = savedOnline == null
            val savedOnPhone = draftStore.load(clubId, id)   // newest answers, typed on this phone
            _state.update {
                it.copy(proposalId = id, draft = savedOnPhone ?: savedOnline ?: ProposalDraft(), loading = false)
            }
        }
    }

    /** Called for every answer the manager types or picks. Also autosaves on the phone (Storage lecture). */
    fun edit(change: (ProposalDraft) -> ProposalDraft) {
        _state.update {
            val updated = change(it.draft)
            it.copy(
                draft = updated,
                // After a Submit attempt, check again as the manager types, so each red mark goes once fixed.
                problems = if (submitAttempted) ProposalRules.allProblems(updated, now()) else emptyList(),
                message = null,
            )
        }
        val current = _state.value
        if (current.proposalId.isEmpty() || clubId.isEmpty()) return
        hasPendingAutosave = true
        autosaveJob?.cancel()                       // drop the save from the previous keystroke
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MS)                // save once typing pauses, not on every letter
            try {
                draftStore.save(clubId, current.proposalId, current.draft)
                hasPendingAutosave = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                // autosave is best effort: never crash the form if the phone copy can't be written
            }
        }
    }

    /**
     * Immediately persists any debounced edit that has not yet been written to disk,
     * so leaving the screen within [AUTOSAVE_DELAY_MS] never drops the last keystrokes.
     */
    fun flushAutosave() {
        if (!hasPendingAutosave) return
        val current = _state.value
        if (current.proposalId.isEmpty() || current.submitted || clubId.isEmpty()) return
        autosaveJob?.cancel()
        hasPendingAutosave = false
        val targetScope = flushScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val activeClubId = clubId
        val id = current.proposalId
        val draftToSave = current.draft
        targetScope.launch {
            try {
                draftStore.save(activeClubId, id, draftToSave)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                // best effort flush on exit
            }
        }
    }

    override fun onCleared() {
        flushAutosave()
        super.onCleared()
    }

    fun goTo(section: FormSection) = _state.update { it.copy(section = section) }

    fun next() {
        FormSection.entries.getOrNull(_state.value.section.ordinal + 1)?.let(::goTo)
    }

    fun back() {
        FormSection.entries.getOrNull(_state.value.section.ordinal - 1)?.let(::goTo)
    }

    /** Saves to Firestore as a draft, so the manager can finish it later, even on another phone. */
    fun saveDraft() {
        val current = _state.value
        if (current.loading || current.submitting) return
        viewModelScope.launch {
            try {
                repository.saveDraft(current.proposalId, current.draft, owner(), firstSave)
                firstSave = false
                _state.update { it.copy(message = MSG_DRAFT_SAVED) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                _state.update { it.copy(message = MSG_KEPT_ON_PHONE) }
            } catch (e: Exception) {
                _state.update { it.copy(message = MSG_FAILED) }
            }
        }
    }

    /** Checks every answer; marks the problems in red, or sends the proposal for approval. */
    fun submit() {
        val current = _state.value
        if (current.loading || current.submitting) return   // stops double taps
        submitAttempted = true
        val problems = ProposalRules.allProblems(current.draft, now())
        if (problems.isNotEmpty()) {
            // Mark every problem and jump to the page of the first one.
            _state.update { it.copy(problems = problems, section = problems.first().section, message = null) }
            return
        }
        _state.update { it.copy(submitting = true, problems = emptyList(), message = null) }
        viewModelScope.launch {
            try {
                repository.submit(current.proposalId, current.draft, owner(), firstSave)
                firstSave = false
                hasPendingAutosave = false
                autosaveJob?.cancelAndJoin()           // stop any autosave first, so it can't bring the draft back
                draftStore.clear(clubId, current.proposalId)   // sent, so the phone copy is no longer needed
                _state.update { it.copy(submitting = false, submitted = true, message = MSG_SUBMITTED) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                _state.update { it.copy(submitting = false, message = MSG_OFFLINE) }
            } catch (e: SecurityException) {
                _state.update { it.copy(submitting = false, message = MSG_NOT_ALLOWED) }
            } catch (e: Exception) {
                _state.update { it.copy(submitting = false, message = MSG_FAILED) }
            }
        }
    }

    /** Who the proposal belongs to: this manager and their club. */
    private suspend fun owner(): ProposalOwner {
        val uid = currentUserId() ?: throw SecurityException("Not signed in")
        return ProposalOwner(clubId, repository.clubName(clubId), uid)
    }

    companion object {
        const val MSG_DRAFT_SAVED = "Draft saved. You can come back and finish it later."
        const val MSG_KEPT_ON_PHONE = "No internet. Your answers are kept on this phone; save the draft again when you're online."
        const val MSG_SUBMITTED = "Submitted. Waiting for the s-CPD office to approve."
        const val MSG_OFFLINE = "No internet connection. Your answers are kept; submit again when you're online."
        const val MSG_NOT_ALLOWED = "Only this club's event manager can submit proposals."
        const val MSG_FAILED = "Something went wrong. Please try again."
        const val AUTOSAVE_DELAY_MS = 300L      // 300 milliseconds, which is 0.3 seconds

        /** Builds the ViewModel with the repository and draft store from the AppContainer. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ProposalFormViewModel(
                    repository = app.container.proposalRepository,
                    draftStore = app.container.proposalDraftStore,
                    currentUserId = app.container.currentUserId,
                    flushScope = app.container.appIoScope,
                )
            }
        }
    }
}
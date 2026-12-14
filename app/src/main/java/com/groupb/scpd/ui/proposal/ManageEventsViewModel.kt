package com.groupb.scpd.ui.proposal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.proposal.ApprovedNoticeStore
import com.groupb.scpd.data.proposal.DataStoreApprovedNoticeStore
import com.groupb.scpd.data.proposal.EpfPdfExporter
import com.groupb.scpd.data.proposal.InMemoryApprovedNoticeStore
import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.domain.proposal.EpfDocument
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalList
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import kotlinx.coroutines.CancellationException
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
    val exporting: Boolean = false,        // true while a PDF is being made, so the buttons are disabled
    val exportMessage: String? = null,     // the result of the last Export as PDF
    val newlyApproved: ProposalSummary? = null,   // an approval the manager has not seen yet: shown as a pop-up with the event ID
)

/** Manage events (C2): the club's proposals with their status, plus forms kept only on this phone. */
class ManageEventsViewModel(
    private val repository: ProposalRepository,
    private val draftStore: ProposalDraftStore,
    private val pdfExporter: EpfPdfExporter,
    private val approvedNotices: ApprovedNoticeStore = InMemoryApprovedNoticeStore(),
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
                    val proposals = ProposalList.build(online, draftsOnPhone())
                    val unseen = firstUnseenApproval(proposals)
                    _state.update {
                        it.copy(loading = false, proposals = proposals, message = null, newlyApproved = unseen)
                    }
                }
        }
    }

    /**
     * The manager closed the "Event approved" pop-up: remember it, so it is not shown again,
     * then show the next new approval if there is one.
     */
    fun dismissApproved(proposal: ProposalSummary) {
        viewModelScope.launch {
            approvedNotices.markSeen(proposal.id)
            _state.update { it.copy(newlyApproved = firstUnseenApproval(it.proposals)) }
        }
    }

    /** The first approved event the manager has not been told about yet, or null. */
    private suspend fun firstUnseenApproval(proposals: List<ProposalSummary>): ProposalSummary? {
        val seen = try {
            approvedNotices.seen()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null   // cannot tell: better no pop-up than the same one again and again
        }
        return proposals.firstOrNull { it.status == ProposalStatus.APPROVED && !it.onThisPhoneOnly && it.id !in seen }
    }

    /** Deletes a draft: the copy on this phone and, if it was saved online, the Firestore copy. */
    fun deleteDraft(proposal: ProposalSummary) {
        if (proposal.status != ProposalStatus.DRAFT) return   // only drafts can be deleted
        viewModelScope.launch {
            draftStore.clear(clubId, proposal.id)
            if (!proposal.onThisPhoneOnly) repository.deleteDraft(proposal.id)
            start(clubId)   // rebuild the list, so a phone-only draft disappears too
        }
    }

    /**
     * Export as PDF: builds the EPF of an approved proposal and saves it to `target`,
     * the file the manager picked in the system's save screen (CreateDocument).
     * Only approved proposals can be exported: that is the official, final EPF.
     */
    fun exportPdf(proposal: ProposalSummary, target: String) {
        if (proposal.status != ProposalStatus.APPROVED) return
        viewModelScope.launch {
            _state.update { it.copy(exporting = true, exportMessage = null) }
            val result = try {
                val draft = repository.load(proposal.id)   // the copy the s-CPD office approved
                if (draft == null) {
                    MSG_PDF_NOT_FOUND
                } else {
                    val blocks = EpfDocument.build(
                        draft, clubNameOrId(), proposal.status,
                        approvedPoints = proposal.points, reviewNote = proposal.reviewNote,
                    )
                    pdfExporter.export(blocks, target)
                    MSG_PDF_SAVED
                }
            } catch (e: CancellationException) {
                throw e   // the screen was closed: stop quietly
            } catch (e: Exception) {
                MSG_PDF_FAILED
            }
            // The save screen already created the file: remove it if nothing was written into it.
            if (result != MSG_PDF_SAVED) pdfExporter.discard(target)
            _state.update { it.copy(exporting = false, exportMessage = result) }
        }
    }

    /** The club's name for the PDF title. Offline, the club id is good enough. */
    private suspend fun clubNameOrId(): String = try {
        repository.clubName(clubId)
    } catch (e: IOException) {
        clubId
    }

    /** Every unfinished form autosaved on this phone for the active club, by id. */
    private suspend fun draftsOnPhone(): Map<String, ProposalDraft> =
        if (clubId.isBlank()) emptyMap()
        else draftStore.savedIds(clubId).mapNotNull { id -> draftStore.load(clubId, id)?.let { id to it } }.toMap()

    companion object {
        const val MSG_OFFLINE = "No internet connection. Showing what was saved on this phone."
        const val MSG_FAILED = "Could not load your club's proposals. Please try again."
        const val MSG_PDF_SAVED = "PDF saved."
        const val MSG_PDF_NOT_FOUND = "This proposal could not be found."
        const val MSG_PDF_FAILED = "Could not save the PDF. Check your connection and try again."

        /** Builds the ViewModel with the repository, draft store and PDF exporter from the AppContainer. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                ManageEventsViewModel(
                    app.container.proposalRepository,
                    app.container.proposalDraftStore,
                    app.container.epfPdfExporter,
                    DataStoreApprovedNoticeStore(app, app.container.currentUserId),
                )
            }
        }
    }
}
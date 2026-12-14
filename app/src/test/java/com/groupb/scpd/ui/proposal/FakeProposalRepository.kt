package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.ProposalOwner
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import java.io.IOException

/** In-memory ProposalRepository for tests: no Firebase, no internet. */
class FakeProposalRepository : ProposalRepository {
    var offline = false                                   // set true to pretend there is no internet
    var loadError: Exception? = null                      // set to simulate load() failing before cache existed
    val saved = mutableMapOf<String, ProposalDraft>()     // what was saved, by id
    val firstSaves = mutableListOf<Boolean>()             // the firstSave flag of each save
    val submitted = mutableListOf<String>()               // ids that were submitted
    val clubList = MutableStateFlow<List<ProposalSummary>>(emptyList())   // the "live" list; tests change it
    val deleted = mutableListOf<String>()   // ids whose online draft was deleted
    private var nextId = 0

    override fun newProposalId() = "proposal${++nextId}"

    override suspend fun clubName(clubId: String): String {
        if (offline) throw IOException("No connection")
        return "Robotics Club"
    }

    override fun saveDraft(id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean) {
        saved[id] = draft
        firstSaves += firstSave
    }

    override suspend fun submit(id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean) {
        if (offline) throw IOException("No connection")
        saved[id] = draft
        firstSaves += firstSave
        submitted += id
    }

    override suspend fun load(id: String): ProposalDraft? {
        loadError?.let { throw it }
        return saved[id]
    }

    override fun clubProposals(clubId: String): Flow<List<ProposalSummary>> =
        if (offline) flow { throw IOException("No connection") } else clubList
    
    override fun deleteDraft(id: String) {
        deleted += id
        clubList.value = clubList.value.filterNot { it.id == id }
    }
}
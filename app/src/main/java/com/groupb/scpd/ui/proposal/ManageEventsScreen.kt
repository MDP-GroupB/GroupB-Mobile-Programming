package com.groupb.scpd.ui.proposal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary

/** Connects the Manage events screen to its ViewModel. Used by AppNavHost. */
@Composable
fun ManageEventsRoute(
    clubId: String,
    onNewProposal: () -> Unit,
    onOpenProposal: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
) {
    val viewModel: ManageEventsViewModel = viewModel(factory = ManageEventsViewModel.Factory)
    // Runs every time this screen is shown, so a form just left on this phone appears at once.
    LaunchedEffect(clubId) { viewModel.start(clubId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManageEventsScreen(state, onNewProposal, onOpenProposal, onOpenTeam, onDeleteDraft = viewModel::deleteDraft)
}

/** Manage events (C2): every proposal of the club with its status. It only shows the state and reports taps. */
@Composable
fun ManageEventsScreen(
    state: ManageEventsUiState,
    onNewProposal: () -> Unit,
    onOpenProposal: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onDeleteDraft: (ProposalSummary) -> Unit,
) {
    // The draft waiting for "Delete?" to be confirmed, or null when no question is open.
    var toDelete by remember { mutableStateOf<ProposalSummary?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Manage events", style = MaterialTheme.typography.headlineSmall)

        // The main action sits at the top, so it is the first thing the manager sees.
        Button(onClick = onNewProposal, modifier = Modifier.fillMaxWidth()) { Text("+ New proposal") }

        state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        when {
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.proposals.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No proposals yet. Tap New proposal to start one.")
            }
            else -> LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(state.proposals, key = { it.id }) { proposal ->
                    ProposalCard(proposal, onOpenProposal, onOpenTeam, onDelete = { toDelete = proposal })
                }
            }
        }
    }

    // Ask before deleting, because it cannot be undone.
    toDelete?.let { proposal ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this draft?") },
            text = { Text("\"${proposal.title}\" will be deleted. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteDraft(proposal)
                    toDelete = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

/** One proposal: title, date, status, and what the manager can do next. */
@Composable
private fun ProposalCard(
    proposal: ProposalSummary,
    onOpen: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onDelete: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(proposal.title, style = MaterialTheme.typography.titleMedium)
            Text(
                proposal.startMillis?.let(::formatDateTime) ?: "Date not set yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusLabel(proposal)

            when (proposal.status) {
                ProposalStatus.REJECTED -> proposal.reviewNote?.let {
                    Text("Reason: $it", color = MaterialTheme.colorScheme.error)
                }
                ProposalStatus.PENDING -> Text("Waiting for the s-CPD office. Locked while it is reviewed.")
                ProposalStatus.APPROVED -> Text("Approved points: ${proposal.points ?: "-"}. Locked, it can no longer be changed.")
                else -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (proposal.canEdit) {
                    Button(onClick = { onOpen(proposal.id) }) {
                        Text(if (proposal.status == ProposalStatus.REJECTED) "Edit and resubmit" else "Continue")
                    }
                }
                // C3: only an approved event has a team (people who can scan it).
                if (proposal.status == ProposalStatus.APPROVED) {
                    Button(onClick = { onOpenTeam(proposal.id) }) { Text("Event team") }
                }
                if (proposal.status == ProposalStatus.DRAFT) {
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

/** The coloured status line, e.g. "Rejected" in red. */
@Composable
private fun StatusLabel(proposal: ProposalSummary) {
    val color = when (proposal.status) {
        ProposalStatus.APPROVED -> MaterialTheme.colorScheme.primary
        ProposalStatus.REJECTED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val text = if (proposal.onThisPhoneOnly) "${proposal.status.label} (on this phone)" else proposal.status.label
    Text("● $text", color = color, style = MaterialTheme.typography.labelLarge)
}
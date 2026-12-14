package com.groupb.scpd.ui.proposal

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.proposal.EpfDocument
import com.groupb.scpd.domain.proposal.ProposalStatus
import com.groupb.scpd.domain.proposal.ProposalSummary
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.EventIdRow

/** Connects the Manage events screen to its ViewModel. Used by AppNavHost. */
@Composable
fun ManageEventsRoute(
    clubId: String,
    onNewProposal: () -> Unit,
    onOpenProposal: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onBack: () -> Unit,
    readOnly: Boolean = false,   // president/VP: they can view the club's proposals but not create or change them
) {
    val viewModel: ManageEventsViewModel = viewModel(factory = ManageEventsViewModel.Factory)
    // Runs every time this screen is shown, so a form just left on this phone appears at once.
    LaunchedEffect(clubId) { viewModel.start(clubId) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Export as PDF (Storage lecture, "Saving a receipt with CreateDocument"):
    // the system's save screen lets the manager pick the folder and name, then we write to that file.
    // rememberSaveable keeps the id if Android recreates the screen while the save screen is open.
    var exportId by rememberSaveable { mutableStateOf<String?>(null) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val proposal = state.proposals.find { it.id == exportId }
        if (uri != null && proposal != null) viewModel.exportPdf(proposal, uri.toString())   // null = cancelled
        exportId = null
    }

    ManageEventsScreen(
        state, onNewProposal, onOpenProposal, onOpenTeam,
        onBack = onBack,
        onDeleteDraft = viewModel::deleteDraft,
        onDismissApproved = viewModel::dismissApproved,
        readOnly = readOnly,
        onExportPdf = { proposal ->
            exportId = proposal.id
            saveFile.launch(EpfDocument.fileName(proposal.title))   // the suggested file name
        },
    )
}

/** Manage events (C2): every proposal of the club with its status. It only shows the state and reports taps. */
@Composable
fun ManageEventsScreen(
    state: ManageEventsUiState,
    onNewProposal: () -> Unit,
    onOpenProposal: (String) -> Unit,
    onOpenTeam: (String) -> Unit,
    onDeleteDraft: (ProposalSummary) -> Unit,
    onExportPdf: (ProposalSummary) -> Unit,
    onBack: () -> Unit = {},
    onDismissApproved: (ProposalSummary) -> Unit = {},
    readOnly: Boolean = false,
) {
    // The draft waiting for "Delete?" to be confirmed, or null when no question is open.
    var toDelete by remember { mutableStateOf<ProposalSummary?>(null) }
    // The proposal waiting for "Export as PDF?" to be confirmed, or null when no question is open.
    var toExport by remember { mutableStateOf<ProposalSummary?>(null) }

    AppScreen(title = if (readOnly) "Club Events" else "Manage Events", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 20.dp, top = 16.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // The main action sits at the top, so it is the first thing the manager sees.
            if (readOnly) {
                Text(
                    "View only. Your club's event manager creates and submits proposals; " +
                        "you can follow their status and copy approved event IDs for the scanner.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                AppButton(onClick = onNewProposal, modifier = Modifier.fillMaxWidth()) { Text("+ New proposal") }
            }

            state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            state.exportMessage?.let {
                val failed = it != ManageEventsViewModel.MSG_PDF_SAVED
                Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }

            when {
                state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.proposals.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No proposals yet. Tap New proposal to start one.")
                }
                else -> LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(state.proposals, key = { it.id }) { proposal ->
                        ProposalCard(
                            proposal, onOpenProposal, onOpenTeam,
                            onDelete = { toDelete = proposal },
                            onExport = { toExport = proposal },
                            exporting = state.exporting,
                            readOnly = readOnly,
                        )
                    }
                }
            }
        }
    }

    // A new approval: tell the manager straight away and give them the event ID for the committee's scanner.
    state.newlyApproved?.takeUnless { readOnly }?.let { approved ->
        AlertDialog(
            onDismissRequest = { onDismissApproved(approved) },
            title = { Text("Event approved 🎉") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("\"${approved.title}\" was approved by the s-CPD office.")
                    Text("Send this event ID to your committee. They type it into Committee tools › Prepare scanner.")
                    EventIdRow(approved.id)
                }
            },
            confirmButton = { TextButton(onClick = { onDismissApproved(approved) }) { Text("Done") } },
        )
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

    // Ask before opening the save screen, so the manager can still back out with a clear Cancel button.
    toExport?.let { proposal ->
        AlertDialog(
            onDismissRequest = { toExport = null },
            title = { Text("Export as PDF?") },
            text = { Text("\"${proposal.title}\" will be saved as a PDF. You'll choose where to save it next.") },
            confirmButton = {
                TextButton(onClick = {
                    onExportPdf(proposal)
                    toExport = null
                }) { Text("Choose where to save") }
            },
            dismissButton = { TextButton(onClick = { toExport = null }) { Text("Cancel") } },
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
    onExport: () -> Unit,
    exporting: Boolean,
    readOnly: Boolean = false,
) {
    AppCard(Modifier.fillMaxWidth()) {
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
                ProposalStatus.APPROVED -> {
                    Text("Approved points: ${proposal.points ?: "-"}. Locked, it can no longer be changed.")
                    // Only the club sees Manage events, so the ID is never shown to students
                    EventIdRow(proposal.id)
                }
                else -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (proposal.canEdit && !readOnly) {
                    AppButton(onClick = { onOpen(proposal.id) }) {
                        Text(if (proposal.status == ProposalStatus.REJECTED) "Edit and resubmit" else "Continue")
                    }
                }
                // C3: only an approved event has a team (people who can scan it).
                if (proposal.status == ProposalStatus.APPROVED) {
                    if (!readOnly) AppButton(onClick = { onOpenTeam(proposal.id) }) { Text("Event team") }
                    // Only the approved EPF is official, so only it can be exported.
                    TextButton(onClick = onExport, enabled = !exporting) { Text("Export as PDF") }
                }
                if (proposal.status == ProposalStatus.DRAFT && !readOnly) {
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
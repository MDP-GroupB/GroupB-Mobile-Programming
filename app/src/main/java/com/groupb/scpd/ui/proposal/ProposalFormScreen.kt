package com.groupb.scpd.ui.proposal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.proposal.FormSection
import com.groupb.scpd.ui.common.PlaceholderScreen

/** Connects the form screen to its ViewModel. Used by AppNavHost. */
@Composable
fun ProposalFormRoute(clubId: String, proposalId: String?, onDone: () -> Unit) {
    val viewModel: ProposalFormViewModel = viewModel(factory = ProposalFormViewModel.Factory)
    LaunchedEffect(Unit) { viewModel.start(clubId, proposalId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ProposalFormScreen(
        state = state,
        onEdit = viewModel::edit,
        onGoTo = viewModel::goTo,
        onNext = viewModel::next,
        onBack = viewModel::back,
        onSaveDraft = viewModel::saveDraft,
        onSubmit = viewModel::submit,
        onDone = {
            viewModel.flushAutosave()
            onDone()
        },
    )
}

/** The proposal form: one page per EPF section. It only shows the state and reports taps. */
@Composable
fun ProposalFormScreen(
    state: ProposalFormUiState,
    onEdit: Edit,
    onGoTo: (FormSection) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSaveDraft: () -> Unit,
    onSubmit: () -> Unit,
    onDone: () -> Unit,
) {
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (state.submitted) {
        PlaceholderScreen(state.message ?: "Submitted", actions = listOf("Back to Manage events" to onDone))
        return
    }

    val sections = FormSection.entries
    val index = state.section.ordinal

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onDone) { Text("← Manage events") }   // leave the form; answers are already autosaved
        Text("Event proposal", style = MaterialTheme.typography.headlineSmall)
        Text("Section ${index + 1} of ${sections.size}: ${state.section.title}", style = MaterialTheme.typography.titleMedium)

        // Tap a number to jump to that page. A red "!" marks a page that still has something to fix.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.forEach { section ->
                val needsFixing = section in state.sectionsWithProblems
                FilterChip(
                    selected = section == state.section,
                    onClick = { onGoTo(section) },
                    label = {
                        Text(
                            if (needsFixing) "${section.ordinal + 1} !" else "${section.ordinal + 1}",
                            color = if (needsFixing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
            }
        }

        if (state.problems.isNotEmpty()) {
            Text(
                "Some answers need attention. The questions to fix are marked in red.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

        // The page itself. key() gives each page its own scroll position.
        key(state.section) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (state.section) {
                    FormSection.SUMMARY -> SummarySection(state.draft, state.problems, onEdit)
                    FormSection.SAFAS -> SafasSection(state.draft, state.problems, onEdit)
                    FormSection.OBJECTIVES -> ObjectivesSection(state.draft, state.problems, onEdit)
                    FormSection.COMMITTEE -> CommitteeSection(state.draft, state.problems, onEdit)
                    FormSection.TIMELINE -> TimelineSection(state.draft, state.problems, onEdit)
                    FormSection.ITINERARY -> ItinerarySection(state.draft, state.problems, onEdit)
                    FormSection.BUDGET -> BudgetSection(state.draft, state.problems, onEdit)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            // "Previous" moves between pages. To leave the form, use "← Manage events" at the top.
            if (index > 0) {
                OutlinedButton(onClick = onBack) { Text("← Previous") }
            } else {
                Spacer(Modifier.width(1.dp))   // keeps Save draft and Next in place on page 1
            }
            OutlinedButton(onClick = onSaveDraft, enabled = !state.submitting) { Text("Save draft") }
            if (index < sections.lastIndex) {
                Button(onClick = onNext) { Text("Next →") }
            } else {
                Button(onClick = onSubmit, enabled = !state.submitting) {
                    Text(if (state.submitting) "Submitting…" else "Submit")
                }
            }
        }
    }
}
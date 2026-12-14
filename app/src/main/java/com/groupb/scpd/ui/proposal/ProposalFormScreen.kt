package com.groupb.scpd.ui.proposal

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.proposal.FormSection
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.LoadingContent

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
        onRetry = viewModel::retry,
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
    onRetry: () -> Unit = {},
) {
    if (state.loading) {
        AppScreen(title = "Event Proposal", onBack = onDone) { LoadingContent() }
        return
    }
    state.loadError?.let { error ->
        AppScreen(title = "Event Proposal", onBack = onDone) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.error,
                )
                AppButton(onClick = onRetry) { Text("Retry") }
            }
        }
        return
    }
    if (state.submitted) {
        AppScreen(title = "Event Proposal") {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(state.message ?: "Submitted", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                AppButton(onClick = onDone) { Text("Back to Manage events") }
            }
        }
        return
    }

    val sections = FormSection.entries
    val index = state.section.ordinal

    // Back leaves the form; answers are already autosaved.
    AppScreen(title = "Event Proposal", onBack = onDone) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                // "Previous" moves between pages. To leave the form, use "Back" at the top.
                if (index > 0) {
                    AppOutlinedButton(onClick = onBack) { Text("← Previous") }
                } else {
                    Spacer(Modifier.width(1.dp))   // keeps Save draft and Next in place on page 1
                }
                AppOutlinedButton(onClick = onSaveDraft, enabled = !state.submitting) { Text("Save draft") }
                if (index < sections.lastIndex) {
                    AppButton(onClick = onNext) { Text("Next →") }
                } else {
                    AppButton(onClick = onSubmit, enabled = !state.submitting) {
                        Text(if (state.submitting) "Submitting…" else "Submit")
                    }
                }
            }
        }
    }
}

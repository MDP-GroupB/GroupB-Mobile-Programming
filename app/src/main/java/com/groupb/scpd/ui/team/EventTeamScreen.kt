package com.groupb.scpd.ui.team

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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.team.TeamMember
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.SectionLabel

/** Connects the Event team screen to its ViewModel. Used by AppNavHost. */
@Composable
fun EventTeamRoute(eventId: String, onBack: () -> Unit) {
    val viewModel: EventTeamViewModel = viewModel(factory = EventTeamViewModel.Factory)
    LaunchedEffect(eventId) { viewModel.start(eventId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventTeamScreen(
        state = state,
        onBack = onBack,
        onEmailChange = viewModel::onEmailChange,
        onFind = viewModel::findStudent,
        onAddAsReviewerChange = viewModel::onAddAsReviewerChange,
        onConfirmAdd = viewModel::confirmAdd,
        onCancelAdd = viewModel::cancelAdd,
        onCanReviewChange = viewModel::setCanReview,
        onRemove = viewModel::remove,
    )
}

/** Manage event team (C3). It only shows the state and reports taps. */
@Composable
fun EventTeamScreen(
    state: EventTeamUiState,
    onBack: () -> Unit,
    onEmailChange: (String) -> Unit,
    onFind: () -> Unit,
    onAddAsReviewerChange: (Boolean) -> Unit,
    onConfirmAdd: () -> Unit,
    onCancelAdd: () -> Unit,
    onCanReviewChange: (TeamMember, Boolean) -> Unit,
    onRemove: (TeamMember) -> Unit,
) {
    // The member waiting for "Remove?" to be confirmed, or null when no question is open.
    var toRemove by remember { mutableStateOf<TeamMember?>(null) }

    AppScreen(title = "Event Team", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().padding(start = 20.dp, top = 16.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Everyone on the team can scan passes for this event. Tick Can review to also let them " +
                        "confirm or reject attendance. The club president and vice-president can do both without being added.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 1. Type an email and find the student.
            OutlinedTextField(
                value = state.emailInput,
                onValueChange = onEmailChange,
                label = { Text("Student's university email") },
                singleLine = true,
                enabled = state.found == null,
                isError = state.problem != null,
                supportingText = if (state.problem != null) { { Text(state.problem) } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onFind() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.found == null) {
                AppButton(
                    onClick = onFind,
                    enabled = !state.searching && state.emailInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.searching) "Finding…" else "Find student") }
            }

            // 2. Confirm it is the right person before adding them.
            state.found?.let { entry ->
                AppCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Is this the right student?", style = MaterialTheme.typography.titleSmall)
                        Text(entry.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Student ID ${entry.maskedId} · ${entry.email}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = state.addAsReviewer, onCheckedChange = onAddAsReviewerChange)
                            Text("Can also review attendance")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppButton(onClick = onConfirmAdd) { Text("Add to team") }
                            TextButton(onClick = onCancelAdd) { Text("Cancel") }
                        }
                    }
                }
            }

            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

            // 3. The team, updated live.
            SectionLabel("Team (${state.members.size})")
            when {
                state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.members.isEmpty() -> Text(
                    "No one added yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.members, key = { it.email }) { member ->
                        MemberCard(member, onCanReviewChange, onRemove = { toRemove = member })
                    }
                }
            }
        }
    }

    // Ask before removing, because they lose scan access at once.
    toRemove?.let { member ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Remove ${member.name}?") },
            text = { Text("They will no longer be able to scan or review this event.") },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(member)
                    toRemove = null
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("Cancel") } },
        )
    }
}

/** One team member: name, masked ID, the Can review switch and Remove. */
@Composable
private fun MemberCard(member: TeamMember, onCanReviewChange: (TeamMember, Boolean) -> Unit, onRemove: () -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(member.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "${member.maskedId} · ${member.email}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Can review", Modifier.weight(1f))
                Switch(checked = member.canReview, onCheckedChange = { onCanReviewChange(member, it) })
            }
            TextButton(onClick = onRemove, contentPadding = PaddingValues(0.dp)) {
                Text("Remove from team", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

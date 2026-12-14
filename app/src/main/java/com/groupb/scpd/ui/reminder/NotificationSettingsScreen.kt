package com.groupb.scpd.ui.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen

/** Connects the screen to its ViewModel and asks for the notification permission when needed. */
@Composable
fun NotificationSettingsRoute(
    onBack: () -> Unit,
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationsAllowed = rememberCanShowReminders()

    // Asked at a meaningful moment, when the student turns reminders on (Concurrency and Services lecture)
    val askPermission = rememberNotificationPermissionRequest { granted ->
        if (granted) viewModel.setEnabled(true) else viewModel.onPermissionDenied()
    }

    // Like a maps app asking for location: if reminders are on but the phone won't show them,
    // pop up once per visit. "Not now" hides it; the warning card below stays as a reminder.
    var popUpDismissed by rememberSaveable { mutableStateOf(false) }
    if (state.enabled && !notificationsAllowed && !popUpDismissed) {
        AlertDialog(
            onDismissRequest = { popUpDismissed = true },
            title = { Text("Turn on notifications?") },
            text = { Text(NotificationSettingsViewModel.MSG_TURNED_OFF) },
            confirmButton = {
                TextButton(onClick = {
                    popUpDismissed = true
                    turnOnNotifications(context, askPermission)
                }) { Text("Turn on") }
            },
            dismissButton = { TextButton(onClick = { popUpDismissed = true }) { Text("Not now") } },
        )
    }

    NotificationSettingsScreen(
        state = state,
        onToggle = { on ->
            if (on && needsNotificationPermission(context)) askPermission() else viewModel.setEnabled(on)
        },
        onLead = viewModel::setLead,
        notificationsAllowed = notificationsAllowed,
        onOpenNotificationSettings = { openNotificationSettings(context) },
        onBack = onBack,
    )
}

/** Figure 16: reminders on or off, and when they arrive. Draws the state and passes taps up. */
@Composable
fun NotificationSettingsScreen(
    state: NotificationSettingsUiState,
    onToggle: (Boolean) -> Unit,
    onLead: (ReminderLead) -> Unit,
    notificationsAllowed: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onBack: () -> Unit,
) {
    AppScreen(title = "Notification Settings", onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Get a reminder before events you have booked. Tap it to open My bookings and your attendance pass.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            AppCard(Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // The whole row is one switch, so it is easy to tap and reads well with TalkBack
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = state.enabled, role = Role.Switch, onValueChange = onToggle),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Event reminders", style = MaterialTheme.typography.titleMedium)
                        Switch(checked = state.enabled, onCheckedChange = null)
                    }

                    Text(
                        "Remind me",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.enabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(modifier = Modifier.selectableGroup()) {
                        state.choices.forEach { lead ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = state.lead == lead,
                                        enabled = state.enabled,   // the time only matters when reminders are on
                                        role = Role.RadioButton,
                                        onClick = { onLead(lead) },
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = state.lead == lead, onClick = null, enabled = state.enabled)
                                Text(lead.label, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }

            // Reminders are on (or the student just refused), but the phone will not show them: say so and offer the fix
            val warning = when {
                notificationsAllowed -> null
                state.enabled -> NotificationSettingsViewModel.MSG_TURNED_OFF
                else -> state.message
            }
            if (warning != null) {
                AppCard(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.errorContainer) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(warning, color = MaterialTheme.colorScheme.onErrorContainer)
                        TextButton(onClick = onOpenNotificationSettings, modifier = Modifier.align(Alignment.End)) {
                            Text("Open notification settings")
                        }
                    }
                }
            }
        }
    }
}

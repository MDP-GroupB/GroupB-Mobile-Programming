package com.groupb.scpd.ui.reminder

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.groupb.scpd.data.reminder.ReminderNotifications
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.reminder.ReminderLead

/** Connects the screen to its ViewModel and asks for the notification permission when needed. */
@Composable
fun NotificationSettingsRoute(
    onBack: () -> Unit,
    viewModel: NotificationSettingsViewModel = viewModel(factory = NotificationSettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Android does not tell the app when notifications are switched off in Settings, so check
    // every time this screen is shown, including when the student comes back from Settings
    // (same pattern as the camera permission check in ScanScreen).
    var notificationsAllowed by remember { mutableStateOf(canShowReminders(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notificationsAllowed = canShowReminders(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Android 13+: ask at a meaningful moment, here when the student turns reminders on
    // (Concurrency and Services lecture, "Channels and the notification permission")
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setEnabled(true) else viewModel.onPermissionDenied()
    }

    // Opens SCPD's own page in the phone's notification settings
    val openNotificationSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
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
                    // Android's own "Allow notifications?" box when it can be shown; otherwise the settings page
                    if (needsNotificationPermission(context)) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else openNotificationSettings()
                }) { Text("Turn on") }
            },
            dismissButton = { TextButton(onClick = { popUpDismissed = true }) { Text("Not now") } },
        )
    }

    NotificationSettingsScreen(
        state = state,
        onToggle = { on ->
            if (on && needsNotificationPermission(context)) {
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setEnabled(on)
            }
        },
        onLead = viewModel::setLead,
        notificationsAllowed = notificationsAllowed,
        onOpenNotificationSettings = openNotificationSettings,
        onBack = onBack,
    )
}

/**
 * True when this phone will actually show our reminders: notifications are allowed for SCPD
 * (on Android 13+ that is the permission) and the "Event reminders" category is not switched off.
 */
private fun canShowReminders(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    val channel = context.getSystemService(NotificationManager::class.java)
        .getNotificationChannel(ReminderNotifications.CHANNEL_ID)
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

/** True on Android 13+ when the student has not allowed notifications yet. */
private fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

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
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Home") }
        Text("Notification settings", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Get a reminder before events you have booked. Tap it to open My bookings and your attendance pass.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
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
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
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
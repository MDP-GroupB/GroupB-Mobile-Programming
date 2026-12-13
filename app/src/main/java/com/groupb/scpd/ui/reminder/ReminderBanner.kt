package com.groupb.scpd.ui.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Everything about reminders on Home: the one-time "Never miss an event" prompt and the
 * "notifications are off" banner. Our own prompt comes first, and Android's Allow box only if the
 * student says yes, so a "Not now" does not use up Android's limited chances to ask
 * (lecture: ask at a meaningful moment, not at first launch).
 */
@Composable
fun RemindersOnHome(
    state: HomeRemindersState,
    onTurnOn: () -> Unit,        // switch reminders on
    onDismissPrompt: () -> Unit, // never show the prompt again
) {
    val context = LocalContext.current
    val askPermission = rememberNotificationPermissionRequest { granted ->
        if (granted) onTurnOn()   // refused: the prompt is already marked as seen, reminders stay off
    }

    if (state.showPrompt) {
        AlertDialog(
            onDismissRequest = onDismissPrompt,
            title = { Text("Never miss an event") },
            text = {
                Text(
                    "Get a reminder 1 hour before events you book. " +
                            "You can change this anytime in Notification settings.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (needsNotificationPermission(context)) {
                        onDismissPrompt()   // close our prompt; Android's Allow box comes next
                        askPermission()
                    } else {
                        onTurnOn()
                    }
                }) { Text("Turn on") }
            },
            dismissButton = { TextButton(onClick = onDismissPrompt) { Text("Not now") } },
        )
    }

    ReminderBannerHost(state.remindersOn)
}

/**
 * The banner at the top of Home. Shown only when the student turned reminders on but the phone
 * will not show them. A banner, not a pop-up, so it never blocks Home; ✕ hides it until the
 * app is opened again, and it disappears by itself once notifications are back on.
 */
@Composable
fun ReminderBannerHost(remindersOn: Boolean) {
    val context = LocalContext.current
    val allowed = rememberCanShowReminders()
    var dismissed by rememberSaveable { mutableStateOf(false) }
    // If Android won't show its Allow box any more (refused twice), the answer comes back "no" at once:
    // the student asked to turn notifications on, so take them to SCPD's notification settings instead.
    val askPermission = rememberNotificationPermissionRequest { granted ->
        if (!granted) openNotificationSettings(context)
    }

    if (remindersOn && !allowed && !dismissed) {
        ReminderBanner(
            onTurnOn = { turnOnNotifications(context, askPermission) },
            onDismiss = { dismissed = true },
        )
    }
}

/** How the banner looks: draws only, passes taps up. */
@Composable
fun ReminderBanner(onTurnOn: () -> Unit, onDismiss: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // A short headline first, so the point is clear at a glance; the details and the way out below
            Text(
                "You won't get event reminders",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                "Notifications are off for SCPD. Turn them on, or switch reminders off in " +
                        "Notification settings if you don't need them.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = onTurnOn) { Text("Turn on") }
            }
        }
    }
}
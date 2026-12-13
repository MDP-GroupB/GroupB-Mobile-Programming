package com.groupb.scpd.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.data.model.isAdmin
import com.groupb.scpd.data.model.isManager

/** Home after sign-in: shows only the tools this user's role allows (R6). */
@Composable
fun HomeScreen(
    profile: UserProfile,
    canScan: Boolean,      // event manager, president/VP or invited team member
    canReview: Boolean,    // event manager, president/VP or team member with Can review
    onDiscover: () -> Unit,
    onMyBookings: () -> Unit,
    onPass: () -> Unit,
    onPoints: () -> Unit = {},
    onReviewer: () -> Unit = {},
    onManageEvents: () -> Unit,
    onScanner: () -> Unit,
    onNotificationSettings: () -> Unit = {},
    onSignOut: () -> Unit,
    pendingUploadsBeforeSignOut: Int? = null,
    onConfirmSignOutWithPending: () -> Unit = onSignOut,
    onDismissSignOutWarning: () -> Unit = {},
    banner: @Composable () -> Unit = {},   // Area A: the "notifications are off" banner, shown only when needed
) {
    // Scrolls when the buttons don't fit (landscape, several roles, or the reminder banner showing),
    // and stays centred when they do: the column is at least as tall as the screen.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            banner()
            Text("Welcome, ${profile.name}", style = MaterialTheme.typography.headlineSmall)
            if (profile.isAdmin) {
                // Admin has no app screens: approvals and roles are done in the Firebase console.
                Text("Admin tasks are done in the Firebase console.")
            } else {
                Text("Student ID ${profile.maskedId}")

                Button(
                    onClick = onMyBookings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("My bookings")
                }

                Button(onClick = onDiscover, modifier = Modifier.fillMaxWidth()) { Text("Discover events") }
                Button(onClick = onPass, modifier = Modifier.fillMaxWidth()) { Text("My pass") }
                Button(onClick = onPoints, modifier = Modifier.fillMaxWidth()) { Text("My SCPD points") }
                if (profile.isManager) {
                    Button(onClick = onManageEvents, modifier = Modifier.fillMaxWidth()) { Text("Manage events") }
                }
                if (canScan) {
                    Button(onClick = onScanner, modifier = Modifier.fillMaxWidth()) { Text("Committee tools") }
                }
                if (canReview) {
                    Button(onClick = onReviewer, modifier = Modifier.fillMaxWidth()) { Text("Reviewer queue") }
                }
                // Area A (S13): event reminders on or off, and 1 hour or 1 day before
                OutlinedButton(onClick = onNotificationSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Notification settings")
                }
            }
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
        }
    }

    pendingUploadsBeforeSignOut?.let { count ->
        AlertDialog(
            onDismissRequest = onDismissSignOutWarning,
            title = { Text("Unsynced offline check-ins") },
            text = {
                Text(
                    "You have $count offline attendance check-in(s) not uploaded yet. " +
                        "They will stay saved on this phone and upload once you sign back in online."
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmSignOutWithPending) {
                    Text("Sign out anyway", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissSignOutWarning) {
                    Text("Stay signed in")
                }
            }
        )
    }
}
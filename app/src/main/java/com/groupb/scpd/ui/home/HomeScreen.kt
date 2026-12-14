package com.groupb.scpd.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.groupb.scpd.R
import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.data.model.isAdmin
import com.groupb.scpd.data.model.isManager
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.HeaderPill
import com.groupb.scpd.ui.common.HeaderShape
import com.groupb.scpd.ui.common.SectionLabel
import com.groupb.scpd.ui.common.StatusBadge
import com.groupb.scpd.ui.theme.SuccessDot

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
    onViewClubEvents: (() -> Unit)? = null,   // president/VP: view the club's proposals (null = not an officer)
    onNotificationSettings: () -> Unit = {},
    onSignOut: () -> Unit,
    pendingUploadsBeforeSignOut: Int? = null,
    onConfirmSignOutWithPending: () -> Unit = onSignOut,
    onDismissSignOutWarning: () -> Unit = {},
    summary: HomeSummary = HomeSummary(),
    banner: @Composable () -> Unit = {},   // Area A: the "notifications are off" banner, shown only when needed
) {
    var confirmingSignOut by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        HomeHeader(profile, onSignOut = { confirmingSignOut = true })

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (profile.isAdmin) {
                // Admin has no app screens: approvals and roles are done in the Firebase console.
                AppCard(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                    Text("Admin tasks are done in the Firebase console.", Modifier.padding(16.dp))
                }
            } else {
                // Sits half over the navy header
                SummaryCard(summary.points, onPoints, onPass, Modifier.offset(y = (-32).dp))

                Column(Modifier.offset(y = (-20).dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    banner()
                    SectionLabel("Quick actions")
                    NavCard(
                        R.drawable.ic_search, "Discover Events", "Browse upcoming club sessions", onDiscover,
                    )
                    NavCard(
                        R.drawable.ic_calendar, "My Bookings", "View your registered events", onMyBookings,
                        badge = summary.activeBookings?.takeIf { it > 0 }?.let { "$it Active" },
                    )
                    NavCard(R.drawable.ic_ticket, "My Pass", "Show entry QR code", onPass)
                    NavCard(R.drawable.ic_star, "My SCPD Points", "Track your activity points", onPoints)
                    if (profile.isManager) {
                        NavCard(R.drawable.ic_clipboard, "Manage Events", "Create and track proposals", onManageEvents)
                    }
                    if (!profile.isManager && onViewClubEvents != null) {
                        NavCard(R.drawable.ic_clipboard, "Club Events", "View your club's proposals", onViewClubEvents)
                    }
                    if (canScan) {
                        NavCard(R.drawable.ic_scan, "Committee Tools", "Scan attendance passes", onScanner)
                    }
                    if (canReview) {
                        NavCard(R.drawable.ic_check_circle, "Reviewer Queue", "Check attendance requests", onReviewer)
                    }
                    // Area A (S13): event reminders on or off, and 1 hour or 1 day before
                    NavCard(R.drawable.ic_bell, "Notification Settings", "Choose your event reminders", onNotificationSettings)
                }
            }
            Text(
                "University of Nottingham • SCPD Portal",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmingSignOut) {
        AlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            icon = { Icon(painterResource(R.drawable.ic_sign_out), contentDescription = null) },
            title = { Text("Sign out of SCPD?") },
            text = { Text("You will need to sign in again with your university account to open your event pass.") },
            confirmButton = {
                AppButton(onClick = {
                    confirmingSignOut = false
                    onSignOut()
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmingSignOut = false }) { Text("Cancel") } },
        )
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

/** The navy top of Home: app name, Sign out, greeting and student ID. */
@Composable
private fun HomeHeader(profile: UserProfile, onSignOut: () -> Unit) {
    val onNavy = MaterialTheme.colorScheme.onPrimary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary, HeaderShape)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 56.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(onNavy.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                    .border(1.dp, onNavy.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_shield), contentDescription = null, Modifier.size(16.dp), tint = onNavy)
            }
            Spacer(Modifier.width(10.dp))
            Text("SCPD Club", style = MaterialTheme.typography.titleMedium, color = onNavy, modifier = Modifier.weight(1f))
            HeaderPill("Sign out", onSignOut, iconEnd = R.drawable.ic_sign_out)
        }

        Spacer(Modifier.height(24.dp))
        Text(
            if (profile.isAdmin) "ADMIN" else "STUDENT PORTAL",
            style = MaterialTheme.typography.labelMedium,
            color = onNavy.copy(alpha = 0.75f),
        )
        Text("Welcome, ${profile.name}", style = MaterialTheme.typography.headlineSmall, color = onNavy)

        if (!profile.isAdmin) {
            Row(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .clip(CircleShape)
                    .background(onNavy.copy(alpha = 0.1f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(SuccessDot, CircleShape))
                Text("Student ID ${profile.maskedId}", style = MaterialTheme.typography.labelMedium, color = onNavy)
            }
        }
    }
}

/** Points balance on the left, a shortcut to the QR pass on the right. */
@Composable
private fun SummaryCard(points: Int?, onPoints: () -> Unit, onPass: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onPoints),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(R.drawable.ic_award)
                Column {
                    Text(
                        "SCPD Balance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${points ?: "—"} pts",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            VerticalDivider(Modifier.height(36.dp).padding(horizontal = 12.dp))
            AppButton(onClick = onPass) {
                Icon(painterResource(R.drawable.ic_qr), contentDescription = null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Show Pass")
            }
        }
    }
}

/** One row of the quick actions list: icon, title, short description and an arrow. */
@Composable
private fun NavCard(icon: Int, title: String, subtitle: String, onClick: () -> Unit, badge: String? = null) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(icon)
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    badge?.let { StatusBadge(it) }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The tinted square behind an icon. */
@Composable
private fun IconTile(icon: Int) {
    Box(
        modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

package com.groupb.scpd.ui.scanner

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.checkin.ScanResult

@Composable
fun ScanScreen(
    eventId: String,
    onBack: () -> Unit,
    onOpenManualAttendance: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val viewModel: ScanViewModel = viewModel(
        key = "scan_$eventId",
        factory = ScanViewModel.provideFactory(eventId)
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var useCameraMode by rememberSaveable { mutableStateOf(true) }
    var hasCameraPermission by rememberSaveable {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }
    var isPermissionPermanentlyDenied by rememberSaveable { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            isPermissionPermanentlyDenied = false
        } else {
            val activity = context.findActivity()
            isPermissionPermanentlyDenied = activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.CAMERA
                    )
        }
    }

    // Re-check camera permission if the user returns from Android Settings.
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = granted
                if (granted) {
                    isPermissionPermanentlyDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(useCameraMode) {
        if (useCameraMode && !hasCameraPermission && !hasRequestedPermission) {
            hasRequestedPermission = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    ScanContent(
        uiState = uiState,
        onCodeInputChanged = viewModel::onCodeInputChanged,
        onVerifyClick = viewModel::verifyPastedCode,
        onRefreshRoster = viewModel::refreshRoster,
        onOpenManualAttendance = onOpenManualAttendance,
        onSyncNow = viewModel::syncNow,
        onBack = onBack,
        useCameraMode = useCameraMode,
        onModeChanged = { useCameraMode = it },
        cameraSection = {
            if (hasCameraPermission) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .testTag("cameraPreviewCard")
                ) {
                    QrCameraPreview(
                        onQrScanned = viewModel::onQrScanned,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    text = "Point the camera at the student's QR pass.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cameraPermissionCard")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Camera permission needed",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isPermissionPermanentlyDenied) {
                                "Camera access is turned off for this app. Turn it on in Settings → Apps → Permissions, or use Paste Code."
                            } else {
                                "Allow camera access to scan student QR passes offline, or switch to Paste Code."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isPermissionPermanentlyDenied) {
                                Button(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    }
                                ) {
                                    Text("Open Settings")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                ) {
                                    Text("Allow Camera")
                                }
                            }
                            OutlinedButton(onClick = { useCameraMode = false }) {
                                Text("Use Paste Code")
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier
    )
}

@Composable
fun ScanContent(
    uiState: ScanUiState,
    onCodeInputChanged: (String) -> Unit,
    onVerifyClick: () -> Unit,
    onBack: () -> Unit,
    onRefreshRoster: () -> Unit = {},
    onOpenManualAttendance: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    useCameraMode: Boolean = false,
    onModeChanged: (Boolean) -> Unit = {},
    cameraSection: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val pendingCount = uiState.recentScans.count { it.syncState == "PENDING" }
    val verifiedCount = uiState.recentScans.count {
        it.syncState == "SYNCED_VERIFIED" || it.syncState == "SYNCED_NEEDS_REVIEW"
    }
    val duplicateCount = uiState.recentScans.count { it.syncState == "DUPLICATE" }
    val rejectedCount = uiState.recentScans.count { it.syncState == "REJECTED" }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scan Attendance",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = uiState.eventTitle.ifBlank { uiState.eventId },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.lastUpdatedAtMillis != null) {
                        Text(
                            text = "List updated at: ${formatRosterTime(uiState.lastUpdatedAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshRoster,
                        enabled = !uiState.isRefreshingRoster
                    ) {
                        Text(if (uiState.isRefreshingRoster) "Refreshing..." else "Refresh")
                    }
                    OutlinedButton(onClick = onBack) {
                        Text("Back")
                    }
                }
            }
        }

        if (uiState.isRosterOutdated) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF4D6),
                        contentColor = Color(0xFF1C1B1F)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanOutdatedListWarning")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Outdated list",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Downloaded before T-15 cut-off. Refresh for latest bookings.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        OutlinedButton(
                            onClick = onRefreshRoster,
                            enabled = !uiState.isRefreshingRoster
                        ) {
                            Text("Refresh")
                        }
                    }
                }
            }
        }

        if (uiState.rosterStatusMessage != null) {
            item {
                Text(
                    text = uiState.rosterStatusMessage,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = useCameraMode,
                    onClick = { onModeChanged(true) },
                    label = { Text("Camera QR") },
                    modifier = Modifier.testTag("cameraModeChip")
                )
                FilterChip(
                    selected = !useCameraMode,
                    onClick = { onModeChanged(false) },
                    label = { Text("Paste Code") },
                    modifier = Modifier.testTag("pasteModeChip")
                )
            }
        }

        if (useCameraMode) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cameraSection()
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = uiState.pastedCodeInput,
                        onValueChange = onCodeInputChanged,
                        label = { Text("Paste student pass code") },
                        placeholder = { Text("eventId|uid|slot|code") },
                        enabled = !uiState.isVerifying,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pasteCodeInput")
                    )

                    Button(
                        onClick = onVerifyClick,
                        enabled = uiState.pastedCodeInput.isNotBlank() && !uiState.isVerifying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("verifyCodeButton")
                    ) {
                        if (uiState.isVerifying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Verify & Check In")
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenManualAttendance,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("openManualCheckInButton")
            ) {
                Text("Manual Check-in (No Pass)")
            }
        }

        if (uiState.errorMessage != null) {
            item {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        uiState.lastResult?.let { result ->
            item {
                ScanResultBanner(
                    result = result,
                    isRefreshingRoster = uiState.isRefreshingRoster,
                    onRefreshRoster = onRefreshRoster,
                    onRequestManualReview = onOpenManualAttendance
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Attendance scans (${uiState.recentScans.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (pendingCount > 0) {
                    OutlinedButton(onClick = onSyncNow) {
                        Text("Sync now ($pendingCount)")
                    }
                }
            }
            if (uiState.recentScans.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pending: $pendingCount · Uploaded: $verifiedCount · Duplicate: $duplicateCount · Rejected: $rejectedCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (uiState.recentScans.isEmpty()) {
            item {
                Text(
                    text = "No students checked in yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(uiState.recentScans, key = { "${it.eventId}_${it.userId}" }) { record ->
                val (statusLabel, statusColor) = syncStateBadge(record.syncState)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = record.studentName,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (record.method == "manual") {
                                    "ID: ${record.maskedId} · Manual"
                                } else {
                                    "ID: ${record.maskedId}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun syncStateBadge(syncState: String): Pair<String, Color> = when (syncState) {
    "PENDING" -> "Pending upload" to MaterialTheme.colorScheme.secondary
    "SYNCED_VERIFIED" -> "Verified" to Color(0xFF1B7A3E)
    "SYNCED_NEEDS_REVIEW" -> "Needs review" to Color(0xFFB26A00)
    "DUPLICATE" -> "Duplicate" to MaterialTheme.colorScheme.onSurfaceVariant
    "REJECTED" -> "Rejected" to MaterialTheme.colorScheme.error
    else -> syncState to MaterialTheme.colorScheme.primary
}

@Composable
private fun ScanResultBanner(
    result: ScanResult,
    isRefreshingRoster: Boolean,
    onRefreshRoster: () -> Unit,
    onRequestManualReview: () -> Unit
) {
    val (containerColor, title, details) = when (result) {
        is ScanResult.Valid -> Triple(
            Color(0xFFDFF5E1),
            "Check-in Recorded (Offline)",
            "${result.studentName} (${result.maskedId})"
        )
        is ScanResult.AlreadyRecorded -> Triple(
            Color(0xFFFFF4D6),
            "Already Checked In",
            "${result.studentName} (${result.maskedId}) was already scanned."
        )
        ScanResult.InvalidFormat -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Invalid Code Format",
            "Not a valid student pass code."
        )
        ScanResult.WrongEvent -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Wrong Event",
            "This pass belongs to a different event."
        )
        ScanResult.OutsideWindow -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Check-in Window Closed",
            "Scanning is only allowed from 10 minutes before start until 30 minutes after."
        )
        is ScanResult.NotFound -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Booking Not Found",
            "No confirmed booking found for this student in the downloaded roster."
        )
        ScanResult.Expired -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Code Expired",
            "This 20-second pass code has expired. Ask the student to show the current code."
        )
        ScanResult.InvalidHash -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            "Invalid Pass Code",
            "The pass code could not be verified against the student's booking."
        )
    }

    val contentColor = when (result) {
        is ScanResult.Valid, is ScanResult.AlreadyRecorded -> Color(0xFF1C1B1F)
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanResultBanner")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = details, style = MaterialTheme.typography.bodyMedium)

            if (result is ScanResult.NotFound) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onRefreshRoster,
                        enabled = !isRefreshingRoster,
                        modifier = Modifier.testTag("notFoundRefreshButton")
                    ) {
                        Text(if (isRefreshingRoster) "Refreshing..." else "Refresh")
                    }
                    Button(
                        onClick = onRequestManualReview,
                        modifier = Modifier.testTag("requestManualReviewButton")
                    ) {
                        Text("Request manual review")
                    }
                }
            }
        }
    }
}
package com.groupb.scpd.ui.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun PrepareScannerScreen(
    modifier: Modifier = Modifier,
    onStartScanning: (String) -> Unit = {}
) {
    val viewModel: PrepareScannerViewModel = viewModel(factory = PrepareScannerViewModel.Factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    PrepareScannerContent(
        uiState = uiState,
        onEventIdChanged = viewModel::onEventIdChanged,
        onPrepareClick = viewModel::prepareScanner,
        onStartScanning = { onStartScanning(uiState.eventIdInput.trim()) },
        modifier = modifier
    )
}

@Composable
fun PrepareScannerContent(
    uiState: PrepareScannerUiState,
    onEventIdChanged: (String) -> Unit,
    onPrepareClick: () -> Unit,
    onStartScanning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasCachedRoster = uiState.cachedCount > 0 || uiState.lastUpdatedAtMillis != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Prepare Committee Scanner",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = "Download confirmed student bookings before check-in opens so QR verification works offline.",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedTextField(
            value = uiState.eventIdInput,
            onValueChange = onEventIdChanged,
            label = { Text("Event ID") },
            singleLine = true,
            enabled = !uiState.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("eventIdInput")
        )

        Button(
            onClick = onPrepareClick,
            enabled = uiState.eventIdInput.isNotBlank() && !uiState.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prepareScannerButton")
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text(if (hasCachedRoster) "Refresh Roster" else "Download Roster for Offline Scanning")
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Offline Roster Status",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Cached bookings in Room: ${uiState.cachedCount}",
                    style = MaterialTheme.typography.bodyLarge
                )
                if (uiState.lastUpdatedAtMillis != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "List updated at: ${formatRosterTime(uiState.lastUpdatedAtMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("listUpdatedAtText")
                    )
                }
                if (uiState.postCutoffSyncScheduled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Auto-refresh scheduled after T-15 booking cut-off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (uiState.isOutdated) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4D6)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("outdatedListWarning")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Outdated list",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "This roster was downloaded before the T-15 booking cut-off. Refresh after cut-off to include late bookings or cancellations.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onPrepareClick,
                        enabled = !uiState.isLoading
                    ) {
                        Text("Refresh")
                    }
                }
            }
        }

        if (uiState.statusMessage != null) {
            Text(
                text = uiState.statusMessage,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (uiState.errorMessage != null) {
            Text(
                text = uiState.errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        if (uiState.cachedCount > 0 && uiState.eventIdInput.isNotBlank()) {
            Button(
                onClick = onStartScanning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Proceed to Scanner")
            }
        }
    }
}

internal fun formatRosterTime(millis: Long): String {
    val formatter = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    }
    return formatter.format(Date(millis))
}
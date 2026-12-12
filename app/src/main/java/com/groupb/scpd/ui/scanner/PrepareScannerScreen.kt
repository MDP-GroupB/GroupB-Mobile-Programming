package com.groupb.scpd.ui.scanner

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.checkin.ScannerEventPreview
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
        onFindEventClick = viewModel::findEvent,
        onConfirmEventClick = viewModel::confirmAndDownloadRoster,
        onRefreshRosterClick = viewModel::refreshCachedRoster,
        onStartScanning = { onStartScanning(uiState.confirmedEventId ?: uiState.eventIdInput.trim()) },
        modifier = modifier
    )
}

@Composable
fun PrepareScannerContent(
    uiState: PrepareScannerUiState,
    onEventIdChanged: (String) -> Unit,
    onFindEventClick: () -> Unit,
    onConfirmEventClick: () -> Unit,
    onRefreshRosterClick: () -> Unit,
    onStartScanning: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusy = uiState.isSearching || uiState.isDownloading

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
            text = "Enter the event code, confirm the event details, and download the roster so QR verification works offline.",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedTextField(
            value = uiState.eventIdInput,
            onValueChange = onEventIdChanged,
            label = { Text("Event ID") },
            singleLine = true,
            enabled = !isBusy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onFindEventClick() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("eventIdInput")
        )

        Button(
            onClick = onFindEventClick,
            enabled = uiState.eventIdInput.isNotBlank() && !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("findEventButton")
        ) {
            if (uiState.isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Find Event")
            }
        }

        uiState.foundEvent?.let { preview ->
            EventConfirmationCard(
                preview = preview,
                isConfirmed = uiState.isConfirmed,
                isDownloading = uiState.isDownloading,
                onClick = onConfirmEventClick
            )
        }

        if (uiState.isConfirmed || uiState.hasSavedRoster) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Offline Roster Status",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (uiState.cachedEventTitle != null) {
                        Text(
                            text = "Event: ${uiState.cachedEventTitle}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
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
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFF4D6),
                        contentColor = Color(0xFF1C1B1F)
                    ),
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
                            onClick = onRefreshRosterClick,
                            enabled = !isBusy
                        ) {
                            Text("Refresh")
                        }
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

        if (uiState.hasSavedRoster) {
            Button(
                onClick = onStartScanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("proceedToScannerButton")
            ) {
                Text("Proceed to Scanner")
            }
        }
    }
}

@Composable
private fun EventConfirmationCard(
    preview: ScannerEventPreview,
    isConfirmed: Boolean,
    isDownloading: Boolean,
    onClick: () -> Unit
) {
    OutlinedCard(
        onClick = onClick,
        enabled = !isDownloading,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eventConfirmationCard")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (isConfirmed) "Event confirmed" else "Is this the right event?",
                style = MaterialTheme.typography.labelLarge,
                color = if (isConfirmed) Color(0xFF1B7A3E) else MaterialTheme.colorScheme.primary
            )
            Text(
                text = preview.title,
                style = MaterialTheme.typography.titleMedium
            )
            if (preview.clubName.isNotBlank()) {
                Text(
                    text = "Club: ${preview.clubName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (preview.startTimeMillis > 0L) {
                Text(
                    text = formatEventTimeRange(preview.startTimeMillis, preview.endTimeMillis),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDownloading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Downloading roster...",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = if (isConfirmed) {
                            "Tap card to refresh roster"
                        } else {
                            "Tap this card to confirm and download roster"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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

private fun formatEventTimeRange(startMillis: Long, endMillis: Long): String {
    val startText = formatRosterTime(startMillis)
    if (endMillis <= startMillis) return startText

    val tz = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).apply { timeZone = tz }
    return if (dayFmt.format(Date(startMillis)) == dayFmt.format(Date(endMillis))) {
        val timeFmt = SimpleDateFormat("h:mm a", Locale.ENGLISH).apply { timeZone = tz }
        "$startText – ${timeFmt.format(Date(endMillis))}"
    } else {
        "$startText – ${formatRosterTime(endMillis)}"
    }
}
package com.groupb.scpd.ui.scanner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.checkin.ScannerEventPreview
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.theme.Success
import com.groupb.scpd.ui.theme.WarningContainer

@Composable
fun PrepareScannerScreen(
    modifier: Modifier = Modifier,
    onStartScanning: (String) -> Unit = {},
    onBack: () -> Unit = {},
    // Area A: the club's own events with their IDs, for the manager, president and VP only
    clubEvents: @Composable (onUseEventId: (String) -> Unit) -> Unit = {},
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
        onBack = onBack,
        modifier = modifier,
        topContent = {
            clubEvents { eventId ->
                viewModel.onEventIdChanged(eventId)
                viewModel.findEvent()   // shows the confirmation card straight away
            }
        },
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
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    topContent: @Composable () -> Unit = {},
) {
    val isBusy = uiState.isSearching || uiState.isDownloading

    AppScreen(title = "Committee Scanner", modifier = modifier, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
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

            AppButton(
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

            // The club's event list (manager/president/VP) sits under Find Event and disappears once an
            // event is found, so only that one event shows. Changing the ID brings the list back.
            if (uiState.foundEvent == null && !uiState.isConfirmed) {
                topContent()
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
                AppCard(modifier = Modifier.fillMaxWidth()) {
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
                    AppCard(
                        containerColor = WarningContainer,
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
                            AppOutlinedButton(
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
                AppButton(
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
}

@Composable
private fun EventConfirmationCard(
    preview: ScannerEventPreview,
    isConfirmed: Boolean,
    isDownloading: Boolean,
    onClick: () -> Unit
) {
    AppCard(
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
                color = if (isConfirmed) Success else MaterialTheme.colorScheme.primary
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

internal fun formatRosterTime(millis: Long): String =
    ScpdDateTime.formatDateTime(millis)

private fun formatEventTimeRange(startMillis: Long, endMillis: Long): String =
    ScpdDateTime.formatDateTimeRange(startMillis, endMillis)
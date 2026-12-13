package com.groupb.scpd.ui.scanner

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.ManualAttendanceRules
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.theme.SuccessContainer

@Composable
fun ManualAttendanceScreen(
    eventId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewModel: ManualAttendanceViewModel = viewModel(
        key = "manual_$eventId",
        factory = ManualAttendanceViewModel.provideFactory(eventId)
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ManualAttendanceContent(
        uiState = uiState,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onSelectStudent = viewModel::onSelectStudent,
        onClearSelection = viewModel::onClearSelection,
        onReasonChanged = viewModel::onReasonChanged,
        onIdCheckMethodChanged = viewModel::onIdCheckMethodChanged,
        onSubmit = viewModel::submitManualRequest,
        onBack = onBack,
        modifier = modifier
    )
}

@Composable
fun ManualAttendanceContent(
    uiState: ManualAttendanceUiState,
    onSearchQueryChanged: (String) -> Unit,
    onSelectStudent: (CachedBookingForCheck) -> Unit,
    onClearSelection: () -> Unit,
    onReasonChanged: (String) -> Unit,
    onIdCheckMethodChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppScreen(title = "Manual Check-in Request", modifier = modifier, onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = uiState.eventTitle.ifBlank { uiState.eventId },
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = "For booked students who cannot show a QR pass. Saved offline and sent to the reviewer queue.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (uiState.submittedMessage != null) {
                AppCard(
                    containerColor = SuccessContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manualSubmittedBanner")
                ) {
                    Text(
                        text = uiState.submittedMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (uiState.errorMessage != null) {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag("manualErrorText")
                )
            }

            when {
                uiState.isLoading -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                uiState.selectedStudent == null -> {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChanged,
                        label = { Text("Search booked student (name or masked ID)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manualSearchInput")
                    )

                    Text(
                        text = "Not on the list? Go back and tap Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val filtered = uiState.filteredRoster
                    if (filtered.isEmpty()) {
                        Text(
                            text = if (uiState.roster.isEmpty()) {
                                "No confirmed bookings cached for this event."
                            } else {
                                "No matching student found in the offline roster."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "Select a booked student (${filtered.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { it.userId }) { booking ->
                                val alreadyRecorded = booking.userId in uiState.alreadyRecordedUserIds
                                AppCard(
                                    onClick = { onSelectStudent(booking) },
                                    enabled = !alreadyRecorded,
                                    modifier = Modifier.fillMaxWidth()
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
                                                text = booking.studentName,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "ID: ${booking.maskedId}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = if (alreadyRecorded) "Already recorded" else "Select",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (alreadyRecorded) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val student = uiState.selectedStudent
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AppCard(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Selected student",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = student.studentName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "ID: ${student.maskedId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(
                                    onClick = onClearSelection,
                                    enabled = !uiState.isSubmitting
                                ) {
                                    Text("Change")
                                }
                            }
                        }

                        Text(
                            text = "Reason (required)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ManualAttendanceRules.PRESET_REASONS.forEach { preset ->
                                FilterChip(
                                    selected = uiState.reason == preset,
                                    onClick = { onReasonChanged(preset) },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.reason,
                            onValueChange = onReasonChanged,
                            label = { Text("Reason") },
                            placeholder = { Text("e.g. Phone battery died") },
                            enabled = !uiState.isSubmitting,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manualReasonInput")
                        )

                        Text(
                            text = "How ID was checked (required)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ManualAttendanceRules.PRESET_ID_CHECK_METHODS.forEach { preset ->
                                FilterChip(
                                    selected = uiState.idCheckMethod == preset,
                                    onClick = { onIdCheckMethodChanged(preset) },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.idCheckMethod,
                            onValueChange = onIdCheckMethodChanged,
                            label = { Text("ID check method") },
                            placeholder = { Text("e.g. Student card checked") },
                            enabled = !uiState.isSubmitting,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manualIdCheckInput")
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        AppButton(
                            onClick = onSubmit,
                            enabled = !uiState.isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("submitManualRequestButton")
                        ) {
                            if (uiState.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Submit for Review")
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.groupb.scpd.domain.booking.BookedEvent
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.LoadingContent
import com.groupb.scpd.ui.common.StatusBadge
import com.groupb.scpd.ui.theme.Danger
import com.groupb.scpd.ui.theme.DangerContainer
import com.groupb.scpd.ui.theme.Success
import com.groupb.scpd.ui.theme.SuccessContainer

@Composable
fun MyBookingsScreen(
    viewModel: MyBookingsViewModel,
    onBack: () -> Unit
) {

    val uiState by viewModel.state.collectAsStateWithLifecycle()

    val bookings = uiState.bookings
    val isLoading = uiState.isLoading
    val errorMessage = uiState.errorMessage
    val cancellingId = uiState.cancellingId
    val cancellationMessage = uiState.cancellationMessage

    var pendingCancel by remember {
        mutableStateOf<BookedEvent?>(null)
    }

    AppScreen(title = "My Bookings", onBack = onBack) {
        when {
            isLoading -> LoadingContent()

            errorMessage != null -> Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(20.dp)
            )

            else -> LazyColumn(
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                cancellationMessage?.let { message -> item { Text(message) } }

                if (bookings.isEmpty()) {
                    item { Text("You have no confirmed bookings yet.") }
                }

                items(bookings, key = { it.id }) { booking ->
                    AppCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    StatusBadge(ScpdDateTime.formatDateTime(booking.startMillis))
                                }
                                // SQA F05: a cancelled event must not look confirmed
                                if (booking.eventCancelled) StatusBadge("Cancelled", DangerContainer, Danger)
                                else StatusBadge("Confirmed", SuccessContainer, Success)
                            }
                            Text(booking.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                booking.venue,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (booking.eventCancelled) {
                                Text(
                                    "The organiser cancelled this event. It will not take place.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Danger
                                )
                            } else {
                                AppOutlinedButton(
                                    onClick = { pendingCancel = booking },
                                    enabled = cancellingId == null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        if (cancellingId == booking.id) "Cancelling..." else "Cancel Booking"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    val selectedBooking = pendingCancel

    if (selectedBooking != null) {
        AlertDialog(
            onDismissRequest = {
                pendingCancel = null
            },
            title = {
                Text("Cancel Booking")
            },
            text = {
                Text("Cancel ${selectedBooking.title}?")
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCancel = null
                        viewModel.cancelBooking(selectedBooking.id)
                    }
                ) {
                    Text("Confirm")
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        pendingCancel = null
                    }
                ) {
                    Text("Back")
                }
            }
        )
    }
}
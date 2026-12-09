package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.groupb.scpd.domain.booking.BookedEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp)
    ) {
        Text(
            "My bookings",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(Modifier.height(16.dp))

        OutlinedButton(onClick = onBack) {
            Text("Back")
        }

        Spacer(Modifier.height(24.dp))

        if (cancellationMessage != null) {
            Text(cancellationMessage ?: "")
            Spacer(Modifier.height(12.dp))
        }
        when {
            isLoading -> CircularProgressIndicator()

            errorMessage != null -> Text(
                text = errorMessage ?: "",
                color = MaterialTheme.colorScheme.error
            )

            bookings.isEmpty() -> Text(
                "You have no confirmed bookings yet."
            )

            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(bookings, key = { it.id }) { booking ->
                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                booking.title,
                                style = MaterialTheme.typography.titleMedium
                            )

                            Spacer(Modifier.height(8.dp))

                            Text("Venue: ${booking.venue}")

                            val dateFormatter = SimpleDateFormat(
                                "dd MMM yyyy, h:mm a",
                                Locale.ENGLISH
                            ).apply {
                                timeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
                            }

                            val date = dateFormatter.format(Date(booking.startMillis))

                            Text("Date: $date")
                            Text("Status: Confirmed")
                                Spacer(Modifier.height(12.dp))

                                OutlinedButton(
                                    onClick = {
                                        pendingCancel = booking
                                    },
                                    enabled = cancellingId == null
                                ) {
                                    Text(
                                        if (cancellingId == booking.id)
                                            "Cancelling..."
                                        else
                                            "Cancel Booking"
                                    )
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
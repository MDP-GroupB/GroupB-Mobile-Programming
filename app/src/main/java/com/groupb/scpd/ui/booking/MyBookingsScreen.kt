package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.platform.LocalContext
import com.groupb.scpd.ScpdApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.groupb.scpd.domain.booking.BookedEvent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
@Composable
fun MyBookingsScreen(
    viewModel: MyBookingsViewModel,
    onBack: () -> Unit
) {
    val app = LocalContext.current.applicationContext as ScpdApp

    val uiState by viewModel.state.collectAsStateWithLifecycle()

    val bookings = uiState.bookings
    val isLoading = uiState.isLoading
    val errorMessage = uiState.errorMessage
    val cancellingId = uiState.cancellingId
    val cancellationMessage = uiState.cancellationMessage

    var pendingCancel by remember {
        mutableStateOf<BookedEvent?>(null)
    }

    // 原来的 Column(...) 从这里继续


    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp)
    ) {
        Text(
            "My Bookings",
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
                            if (app.isLocalEmulatorMode) {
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
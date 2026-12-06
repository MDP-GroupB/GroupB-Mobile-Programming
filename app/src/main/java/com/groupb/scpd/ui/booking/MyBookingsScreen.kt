package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.platform.LocalContext
import com.groupb.scpd.ScpdApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
private data class BookedEventItem(
    val id: String,
    val title: String,
    val venue: String,
    val startMillis: Long
)

@Composable
fun MyBookingsScreen(
    onBack: () -> Unit
) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid
    val app = LocalContext.current.applicationContext as ScpdApp
    val bookingRepository = remember(app) {
        app.container.bookingRepository
    }
    val scope = rememberCoroutineScope()

    var pendingCancel by remember(uid) {
        mutableStateOf<BookedEventItem?>(null)
    }
    var cancellingId by remember(uid) {
        mutableStateOf<String?>(null)
    }
    var cancellationMessage by remember(uid) {
        mutableStateOf<String?>(null)
    }
    var bookings by remember(uid) {
        mutableStateOf<List<BookedEventItem>>(emptyList())
    }
    var isLoading by remember(uid) { mutableStateOf(true) }
    var errorMessage by remember(uid) {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(uid) {
        isLoading = true
        errorMessage = null
        bookings = emptyList()

        if (uid == null) {
            errorMessage = "Please sign in first."
            isLoading = false
            return@LaunchedEffect
        }

        try {
            val db = FirebaseFirestore.getInstance()

            val schedule = db.collection("bookingSchedules")
                .document(uid)
                .get()
                .await()

            val entries =
                (schedule.get("confirmedEvents") as? List<*>)
                    ?.mapNotNull { it as? Map<*, *> }
                    ?: emptyList()

            val loaded = mutableListOf<BookedEventItem>()

            for (entry in entries) {
                val eventId = entry["eventId"] as? String
                    ?: continue

                val eventDoc = db.collection("events")
                    .document(eventId)
                    .get()
                    .await()

                val fallbackStart =
                    (entry["startTimeMillis"] as? Number)
                        ?.toLong() ?: 0L

                loaded.add(
                    BookedEventItem(
                        id = eventId,
                        title = eventDoc.getString("title")
                            ?: eventId,
                        venue = eventDoc.getString("venue")
                            ?: "Unknown venue",
                        startMillis = eventDoc
                            .getTimestamp("startTime")
                            ?.toDate()?.time ?: fallbackStart
                    )
                )
            }

            bookings = loaded.sortedBy { it.startMillis }
        } catch (e: Exception) {
            errorMessage = e.message ?: "Failed to load bookings."
        } finally {
            isLoading = false
        }
    }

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
                        cancellingId = selectedBooking.id
                        cancellationMessage = null

                        scope.launch {
                            try {
                                val result = bookingRepository.cancelBooking(
                                    selectedBooking.id
                                )
                                result.fold(
                                    onSuccess = {
                                        bookings = bookings.filterNot {
                                            it.id == selectedBooking.id
                                        }
                                        cancellationMessage =
                                            "Booking cancelled."
                                    },
                                    onFailure = {
                                        cancellationMessage =
                                            "Cancellation failed: ${it.message}"
                                    }
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                cancellationMessage =
                                    "Cancellation failed: ${e.message}"
                            } finally {
                                cancellingId = null
                            }
                        }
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
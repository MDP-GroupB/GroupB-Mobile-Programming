package com.groupb.scpd.ui.booking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.groupb.scpd.domain.booking.Event
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone
import androidx.lifecycle.compose.collectAsStateWithLifecycle
@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onEventClick: (Event) -> Unit
) {

    var searchQuery by remember { mutableStateOf("") }
    var selectedClub by remember {
        mutableStateOf("All clubs")
    }

    val uiState by viewModel.state.collectAsStateWithLifecycle()

    val events = uiState.events
    val isLoading = uiState.isLoading
    val errorMessage = uiState.errorMessage

    val clubs = listOf("All clubs") +
            events.map { it.clubName }.distinct().sorted()

    val filteredEvents = events.filter { event ->
        val matchesSearch =
            event.title.contains(
                searchQuery,
                ignoreCase = true
            ) || event.clubName.contains(
                searchQuery,
                ignoreCase = true
            )

        val matchesClub =
            selectedClub == "All clubs" ||
                    event.clubName == selectedClub

        matchesSearch && matchesClub
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(16.dp)
    ) {
        Text(
            text = "Discover Events",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search events or clubs") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(clubs) { club ->
                FilterChip(
                    selected = selectedClub == club,
                    onClick = { selectedClub = club },
                    label = { Text(club) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isLoading -> {
                CircularProgressIndicator()
            }

            errorMessage != null -> {
                Text(
                    text = "Failed to load events: $errorMessage",
                    color = MaterialTheme.colorScheme.error
                )
            }

            filteredEvents.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No approved events found.",
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement =
                        Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        filteredEvents,
                        key = { it.id }
                    ) { event ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onEventClick(event)
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme
                                        .typography.titleLarge
                                )

                                Spacer(
                                    modifier = Modifier.height(6.dp)
                                )

                                Text("Organiser: ${event.clubName}")
                                Text("Venue: ${event.venue}")

                                val formattedDate =
                                    DateFormat.getDateTimeInstance()
                                        .apply {
                                            timeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
                                        }
                                        .format(
                                            Date(event.startTimeMillis)
                                        )


                                Text("Date: $formattedDate")

                                val placesLeft =
                                    (event.capacity - event.bookedCount)
                                        .coerceAtLeast(0)

                                Text("Places left: $placesLeft")
                                Text(
                                    "Points: ${event.points ?: "TBD"}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


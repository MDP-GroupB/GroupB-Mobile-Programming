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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.domain.common.ScpdDateTime

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onEventClick: (Event) -> Unit
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    DiscoverContent(
        uiState = uiState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onClubSelected = viewModel::onClubSelected,
        onEventClick = onEventClick,
        onClearFilters = viewModel::clearFilters,
    )
}

@Composable
fun DiscoverContent(
    uiState: DiscoverUiState,
    onSearchQueryChange: (String) -> Unit,
    onClubSelected: (String) -> Unit,
    onEventClick: (Event) -> Unit,
    onClearFilters: () -> Unit = {},
) {
    val clubs = uiState.clubs
    val filteredEvents = uiState.filteredEvents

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
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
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
                    selected = uiState.selectedClub == club,
                    onClick = { onClubSelected(club) },
                    label = { Text(club) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            uiState.isLoading -> {
                CircularProgressIndicator()
            }

            uiState.errorMessage != null -> {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error
                )
            }

            filteredEvents.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No events found",
                            textAlign = TextAlign.Center
                        )
                        if (uiState.hasActiveFilters) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onClearFilters) {
                                Text("Clear filters")
                            }
                        }
                    }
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

                                Text("Date: ${ScpdDateTime.formatDateTime(event.startTimeMillis)}")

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

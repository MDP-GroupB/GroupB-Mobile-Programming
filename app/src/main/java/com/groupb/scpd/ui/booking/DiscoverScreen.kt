package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.LoadingContent
import com.groupb.scpd.ui.common.StatusBadge

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onEventClick: (Event) -> Unit,
    onBack: () -> Unit = {},
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    DiscoverContent(
        uiState = uiState,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onClubSelected = viewModel::onClubSelected,
        onEventClick = onEventClick,
        onClearFilters = viewModel::clearFilters,
        onBack = onBack,
    )
}

@Composable
fun DiscoverContent(
    uiState: DiscoverUiState,
    onSearchQueryChange: (String) -> Unit,
    onClubSelected: (String) -> Unit,
    onEventClick: (Event) -> Unit,
    onClearFilters: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    val clubs = uiState.clubs
    val filteredEvents = uiState.filteredEvents

    AppScreen(title = "Discover Events", onBack = onBack) {
        Column(
            modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Search events or clubs") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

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
        }

        when {
            uiState.isLoading -> LoadingContent()

            uiState.errorMessage != null -> {
                Text(
                    text = uiState.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(20.dp)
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
                            AppOutlinedButton(onClick = onClearFilters) {
                                Text("Clear filters")
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredEvents, key = { it.id }) { event ->
                        EventCard(event, onClick = { onEventClick(event) })
                    }
                }
            }
        }
    }
}

/** One event in the list. */
@Composable
private fun EventCard(event: Event, onClick: () -> Unit) {
    val placesLeft = (event.capacity - event.bookedCount).coerceAtLeast(0)

    AppCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = ScpdDateTime.formatDateTime(event.startTimeMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(event.points?.let { "+$it pts" } ?: "Points TBD")
            }
            Text(event.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "${event.clubName}\n${event.venue} • $placesLeft places left",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

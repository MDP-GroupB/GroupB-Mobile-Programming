
package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.domain.common.ScpdDateTime

@Composable
fun EventDetailsScreen(
    event: Event,
    onBack: () -> Unit,
    onBook: () -> Unit,
    isBooking: Boolean = false,
    bookingMessage: String? = null

) {
    val placesLeft = (event.capacity - event.bookedCount)
        .coerceAtLeast(0)

    val startDate = ScpdDateTime.formatDateTime(event.startTimeMillis)
    val endDate = ScpdDateTime.formatDateTime(event.endTimeMillis)

    val cutoffMillis = if (event.bookingCutoffMillis > 0L) {
        event.bookingCutoffMillis
    } else {
        event.startTimeMillis - 15 * 60 * 1000L
    }

    val bookingOpen = event.status == "approved" &&
            placesLeft > 0 &&
            System.currentTimeMillis() < cutoffMillis

    val bookingButtonLabel = when {
        event.status != "approved" -> "Booking unavailable"
        placesLeft <= 0 -> "Event full"
        System.currentTimeMillis() >= cutoffMillis -> "Booking closed"
        isBooking -> "Booking..."
        else -> "Book this event"
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onBack) {
            Text("← Back to events")
        }

        Text(
            text = event.title,
            style = MaterialTheme.typography.headlineMedium
        )

        HorizontalDivider()

        Text(
            text = "Organiser: ${event.clubName}"
        )

        Text(
            text = "Description",
            style = MaterialTheme.typography.titleMedium
        )
        Text(event.description.ifBlank { "No description provided." })

        Text("Venue: ${event.venue}")
        Text("Start: $startDate")
        Text("End: $endDate")
        Text("Booking closes: ${ScpdDateTime.formatDateTime(cutoffMillis)} (15 minutes before the start)")

        Text(
            text = "Places left: $placesLeft / ${event.capacity}"
        )

        Text("Points: ${event.points ?: "TBD"}")

        Text(
            text = "Status: ${event.status}"
        )

        HorizontalDivider()

        Button(
            onClick = onBook,
            enabled = bookingOpen && !isBooking,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(bookingButtonLabel)
        }
        if (event.status == "approved" && System.currentTimeMillis() >= cutoffMillis) {
            Text(
                "Booking closed 15 minutes before the start, so the committee's check-in list is final. " +
                        "You can still attend, but s-CPD points are only given for booked places.",
                style = MaterialTheme.typography.bodySmall
            )
        }


        if (bookingMessage != null) {
            Text(
                text = bookingMessage,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

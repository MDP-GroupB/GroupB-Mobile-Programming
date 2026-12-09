
package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

@Composable
fun EventDetailsScreen(
    event: Event,
    onBack: () -> Unit,
    onBook: () -> Unit,
    bookingReady: Boolean = false,
    isBooking: Boolean = false,
    bookingMessage: String? = null

) {
    val placesLeft = (event.capacity - event.bookedCount)
        .coerceAtLeast(0)

    val dateFormatter = DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT
    ).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")
    }


    val startDate = dateFormatter.format(Date(event.startTimeMillis))
    val endDate = dateFormatter.format(Date(event.endTimeMillis))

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
        !bookingReady -> "Booking unavailable"
        isBooking -> "Booking..."
        else -> "Book this event"
    }


    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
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
            enabled = bookingReady && bookingOpen && !isBooking,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(bookingButtonLabel)
        }


        if (bookingMessage != null) {
            Text(
                text = bookingMessage,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

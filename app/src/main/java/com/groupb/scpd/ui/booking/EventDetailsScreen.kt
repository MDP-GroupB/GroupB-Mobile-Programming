
package com.groupb.scpd.ui.booking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.groupb.scpd.domain.booking.Event
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.ui.common.AppButton
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.SectionLabel
import com.groupb.scpd.ui.common.StatusBadge
import com.groupb.scpd.ui.theme.Success
import com.groupb.scpd.ui.theme.White

@Composable
fun EventDetailsScreen(
    event: Event,
    onBack: () -> Unit,
    onBook: () -> Unit,
    isBooking: Boolean = false,
    bookingMessage: String? = null,
    isBooked: Boolean = false,              // this student already has a place
    onMyBookings: () -> Unit = {}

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
        isBooked -> "Booked \u2713"
        event.status != "approved" -> "Booking unavailable"
        placesLeft <= 0 -> "Event full"
        System.currentTimeMillis() >= cutoffMillis -> "Booking closed"
        isBooking -> "Booking..."
        else -> "Book this event"
    }


    AppScreen(title = "Event Details", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(event.points?.let { "+$it pts" } ?: "Points TBD")
                        StatusBadge("Status: ${event.status}")
                    }
                    Text(text = event.title, style = MaterialTheme.typography.headlineSmall)
                    Text("Organiser: ${event.clubName}")
                    Text("Venue: ${event.venue}")
                    Text("Start: $startDate")
                    Text("End: $endDate")
                    Text("Booking closes: ${ScpdDateTime.formatDateTime(cutoffMillis)} (15 minutes before the start)")
                    Text("Places left: $placesLeft / ${event.capacity}")
                }
            }

            SectionLabel("Description")
            AppCard(Modifier.fillMaxWidth()) {
                Text(event.description.ifBlank { "No description provided." }, Modifier.padding(16.dp))
            }

            AppButton(
                onClick = onBook,
                enabled = bookingOpen && !isBooking && !isBooked,
                modifier = Modifier.fillMaxWidth(),
                // Booked: keep the button green (not the grey "disabled" look) so the student sees it worked.
                colors = if (isBooked) ButtonDefaults.buttonColors(
                    disabledContainerColor = Success,
                    disabledContentColor = White
                ) else ButtonDefaults.buttonColors()
            ) {
                Text(bookingButtonLabel)
            }
            if (isBooked) {
                AppOutlinedButton(
                    onClick = onMyBookings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("My bookings")
                }
            }
            if (!isBooked && event.status == "approved" && System.currentTimeMillis() >= cutoffMillis) {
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
}

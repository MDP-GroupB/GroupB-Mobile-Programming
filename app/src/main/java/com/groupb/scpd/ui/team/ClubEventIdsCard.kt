package com.groupb.scpd.ui.team

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.groupb.scpd.data.access.ClubEvent
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.EventIdRow

/**
 * "Your club's events" on Prepare scanner, for the club's manager, president and VP:
 * each approved event with its ID (Copy, to send to the committee) and "Use this event".
 * Shows nothing when the list is empty, e.g. for an ordinary committee member.
 */
@Composable
fun ClubEventIdsCard(events: List<ClubEvent>, onUse: (String) -> Unit) {
    if (events.isEmpty()) return
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your club's events", style = MaterialTheme.typography.titleMedium)
            Text(
                "Only your club's manager, president and VP see this. Copy an ID to send to your committee, " +
                        "or tap Use this event to fill it in here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            events.forEachIndexed { index, event ->
                if (index > 0) HorizontalDivider()
                Text(event.title, style = MaterialTheme.typography.bodyLarge)
                event.startMillis?.let {
                    Text(
                        ScpdDateTime.formatDateTime(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                EventIdRow(event.id)
                TextButton(onClick = { onUse(event.id) }) { Text("Use this event") }
            }
        }
    }
}
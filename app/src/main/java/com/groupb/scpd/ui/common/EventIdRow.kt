package com.groupb.scpd.ui.common

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily

/**
 * An event ID with a Copy button, so the club can send it to the committee, who type it into
 * Prepare scanner. Shown only to the club's event manager, president and VP (never on student
 * screens). The ID is not a secret: scanning is still only allowed for the event's team, which
 * the Security Rules check on every upload.
 */
@Composable
fun EventIdRow(eventId: String, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Event ID (for the scanner)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Selectable as well, in case the student prefers long-press → Copy
            SelectionContainer {
                Text(eventId, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            }
        }
        TextButton(onClick = {
            clipboard.setText(AnnotatedString(eventId))
            Toast.makeText(context, "Event ID copied", Toast.LENGTH_SHORT).show()
        }) { Text("Copy") }
    }
}
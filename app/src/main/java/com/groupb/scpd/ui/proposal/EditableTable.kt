package com.groupb.scpd.ui.proposal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * One column of an EditableTable: its heading, how to read its value from a row,
 * and how to make a changed copy of the row. Rows are data classes, so `set` uses copy().
 */
class TableColumn<T>(
    val label: String,
    val get: (T) -> String,
    val set: (T, String) -> T,
    val keyboard: KeyboardType = KeyboardType.Text,
    val required: Boolean = true,      // a required box turns red when the page has a problem and it is not valid
    val placeholder: String? = null,   // grey example inside the empty box, e.g. "e.g. 22 Oct 2026"
    val valid: (String) -> Boolean = { it.isNotBlank() },   // e.g. an amount must be a number
    val multiLine: Boolean = false,    // for longer answers such as itinerary details
)

/**
 * A table the manager can grow and shrink, used by several EPF sections (committee, timeline, ...).
 * A phone is too narrow for a wide table, so each row is a card with its fields stacked inside.
 * The table holds no state of its own: every change hands back a new list through onChange,
 * and the ViewModel saves it like any other answer.
 */
@Composable
fun <T> EditableTable(
    rowName: String,              // e.g. "Committee member", shown as "Committee member 1"
    rows: List<T>,
    columns: List<TableColumn<T>>,
    newRow: () -> T,
    addLabel: String,             // e.g. "+ Add committee member"
    error: String? = null,
    onChange: (List<T>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEachIndexed { index, row ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$rowName ${index + 1}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onChange(rows.filterIndexed { i, _ -> i != index }) }) {
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    columns.forEach { column ->
                        val value = column.get(row)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            FieldLabel(if (column.required) column.label else "${column.label} (optional)")
                            OutlinedTextField(
                                value = value,
                                onValueChange = { v -> onChange(rows.mapIndexed { i, r -> if (i == index) column.set(r, v) else r }) },
                                singleLine = !column.multiLine,
                                minLines = if (column.multiLine) 2 else 1,
                                placeholder = column.placeholder?.let { { Text(it) } },
                                // Only the empty required boxes turn red, so the manager sees exactly what to fill in.
                                isError = error != null && column.required && !column.valid(value),
                                keyboardOptions = KeyboardOptions(keyboardType = column.keyboard),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        error?.let { ErrorText(it) }
        OutlinedButton(onClick = { onChange(rows + newRow()) }, modifier = Modifier.fillMaxWidth()) { Text(addLabel) }
    }
}
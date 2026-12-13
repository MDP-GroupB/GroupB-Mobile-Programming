package com.groupb.scpd.ui.proposal

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar

/** The heading shown above every question. */
@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall)
}

/** The red message under a question that needs fixing. */
@Composable
fun ErrorText(message: String) {
    Text("⚠ $message", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

/** A text box with its heading above. Multi-line boxes start 3 lines tall. */
@Composable
fun FormTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    supporting: String? = null,   // e.g. a word count
    placeholder: String? = null,
    error: String? = null,        // when set, the box turns red and shows this message
    maxLength: Int? = null,       // when set, typing stops at this many characters and a counter shows
) {
    // Show the error first, then any other note such as the word count, then the character counter.
    val counter = maxLength?.let { characterCounter(value.length, it) }
    val note = listOfNotNull(error?.let { "⚠ $it" }, supporting, counter).joinToString("  ·  ").ifEmpty { null }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        OutlinedTextField(
            value = value,
            // A pasted paragraph is cut to the limit, so the box can never hold more
            onValueChange = { onChange(limitLength(it, maxLength)) },
            placeholder = placeholder?.let { { Text(it) } },
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 3,
            isError = error != null,
            supportingText = note?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Cuts `text` to `maxLength` characters; no limit when `maxLength` is null. */
internal fun limitLength(text: String, maxLength: Int?): String =
    if (maxLength == null) text else text.take(maxLength)

/**
 * The counter under a limited box, e.g. "27 / 100". At the limit it also says so, because typing
 * stops there and a pasted title may have been cut: "100 / 100 · Maximum length reached".
 */
internal fun characterCounter(length: Int, maxLength: Int): String =
    if (length >= maxLength) "$length / $maxLength · Maximum length reached" else "$length / $maxLength"

/**
 * A number box with its heading above. It keeps exactly what the user types
 * (e.g. "12." while typing 12.50) and passes the text on, so the caller turns it into a number.
 */
@Composable
fun NumberField(
    label: String,
    initial: Number?,
    allowDecimal: Boolean,
    error: String? = null,
    onChange: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial?.let(::formatNumber) ?: "") }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        OutlinedTextField(
            value = text,
            onValueChange = { new ->
                val allowed = if (allowDecimal) new.matches(Regex("\\d*(\\.\\d{0,2})?")) else new.all(Char::isDigit)
                if (allowed) {
                    text = new
                    onChange(new)
                }
            },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text("⚠ $it") } },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Shows 30.0 as "30" and 12.5 as "12.5", so a saved number looks like what was typed. */
private fun formatNumber(n: Number): String =
    if (n is Double && n % 1.0 == 0.0) n.toLong().toString() else n.toString()

/** A question with one answer, shown as radio buttons (used for SAFAS Yes/No). */
@Composable
fun <T> ChoiceGroup(
    title: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    error: String? = null,
    onSelect: (T) -> Unit,
) {
    FieldLabel(title)
    Column(Modifier.selectableGroup()) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = option == selected, onClick = { onSelect(option) }, role = Role.RadioButton)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = option == selected, onClick = null)
                Spacer(Modifier.width(8.dp))
                Text(label(option))
            }
        }
    }
    error?.let { ErrorText(it) }
}

/** A question with one answer, shown as a dropdown with its heading above. */
@Composable
fun <T> DropdownField(
    label: String,
    options: List<T>,
    selected: T?,
    optionLabel: (T) -> String,
    error: String? = null,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        Box {
            OutlinedTextField(
                value = selected?.let(optionLabel) ?: "",
                onValueChange = {},
                readOnly = true,
                placeholder = { Text("Choose…") },
                trailingIcon = { Text(if (expanded) "▲" else "▼") },
                isError = error != null,
                supportingText = error?.let { { Text("⚠ $it") } },
                modifier = Modifier.fillMaxWidth(),
            )
            // A see-through layer over the box, so a tap anywhere on it opens the list.
            Box(Modifier.matchParentSize().clickable { expanded = true })
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(optionLabel(option)) },
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/** A date-and-time question: a button that opens Android's date picker, then its time picker. */
@Composable
fun DateTimeField(label: String, millis: Long?, error: String? = null, onPicked: (Long) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        OutlinedButton(
            onClick = { pickDateTime(context, millis, onPicked) },
            colors = if (error != null) {
                ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            } else {
                ButtonDefaults.outlinedButtonColors()
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (millis == null) "Choose date and time" else formatDateTime(millis))
        }
        error?.let { ErrorText(it) }
    }
}

private val dateTimeFormat = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a")
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a")

/** e.g. "17 Jan 2027, 6:00 PM", in the phone's time zone. */
fun formatDateTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(dateTimeFormat)

/** e.g. "5:45 PM". */
fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFormat)

private fun pickDateTime(context: Context, initial: Long?, onPicked: (Long) -> Unit) {
    val calendar = Calendar.getInstance().apply { if (initial != null) timeInMillis = initial }
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            calendar.set(year, month, day, hour, minute, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            onPicked(calendar.timeInMillis)
        }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
    }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
}
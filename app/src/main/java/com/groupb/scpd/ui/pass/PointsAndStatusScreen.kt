package com.groupb.scpd.ui.pass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.domain.pass.AttendanceStatusDisplay
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.HeaderPill
import com.groupb.scpd.ui.common.LoadingContent
import com.groupb.scpd.ui.common.SectionLabel
import com.groupb.scpd.ui.common.StatusBadge
import com.groupb.scpd.ui.theme.Success

/** Connects My SCPD Points & Attendance Status to PointsViewModel. Used by AppNavHost. */
@Composable
fun PointsAndStatusRoute(
    modifier: Modifier = Modifier,
    uidOverride: String? = null,
    onBack: () -> Unit = {},
) {
    val viewModel: PointsViewModel = viewModel(factory = PointsViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(uidOverride) {
        viewModel.start(uidOverride)
    }

    PointsAndStatusScreen(
        state = state,
        onRefresh = { viewModel.refresh(uidOverride) },
        onBack = onBack,
        modifier = modifier,
    )
}

/** Stateless My SCPD Points screen: displays PointsUiState and reports Refresh taps. */
@Composable
fun PointsAndStatusScreen(
    state: PointsUiState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    AppScreen(
        title = "My SCPD Points",
        modifier = modifier,
        onBack = onBack,
        action = { HeaderPill("Refresh", onRefresh, enabled = !state.isLoading) },
    ) {
        if (state.isLoading) {
            LoadingContent(text = "Loading points and attendance...")
            return@AppScreen
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.errorMessage?.let { error ->
                item {
                    AppCard(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.errorContainer) {
                        Text(
                            text = error,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            val data = state.overview
            if (data != null) {
                item {
                    AppCard(Modifier.fillMaxWidth(), containerColor = MaterialTheme.colorScheme.primary) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text(
                                text = "Total Verified Points (Ended Events)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${data.pointsSummary.totalPoints} pts",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                item { SectionLabel("Attendance Status (${data.records.size})") }

                if (data.records.isEmpty()) {
                    item {
                        Text(
                            text = "No attendance records yet.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(data.records, key = { recordKey(it.eventId, it.id) }) { record ->
                        val status = AttendanceStatusDisplay.fromRaw(record.rawStatus)
                        AppCard(Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = record.eventTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatusBadge(status.label)
                                }
                                Text(
                                    text = "Event points: ${record.points}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (status == AttendanceStatusDisplay.REJECTED && !record.rejectReason.isNullOrBlank()) {
                                    Text(
                                        text = "Reason: ${record.rejectReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                item { SectionLabel("Points History & Reversals") }

                if (data.pointsSummary.history.isEmpty()) {
                    item {
                        Text(
                            text = "No points credited yet. Points appear after verified events end.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    itemsIndexed(data.pointsSummary.history, key = { index, entry -> historyKey(index, entry.recordId) }) { _, entry ->
                        AppCard(Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.eventTitle,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = entry.detailText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val sign = if (entry.pointsDelta >= 0) "+" else ""
                                Text(
                                    text = "$sign${entry.pointsDelta} pts",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (entry.isReversal) MaterialTheme.colorScheme.error else Success
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// SQA F02: one LazyColumn shows both attendance records and points history. A record and its
// history entry share the record id, and an award and its reversal do too, so using the raw id
// as the key crashed with "duplicate key". Each list gets its own prefix, and history rows are
// numbered, so every key on the screen is different.
// Attendance docs live at events/{eventId}/attendance/{studentUid}, so the doc id is the student's
// uid and is the SAME for every record of one student: the key must include the event id too.
internal fun recordKey(eventId: String, recordId: String): String = "record-$eventId-$recordId"
internal fun historyKey(index: Int, recordId: String): String = "history-$index-$recordId"
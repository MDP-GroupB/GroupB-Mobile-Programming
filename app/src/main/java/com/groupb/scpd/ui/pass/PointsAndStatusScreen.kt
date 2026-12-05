package com.groupb.scpd.ui.pass

import androidx.compose.ui.platform.LocalContext
import com.groupb.scpd.di.AppContainer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import com.groupb.scpd.data.pass.StudentAttendanceOverview
import com.groupb.scpd.domain.pass.AttendanceStatusDisplay

@Composable
fun PointsAndStatusScreen(
    modifier: Modifier = Modifier,
    uidOverride: String? = null,
    appContainer: AppContainer? = null
) {
    val context = LocalContext.current
    val container = remember(context, appContainer) { appContainer ?: AppContainer(context) }
    val repository = container.attendanceAndPointsRepository
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var overview by remember { mutableStateOf<StudentAttendanceOverview?>(null) }

    LaunchedEffect(uidOverride, refreshTrigger) {
        isLoading = true
        errorMessage = null
        val uid = uidOverride ?: repository.currentUid()
        if (uid.isNullOrBlank()) {
            errorMessage = "Please sign in first."
            isLoading = false
            return@LaunchedEffect
        }
        try {
            overview = repository.loadStudentOverview(uid)
        } catch (e: Exception) {
            errorMessage = "Could not load records: ${e.message ?: "Offline or permission error"}"
        } finally {
            isLoading = false
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (isLoading) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text("Loading points and attendance...")
            }
            return@Surface
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "My SCPD Points",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Button(onClick = { refreshTrigger++ }) {
                        Text("Refresh")
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            val data = overview
            if (data != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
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

                item {
                    Text(
                        text = "Attendance Status (${data.records.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (data.records.isEmpty()) {
                    item {
                        Text(
                            text = "No attendance records yet.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(data.records, key = { it.id }) { record ->
                        val status = AttendanceStatusDisplay.fromRaw(record.rawStatus)
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = record.eventTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(status.label) }
                                    )
                                }
                                Text(
                                    text = "Event points: ${record.eventPoints}",
                                    style = MaterialTheme.typography.bodySmall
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

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Points History & Reversals",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (data.pointsSummary.history.isEmpty()) {
                    item {
                        Text(
                            text = "No points credited yet. Points appear after verified events end.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    items(data.pointsSummary.history, key = { it.recordId }) { entry ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.eventTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = entry.detailText,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                val sign = if (entry.pointsDelta >= 0) "+" else ""
                                Text(
                                    text = "$sign${entry.pointsDelta} pts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.isReversal) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
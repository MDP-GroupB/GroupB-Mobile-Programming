package com.groupb.scpd.ui.pass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.pass.ReviewRequestItem
import com.groupb.scpd.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ReviewerScreen(
    modifier: Modifier = Modifier,
    appContainer: AppContainer = (LocalContext.current.applicationContext as ScpdApp).container
) {
    val repository = remember(appContainer) { appContainer.attendanceAndPointsRepository }
    val scope = rememberCoroutineScope()

    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var requests by remember { mutableStateOf<List<ReviewRequestItem>>(emptyList()) }

    var rejectingTarget by remember { mutableStateOf<ReviewRequestItem?>(null) }
    var rejectReason by remember { mutableStateOf("") }
    var processingPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(refreshTrigger) {
        isLoading = true
        statusMessage = null
        val reviewerUid = repository.currentUid()
        if (reviewerUid.isNullOrBlank()) {
            statusMessage = "Please sign in first."
            isLoading = false
            return@LaunchedEffect
        }
        try {
            requests = repository.loadPendingReviews(reviewerUid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            statusMessage = "Couldn't load, check your connection."
        } finally {
            isLoading = false
        }
    }

    if (rejectingTarget != null) {
        val target = rejectingTarget!!
        val isProcessingTarget = target.documentPath in processingPaths
        AlertDialog(
            onDismissRequest = { if (!isProcessingTarget) rejectingTarget = null },
            title = { Text("Reject Attendance Request") },
            text = {
                Column {
                    Text("Student: ${target.studentName} (${target.maskedId})")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        enabled = !isProcessingTarget,
                        label = { Text("Rejection reason (required)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = rejectReason.isNotBlank() && !isProcessingTarget,
                    onClick = {
                        val reviewerUid = repository.currentUid()
                        if (reviewerUid.isNullOrBlank()) {
                            statusMessage = "Please sign in first."
                            rejectingTarget = null
                            return@Button
                        }
                        if (target.documentPath in processingPaths) return@Button
                        processingPaths = processingPaths + target.documentPath
                        val reasonToSend = rejectReason
                        scope.launch {
                            try {
                                repository.rejectReview(target.documentPath, reviewerUid, reasonToSend)
                                statusMessage = "Rejected ${target.studentName}"
                                rejectingTarget = null
                                rejectReason = ""
                                refreshTrigger++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                statusMessage = "Couldn't save, try again."
                            } finally {
                                processingPaths = processingPaths - target.documentPath
                            }
                        }
                    }
                ) {
                    Text(if (isProcessingTarget) "Saving..." else "Confirm Reject")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessingTarget,
                    onClick = { rejectingTarget = null }
                ) {
                    Text("Cancel")
                }
            }
        )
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
                Text("Loading review requests...")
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
                        text = "Attendance Reviewer",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Button(onClick = { refreshTrigger++ }) {
                        Text("Refresh")
                    }
                }
            }

            if (statusMessage != null) {
                item {
                    Text(
                        text = statusMessage!!,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (requests.isEmpty()) {
                item {
                    Text(
                        text = "No pending review requests.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                items(requests, key = { it.documentPath }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = item.eventTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Student: ${item.studentName} (${item.maskedId})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Status: ${item.rawStatus}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (item.note.isNotBlank()) {
                                Text(
                                    text = "Note: ${item.note}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val isProcessing = item.documentPath in processingPaths
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    enabled = !isProcessing,
                                    onClick = {
                                        rejectReason = ""
                                        rejectingTarget = item
                                    }
                                ) {
                                    Text("Reject")
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    enabled = !isProcessing,
                                    onClick = {
                                        val reviewerUid = repository.currentUid()
                                        if (reviewerUid.isNullOrBlank()) {
                                            statusMessage = "Please sign in first."
                                            return@Button
                                        }
                                        if (item.documentPath in processingPaths) return@Button
                                        processingPaths = processingPaths + item.documentPath
                                        scope.launch {
                                            try {
                                                repository.confirmReview(item.documentPath, reviewerUid)
                                                statusMessage = "Confirmed ${item.studentName}"
                                                refreshTrigger++
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {
                                                statusMessage = "Couldn't save, try again."
                                            } finally {
                                                processingPaths = processingPaths - item.documentPath
                                            }
                                        }
                                    }
                                ) {
                                    Text(if (isProcessing) "Saving..." else "Confirm")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
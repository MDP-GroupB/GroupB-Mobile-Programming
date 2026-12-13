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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.groupb.scpd.data.pass.ReviewRequestItem

/** Connects the Attendance Reviewer screen to ReviewerViewModel. Used by AppNavHost. */
@Composable
fun ReviewerRoute(
    modifier: Modifier = Modifier,
) {
    val viewModel: ReviewerViewModel = viewModel(factory = ReviewerViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.start()
    }

    ReviewerScreen(
        state = state,
        onRefresh = { viewModel.refresh() },
        onConfirm = viewModel::confirm,
        onReject = viewModel::reject,
        modifier = modifier,
    )
}

/** Stateless Attendance Reviewer queue UI: displays ReviewerUiState and reports user actions. */
@Composable
fun ReviewerScreen(
    state: ReviewerUiState,
    onRefresh: () -> Unit,
    onConfirm: (ReviewRequestItem) -> Unit,
    onReject: (ReviewRequestItem, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // rememberSaveable keeps the open dialog and typed reason when the screen rotates
    var rejectingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var rejectReason by rememberSaveable { mutableStateOf("") }
    val rejectingTarget = state.requests.firstOrNull { it.documentPath == rejectingPath }

    rejectingTarget?.let { target ->
        val isProcessingTarget = target.documentPath in state.processingPaths
        AlertDialog(
            onDismissRequest = { if (!isProcessingTarget) rejectingPath = null },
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
                        onReject(target, rejectReason)
                        rejectingPath = null
                        rejectReason = ""
                    }
                ) {
                    Text(if (isProcessingTarget) "Saving..." else "Confirm Reject")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isProcessingTarget,
                    onClick = { rejectingPath = null }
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
        if (state.isLoading) {
            Column(
                modifier = Modifier.fillMaxSize().safeDrawingPadding(),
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
                    Button(onClick = onRefresh) {
                        Text("Refresh")
                    }
                }
            }

            state.statusMessage?.let { message ->
                item {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (state.requests.isEmpty()) {
                item {
                    Text(
                        text = "No pending review requests.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            } else {
                items(state.requests, key = { it.documentPath }) { item ->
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
                            val isProcessing = item.documentPath in state.processingPaths
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                OutlinedButton(
                                    enabled = !isProcessing,
                                    onClick = {
                                        rejectReason = ""
                                        rejectingPath = item.documentPath
                                    }
                                ) {
                                    Text("Reject")
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    enabled = !isProcessing,
                                    onClick = { onConfirm(item) }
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

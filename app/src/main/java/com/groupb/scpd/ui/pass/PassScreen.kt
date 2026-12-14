package com.groupb.scpd.ui.pass

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.groupb.scpd.data.pass.ActivePassBooking
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.domain.pass.PassWindowState
import com.groupb.scpd.ui.common.AppCard
import com.groupb.scpd.ui.common.AppOutlinedButton
import com.groupb.scpd.ui.common.AppScreen
import com.groupb.scpd.ui.common.LoadingContent
import com.groupb.scpd.ui.common.StatusBadge
import com.groupb.scpd.ui.theme.Success
import com.groupb.scpd.ui.theme.SuccessContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun generateQrBitmap(content: String, width: Int = 512, height: Int = 512): ImageBitmap? {
    return try {
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        for (x in 0 until width) {
            for (y in 0 until height) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        bmp.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

private fun formatPassTimestamp(millis: Long): String =
    ScpdDateTime.formatDateTime(millis)

private fun copyPassCodeToClipboard(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("s-CPD pass code", code)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

/** Connects My Pass to PassViewModel and sets FLAG_SECURE while the pass is on screen. */
@Composable
fun PassRoute(
    modifier: Modifier = Modifier,
    uidOverride: String? = null,
    onBack: () -> Unit = {},
) {
    val context = LocalContext.current
    val viewModel: PassViewModel = viewModel(factory = PassViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isDebugBuild = remember(context) {
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    // Block screenshots and screen recording while viewing the pass
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    LaunchedEffect(uidOverride) {
        viewModel.start(uidOverride)
    }

    PassScreen(
        state = state,
        isDebugBuild = isDebugBuild,
        onSelectEvent = viewModel::selectEvent,
        onCopyCode = { code -> copyPassCodeToClipboard(context, code) },
        onBack = onBack,
        modifier = modifier,
    )
}

/** Stateless My Pass UI: renders state from PassViewModel and forwards user taps. */
@Composable
fun PassScreen(
    state: PassUiState,
    isDebugBuild: Boolean,
    onSelectEvent: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
) {
    AppScreen(title = "My Entry Pass", modifier = modifier, onBack = onBack) {
        when (state) {
            is PassUiState.Loading -> LoadingContent(text = "Loading your pass...")

            is PassUiState.NoBooking -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No Active Booking",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Book an approved event from Discover first, then open My Pass to view your QR code.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is PassUiState.Loaded -> {
                val selected = state.selectedBooking

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.bookings.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.bookings.forEach { item ->
                                FilterChip(
                                    selected = item.eventId == selected.eventId,
                                    onClick = { onSelectEvent(item.eventId) },
                                    label = {
                                        Text(item.booking.eventTitle.ifBlank { item.eventId })
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (!state.seedAvailable || state.windowState == null) {
                        PassUnavailableCard(
                            eventTitle = selected.booking.eventTitle.ifBlank { selected.eventId },
                            reason = "Your pass isn't on this phone (passes can't be moved between phones). " +
                                    "At the event, ask a committee member to record your attendance with a manual check-in."
                        )
                    } else {
                        ReadyPassContent(
                            uid = state.uid,
                            activeBooking = selected,
                            windowState = state.windowState,
                            currentPayload = state.currentPayload,
                            isDebugBuild = isDebugBuild,
                            onCopyCode = onCopyCode,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PassUnavailableCard(
    eventTitle: String,
    reason: String
) {
    PassMessageCard(
        title = "Pass Unavailable",
        message = "$eventTitle\n\n$reason",
        containerColor = MaterialTheme.colorScheme.errorContainer
    )
}

/** A centred title and message, used when there is no QR code to show. */
@Composable
private fun PassMessageCard(
    title: String,
    message: String,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surface
) {
    AppCard(Modifier.fillMaxWidth(), containerColor = containerColor) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(text = message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ReadyPassContent(
    uid: String,
    activeBooking: ActivePassBooking,
    windowState: PassWindowState,
    currentPayload: String,
    isDebugBuild: Boolean,
    onCopyCode: (String) -> Unit,
) {
    val eventId = activeBooking.eventId
    var qrBitmap by remember(eventId) { mutableStateOf<ImageBitmap?>(null) }
    var copiedFeedback by remember(eventId) { mutableStateOf(false) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2_000L)
            copiedFeedback = false
        }
    }

    LaunchedEffect(currentPayload) {
        qrBitmap = if (currentPayload.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                generateQrBitmap(currentPayload)
            }
        }
    }

    AppCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (windowState is PassWindowState.Open) {
                StatusBadge("Active Student Pass", SuccessContainer, Success)
            }
            Text(
                text = activeBooking.booking.studentName.ifBlank { uid },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Text(
                text = "ID: ${activeBooking.booking.maskedId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = activeBooking.booking.eventTitle.ifBlank { eventId },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            when (windowState) {
                is PassWindowState.BeforeWindow -> PassMessageCard(
                    title = "Check-in Not Open Yet",
                    message = "Your live QR pass will appear automatically when check-in opens at ${formatPassTimestamp(windowState.opensAtMillis)} (10 minutes before start).",
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )

                is PassWindowState.Closed -> PassMessageCard(
                    title = "Check-in Window Closed",
                    message = "Check-in closed at ${formatPassTimestamp(windowState.closedAtMillis)} (30 minutes after start).",
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )

                is PassWindowState.Open -> {
                    Box(
                        modifier = Modifier
                            .border(2.dp, MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap!!,
                                contentDescription = "Pass QR Code",
                                modifier = Modifier.size(240.dp)
                            )
                        } else {
                            CircularProgressIndicator(modifier = Modifier.size(60.dp))
                        }
                    }

                    Text(
                        text = "Auto-refreshes in: ${windowState.remainingSeconds}s",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Scan at event entrance to record attendance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isDebugBuild) {
                        Text(
                            text = currentPayload.ifEmpty { "Generating..." },
                            style = MaterialTheme.typography.bodySmall
                        )
                        AppOutlinedButton(
                            onClick = {
                                if (currentPayload.isNotEmpty()) {
                                    onCopyCode(currentPayload)
                                    copiedFeedback = true
                                }
                            },
                            enabled = currentPayload.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (copiedFeedback) "Code copied!" else "Copy pass code (Debug test tool)")
                        }
                    }
                }
            }
        }
    }
}
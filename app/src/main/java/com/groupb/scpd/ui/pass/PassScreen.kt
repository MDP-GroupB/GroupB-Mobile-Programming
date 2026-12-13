package com.groupb.scpd.ui.pass
import com.groupb.scpd.ScpdApp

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.groupb.scpd.data.pass.ActivePassBooking
import com.groupb.scpd.di.AppContainer
import com.groupb.scpd.domain.common.ScpdDateTime
import com.groupb.scpd.domain.pass.CodeGenerator
import com.groupb.scpd.domain.pass.PassSeedManager
import com.groupb.scpd.domain.pass.PassWindowState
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

private sealed interface PassUiState {
    data object Loading : PassUiState
    data object NoBooking : PassUiState
    data class Loaded(
        val uid: String,
        val bookings: List<ActivePassBooking>,
        val selectedEventId: String
    ) : PassUiState {
        val selectedBooking: ActivePassBooking
            get() = bookings.firstOrNull { it.eventId == selectedEventId } ?: bookings.first()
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

@Composable
fun PassScreen(
    modifier: Modifier = Modifier,
    uidOverride: String? = null,
    isDebugBuild: Boolean = (LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
    appContainer: AppContainer = (LocalContext.current.applicationContext as ScpdApp).container
) {
    val context = LocalContext.current
    val seedStore = remember(appContainer) { appContainer.seedStore }
    val repository = remember(appContainer) { appContainer.passRepository }

    // Block screenshots and screen recording while viewing the pass
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var uiState by remember { mutableStateOf<PassUiState>(PassUiState.Loading) }

    LaunchedEffect(uidOverride) {
        val uid = uidOverride ?: repository.currentUid()
        if (uid.isNullOrBlank()) {
            uiState = PassUiState.NoBooking
            return@LaunchedEffect
        }

        uiState = try {
            val bookings = repository.loadActiveBookings(uid)
            if (bookings.isEmpty()) {
                PassUiState.NoBooking
            } else {
                PassUiState.Loaded(
                    uid = uid,
                    bookings = bookings,
                    selectedEventId = bookings.first().eventId
                )
            }
        } catch (_: Exception) {
            PassUiState.NoBooking
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (val state = uiState) {
            is PassUiState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Loading your pass...")
                }
            }

            is PassUiState.NoBooking -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No Active Booking",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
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
                val seed = remember(state.uid, selected.eventId) {
                    seedStore.getSeed(state.uid, selected.eventId)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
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
                                    onClick = {
                                        uiState = state.copy(selectedEventId = item.eventId)
                                    },
                                    label = {
                                        Text(item.booking.eventTitle.ifBlank { item.eventId })
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (seed == null) {
                        PassUnavailableCard(
                            eventTitle = selected.booking.eventTitle.ifBlank { selected.eventId },
                            reason = "Pass unavailable: secret seed not found on this device. Passes cannot be transferred across devices."
                        )
                    } else {
                        ReadyPassContent(
                            uid = state.uid,
                            activeBooking = selected,
                            secretSeed = seed,
                            isDebugBuild = isDebugBuild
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
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Pass Unavailable",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = eventTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ReadyPassContent(
    uid: String,
    activeBooking: ActivePassBooking,
    secretSeed: String,
    isDebugBuild: Boolean
) {
    val context = LocalContext.current
    val eventId = activeBooking.eventId
    val eventStartMillis = activeBooking.booking.eventStart

    var windowState by remember(eventId, eventStartMillis) {
        mutableStateOf(PassSeedManager.windowState(System.currentTimeMillis(), eventStartMillis))
    }
    var currentPayload by remember(eventId) { mutableStateOf("") }
    var qrBitmap by remember(eventId) { mutableStateOf<ImageBitmap?>(null) }
    var copiedFeedback by remember(eventId) { mutableStateOf(false) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2_000L)
            copiedFeedback = false
        }
    }

    LaunchedEffect(eventId, uid, secretSeed, eventStartMillis) {
        while (true) {
            val nowMillis = System.currentTimeMillis()
            val state = PassSeedManager.windowState(nowMillis, eventStartMillis)
            windowState = state

            if (state is PassWindowState.Open) {
                val payload = CodeGenerator.buildQrPayload(
                    eventId = eventId,
                    uid = uid,
                    slot = state.slot,
                    secretSeed = secretSeed
                )
                if (payload != currentPayload) {
                    currentPayload = payload
                    qrBitmap = withContext(Dispatchers.Default) {
                        generateQrBitmap(payload)
                    }
                }
            } else {
                if (currentPayload.isNotEmpty()) currentPayload = ""
                if (qrBitmap != null) qrBitmap = null
            }

            val afterWorkMillis = System.currentTimeMillis()
            val millisUntilNextSecond = 1000L - (afterWorkMillis % 1000L)
            delay(millisUntilNextSecond.coerceIn(50L, 1000L))
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "s-CPD Student Pass",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = activeBooking.booking.eventTitle.ifBlank { eventId },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        when (val state = windowState) {
            is PassWindowState.BeforeWindow -> {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Check-in Not Open Yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Your live QR pass will appear automatically when check-in opens at ${formatPassTimestamp(state.opensAtMillis)} (10 minutes before start).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            is PassWindowState.Closed -> {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Check-in Window Closed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Check-in closed at ${formatPassTimestamp(state.closedAtMillis)} (30 minutes after start).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            is PassWindowState.Open -> {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap!!,
                        contentDescription = "Pass QR Code",
                        modifier = Modifier.size(260.dp)
                    )
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(60.dp))
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Auto-refreshes in: ${state.remainingSeconds}s",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(16.dp))

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Student: ${activeBooking.booking.studentName.ifBlank { uid }} (${activeBooking.booking.maskedId})",
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (isDebugBuild) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = currentPayload.ifEmpty { "Generating..." },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    if (currentPayload.isNotEmpty()) {
                                        copyPassCodeToClipboard(context, currentPayload)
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
}
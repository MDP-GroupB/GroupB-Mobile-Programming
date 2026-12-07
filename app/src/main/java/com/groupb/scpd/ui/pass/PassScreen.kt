package com.groupb.scpd.ui.pass
import com.groupb.scpd.ScpdApp

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.groupb.scpd.data.pass.PassRepository
import com.groupb.scpd.data.pass.SeedStore
import com.groupb.scpd.di.AppContainer
import com.groupb.scpd.domain.pass.CodeGenerator
import com.groupb.scpd.domain.pass.PassSeedManager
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
    data class PassUnavailable(val eventTitle: String, val reason: String) : PassUiState
    data class Ready(
        val uid: String,
        val activeBooking: ActivePassBooking,
        val secretSeed: String
    ) : PassUiState
}

@Composable
fun PassScreen(
    modifier: Modifier = Modifier,
    uidOverride: String? = null,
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
            val activeBooking = repository.loadActiveBooking(uid)
            if (activeBooking == null) {
                PassUiState.NoBooking
            } else {
                val seed = seedStore.getSeed(uid, activeBooking.eventId)
                if (seed == null) {
                    PassUiState.PassUnavailable(
                        eventTitle = activeBooking.booking.eventTitle.ifBlank { activeBooking.eventId },
                        reason = "Pass unavailable: secret seed not found on this device. Passes cannot be transferred across devices."
                    )
                } else {
                    PassUiState.Ready(
                        uid = uid,
                        activeBooking = activeBooking,
                        secretSeed = seed
                    )
                }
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
                    modifier = Modifier.fillMaxSize(),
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

            is PassUiState.PassUnavailable -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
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
                                text = state.eventTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            is PassUiState.Ready -> {
                ReadyPassContent(
                    uid = state.uid,
                    activeBooking = state.activeBooking,
                    secretSeed = state.secretSeed
                )
            }
        }
    }
}

@Composable
private fun ReadyPassContent(
    uid: String,
    activeBooking: ActivePassBooking,
    secretSeed: String
) {
    var timeLeft by remember { mutableIntStateOf(20) }
    var currentPayload by remember { mutableStateOf("") }
    var qrBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val eventId = activeBooking.eventId
    val eventStartMillis = activeBooking.booking.eventStart

    LaunchedEffect(eventId, uid, secretSeed, eventStartMillis) {
        while (true) {
            val nowMillis = System.currentTimeMillis()
            val currentSlot = PassSeedManager.calculateSlot(nowMillis, eventStartMillis)
            val remainingInSlot = PassSeedManager.remainingSecondsInSlot(nowMillis, eventStartMillis)

            val payload = CodeGenerator.buildQrPayload(
                eventId = eventId,
                uid = uid,
                slot = currentSlot,
                secretSeed = secretSeed
            )
            if (payload != currentPayload) {
                currentPayload = payload
                qrBitmap = withContext(Dispatchers.Default) {
                    generateQrBitmap(payload)
                }
            }

            timeLeft = remainingInSlot

            val afterWorkMillis = System.currentTimeMillis()
            val millisUntilNextSecond = 1000L - (afterWorkMillis % 1000L)
            delay(millisUntilNextSecond.coerceIn(50L, 1000L))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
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
            text = "Auto-refreshes in: ${timeLeft}s",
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
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = currentPayload.ifEmpty { "Generating..." },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
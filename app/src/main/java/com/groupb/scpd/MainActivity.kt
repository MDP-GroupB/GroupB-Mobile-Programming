package com.groupb.scpd

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.groupb.scpd.data.reminder.ReminderWorker
import com.groupb.scpd.navigation.AppNavHost
import com.groupb.scpd.ui.theme.SCPDTheme

class MainActivity : ComponentActivity() {

    // Area A (S13): which screen a tapped reminder asked for. Only one known value is acted on,
    // so another app sending this extra can do no more than open My bookings.
    private var openRequest by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only on a fresh start: after a rotation the request was already handled
        if (savedInstanceState == null) openRequest = intent?.getStringExtra(ReminderWorker.EXTRA_OPEN)
        setContent {
            SCPDTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(
                        openRequest = openRequest,
                        onOpenRequestHandled = { openRequest = null },
                    )
                }
            }
        }
    }

    /** A reminder tapped while the app is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest = intent.getStringExtra(ReminderWorker.EXTRA_OPEN)
    }
}
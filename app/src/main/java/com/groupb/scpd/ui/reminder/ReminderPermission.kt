package com.groupb.scpd.ui.reminder

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.groupb.scpd.data.reminder.ReminderNotifications

// Shared by Home's banner and the Notification settings screen, so the check lives in one place.

/**
 * True when this phone will actually show our reminders: notifications are allowed for SCPD
 * (on Android 13+ that is the permission) and the "Event reminders" category is not switched off.
 */
fun canShowReminders(context: Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    val channel = context.getSystemService(NotificationManager::class.java)
        .getNotificationChannel(ReminderNotifications.CHANNEL_ID)
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

/** True on Android 13+ when the student has not allowed notifications yet. */
fun needsNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

/** Opens SCPD's own page in the phone's notification settings. */
fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

/**
 * Whether reminders can be shown, checked again every time the screen is shown.
 * Android does not tell the app when notifications are switched off in Settings, so we check
 * when the student comes back (same pattern as the camera permission check in ScanScreen).
 */
@Composable
fun rememberCanShowReminders(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var allowed by remember { mutableStateOf(canShowReminders(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) allowed = canShowReminders(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return allowed
}

/**
 * Android's own "Allow notifications?" box (Concurrency and Services lecture: Android 13+
 * asks at runtime). Returns the function that shows it; `onResult` gets the student's answer.
 */
@Composable
fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

/** "Turn on": Android's Allow box when it can be shown, otherwise SCPD's notification settings page. */
fun turnOnNotifications(context: Context, askPermission: () -> Unit) {
    if (needsNotificationPermission(context)) askPermission() else openNotificationSettings(context)
}
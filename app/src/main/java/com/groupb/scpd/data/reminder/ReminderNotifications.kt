package com.groupb.scpd.data.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/**
 * The notification channel for event reminders (S13, own feature 1).
 * Since Android 8 every notification belongs to a channel, and the user can switch each
 * channel on or off in Settings (Concurrency and Services lecture, "Channels and the
 * notification permission"). Creating a channel that already exists does nothing, so it is
 * safe to call this every time the app starts.
 */
object ReminderNotifications {
    const val CHANNEL_ID = "event_reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Event reminders",
            NotificationManager.IMPORTANCE_DEFAULT,   // sound, no pop-up over other apps
        ).apply { description = "Reminders before events you have booked" }

        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }
}
package com.groupb.scpd.data.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.MainActivity
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Runs at the reminder time and shows the notification for one booked event.
 * Tapping it opens the app on My bookings, where the student can open the attendance pass (S13).
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString(KEY_EVENT_ID) ?: return Result.success()
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val venue = inputData.getString(KEY_VENUE).orEmpty()
        val lead = ReminderLead.entries.find { it.name == inputData.getString(KEY_LEAD) } ?: ReminderLead.ONE_HOUR

        if (stillBooked(eventId)) show(eventId, title, venue, lead)
        return Result.success()   // a reminder is shown once; nothing to retry
    }

    /**
     * Checks the event is not cancelled and the booking is still confirmed, so a cancelled event
     * or a booking cancelled on another phone gets no reminder.
     * With no connection and no saved copy we cannot tell, so we remind anyway
     * (the limit Part 1 names: an offline phone learns about a cancellation late).
     */
    private suspend fun stillBooked(eventId: String): Boolean {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return false   // signed out: no reminders
        return try {
            val db = FirebaseFirestore.getInstance()
            val event = db.collection("events").document(eventId).get().await()
            if (event.exists() && event.getString("status").equals("cancelled", ignoreCase = true)) {
                return false
            }
            val booking = db.collection("events").document(eventId)
                .collection("bookings").document(uid)
                .get().await()
            booking.exists() && booking.getString("status") == "confirmed"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            true
        }
    }

    /** Posts the notification (Concurrency and Services lecture, "Posting a notification with an action"). */
    private fun show(eventId: String, title: String, venue: String, lead: ReminderLead) {
        val context = applicationContext

        // A PendingIntent lets the system open our app later, on our behalf
        val open = PendingIntent.getActivity(
            context,
            eventId.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, OPEN_MY_BOOKINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, ReminderNotifications.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)   // Android's own bell icon
            .setContentTitle(ReminderRules.title(title, lead))
            .setContentText(ReminderRules.text(venue))
            .setContentIntent(open)
            .setAutoCancel(true)   // disappears once tapped
            .build()

        // Android 13+: only post if the student allowed notifications
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (allowed) {
            try {
                // The same id for the same event replaces an old reminder instead of adding another
                NotificationManagerCompat.from(context).notify(eventId.hashCode(), notification)
            } catch (e: SecurityException) {
                // Permission taken away at the last moment: nothing to show
            }
        }
    }

    companion object {
        const val KEY_EVENT_ID = "eventId"
        const val KEY_TITLE = "title"
        const val KEY_VENUE = "venue"
        const val KEY_LEAD = "lead"

        /** Extra on the Intent that opens MainActivity; N5 reads it to go to My bookings. */
        const val EXTRA_OPEN = "open"
        const val OPEN_MY_BOOKINGS = "my_bookings"
    }
}
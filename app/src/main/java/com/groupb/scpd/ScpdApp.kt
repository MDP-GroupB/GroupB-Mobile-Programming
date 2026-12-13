package com.groupb.scpd

import android.app.Application
import android.content.pm.ApplicationInfo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.groupb.scpd.data.reminder.ReminderNotifications
import com.groupb.scpd.di.AppContainer

class ScpdApp : Application() {

    companion object {
        // Local testing only. Disable before submitting.
        private const val USE_LOCAL_EMULATORS = false
    }
    val isLocalEmulatorMode: Boolean
        get() = (applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                USE_LOCAL_EMULATORS
    override fun onCreate() {
        super.onCreate()

        // Area A (S13): the "Event reminders" channel must exist before any reminder is posted.
        ReminderNotifications.createChannel(this)

        val isDebugBuild =
            (applicationInfo.flags and
                    ApplicationInfo.FLAG_DEBUGGABLE) != 0

        if (isDebugBuild && USE_LOCAL_EMULATORS) {

            FirebaseAuth.getInstance().useEmulator(
                "10.0.2.2",
                9099
            )

            val firestore = FirebaseFirestore.getInstance()

            firestore.useEmulator(
                "10.0.2.2",
                8085
            )

            // Avoid mixing cached cloud data with emulator data.
            firestore.firestoreSettings =
                FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(false)
                    .build()
        }
    }

    val container by lazy {
        AppContainer(this)
    }
}
package com.groupb.scpd.data.pass

import android.content.Context
import android.content.SharedPreferences

/**
 * Keeps one secret seed per (user, event) locally on the phone.
 * Seeds never leave the device.
 */
class SeedStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveSeed(uid: String, eventId: String, seed: String) {
        prefs.edit()
            .putString(keyFor(uid, eventId), seed)
            .apply()
    }

    fun getSeed(uid: String, eventId: String): String? {
        val value = prefs.getString(keyFor(uid, eventId), null)
        return value?.takeIf { it.isNotBlank() }
    }

    fun hasSeed(uid: String, eventId: String): Boolean {
        return getSeed(uid, eventId) != null
    }

    fun removeSeed(uid: String, eventId: String) {
        prefs.edit()
            .remove(keyFor(uid, eventId))
            .apply()
    }

    private fun keyFor(uid: String, eventId: String): String = "seed_${uid}_$eventId"

    companion object {
        private const val PREFS_NAME = "scpd_pass_seeds"
    }
}
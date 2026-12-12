package com.groupb.scpd.data.reminder

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

// One DataStore for the whole app, created at the top level of the file
// (Storage lecture: two DataStore objects on the same file throw an exception).
private val Context.reminderSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "reminder_settings")

/** The signed-in student's Notification settings. An interface, so ViewModel tests can use a fake. */
interface ReminderSettingsRepository {
    /** The current settings of whoever is signed in, and every change to them. */
    val settings: Flow<ReminderSettings>
    /** Turns reminders on or off. Any choice also counts as having seen the Home prompt. */
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setLead(lead: ReminderLead)
    /** "Not now" on the Home prompt: never show it again for this account. */
    suspend fun markPromptSeen()
}

/**
 * Keeps the settings in Preferences DataStore (Storage lecture, "Reading and writing settings").
 * Each account has its own keys on this phone (e.g. "reminders_enabled_<uid>"), so a student who
 * signs out and back in gets their choice back, while someone else on the same phone starts with
 * reminders off.
 */
class DataStoreReminderSettingsRepository(
    context: Context,
    private val currentUserId: () -> String?,
) : ReminderSettingsRepository {

    private val store = context.applicationContext.reminderSettingsStore

    private fun enabledKey(uid: String) = booleanPreferencesKey("reminders_enabled_$uid")
    private fun leadKey(uid: String) = stringPreferencesKey("reminder_lead_$uid")   // the ReminderLead name, e.g. "ONE_HOUR"
    private fun promptSeenKey(uid: String) = booleanPreferencesKey("reminder_prompt_seen_$uid")

    override val settings: Flow<ReminderSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }   // unreadable file: use the defaults
        .map { p ->
            val uid = currentUserId() ?: return@map ReminderSettings()   // signed out: defaults
            ReminderSettings(
                enabled = p[enabledKey(uid)] ?: false,
                lead = ReminderLead.entries.find { it.name == p[leadKey(uid)] } ?: ReminderLead.ONE_HOUR,
                promptSeen = p[promptSeenKey(uid)] ?: false,
            )
        }

    override suspend fun setEnabled(enabled: Boolean) {
        val uid = currentUserId() ?: return   // nothing to save without an account
        store.edit {
            it[enabledKey(uid)] = enabled
            it[promptSeenKey(uid)] = true   // the student has decided, so the Home prompt is not needed
        }
    }

    override suspend fun setLead(lead: ReminderLead) {
        val uid = currentUserId() ?: return
        store.edit { it[leadKey(uid)] = lead.name }
    }

    override suspend fun markPromptSeen() {
        val uid = currentUserId() ?: return
        store.edit { it[promptSeenKey(uid)] = true }
    }
}
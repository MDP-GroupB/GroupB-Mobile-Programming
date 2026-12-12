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

/** The student's Notification settings. An interface, so ViewModel tests can use a fake. */
interface ReminderSettingsRepository {
    /** The current settings, and every change to them. */
    val settings: Flow<ReminderSettings>
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setLead(lead: ReminderLead)
    /** Back to the defaults (off), used on sign-out so the next person on this phone starts fresh. */
    suspend fun clear()
}

/** Keeps the settings in Preferences DataStore (Storage lecture, "Reading and writing settings"). */
class DataStoreReminderSettingsRepository(context: Context) : ReminderSettingsRepository {

    private val store = context.applicationContext.reminderSettingsStore

    private object Keys {
        val ENABLED = booleanPreferencesKey("reminders_enabled")
        val LEAD = stringPreferencesKey("reminder_lead")   // the ReminderLead name, e.g. "ONE_HOUR"
    }

    override val settings: Flow<ReminderSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }   // unreadable file: use the defaults
        .map { p ->
            ReminderSettings(
                enabled = p[Keys.ENABLED] ?: false,
                lead = ReminderLead.entries.find { it.name == p[Keys.LEAD] } ?: ReminderLead.ONE_HOUR,
            )
        }

    override suspend fun setEnabled(enabled: Boolean) {
        store.edit { it[Keys.ENABLED] = enabled }
    }

    override suspend fun setLead(lead: ReminderLead) {
        store.edit { it[Keys.LEAD] = lead.name }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }
}
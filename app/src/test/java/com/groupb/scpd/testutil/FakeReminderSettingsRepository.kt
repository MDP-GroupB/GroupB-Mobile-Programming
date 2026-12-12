package com.groupb.scpd.testutil

import com.groupb.scpd.data.reminder.ReminderSettingsRepository
import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderSettings
import kotlinx.coroutines.flow.MutableStateFlow

/** ReminderSettingsRepository for tests: keeps the settings in memory instead of DataStore. */
class FakeReminderSettingsRepository(initial: ReminderSettings = ReminderSettings()) : ReminderSettingsRepository {
    override val settings = MutableStateFlow(initial)

    override suspend fun setEnabled(enabled: Boolean) {
        settings.value = settings.value.copy(enabled = enabled, promptSeen = true)   // same as DataStore
    }

    override suspend fun setLead(lead: ReminderLead) {
        settings.value = settings.value.copy(lead = lead)
    }

    override suspend fun markPromptSeen() {
        settings.value = settings.value.copy(promptSeen = true)
    }
}
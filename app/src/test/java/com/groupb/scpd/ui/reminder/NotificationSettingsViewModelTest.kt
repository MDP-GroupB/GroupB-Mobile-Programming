package com.groupb.scpd.ui.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.reminder.ReminderSettingsRepository
import com.groupb.scpd.domain.reminder.ReminderLead
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Notification settings screen shows. */
data class NotificationSettingsUiState(
    val enabled: Boolean = false,
    val lead: ReminderLead = ReminderLead.ONE_HOUR,
    val choices: List<ReminderLead> = ReminderLead.entries,   // the radio buttons, from the enum
    val message: String? = null,                               // e.g. notifications blocked
)

/**
 * Notification settings (S13, Figure 16): reminders on or off, and 1 hour or 1 day before.
 * Every change is saved, then the reminder jobs are refreshed so they match straight away.
 */
class NotificationSettingsViewModel(
    private val settings: ReminderSettingsRepository,
    private val refreshReminders: suspend () -> Unit,
) : ViewModel() {

    private val _state = MutableStateFlow(NotificationSettingsUiState())
    val state: StateFlow<NotificationSettingsUiState> = _state.asStateFlow()

    init {
        // Show the saved settings, and keep showing them as they change
        viewModelScope.launch {
            settings.settings.collect { saved ->
                _state.update { it.copy(enabled = saved.enabled, lead = saved.lead) }
            }
        }
    }

    /** The switch. The screen asks for the notification permission first when turning on. */
    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(message = null) }
            settings.setEnabled(enabled)
            refreshReminders()
        }
    }

    /** 1 hour or 1 day before. */
    fun setLead(lead: ReminderLead) {
        viewModelScope.launch {
            settings.setLead(lead)
            refreshReminders()
        }
    }

    /** The student said no to notifications: reminders stay off, and we say how to allow them later. */
    fun onPermissionDenied() {
        _state.update { it.copy(message = MSG_BLOCKED) }
    }

    companion object {
        const val MSG_BLOCKED =
            "Notifications are blocked, so reminders can't be shown. Allow them in your phone's notification settings."
        const val MSG_TURNED_OFF =
            "Reminders are on, but notifications are turned off for SCPD on this phone, so you won't see them."

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                NotificationSettingsViewModel(
                    settings = app.container.reminderSettings,
                    refreshReminders = { app.container.reminderSync.refresh() },
                )
            }
        }
    }
}
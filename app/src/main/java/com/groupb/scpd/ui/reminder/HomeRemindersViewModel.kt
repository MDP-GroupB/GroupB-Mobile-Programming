package com.groupb.scpd.ui.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.reminder.ReminderSettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What Home needs to know about reminders. */
data class HomeRemindersState(
    val remindersOn: Boolean = false,   // for the "notifications are off" banner
    val showPrompt: Boolean = false,    // the one-time "Never miss an event" prompt
)

/**
 * Reminders on Home (S13): refreshes the reminder jobs each time Home is shown, which is how a new
 * booking gets its reminder and a cancelled one loses it, and decides whether to show the banner
 * and the one-time prompt.
 */
class HomeRemindersViewModel(
    private val settings: ReminderSettingsRepository,
    private val refreshReminders: suspend () -> Unit,
) : ViewModel() {

    val state: StateFlow<HomeRemindersState> = settings.settings
        .map { HomeRemindersState(remindersOn = it.enabled, showPrompt = !it.enabled && !it.promptSeen) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomeRemindersState())   // nothing shown until loaded

    /** Called when Home is shown, e.g. after booking or cancelling on another screen. */
    fun refresh() {
        viewModelScope.launch { refreshReminders() }
    }

    /** "Turn on" on the prompt (after the notification permission, if Android asked): 1 hour before by default. */
    fun turnOnReminders() {
        viewModelScope.launch {
            settings.setEnabled(true)
            refreshReminders()
        }
    }

    /** "Not now", or the student refused the permission: never show the prompt again for this account. */
    fun dismissPrompt() {
        viewModelScope.launch { settings.markPromptSeen() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                HomeRemindersViewModel(
                    settings = app.container.reminderSettings,
                    refreshReminders = { app.container.reminderSync.refresh() },
                )
            }
        }
    }
}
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

/**
 * Reminders on Home (S13): refreshes the reminder jobs each time Home is shown, which is how a new
 * booking gets its reminder and a cancelled one loses it, and tells Home whether reminders are on
 * (for the banner).
 */
class HomeRemindersViewModel(
    settings: ReminderSettingsRepository,
    private val refreshReminders: suspend () -> Unit,
) : ViewModel() {

    /** True when the signed-in student turned reminders on. */
    val remindersOn: StateFlow<Boolean> = settings.settings
        .map { it.enabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Called when Home is shown, e.g. after booking or cancelling on another screen. */
    fun refresh() {
        viewModelScope.launch { refreshReminders() }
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
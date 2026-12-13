package com.groupb.scpd.ui.reminder

import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderSettings
import com.groupb.scpd.testutil.FakeReminderSettingsRepository
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeRemindersViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeReminderSettingsRepository()
    private var refreshes = 0
    private fun vm() = HomeRemindersViewModel(settings, refreshReminders = { refreshes++ })

    @Test fun `remindersOn follows the saved settings`() = runTest {
        val vm = vm()
        assertFalse(vm.state.value.remindersOn)
        settings.settings.value = ReminderSettings(enabled = true)
        assertTrue(vm.state.value.remindersOn)
    }

    @Test fun `showing Home refreshes the reminders`() = runTest {
        val vm = vm()
        vm.refresh()
        vm.refresh()
        assertEquals(2, refreshes)
    }

    @Test fun `a student who has never decided sees the prompt`() = runTest {
        assertTrue(vm().state.value.showPrompt)
    }

    @Test fun `Turn on switches reminders on at 1 hour before and hides the prompt`() = runTest {
        val vm = vm()
        vm.turnOnReminders()
        assertTrue(settings.settings.value.enabled)
        assertEquals(ReminderLead.ONE_HOUR, settings.settings.value.lead)
        assertFalse(vm.state.value.showPrompt)
        assertEquals(1, refreshes)
    }

    @Test fun `Not now hides the prompt for good and leaves reminders off`() = runTest {
        val vm = vm()
        vm.dismissPrompt()
        assertFalse(vm.state.value.showPrompt)
        assertFalse(settings.settings.value.enabled)
    }

    @Test fun `no prompt after a choice in Notification settings, even if reminders are turned off again`() = runTest {
        settings.setEnabled(true)
        settings.setEnabled(false)
        assertFalse(vm().state.value.showPrompt)
    }
}
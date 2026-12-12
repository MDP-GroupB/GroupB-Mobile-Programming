package com.groupb.scpd.ui.reminder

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
        assertFalse(vm.remindersOn.value)
        settings.settings.value = ReminderSettings(enabled = true)
        assertTrue(vm.remindersOn.value)
    }

    @Test fun `showing Home refreshes the reminders`() = runTest {
        val vm = vm()
        vm.refresh()
        vm.refresh()
        assertEquals(2, refreshes)
    }
}
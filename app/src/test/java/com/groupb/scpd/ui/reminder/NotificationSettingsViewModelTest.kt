package com.groupb.scpd.ui.reminder

import com.groupb.scpd.domain.reminder.ReminderLead
import com.groupb.scpd.domain.reminder.ReminderSettings
import com.groupb.scpd.testutil.FakeReminderSettingsRepository
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NotificationSettingsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeReminderSettingsRepository()
    private var refreshes = 0
    private fun vm() = NotificationSettingsViewModel(settings, refreshReminders = { refreshes++ })

    @Test fun `shows the saved settings`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true, lead = ReminderLead.ONE_DAY)
        val state = vm().state.value
        assertTrue(state.enabled)
        assertEquals(ReminderLead.ONE_DAY, state.lead)
        assertEquals(ReminderLead.entries, state.choices)
    }

    @Test fun `reminders are off by default`() = runTest {
        assertFalse(vm().state.value.enabled)
    }

    @Test fun `turning on saves it and refreshes the reminders`() = runTest {
        val vm = vm()
        vm.setEnabled(true)
        assertTrue(settings.settings.value.enabled)
        assertTrue(vm.state.value.enabled)
        assertEquals(1, refreshes)
    }

    @Test fun `turning off saves it and refreshes the reminders`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true)
        val vm = vm()
        vm.setEnabled(false)
        assertFalse(settings.settings.value.enabled)
        assertEquals(1, refreshes)
    }

    @Test fun `choosing 1 day before saves it and refreshes the reminders`() = runTest {
        settings.settings.value = ReminderSettings(enabled = true)
        val vm = vm()
        vm.setLead(ReminderLead.ONE_DAY)
        assertEquals(ReminderLead.ONE_DAY, settings.settings.value.lead)
        assertEquals(ReminderLead.ONE_DAY, vm.state.value.lead)
        assertEquals(1, refreshes)
    }

    @Test fun `permission denied keeps reminders off and explains why`() = runTest {
        val vm = vm()
        vm.onPermissionDenied()
        assertFalse(settings.settings.value.enabled)
        assertEquals(NotificationSettingsViewModel.MSG_BLOCKED, vm.state.value.message)
        assertEquals(0, refreshes)
    }

    @Test fun `turning on after allowing clears the message`() = runTest {
        val vm = vm()
        vm.onPermissionDenied()
        vm.setEnabled(true)
        assertNull(vm.state.value.message)
    }
}
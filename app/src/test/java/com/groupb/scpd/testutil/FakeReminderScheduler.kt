package com.groupb.scpd.testutil

import com.groupb.scpd.data.reminder.ReminderScheduler
import com.groupb.scpd.domain.reminder.PlannedReminder
import com.groupb.scpd.domain.reminder.ReminderLead

/** ReminderScheduler for tests: remembers the reminders that would be booked instead of using WorkManager. */
class FakeReminderScheduler : ReminderScheduler {
    var booked: List<PlannedReminder> = emptyList()   // the reminder jobs "on the phone" right now
        private set
    var lead: ReminderLead? = null
        private set
    var calls = 0                                     // how many times anything was changed
        private set

    override fun replaceAll(reminders: List<PlannedReminder>, lead: ReminderLead, nowMillis: Long) {
        booked = reminders
        this.lead = lead
        calls++
    }

    override fun cancelAll() {
        booked = emptyList()
        calls++
    }
}
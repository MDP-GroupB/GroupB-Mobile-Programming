package com.groupb.scpd.domain.checkin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ManualAttendanceRulesTest {

    private val eventStartMillis = 1_800_000_600_000L
    private val insideWindowMillis = CheckInWindow.opensAtMillis(eventStartMillis) + 60_000L

    @Test
    fun `valid manual request passes validation`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = "stu_001",
            alreadyRecordedUserIds = emptySet(),
            reason = "Phone battery died",
            idCheckMethod = "Student card checked",
            eventStartMillis = eventStartMillis,
            nowMillis = insideWindowMillis
        )
        assertNull(problem)
    }

    @Test
    fun `missing student selection is rejected`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = null,
            alreadyRecordedUserIds = emptySet(),
            reason = "Phone battery died",
            idCheckMethod = "Student card checked",
            eventStartMillis = eventStartMillis,
            nowMillis = insideWindowMillis
        )
        assertEquals(ManualAttendanceProblem.NO_STUDENT_SELECTED, problem)
    }

    @Test
    fun `already recorded student is rejected`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = "stu_001",
            alreadyRecordedUserIds = setOf("stu_001"),
            reason = "Phone battery died",
            idCheckMethod = "Student card checked",
            eventStartMillis = eventStartMillis,
            nowMillis = insideWindowMillis
        )
        assertEquals(ManualAttendanceProblem.ALREADY_RECORDED, problem)
    }

    @Test
    fun `request outside check-in window is rejected`() {
        val exactClose = CheckInWindow.closesAtMillis(eventStartMillis)
        val afterClose = exactClose + 1_000L
        for (time in listOf(exactClose, afterClose)) {
            val problem = ManualAttendanceRules.validate(
                selectedUserId = "stu_001",
                alreadyRecordedUserIds = emptySet(),
                reason = "Phone battery died",
                idCheckMethod = "Student card checked",
                eventStartMillis = eventStartMillis,
                nowMillis = time
            )
            assertEquals(ManualAttendanceProblem.OUTSIDE_WINDOW, problem)
        }
    }

    @Test
    fun `request with missing event start time is rejected as outside window`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = "stu_001",
            alreadyRecordedUserIds = emptySet(),
            reason = "Phone battery died",
            idCheckMethod = "Student card checked",
            eventStartMillis = 0L,
            nowMillis = insideWindowMillis
        )
        assertEquals(ManualAttendanceProblem.OUTSIDE_WINDOW, problem)
    }

    @Test
    fun `blank reason is rejected`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = "stu_001",
            alreadyRecordedUserIds = emptySet(),
            reason = "   ",
            idCheckMethod = "Student card checked",
            eventStartMillis = eventStartMillis,
            nowMillis = insideWindowMillis
        )
        assertEquals(ManualAttendanceProblem.MISSING_REASON, problem)
    }

    @Test
    fun `blank idCheckMethod is rejected`() {
        val problem = ManualAttendanceRules.validate(
            selectedUserId = "stu_001",
            alreadyRecordedUserIds = emptySet(),
            reason = "Phone battery died",
            idCheckMethod = "",
            eventStartMillis = eventStartMillis,
            nowMillis = insideWindowMillis
        )
        assertEquals(ManualAttendanceProblem.MISSING_ID_CHECK, problem)
    }

    @Test
    fun `filterRoster matches student name and maskedId case-insensitively and sorts by name`() {
        val bookings = listOf(
            CachedBookingForCheck("evt_1", "u2", "Zara Lim", "203***99", emptyList()),
            CachedBookingForCheck("evt_1", "u1", "Ali Ahmad", "203***11", emptyList()),
            CachedBookingForCheck("evt_1", "u3", "Mei Ling", "203***44", emptyList())
        )

        assertEquals(
            listOf("Ali Ahmad", "Mei Ling", "Zara Lim"),
            ManualAttendanceRules.filterRoster(bookings, "").map { it.studentName }
        )
        assertEquals(
            listOf("Ali Ahmad"),
            ManualAttendanceRules.filterRoster(bookings, "ali").map { it.studentName }
        )
        assertEquals(
            listOf("Zara Lim"),
            ManualAttendanceRules.filterRoster(bookings, "***99").map { it.studentName }
        )
    }
}
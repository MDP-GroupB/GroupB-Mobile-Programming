package com.groupb.scpd.ui.pass

import org.junit.Assert.assertEquals
import org.junit.Test

/** SQA F02: the Points screen crashed when two rows had the same list key. */
class PointsListKeysTest {

    @Test fun `a record, its award and its reversal all get different keys`() {
        val keys = listOf(
            recordKey("event-1", "booking-1"),  // attendance row
            historyKey(0, "booking-1"),    // +5 award
            historyKey(1, "booking-1"),    // -5 reversal of the same record
        )
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun `keys stay different across many records`() {
        val ids = (1..20).map { "r$it" }
        val keys = ids.map { recordKey("event-$it", it) } + ids.mapIndexed { i, id -> historyKey(i, id) }
        assertEquals(keys.size, keys.toSet().size)
    }

    // The real crash: one student, two events. Both attendance docs have the student's uid as id.
    @Test fun `same student in two events gets different record keys`() {
        val uid = "student-uid"
        assertEquals(2, setOf(recordKey("event-A", uid), recordKey("event-B", uid)).size)
    }
}
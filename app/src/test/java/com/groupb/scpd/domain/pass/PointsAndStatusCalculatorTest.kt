package com.groupb.scpd.domain.pass

import org.junit.Assert.assertEquals
import org.junit.Test

class PointsAndStatusCalculatorTest {

    private val now = 2_000_000L

    @Test
    fun `counts points only for verified ended events and applies reversals`() {
        val records = listOf(
            AttendanceRecordItem(
                id = "r1",
                eventId = "e1",
                eventTitle = "Workshop A",
                eventEnd = 1_500_000L, // ended (+10)
                points = 10,
                rawStatus = "verified",
                timestampMillis = 100L
            ),
            AttendanceRecordItem(
                id = "r2",
                eventId = "e2",
                eventTitle = "Workshop B",
                eventEnd = 1_600_000L, // ended (+5), then reversed by 5 (-5)
                points = 5,
                rawStatus = "verified",
                timestampMillis = 200L
            ),
            AttendanceRecordItem(
                id = "r3",
                eventId = "e3",
                eventTitle = "Future Talk",
                eventEnd = 3_000_000L, // not ended yet
                points = 20,
                rawStatus = "verified",
                timestampMillis = 300L
            ),
            AttendanceRecordItem(
                id = "r4",
                eventId = "e4",
                eventTitle = "Late Entry",
                eventEnd = 1_400_000L,
                points = 8,
                rawStatus = "needs_review", // not verified
                timestampMillis = 400L
            )
        )

        val reversals = listOf(
            PointReversalItem(
                id = "rev1",
                eventId = "e2",
                points = 5,
                reason = "Duplicate claim",
                timestampMillis = 250L
            )
        )

        val summary = PointsAndStatusCalculator.calculatePoints(
            records = records,
            nowMillis = now,
            reversals = reversals
        )
        assertEquals(10, summary.totalPoints)
        assertEquals(3, summary.history.size)
    }

    @Test
    fun `point reversal uses its resolved eventTitle even without a matching attendance record`() {
        val reversals = listOf(
            PointReversalItem(
                id = "rev_orphan",
                eventId = "evt_raw_99",
                eventTitle = "Robotics Showcase",
                points = 3,
                reason = "Admin adjustment",
                timestampMillis = 500L
            )
        )

        val summary = PointsAndStatusCalculator.calculatePoints(
            records = emptyList(),
            nowMillis = now,
            reversals = reversals
        )

        assertEquals(-3, summary.totalPoints)
        assertEquals("Robotics Showcase", summary.history.single().eventTitle)
    }
}
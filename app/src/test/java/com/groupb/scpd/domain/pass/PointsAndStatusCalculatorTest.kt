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
                eventEndMillis = 1_500_000L, // ended
                eventPoints = 10,
                rawStatus = "verified",
                timestampMillis = 100L
            ),
            AttendanceRecordItem(
                id = "r2",
                eventId = "e2",
                eventTitle = "Workshop B",
                eventEndMillis = 1_600_000L, // ended + reversed
                eventPoints = 5,
                rawStatus = "verified",
                isReversed = true,
                reversalReason = "Duplicate claim",
                timestampMillis = 200L
            ),
            AttendanceRecordItem(
                id = "r3",
                eventId = "e3",
                eventTitle = "Future Talk",
                eventEndMillis = 3_000_000L, // not ended yet
                eventPoints = 20,
                rawStatus = "verified",
                timestampMillis = 300L
            ),
            AttendanceRecordItem(
                id = "r4",
                eventId = "e4",
                eventTitle = "Late Entry",
                eventEndMillis = 1_400_000L,
                eventPoints = 8,
                rawStatus = "needs_review", // not verified
                timestampMillis = 400L
            )
        )

        val summary = PointsAndStatusCalculator.calculatePoints(records, nowMillis = now)
        assertEquals(10, summary.totalPoints)
        assertEquals(3, summary.history.size)
    }
}
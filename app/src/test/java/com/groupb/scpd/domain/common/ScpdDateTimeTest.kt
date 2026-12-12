package com.groupb.scpd.domain.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class ScpdDateTimeTest {

    // 25 Nov 2026, 06:00 UTC == 25 Nov 2026, 2:00 PM Asia/Kuala_Lumpur (UTC+8)
    private val nov25At1400Myt = 1795586400000L

    @Test
    fun `formatDateTime defaults to Asia Kuala Lumpur campus time`() {
        assertEquals("25 Nov 2026, 2:00 PM", ScpdDateTime.formatDateTime(nov25At1400Myt))
        assertEquals("2:00 PM", ScpdDateTime.formatTime(nov25At1400Myt))
        assertEquals("25 Nov 2026, 6:00 AM", ScpdDateTime.formatDateTime(nov25At1400Myt, ZoneOffset.UTC))
    }

    @Test
    fun `formatDateTimeRange omits repeated date on same day and includes both dates across midnight`() {
        val twoHoursLater = nov25At1400Myt + 2 * 60 * 60_000L
        assertEquals(
            "25 Nov 2026, 2:00 PM – 4:00 PM",
            ScpdDateTime.formatDateTimeRange(nov25At1400Myt, twoHoursLater)
        )

        val nextDay = nov25At1400Myt + 12 * 60 * 60_000L
        assertEquals(
            "25 Nov 2026, 2:00 PM – 26 Nov 2026, 2:00 AM",
            ScpdDateTime.formatDateTimeRange(nov25At1400Myt, nextDay)
        )
    }
}

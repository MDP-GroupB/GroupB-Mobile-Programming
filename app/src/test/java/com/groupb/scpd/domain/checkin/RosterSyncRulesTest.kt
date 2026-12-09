package com.groupb.scpd.domain.checkin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RosterSyncRulesTest {

    private val eventStartMillis = 1_800_000_000_000L
    private val cutoffMillis = eventStartMillis - 15 * 60_000L

    @Test
    fun `bookingCutoffMillis is 15 minutes before event start`() {
        assertEquals(cutoffMillis, RosterSyncRules.bookingCutoffMillis(eventStartMillis))
    }

    @Test
    fun `roster downloaded before booking cutoff is marked outdated`() {
        assertTrue(
            RosterSyncRules.isRosterOutdated(
                lastUpdatedAtMillis = cutoffMillis - 1_000L,
                eventStartMillis = eventStartMillis
            )
        )
    }

    @Test
    fun `roster downloaded at or after booking cutoff is not outdated`() {
        assertFalse(
            RosterSyncRules.isRosterOutdated(
                lastUpdatedAtMillis = cutoffMillis,
                eventStartMillis = eventStartMillis
            )
        )
        assertFalse(
            RosterSyncRules.isRosterOutdated(
                lastUpdatedAtMillis = cutoffMillis + 60_000L,
                eventStartMillis = eventStartMillis
            )
        )
    }

    @Test
    fun `missing timestamps are not marked outdated`() {
        assertFalse(RosterSyncRules.isRosterOutdated(0L, eventStartMillis))
        assertFalse(RosterSyncRules.isRosterOutdated(cutoffMillis - 1_000L, 0L))
    }

    @Test
    fun `postCutoffSyncDelayMillis returns positive delay before cutoff`() {
        val nowMillis = cutoffMillis - 10 * 60_000L
        val expectedDelay = 10 * 60_000L + RosterSyncRules.POST_CUTOFF_SYNC_BUFFER_MS
        assertEquals(expectedDelay, RosterSyncRules.postCutoffSyncDelayMillis(eventStartMillis, nowMillis))
    }

    @Test
    fun `postCutoffSyncDelayMillis returns null once cutoff buffer has passed`() {
        val afterCutoff = cutoffMillis + RosterSyncRules.POST_CUTOFF_SYNC_BUFFER_MS
        assertNull(RosterSyncRules.postCutoffSyncDelayMillis(eventStartMillis, afterCutoff))
    }
}
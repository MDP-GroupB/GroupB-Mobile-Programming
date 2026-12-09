package com.groupb.scpd.domain.checkin

/**
 * Pure Kotlin rules for Area D roster freshness and post-cutoff syncing.
 * Booking cut-off is T-15 minutes before event start.
 */
object RosterSyncRules {
    const val BOOKING_CUTOFF_BEFORE_START_MS = 15 * 60_000L
    const val POST_CUTOFF_SYNC_BUFFER_MS = 5_000L

    /** Timestamp when bookings and cancellations lock (startTime - 15 min). */
    fun bookingCutoffMillis(eventStartMillis: Long): Long =
        eventStartMillis - BOOKING_CUTOFF_BEFORE_START_MS

    /**
     * True if the cached roster was downloaded before the T-15 booking cut-off,
     * meaning late bookings or cancellations may not be reflected in Room yet.
     */
    fun isRosterOutdated(
        lastUpdatedAtMillis: Long,
        eventStartMillis: Long
    ): Boolean {
        if (lastUpdatedAtMillis <= 0L || eventStartMillis <= 0L) return false
        return lastUpdatedAtMillis < bookingCutoffMillis(eventStartMillis)
    }

    /** Convenience overload for a nullable [CachedEvent] loaded from Room. */
    fun isRosterOutdated(cachedEvent: CachedEvent?): Boolean {
        if (cachedEvent == null) return false
        return isRosterOutdated(
            lastUpdatedAtMillis = cachedEvent.updatedAtMillis,
            eventStartMillis = cachedEvent.startTimeMillis
        )
    }

    /**
     * Delay in milliseconds until the scheduled post-cutoff sync should run
     * (5 seconds after bookingCutoff so last-second bookings settle), or null if
     * the cut-off has already passed (in which case a manual refresh is immediate).
     */
    fun postCutoffSyncDelayMillis(
        eventStartMillis: Long,
        nowMillis: Long
    ): Long? {
        if (eventStartMillis <= 0L) return null
        val targetMillis = bookingCutoffMillis(eventStartMillis) + POST_CUTOFF_SYNC_BUFFER_MS
        val delay = targetMillis - nowMillis
        return if (delay > 0L) delay else null
    }
}
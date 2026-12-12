package com.groupb.scpd.domain.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Shared campus timezone and thread-safe java.time formatters used across all areas. */
object ScpdDateTime {
    val CAMPUS_ZONE: ZoneId = ZoneId.of("Asia/Kuala_Lumpur")

    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** e.g. "25 Nov 2026, 2:00 PM" in [zone] (defaults to Malaysia campus time). */
    fun formatDateTime(millis: Long, zone: ZoneId = CAMPUS_ZONE): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(dateTimeFormatter)

    /** e.g. "5:45 PM" in [zone] (defaults to Malaysia campus time). */
    fun formatTime(millis: Long, zone: ZoneId = CAMPUS_ZONE): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(timeFormatter)

    /** Formats a start–end range, omitting the repeated date when both fall on the same day. */
    fun formatDateTimeRange(
        startMillis: Long,
        endMillis: Long,
        zone: ZoneId = CAMPUS_ZONE,
    ): String {
        val startZdt = Instant.ofEpochMilli(startMillis).atZone(zone)
        val startText = startZdt.format(dateTimeFormatter)
        if (endMillis <= startMillis) return startText

        val endZdt = Instant.ofEpochMilli(endMillis).atZone(zone)
        return if (startZdt.toLocalDate() == endZdt.toLocalDate()) {
            "$startText – ${endZdt.format(timeFormatter)}"
        } else {
            "$startText – ${endZdt.format(dateTimeFormatter)}"
        }
    }
}

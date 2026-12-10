package com.groupb.scpd.domain.checkin

/**
 * Lightweight event summary shown on PrepareScanner so the committee member
 * can confirm they typed the right Event ID before downloading the roster.
 */
data class ScannerEventPreview(
    val eventId: String,
    val title: String,
    val clubName: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long
)
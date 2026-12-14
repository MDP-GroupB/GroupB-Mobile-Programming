package com.groupb.scpd.domain.booking

data class BookedEvent(
    val id: String,
    val title: String,
    val venue: String,
    val startMillis: Long,
    val eventCancelled: Boolean = false   // SQA F05: the office cancelled the event
)
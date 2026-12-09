
package com.groupb.scpd.domain.booking

data class BookedEvent(
    val id: String,
    val title: String,
    val venue: String,
    val startMillis: Long
)


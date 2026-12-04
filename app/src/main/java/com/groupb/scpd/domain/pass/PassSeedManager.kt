package com.groupb.scpd.domain.pass

import java.security.SecureRandom

data class GeneratedPassMaterial(
    val seed: String,
    val slotHashes: List<String>
)

object PassSeedManager {

    const val CHECKIN_OPEN_BEFORE_START_MILLIS = 10 * 60 * 1000L // T-10
    const val CHECKIN_CLOSE_AFTER_START_MILLIS = 30 * 60 * 1000L // T+30
    const val SLOT_DURATION_MILLIS = 20_000L
    const val TOTAL_SLOTS = 120

    private val secureRandom = SecureRandom()

    /** Generate a cryptographically strong 256-bit (64-char hex) seed per event on the device. */
    fun generateNewSeed(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /** Helper for Area B when creating a booking: generates a fresh seed and its 120 slotHashes. */
    fun createSeedAndHashes(eventId: String, uid: String): GeneratedPassMaterial {
        val seed = generateNewSeed()
        val hashes = CodeGenerator.generateSlotHashes(
            secretSeed = seed,
            eventId = eventId,
            uid = uid
        )
        return GeneratedPassMaterial(seed = seed, slotHashes = hashes)
    }

    /** Check-in opens at T-10 minutes. */
    fun checkinOpensMillis(eventStartMillis: Long): Long {
        return eventStartMillis - CHECKIN_OPEN_BEFORE_START_MILLIS
    }

    /** Calculate the current 20-second slot index (0..119) relative to T-10. */
    fun calculateSlot(nowMillis: Long, eventStartMillis: Long): Int {
        val opensAt = checkinOpensMillis(eventStartMillis)
        val elapsedMillis = (nowMillis - opensAt).coerceAtLeast(0L)
        return (elapsedMillis / SLOT_DURATION_MILLIS).toInt().coerceIn(0, TOTAL_SLOTS - 1)
    }

    /** Remaining seconds in the current 20-second window (1..20). */
    fun remainingSecondsInSlot(nowMillis: Long, eventStartMillis: Long): Int {
        val opensAt = checkinOpensMillis(eventStartMillis)
        val elapsedSeconds = ((nowMillis - opensAt).coerceAtLeast(0L)) / 1000L
        return (20L - (elapsedSeconds % 20L)).toInt().coerceIn(1, 20)
    }
}
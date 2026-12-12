package com.groupb.scpd.domain.pass

import com.groupb.scpd.domain.checkin.CheckInSlot
import com.groupb.scpd.domain.checkin.CheckInWindow
import java.security.SecureRandom

data class GeneratedPassMaterial(
    val seed: String,
    val slotHashes: List<String>
)

sealed interface PassWindowState {
    /** Check-in has not opened yet (< T-10m). QR tokens must not be revealed early. */
    data class BeforeWindow(val opensAtMillis: Long) : PassWindowState

    /** Check-in is currently open ([T-10m, T+30m)). Safe to display live rotating QR token. */
    data class Open(val slot: Int, val remainingSeconds: Int) : PassWindowState

    /** Check-in has closed (>= T+30m). */
    data class Closed(val closedAtMillis: Long) : PassWindowState
}

object PassSeedManager {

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

    /** Check-in opens at T-10 minutes via shared CheckInWindow. */
    fun checkinOpensMillis(eventStartMillis: Long): Long {
        return CheckInWindow.opensAtMillis(eventStartMillis)
    }

    /** Calculate the current 20-second slot index (0..119) via shared CheckInSlot. */
    fun calculateSlot(nowMillis: Long, eventStartMillis: Long): Int {
        val opensAt = CheckInWindow.opensAtMillis(eventStartMillis)
        if (nowMillis < opensAt) return 0
        return CheckInSlot.slotIndexFor(opensAt, nowMillis) ?: (CheckInSlot.TOTAL_SLOTS - 1)
    }

    /** Remaining seconds in the current 20-second window (1..20) via shared CheckInSlot. */
    fun remainingSecondsInSlot(nowMillis: Long, eventStartMillis: Long): Int {
        val opensAt = CheckInWindow.opensAtMillis(eventStartMillis)
        val elapsedMillis = (nowMillis - opensAt).coerceAtLeast(0L)
        val elapsedIntoSlot = elapsedMillis % CheckInSlot.SLOT_DURATION_MILLIS
        val remainingMillis = CheckInSlot.SLOT_DURATION_MILLIS - elapsedIntoSlot
        return ((remainingMillis + 999L) / 1000L).toInt().coerceIn(1, CheckInSlot.SLOT_DURATION_SECONDS.toInt())
    }

    /** Evaluates whether the pass check-in window is not open yet, currently live, or closed. */
    fun windowState(nowMillis: Long, eventStartMillis: Long): PassWindowState {
        val opensAt = CheckInWindow.opensAtMillis(eventStartMillis)
        val closesAt = CheckInWindow.closesAtMillis(eventStartMillis)
        return when {
            nowMillis < opensAt -> PassWindowState.BeforeWindow(opensAt)
            nowMillis >= closesAt -> PassWindowState.Closed(closesAt)
            else -> {
                val slot = CheckInSlot.slotIndexFor(opensAt, nowMillis) ?: 0
                val remaining = remainingSecondsInSlot(nowMillis, eventStartMillis)
                PassWindowState.Open(slot = slot, remainingSeconds = remaining)
            }
        }
    }
}
package com.groupb.scpd.domain.pass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeGeneratorTest {

    @Test
    fun `generateSlotHashes produces 120 hashes matching individual slot codes`() {
        val seed = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val eventId = "evt_ai_talk"
        val uid = "student_001"

        val hashes = CodeGenerator.generateSlotHashes(seed, eventId, uid)
        assertEquals(120, hashes.size)

        val slot0Code = CodeGenerator.generateSlotCode(seed, eventId, uid, 0)
        assertEquals(CodeGenerator.sha256(slot0Code), hashes[0])

        val slot119Code = CodeGenerator.generateSlotCode(seed, eventId, uid, 119)
        assertEquals(CodeGenerator.sha256(slot119Code), hashes[119])
    }

    @Test
    fun `different slots or seeds produce different codes`() {
        val eventId = "evt_ai_talk"
        val uid = "student_001"
        val seedA = PassSeedManager.generateNewSeed()
        val seedB = PassSeedManager.generateNewSeed()

        assertNotEquals(seedA, seedB)
        assertEquals(64, seedA.length)

        val codeSlot0 = CodeGenerator.generateSlotCode(seedA, eventId, uid, 0)
        val codeSlot1 = CodeGenerator.generateSlotCode(seedA, eventId, uid, 1)
        assertNotEquals(codeSlot0, codeSlot1)

        val codeOtherSeed = CodeGenerator.generateSlotCode(seedB, eventId, uid, 0)
        assertNotEquals(codeSlot0, codeOtherSeed)
    }

    @Test
    fun `buildQrPayload formats as eventId pipe uid pipe slot pipe code`() {
        val seed = "test_seed_123"
        val payload = CodeGenerator.buildQrPayload(seed, "evt1", "uid1", 5)
        val parts = payload.split("|")

        assertEquals(4, parts.size)
        assertEquals("evt1", parts[0])
        assertEquals("uid1", parts[1])
        assertEquals("5", parts[2])
        assertEquals(64, parts[3].length)
    }

    @Test
    fun `slot calculation aligns to T-10 check-in window and 20s intervals`() {
        val eventStart = 1_000_000_000L
        val opensAt = PassSeedManager.checkinOpensMillis(eventStart) // T - 10 mins

        assertEquals(0, PassSeedManager.calculateSlot(opensAt, eventStart))
        assertEquals(0, PassSeedManager.calculateSlot(opensAt + 19_999L, eventStart))
        assertEquals(1, PassSeedManager.calculateSlot(opensAt + 20_000L, eventStart))
        assertEquals(119, PassSeedManager.calculateSlot(opensAt + 200 * 20_000L, eventStart))
        assertTrue(PassSeedManager.remainingSecondsInSlot(opensAt + 5_000L, eventStart) in 1..20)
    }

    @Test
    fun `windowState gates pass display before T-10, during check-in, and after T+30`() {
        val eventStart = 1_000_000_000L
        val opensAt = eventStart - 10 * 60_000L
        val closesAt = eventStart + 30 * 60_000L

        assertEquals(
            PassWindowState.BeforeWindow(opensAt),
            PassSeedManager.windowState(opensAt - 1L, eventStart)
        )

        val openState = PassSeedManager.windowState(opensAt + 25_000L, eventStart)
        assertTrue(openState is PassWindowState.Open)
        openState as PassWindowState.Open
        assertEquals(1, openState.slot)
        assertEquals(15, openState.remainingSeconds)

        assertEquals(
            PassWindowState.Closed(closesAt),
            PassSeedManager.windowState(closesAt, eventStart)
        )
    }
}
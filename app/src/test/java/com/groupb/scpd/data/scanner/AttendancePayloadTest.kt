package com.groupb.scpd.data.scanner

import com.groupb.scpd.domain.checkin.PendingAttendance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendancePayloadTest {

    private val qrRecord = PendingAttendance(
        eventId = "test-event-1",
        userId = "student-uid-1",
        studentName = "Student One",
        maskedId = "203***11",
        method = "qr",
        slot = 4,
        code = "a".repeat(64),
        scannedAtMillis = 1_800_000_000_000L,
        scannedByUid = "committee-uid",
        points = 2,
        eventEndMillis = 1_800_007_200_000L
    )

    @Test
    fun `qr payload includes required fields and omits manual fields`() {
        val payload = FirestoreScannerRepository.buildAttendancePayload(
            record = qrRecord,
            scannedBy = "committee-uid",
            scannedAt = "ts_scanned",
            eventEnd = "ts_end",
            uploadedAt = "ts_uploaded",
            isLateQrUpload = false
        )

        assertEquals("student-uid-1", payload["userId"])
        assertEquals("Student One", payload["studentName"])
        assertEquals("203***11", payload["maskedId"])
        assertEquals("qr", payload["method"])
        assertEquals("verified", payload["status"])
        assertEquals(4, payload["slot"])
        assertEquals("a".repeat(64), payload["code"])
        assertEquals("committee-uid", payload["scannedBy"])
        assertEquals(2, payload["points"])
        assertEquals("ts_scanned", payload["scannedAt"])
        assertEquals("ts_uploaded", payload["uploadedAt"])
        assertEquals("ts_end", payload["eventEnd"])
        assertFalse(payload.containsKey("reason"))
        assertFalse(payload.containsKey("idCheckMethod"))
    }

    @Test
    fun `late qr upload sets status to needs_review`() {
        val payload = FirestoreScannerRepository.buildAttendancePayload(
            record = qrRecord,
            scannedBy = "committee-uid",
            scannedAt = "ts_scanned",
            eventEnd = "ts_end",
            uploadedAt = "ts_uploaded",
            isLateQrUpload = true
        )

        assertEquals("needs_review", payload["status"])
    }

    @Test
    fun `manual payload includes reason and idCheckMethod and omits qr fields`() {
        val manualRecord = qrRecord.copy(
            method = "manual",
            slot = null,
            code = null,
            reason = "Phone battery died",
            idCheckMethod = "student card checked"
        )

        val payload = FirestoreScannerRepository.buildAttendancePayload(
            record = manualRecord,
            scannedBy = "committee-uid",
            scannedAt = "ts_scanned",
            eventEnd = "ts_end",
            uploadedAt = "ts_uploaded"
        )

        assertEquals("manual", payload["method"])
        assertEquals("needs_review", payload["status"])
        assertEquals("Phone battery died", payload["reason"])
        assertEquals("student card checked", payload["idCheckMethod"])
        assertFalse(payload.containsKey("slot"))
        assertFalse(payload.containsKey("code"))
        assertTrue(payload.values.none { it == null })
    }

    @Test
    fun `isLateQrUpload uses persisted eventStartMillis even when cached event was cleared on sign-out`() {
        val eventStart = 1_800_000_000_000L
        val recordWithStart = qrRecord.copy(eventStartMillis = eventStart)
        val within24h = eventStart + 30 * 60_000L + 12 * 60 * 60_000L
        val after24h = eventStart + 30 * 60_000L + 24 * 60 * 60_000L + 1_000L

        assertFalse(
            FirestoreScannerRepository.isLateQrUpload(
                record = recordWithStart,
                cachedEventStartMillis = null,
                nowMillis = within24h
            )
        )
        assertTrue(
            FirestoreScannerRepository.isLateQrUpload(
                record = recordWithStart,
                cachedEventStartMillis = null,
                nowMillis = after24h
            )
        )
    }

    @Test
    fun `isLateQrUpload falls back to cached event start time for legacy rows`() {
        val eventStart = 1_800_000_000_000L
        val legacyRecord = qrRecord.copy(eventStartMillis = 0L)
        val after24h = eventStart + 30 * 60_000L + 24 * 60 * 60_000L + 1_000L

        assertTrue(
            FirestoreScannerRepository.isLateQrUpload(
                record = legacyRecord,
                cachedEventStartMillis = eventStart,
                nowMillis = after24h
            )
        )
        assertFalse(
            FirestoreScannerRepository.isLateQrUpload(
                record = legacyRecord.copy(method = "manual"),
                cachedEventStartMillis = eventStart,
                nowMillis = after24h
            )
        )
    }
}
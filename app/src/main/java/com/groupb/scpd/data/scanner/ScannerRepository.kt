package com.groupb.scpd.data.scanner

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.groupb.scpd.data.local.CachedBookingEntity
import com.groupb.scpd.data.local.CachedEventEntity
import com.groupb.scpd.data.local.PendingAttendanceEntity
import com.groupb.scpd.data.local.ScannerDao
import com.groupb.scpd.domain.checkin.CachedBookingForCheck
import com.groupb.scpd.domain.checkin.CachedEvent
import com.groupb.scpd.domain.checkin.CheckInWindow
import com.groupb.scpd.domain.checkin.PendingAttendance
import com.groupb.scpd.domain.checkin.ScannerEventPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.Date

/** Thrown when an attendance upload attempt runs with no signed-in Firebase user. */
class ScannerSignedOutException : IllegalStateException("Cannot upload attendance while signed out")

interface ScannerRepository {
    /** Looks up basic event info (name, club, date/time) so the scanner can confirm the right event. */
    suspend fun lookupEvent(eventId: String): ScannerEventPreview?

    /** Downloads event metadata and confirmed bookings for [eventId] from Firestore into Room. */
    suspend fun downloadAndCacheBookings(eventId: String): Int

    /** Observes how many bookings are currently cached offline in Room for [eventId]. */
    fun observeCachedBookingCount(eventId: String): Flow<Int>

    suspend fun getCachedEvent(eventId: String): CachedEvent?
    suspend fun getCachedBookings(eventId: String): List<CachedBookingForCheck>
    suspend fun getRecordedUserIds(eventId: String): Set<String>

    /** Saves a verified scan to Room. Returns true if inserted, false if already recorded. */
    suspend fun savePendingAttendance(record: PendingAttendance): Boolean

    fun observePendingAttendance(eventId: String): Flow<List<PendingAttendance>>
    fun currentScannerUid(): String

    /** Uploads all PENDING offline scans in Room to Firestore. Throws IOException if offline. */
    suspend fun uploadPendingAttendance(): Int
}

class FirestoreScannerRepository(
    private val firestore: FirebaseFirestore,
    private val scannerDao: ScannerDao,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) : ScannerRepository {

    override suspend fun lookupEvent(eventId: String): ScannerEventPreview? {
        val trimmedId = eventId.trim()
        require(trimmedId.isNotEmpty()) { "Event ID cannot be empty" }

        val eventDoc = try {
            firestore.collection("events")
                .document(trimmedId)
                .get(Source.SERVER)
                .await()
        } catch (e: FirebaseNetworkException) {
            throw IOException("No connection", e)
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    throw SecurityException("Permission denied", e)

                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    throw IOException("No connection", e)

                else -> throw e
            }
        }

        if (!eventDoc.exists()) return null

        return ScannerEventPreview(
            eventId = trimmedId,
            title = eventDoc.getString("title")?.ifBlank { trimmedId } ?: trimmedId,
            clubName = eventDoc.getString("clubName").orEmpty(),
            startTimeMillis = eventDoc.getTimestamp("startTime")?.toDate()?.time ?: 0L,
            endTimeMillis = eventDoc.getTimestamp("endTime")?.toDate()?.time ?: 0L
        )
    }

    override suspend fun downloadAndCacheBookings(eventId: String): Int {
        val trimmedId = eventId.trim()
        require(trimmedId.isNotEmpty()) { "Event ID cannot be empty" }

        val (eventDoc, bookingDocs) = try {
            val eventSnapshot = firestore.collection("events")
                .document(trimmedId)
                .get(Source.SERVER)
                .await()

            val bookingsSnapshot = firestore.collection("events")
                .document(trimmedId)
                .collection("bookings")
                .whereEqualTo("status", "confirmed")
                .get(Source.SERVER)
                .await()

            eventSnapshot to bookingsSnapshot.documents
        } catch (e: FirebaseNetworkException) {
            throw IOException("No connection", e)
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    throw SecurityException("Permission denied", e)

                FirebaseFirestoreException.Code.UNAVAILABLE ->
                    throw IOException("No connection", e)

                else -> throw e
            }
        }

        if (eventDoc.exists()) {
            val cachedEvent = CachedEventEntity(
                eventId = trimmedId,
                title = eventDoc.getString("title") ?: trimmedId,
                startTimeMillis = eventDoc.getTimestamp("startTime")?.toDate()?.time ?: 0L,
                endTimeMillis = eventDoc.getTimestamp("endTime")?.toDate()?.time ?: 0L,
                points = (eventDoc.getLong("points") ?: eventDoc.getLong("requestedPoints")
                ?: 0L).toInt(),
                updatedAtMillis = System.currentTimeMillis()
            )
            scannerDao.upsertEvent(cachedEvent)
        }

        val entities = bookingDocs.map { doc ->
            val userId = doc.getString("userId") ?: doc.id
            val studentName = doc.getString("studentName") ?: "Unknown Student"
            val maskedId = doc.getString("maskedId") ?: "***"
            val status = doc.getString("status") ?: "confirmed"
            val slotHashes = (doc.get("slotHashes") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()

            CachedBookingEntity.fromFirestoreBooking(
                eventId = trimmedId,
                userId = userId,
                studentName = studentName,
                maskedId = maskedId,
                status = status,
                slotHashes = slotHashes
            )
        }

        scannerDao.replaceBookingsForEvent(trimmedId, entities)
        return entities.size
    }

    override fun observeCachedBookingCount(eventId: String): Flow<Int> =
        scannerDao.observeBookingCountForEvent(eventId.trim())

    override suspend fun getCachedEvent(eventId: String): CachedEvent? =
        scannerDao.getEvent(eventId.trim())?.toDomain()

    override suspend fun getCachedBookings(eventId: String): List<CachedBookingForCheck> =
        scannerDao.getBookingsForEvent(eventId.trim()).map { it.toDomainCheckModel() }

    override suspend fun getRecordedUserIds(eventId: String): Set<String> =
        scannerDao.getRecordedUserIdsForEvent(eventId.trim()).toSet()

    override suspend fun savePendingAttendance(record: PendingAttendance): Boolean =
        scannerDao.insertPendingAttendance(PendingAttendanceEntity.fromDomain(record)) != -1L

    override fun observePendingAttendance(eventId: String): Flow<List<PendingAttendance>> =
        scannerDao.observePendingAttendanceForEvent(eventId.trim())
            .map { rows -> rows.map { it.toDomain() } }

    override fun currentScannerUid(): String = auth.currentUser?.uid.orEmpty()

    override suspend fun uploadPendingAttendance(): Int {
        val currentUid = currentScannerUid()
        if (currentUid.isBlank()) {
            throw ScannerSignedOutException()
        }

        val pending = scannerDao.getUnsyncedAttendanceForScanner(currentUid)
        if (pending.isEmpty()) return 0

        var uploadedCount = 0

        for (entity in pending) {
            val record = entity.toDomain()
            val cachedEvent = scannerDao.getEvent(record.eventId)
            val isLateQrUpload = isLateQrUpload(
                record = record,
                cachedEventStartMillis = cachedEvent?.startTimeMillis,
                nowMillis = System.currentTimeMillis()
            )

            val payload = buildAttendancePayload(
                record = record,
                scannedBy = currentUid,
                scannedAt = Timestamp(Date(record.scannedAtMillis)),
                eventEnd = Timestamp(Date(record.eventEndMillis)),
                uploadedAt = FieldValue.serverTimestamp(),
                isLateQrUpload = isLateQrUpload
            )

            val docRef = firestore.collection("events")
                .document(record.eventId)
                .collection("attendance")
                .document(record.userId)

            try {
                // Single set() write only (no SetOptions.merge) — Firestore rules reject overwrites.
                docRef.set(payload).await()
                val syncedState = if (payload["status"] == "verified") "SYNCED_VERIFIED" else "SYNCED_NEEDS_REVIEW"
                scannerDao.updateSyncState(record.eventId, record.userId, syncedState)
                uploadedCount++
            } catch (e: FirebaseNetworkException) {
                throw IOException("No connection", e)
            } catch (e: FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.UNAVAILABLE ->
                        throw IOException("No connection", e)
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> {
                        val alreadyExists = runCatching { docRef.get().await().exists() }.getOrDefault(false)
                        if (alreadyExists) {
                            scannerDao.updateSyncState(record.eventId, record.userId, "DUPLICATE")
                        } else if (record.method == "qr" && payload["status"] == "verified") {
                            // Server clock may have crossed the 24h late-upload threshold; retry once as needs_review.
                            val fallbackPayload = buildAttendancePayload(
                                record = record,
                                scannedBy = currentUid,
                                scannedAt = Timestamp(Date(record.scannedAtMillis)),
                                eventEnd = Timestamp(Date(record.eventEndMillis)),
                                uploadedAt = FieldValue.serverTimestamp(),
                                isLateQrUpload = true
                            )
                            try {
                                docRef.set(fallbackPayload).await()
                                scannerDao.updateSyncState(record.eventId, record.userId, "SYNCED_NEEDS_REVIEW")
                                uploadedCount++
                            } catch (retryNet: FirebaseNetworkException) {
                                throw IOException("No connection", retryNet)
                            } catch (retryFs: FirebaseFirestoreException) {
                                if (retryFs.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                                    throw IOException("No connection", retryFs)
                                } else {
                                    scannerDao.updateSyncState(record.eventId, record.userId, "REJECTED")
                                }
                            }
                        } else {
                            scannerDao.updateSyncState(record.eventId, record.userId, "REJECTED")
                        }
                    }
                    else -> throw e
                }
            }
        }

        return uploadedCount
    }

    companion object {
        private const val LATE_UPLOAD_THRESHOLD_MS = 24 * 60 * 60_000L

        /**
         * Determines whether a QR attendance upload crossed the 24-hour late-upload cutoff.
         * Uses [PendingAttendance.eventStartMillis] first so accuracy is preserved even after
         * sign-out clears `cached_events`, falling back to [cachedEventStartMillis] for legacy rows.
         */
        internal fun isLateQrUpload(
            record: PendingAttendance,
            cachedEventStartMillis: Long?,
            nowMillis: Long
        ): Boolean {
            if (record.method != "qr") return false
            val eventStart = record.eventStartMillis.takeIf { it > 0L }
                ?: cachedEventStartMillis?.takeIf { it > 0L }
                ?: return false
            val checkinClosesMillis = CheckInWindow.closesAtMillis(eventStart)
            return nowMillis > checkinClosesMillis + LATE_UPLOAD_THRESHOLD_MS
        }

        /**
         * Builds the Firestore document map matching the strict PR #16 attendance rules:
         * omits any optional/null fields instead of writing nulls.
         */
        internal fun buildAttendancePayload(
            record: PendingAttendance,
            scannedBy: String,
            scannedAt: Any,
            eventEnd: Any,
            uploadedAt: Any,
            isLateQrUpload: Boolean = false
        ): Map<String, Any> = buildMap {
            put("userId", record.userId)
            put("studentName", record.studentName)
            put("maskedId", record.maskedId)
            put("method", record.method)
            put("scannedAt", scannedAt)
            put("uploadedAt", uploadedAt)
            put("scannedBy", scannedBy)
            put("points", record.points)
            put("eventEnd", eventEnd)

            if (record.method == "qr") {
                put("status", if (isLateQrUpload) "needs_review" else "verified")
                record.slot?.let { put("slot", it) }
                record.code?.takeIf { it.isNotBlank() }?.let { put("code", it) }
            } else {
                put("status", "needs_review")
                record.reason?.takeIf { it.isNotBlank() }?.let { put("reason", it) }
                record.idCheckMethod?.takeIf { it.isNotBlank() }?.let { put("idCheckMethod", it) }
            }
        }
    }
}
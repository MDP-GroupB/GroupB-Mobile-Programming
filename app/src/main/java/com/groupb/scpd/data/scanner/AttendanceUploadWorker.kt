package com.groupb.scpd.data.scanner

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import com.groupb.scpd.ScpdApp
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Background worker that uploads PENDING offline attendance scans from Room
 * to Firestore (events/{eventId}/attendance/{uid}) once a network connection is available.
 */
class AttendanceUploadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repository = (applicationContext as ScpdApp).container.scannerRepository
        return try {
            repository.uploadPendingAttendance()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            // Offline or transient Firestore UNAVAILABLE error — let WorkManager retry with backoff.
            Result.retry()
        } catch (_: ScannerSignedOutException) {
            // Scanner is signed out — keep rows PENDING and retry once they sign back in.
            Result.retry()
        } catch (_: IllegalArgumentException) {
            // e.g. scanner is temporarily signed out — retry later.
            Result.retry()
        } catch (_: Exception) {
            Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "scpd_attendance_upload"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<AttendanceUploadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .build()

            // APPEND_OR_REPLACE ensures a new scan recorded while a previous upload is finishing
            // still gets picked up in a follow-up run instead of being dropped.
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }
    }
}
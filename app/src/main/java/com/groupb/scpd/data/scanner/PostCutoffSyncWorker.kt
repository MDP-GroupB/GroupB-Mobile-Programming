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
import androidx.work.workDataOf
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.domain.checkin.RosterSyncRules
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Scheduled one-off background worker that downloads the final locked roster
 * right after the T-15 booking cut-off so late bookings/cancellations are captured
 * before check-in opens at T-10.
 */
class PostCutoffSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString(KEY_EVENT_ID)?.trim().orEmpty()
        if (eventId.isEmpty()) return Result.failure()

        val repository = (applicationContext as ScpdApp).container.scannerRepository
        if (repository.currentScannerUid().isBlank()) return Result.success()
        return try {
            repository.downloadAndCacheBookings(eventId)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            Result.retry()
        } catch (_: SecurityException) {
            Result.failure()
        } catch (_: Exception) {
            Result.failure()
        }
    }

    companion object {
        private const val KEY_EVENT_ID = "event_id"
        const val TAG = "scpd_post_cutoff_sync"

        private fun uniqueWorkName(eventId: String): String =
            "scpd_post_cutoff_sync_$eventId"

        /** Cancels every scheduled post-cutoff roster refresh (called on sign-out). */
        fun cancelAll(context: Context) {
            WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
        }

        /**
         * Schedules a one-off roster sync right after T-15 if the cut-off is still in the future.
         * If the cut-off has already passed, cancels any stale scheduled work for this event.
         */
        fun schedule(
            context: Context,
            eventId: String,
            eventStartMillis: Long,
            nowMillis: Long = System.currentTimeMillis()
        ) {
            val trimmedId = eventId.trim()
            if (trimmedId.isEmpty()) return

            val workManager = WorkManager.getInstance(context)
            val delayMillis = RosterSyncRules.postCutoffSyncDelayMillis(eventStartMillis, nowMillis)
            if (delayMillis == null) {
                workManager.cancelUniqueWork(uniqueWorkName(trimmedId))
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<PostCutoffSyncWorker>()
                .setInputData(workDataOf(KEY_EVENT_ID to trimmedId))
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    WorkRequest.MIN_BACKOFF_MILLIS,
                    TimeUnit.MILLISECONDS
                )
                .addTag(TAG)
                .build()

            workManager.enqueueUniqueWork(
                uniqueWorkName(trimmedId),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
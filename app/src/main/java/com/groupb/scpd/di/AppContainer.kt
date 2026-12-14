package com.groupb.scpd.di

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.data.AuthRepository
import com.groupb.scpd.data.FirebaseAuthRepository
import com.groupb.scpd.data.access.FirestoreScanAccessRepository
import com.groupb.scpd.data.access.ScanAccessRepository
import com.groupb.scpd.data.local.ScannerDatabase
import com.groupb.scpd.data.pass.AttendanceAndPointsRepository
import com.groupb.scpd.data.pass.FirestoreAttendanceAndPointsRepository
import com.groupb.scpd.data.pass.FirestorePassRepository
import com.groupb.scpd.data.pass.PassRepository
import com.groupb.scpd.data.pass.SeedStore
import com.groupb.scpd.data.proposal.AndroidEpfPdfExporter
import com.groupb.scpd.data.proposal.EpfPdfExporter
import com.groupb.scpd.data.proposal.FirestoreProposalRepository
import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.data.reminder.DataStoreReminderSettingsRepository
import com.groupb.scpd.data.reminder.ReminderSettingsRepository
import com.groupb.scpd.data.reminder.ReminderSync
import com.groupb.scpd.data.reminder.WorkManagerReminderScheduler
import com.groupb.scpd.data.scanner.AttendanceUploadWorker
import com.groupb.scpd.data.scanner.FirestoreScannerRepository
import com.groupb.scpd.data.scanner.PostCutoffSyncWorker
import com.groupb.scpd.data.scanner.ScannerRepository
import com.groupb.scpd.data.team.FirestoreTeamRepository
import com.groupb.scpd.data.team.TeamRepository
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.data.booking.FirebaseBookingRepository


/** Creates every repository once. Each area adds its own line here. Uses the application context only. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext   // never an Activity (Storage lecture)

    /** Application-lifetime IO scope for short fire-and-forget clean-up/flush work. */
    val appIoScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val authRepository: AuthRepository by lazy { FirebaseAuthRepository() }
    // Area B: Booking
    val bookingRepository: BookingRepository by lazy {
        FirebaseBookingRepository(
            seedStore = seedStore
        )
    }

    /** Area A: autosaved proposal forms, kept in the app's private file folder. */
    val proposalDraftStore by lazy {
        ProposalDraftStore(File(appContext.filesDir, "proposal_drafts"))
    }

    /** Area A: saves and loads club proposals in Firestore. */
    val proposalRepository: ProposalRepository by lazy { FirestoreProposalRepository() }

    /** Area A: saves a proposal as a PDF file the manager picks (Export as PDF). */
    val epfPdfExporter: EpfPdfExporter by lazy { AndroidEpfPdfExporter(appContext.contentResolver) }

    /** The signed-in user's Firebase uid, or null. Wiring stays here, so ViewModels never touch Firebase. */
    val currentUserId: () -> String? = { FirebaseAuth.getInstance().currentUser?.uid }

    private val scannerDatabase: ScannerDatabase by lazy {
        ScannerDatabase.getInstance(appContext)
    }

    val scannerRepository: ScannerRepository by lazy {
        FirestoreScannerRepository(
            firestore = FirebaseFirestore.getInstance(),
            scannerDao = scannerDatabase.scannerDao()
        )
    }

    /** Area C: device-local secret seed storage for student passes. */
    val seedStore: SeedStore by lazy {
        SeedStore(appContext)
    }

    /** Area C: student pass QR token generation and verification. */
    val passRepository: PassRepository by lazy {
        FirestorePassRepository()
    }

    /** Area C: attendance records, points calculation, and manual review queue. */
    val attendanceAndPointsRepository: AttendanceAndPointsRepository by lazy {
        FirestoreAttendanceAndPointsRepository()
    }

    /** Area D: schedules WorkManager to upload queued offline scans once connected. */
    val enqueueAttendanceUpload: () -> Unit = { AttendanceUploadWorker.enqueue(appContext) }

    /** Area D: schedules WorkManager to refresh the final roster right after the T-15 booking cut-off. */
    val schedulePostCutoffSync: (String, Long) -> Unit = { eventId, eventStartMillis ->
        PostCutoffSyncWorker.schedule(appContext, eventId, eventStartMillis)
    }

    /** Area A: event teams (C3) and the student directory. */
    val teamRepository: TeamRepository by lazy { FirestoreTeamRepository() }

    /** Area A: decides whether Home shows Committee tools and Reviewer queue. */
    val scanAccessRepository: ScanAccessRepository by lazy { FirestoreScanAccessRepository() }

    /** Area A: the signed-in student's reminder settings (S13), kept in DataStore per account. */
    val reminderSettings: ReminderSettingsRepository by lazy {
        DataStoreReminderSettingsRepository(appContext, currentUserId)
    }

    /** Area A: keeps the reminder jobs in step with the student's bookings and settings (S13). */
    val reminderSync: ReminderSync by lazy {
        ReminderSync(
            loadBookings = { bookingRepository.myBookings() },
            settings = reminderSettings,
            scheduler = WorkManagerReminderScheduler(WorkManager.getInstance(appContext)),
        )
    }

    /** Area A: run on sign-out so the next user on this phone starts clean (SQA fix). */
    val clearLocalDataOnSignOut: suspend () -> Unit = {
        scannerDatabase.scannerDao().clearDownloadedRosters()
        PostCutoffSyncWorker.cancelAll(appContext)
        reminderSync.onSignOut()   // no reminders left for the next person; settings stay with the account
    }

    /** Area D/A: counts offline attendance scans waiting to upload for the currently signed-in scanner. */
    val countPendingUploadsForCurrentUser: suspend () -> Int = {
        val uid = currentUserId().orEmpty()
        if (uid.isBlank()) 0 else scannerDatabase.scannerDao().countUnsyncedAttendanceForScanner(uid)
    }
}

package com.groupb.scpd.di

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.data.AuthRepository
import com.groupb.scpd.data.FirebaseAuthRepository
import com.groupb.scpd.data.booking.BookingRepository
import com.groupb.scpd.data.booking.FirebaseBookingRepository
import com.groupb.scpd.data.local.ScannerDatabase
import com.groupb.scpd.data.proposal.FirestoreProposalRepository
import com.groupb.scpd.data.proposal.ProposalDraftStore
import com.groupb.scpd.data.proposal.ProposalRepository
import com.groupb.scpd.data.scanner.FirestoreScannerRepository
import com.groupb.scpd.data.scanner.ScannerRepository
import java.io.File

/** Creates every repository once. Each area adds its own line here. Uses the application context only. */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val authRepository: AuthRepository by lazy {
        FirebaseAuthRepository()
    }

    // Area B: booking
    val bookingRepository: BookingRepository by lazy {
        FirebaseBookingRepository()
    }

    // Area A: proposal drafts
    val proposalDraftStore by lazy {
        ProposalDraftStore(File(appContext.filesDir, "proposal_drafts"))
    }

    // Area A: Firestore proposals
    val proposalRepository: ProposalRepository by lazy {
        FirestoreProposalRepository()
    }

    val currentUserId: () -> String? = {
        FirebaseAuth.getInstance().currentUser?.uid
    }

    private val scannerDatabase: ScannerDatabase by lazy {
        ScannerDatabase.getInstance(appContext)
    }

    val scannerRepository: ScannerRepository by lazy {
        FirestoreScannerRepository(
            firestore = FirebaseFirestore.getInstance(),
            scannerDao = scannerDatabase.scannerDao()
        )
    }
}

package com.groupb.scpd.data.access

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** Answers "may this user open the scanner?" for Home. An interface, so tests can use a fake. */
interface ScanAccessRepository {
    /** True if this email is in any club's officerEmails (president or vice-president). */
    suspend fun isClubOfficer(email: String): Boolean

    /** True if this email is on at least one event's team. */
    suspend fun isOnAnyEventTeam(email: String): Boolean
}

class FirestoreScanAccessRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : ScanAccessRepository {

    override suspend fun isClubOfficer(email: String): Boolean =
        !db.collection("clubs")
            .whereArrayContains("officerEmails", email)
            .limit(1)
            .get().await()
            .isEmpty

    // Searches every event's team at once (collection group). The rules allow it only
    // because we ask for our OWN email, and the team/email index from step 28 makes it fast.
    override suspend fun isOnAnyEventTeam(email: String): Boolean =
        !db.collectionGroup("team")
            .whereEqualTo("email", email)
            .limit(1)
            .get().await()
            .isEmpty
}
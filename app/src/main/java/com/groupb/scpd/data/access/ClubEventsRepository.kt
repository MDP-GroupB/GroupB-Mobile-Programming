package com.groupb.scpd.data.access

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/** An approved event of the user's club, with the ID the committee types into Prepare scanner. */
data class ClubEvent(val id: String, val title: String, val startMillis: Long?)

/** The approved events of the clubs this person runs (event manager, president or VP). */
interface ClubEventsRepository {
    suspend fun approvedEventsOfMyClubs(email: String, managedClubId: String?): List<ClubEvent>
    /** The clubs where this email is president or VP (clubs.officerEmails). */
    suspend fun officerClubIds(email: String): List<String>
}

class FirestoreClubEventsRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : ClubEventsRepository {

    override suspend fun approvedEventsOfMyClubs(email: String, managedClubId: String?): List<ClubEvent> {
        // Clubs where this email is president or VP (officerEmails), plus the club they manage
        val clubIds = (officerClubIds(email) + listOfNotNull(managedClubId?.takeIf { it.isNotBlank() })).distinct()

        // Only approved events: the rules let any signed-in user read those, so the query is allowed
        return clubIds.flatMap { clubId ->
            db.collection("events")
                .whereEqualTo("clubId", clubId)
                .whereEqualTo("status", "approved")
                .get().await()
                .documents.map { doc ->
                    ClubEvent(
                        id = doc.id,
                        title = doc.getString("title").orEmpty().ifBlank { doc.id },
                        startMillis = doc.getTimestamp("startTime")?.toDate()?.time,
                    )
                }
        }.sortedBy { it.startMillis ?: Long.MAX_VALUE }
    }

    override suspend fun officerClubIds(email: String): List<String> =
        db.collection("clubs")
            .whereArrayContains("officerEmails", email)
            .get().await()
            .documents.map { it.id }
}
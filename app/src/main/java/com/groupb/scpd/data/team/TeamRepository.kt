package com.groupb.scpd.data.team

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.groupb.scpd.domain.team.DirectoryEntry
import com.groupb.scpd.domain.team.TeamMember
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.IOException

/** Looks up students and changes an event's team (C3). An interface, so ViewModel tests can use a fake. */
interface TeamRepository {
    /** Finds one student by exact email (directory/{email}), or null if there is none. Needs internet. */
    suspend fun lookUp(email: String): DirectoryEntry?

    /** The event's team, updated live. */
    fun members(eventId: String): Flow<List<TeamMember>>

    /** Adds a student. Every member can scan; canReview also lets them review attendance. */
    fun add(eventId: String, entry: DirectoryEntry, canReview: Boolean, managerUid: String)

    /** Gives or takes away review permission. */
    fun setCanReview(eventId: String, email: String, canReview: Boolean)

    /** Removes a member. They can no longer scan for this event. */
    fun remove(eventId: String, email: String)
}

class FirestoreTeamRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : TeamRepository {

    private fun team(eventId: String) = db.collection("events").document(eventId).collection("team")

    override suspend fun lookUp(email: String): DirectoryEntry? = try {
        // Source.SERVER: always ask the server, so an offline phone gets a clear "no connection".
        val doc = db.collection("directory").document(email).get(Source.SERVER).await()
        if (!doc.exists()) null
        else DirectoryEntry(email, doc.getString("name").orEmpty(), doc.getString("maskedId").orEmpty())
    } catch (e: FirebaseNetworkException) {
        throw IOException("No connection", e)
    } catch (e: FirebaseFirestoreException) {
        when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> throw IOException("No connection", e)
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> throw SecurityException("Not allowed", e)
            else -> throw e
        }
    }

    override fun members(eventId: String): Flow<List<TeamMember>> = callbackFlow {
        // Live list: Firestore calls back now and whenever the team changes.
        val registration = team(eventId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            val members = snapshot?.documents.orEmpty().map { doc ->
                TeamMember(
                    email = doc.id,
                    name = doc.getString("name").orEmpty(),
                    maskedId = doc.getString("maskedId").orEmpty(),
                    canReview = doc.getBoolean("canReview") == true,
                )
            }.sortedBy { it.name }
            trySend(members)
        }
        awaitClose { registration.remove() }
    }

    // The three changes below are not awaited, like saveDraft: Firestore applies them on the phone
    // at once (so the live list updates immediately) and sends them when there is a connection.

    override fun add(eventId: String, entry: DirectoryEntry, canReview: Boolean, managerUid: String) {
        team(eventId).document(entry.email).set(
            mapOf(
                "email" to entry.email,   // also a field, so Home can ask "am I on any event team?"
                "name" to entry.name,
                "maskedId" to entry.maskedId,
                "canScan" to true,
                "canReview" to canReview,
                "addedBy" to managerUid,
                "addedAt" to FieldValue.serverTimestamp(),
            ),
        )
    }

    override fun setCanReview(eventId: String, email: String, canReview: Boolean) {
        team(eventId).document(email).update("canReview", canReview)
    }

    override fun remove(eventId: String, email: String) {
        team(eventId).document(email).delete()
    }
}
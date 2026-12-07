package com.groupb.scpd.data.proposal

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.groupb.scpd.domain.proposal.ProposalDraft
import com.groupb.scpd.domain.proposal.ProposalSummary
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.io.IOException

/** Who a proposal belongs to. Saved once, on its first save. */
data class ProposalOwner(val clubId: String, val clubName: String, val managerUid: String)

/** Saves and loads club proposals (C1, C2). An interface, so ViewModel tests can use a fake. */
interface ProposalRepository {
    /** A new proposal id, made on the phone, so a draft can be saved even offline. */
    fun newProposalId(): String

    /** The club's name, stored on every proposal (the Security Rules check it matches). */
    suspend fun clubName(clubId: String): String

    /** Saves the form as a draft. Works offline: Firestore keeps it on the phone and uploads it later. */
    fun saveDraft(id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean)

    /** Sends the proposal for approval. Needs internet: throws IOException when offline. */
    suspend fun submit(id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean)

    /** Loads a saved proposal back into the form, or null if it was never saved. */
    suspend fun load(id: String): ProposalDraft?

    /** The club's proposals, updated live (e.g. when Admin approves). Works offline from the phone's copy. */
    fun clubProposals(clubId: String): Flow<List<ProposalSummary>>

    /** Deletes a draft saved online. Works offline: Firestore deletes it when the connection returns. */
    fun deleteDraft(id: String)
}

class FirestoreProposalRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : ProposalRepository {

    private val events get() = db.collection("events")

    /** The private EPF sections (committee contacts, student IDs, ...). Students can never read it. */
    private fun epfDoc(id: String) = events.document(id).collection("private").document("epf")

    override fun newProposalId(): String = events.document().id   // no internet needed

    override suspend fun clubName(clubId: String): String = firestoreCall {
        db.collection("clubs").document(clubId).get().await().getString("name")
            ?: throw IllegalStateException("Club $clubId has no name")
    }

    /** The event fields to write. Creation fields are only sent the first time, because the rules lock them. */
    private fun fieldsToWrite(
        draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean, status: String,
    ): MutableMap<String, Any?> {
        val data = ProposalMapper.formFields(draft).toMutableMap()
        data["status"] = status
        if (firstSave) {
            data += ProposalMapper.creationFields(owner.clubId, owner.clubName, owner.managerUid)
            data["createdAt"] = FieldValue.serverTimestamp()
        }
        return data
    }

    /** The event and its private EPF document are always written together, in one batch: both or neither. */
    private fun saveBatch(id: String, eventFields: Map<String, Any?>, draft: ProposalDraft) =
        db.batch()
            .set(events.document(id), eventFields, SetOptions.merge())
            .set(epfDoc(id), ProposalMapper.detailsFields(draft.details))

    override fun saveDraft(id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean) {
        // Not awaited on purpose: Firestore saves it on the phone straight away
        // and uploads it when there is a connection.
        saveBatch(id, fieldsToWrite(draft, owner, firstSave, "draft"), draft).commit()
    }

    override suspend fun submit(
        id: String, draft: ProposalDraft, owner: ProposalOwner, firstSave: Boolean,
    ) = firestoreCall {
        // Check we are online first. A server read fails at once without internet,
        // so the proposal is never queued and sent later without the manager knowing.
        db.collection("clubs").document(owner.clubId).get(Source.SERVER).await()
        val data = fieldsToWrite(draft, owner, firstSave, "pending")
        data["submittedAt"] = FieldValue.serverTimestamp()
        saveBatch(id, data, draft).commit().await()
        Unit
    }

    override suspend fun load(id: String): ProposalDraft? = firestoreCall {
        val snapshot = events.document(id).get().await()   // uses the phone's copy when offline
        if (!snapshot.exists()) return@firestoreCall null
        // Not caught on purpose: if the private part cannot be read, the form must not open half-empty,
        // or the next autosave would overwrite the saved committee and timeline with nothing.
        val details = epfDoc(id).get().await().data
        ProposalMapper.toDraft(snapshot.data.orEmpty().timestampsToDates())
            .copy(details = ProposalMapper.toDetails(details))
    }

    override fun clubProposals(clubId: String): Flow<List<ProposalSummary>> = callbackFlow {
        // A live query: Firestore calls back now and again whenever a proposal of this club changes.
        val registration = events.whereEqualTo("clubId", clubId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(
                    if (error.code == FirebaseFirestoreException.Code.UNAVAILABLE) IOException("No connection", error)
                    else error,
                )
                return@addSnapshotListener
            }
            val rows = snapshot?.documents.orEmpty().map { doc ->
                ProposalMapper.toSummary(doc.id, doc.data.orEmpty().timestampsToDates())
            }
            trySend(rows)
        }
        awaitClose { registration.remove() }   // stop listening when the screen closes
    }

    override fun deleteDraft(id: String) {
        // Not awaited, like saveDraft, so it also works offline. The rules only allow deleting drafts.
        // Firestore does not delete a document's subcollections, so the private part is deleted too.
        db.batch().delete(epfDoc(id)).delete(events.document(id)).commit()
    }

    /** Firestore gives back Timestamp; the mapper expects Date. */
    private fun Map<String, Any?>.timestampsToDates(): Map<String, Any?> =
        mapValues { (_, value) -> if (value is Timestamp) value.toDate() else value }

    /** Turns Firebase errors into the ones the ViewModel understands. */
    private suspend fun <T> firestoreCall(block: suspend () -> T): T = try {
        block()
    } catch (e: FirebaseNetworkException) {
        throw IOException("No connection", e)
    } catch (e: FirebaseFirestoreException) {
        when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE -> throw IOException("No connection", e)
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> throw SecurityException("Not allowed", e)
            else -> throw e
        }
    }
}
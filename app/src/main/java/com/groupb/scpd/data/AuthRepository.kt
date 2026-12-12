package com.groupb.scpd.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.groupb.scpd.data.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.io.IOException

/**
 * Handles signing in and loading the user's profile from Firestore.
 * It is an interface so that unit tests can swap in a fake version
 * that needs no internet or Firebase.
 */
interface AuthRepository {
    /** Signs in and returns the user's profile  (users/{uid}) record. Shows a message if it fails. */
    suspend fun signIn(email: String, password: String): UserProfile

    /**
     * Restores the persisted Firebase Auth user's profile after app restart or process death,
     * falling back to Firestore's local cache when offline. Returns null if no user is signed in.
     */
    suspend fun restoreSession(): UserProfile? = null

    fun signOut()
}

class FirebaseAuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
) : AuthRepository {

    override suspend fun signIn(email: String, password: String): UserProfile {
        try {
            val result = auth.signInWithEmailAndPassword(email.trim().lowercase(), password).await()
            val uid = result.user?.uid ?: throw IllegalStateException("No user")
            try {
                // The role lives in users/{uid}; the Security Rules let a user read only their own profile.
                val snapshot = db.collection("users").document(uid).get().await()
                return snapshot.toObject(UserProfile::class.java)
                    ?: throw IllegalStateException("No user record for this account")
            } catch (e: Exception) {
                auth.signOut()   // signed in to Auth but no usable profile: don't stay half signed in
                throw e
            }
        } catch (e: FirebaseNetworkException) {
            throw IOException("No connection", e)   // so the ViewModel shows the offline message
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                throw IOException("No connection", e)   // Firestore offline: also the offline message
            }
            throw e
        }
    }

    override suspend fun restoreSession(): UserProfile? {
        val uid = auth.currentUser?.uid ?: return null
        val docRef = db.collection("users").document(uid)
        val snapshot = try {
            docRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            runCatching { docRef.get(Source.CACHE).await() }.getOrNull() ?: return null
        }
        return snapshot.toObject(UserProfile::class.java)
    }

    override fun signOut() = auth.signOut()
}
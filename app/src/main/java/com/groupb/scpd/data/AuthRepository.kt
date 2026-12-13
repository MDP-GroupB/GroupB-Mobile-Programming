package com.groupb.scpd.data

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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
     * The profile of the account Firebase still remembers on this phone, or null if nobody is signed in
     * (or the profile cannot be loaded). Lets the app skip the sign-in form when it is reopened.
     */
    suspend fun currentProfile(): UserProfile?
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

    override suspend fun currentProfile(): UserProfile? {
        val uid = auth.currentUser?.uid ?: return null   // Firebase keeps the sign-in until Sign out
        return try {
            // Offline, Firestore answers from its saved copy if it has one
            db.collection("users").document(uid).get().await().toObject(UserProfile::class.java)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null   // cannot load the profile (e.g. offline with no saved copy): show the sign-in form
        }
    }

    override fun signOut() = auth.signOut()
}
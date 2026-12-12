package com.groupb.scpd.testdata

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.groupb.scpd.domain.pass.CodeGenerator
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Ignore
import org.junit.runner.RunWith

/**
 * NOT a normal test: run it by hand to give test-event-1 real bookings for scanner testing (SQA request).
 * It signs in as each test student and writes that student's OWN booking (the rules allow nothing else),
 * with 120 slotHashes made by CodeGenerator from TEST_SEED. Safe to run again: it overwrites the same bookings.
 * The matching pass codes come from the "s-CPD test pass codes" page, which uses the same seed.
 * Real bookings never use this seed: their seed is made and kept on the student's phone (Areas B and C).
 */
@RunWith(AndroidJUnit4::class)
class SeedTestBookings {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    // Manual test-data seeder only: keep @Ignore so connectedDebugAndroidTest passes without mutating Firebase.
    @Test
    @Ignore("Manual seeder only — do not run during automated connectedDebugAndroidTest")
    fun giveTestEvent1RealBookings() = runBlocking {
        for (email in STUDENTS) {
            val uid = auth.signInWithEmailAndPassword(email, PASSWORD).await().user!!.uid
            val user = db.collection("users").document(uid).get().await()
            val event = db.collection("events").document(EVENT_ID).get().await()
            val hashes = CodeGenerator.generateSlotHashes(TEST_SEED, EVENT_ID, uid)

            db.collection("events").document(EVENT_ID).collection("bookings").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "studentName" to (user.getString("name") ?: email),
                    "maskedId" to (user.getString("maskedId") ?: ""),
                    "eventTitle" to (event.getString("title") ?: EVENT_ID),
                    "eventStart" to event.getTimestamp("startTime"),
                    "eventEnd" to event.getTimestamp("endTime"),
                    "status" to "confirmed",
                    "bookedAt" to FieldValue.serverTimestamp(),
                    "cancelledAt" to null,
                    "slotHashes" to hashes,
                ),
            ).await()

            assertEquals(120, hashes.size)
            Log.i(TAG, "$email booked $EVENT_ID, uid = $uid")
            auth.signOut()
        }
    }

    companion object {
        const val TAG = "SeedTestBookings"
        const val EVENT_ID = "test-event-1"
        const val TEST_SEED = "scpd-test-seed-2026"   // must match the test pass code page
        const val PASSWORD = "Test1234!"             // test accounts only (see README)
        val STUDENTS = listOf("student1@example.com", "student2@example.com")
    }
}
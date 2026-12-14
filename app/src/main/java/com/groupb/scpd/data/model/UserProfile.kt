package com.groupb.scpd.data.model

/** One users/{uid} document (see the Firestore schema doc). Defaults let Firestore build it. */
data class UserProfile(
    val name: String = "",
    val email: String = "",
    val maskedId: String = "",
    val role: String = "student",       // "student" or "admin"
    val managedClubId: String? = null,  // set by admin for event managers
)

val UserProfile.isAdmin: Boolean get() = role =="admin"
val UserProfile.isManager: Boolean get() = !managedClubId.isNullOrBlank()   // a blank club id is not a manager
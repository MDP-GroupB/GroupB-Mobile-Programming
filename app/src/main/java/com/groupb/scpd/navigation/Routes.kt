package com.groupb.scpd.navigation

/** Route names for the top-level screens. Each area adds its own routes here. */
object Routes {
    const val HOME = "home"
    const val SIGN_IN = "sign_in"
    const val STUDENT_HOME = "student_home"
    const val CLUB_HOME = "club_home"
    const val SCANNER_HOME = "scanner_home"
    const val PASS = "pass"

    const val MY_BOOKINGS = "my_bookings"

    const val SCAN = "scan/{eventId}"
    fun scanRoute(eventId: String): String =
        "scan/${android.net.Uri.encode(eventId)}"
}

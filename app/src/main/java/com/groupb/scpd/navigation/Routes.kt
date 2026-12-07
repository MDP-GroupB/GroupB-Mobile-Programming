
package com.groupb.scpd.navigation

/** Route names for the top-level screens. */
object Routes {
    const val HOME = "home"
    const val SIGN_IN = "sign_in"
    const val STUDENT_HOME = "student_home"
    const val CLUB_HOME = "club_home"

    // Area A: Proposal
    const val PROPOSAL_FORM = "proposal_form"

    // Area B: Booking
    const val MY_BOOKINGS = "my_bookings"

    // Area C: Pass
    const val PASS = "pass"

    // Area D: Scanner
    const val SCANNER_HOME = "scanner_home"
    const val SCAN = "scan/{eventId}"

    fun scanRoute(eventId: String): String =
        "scan/${android.net.Uri.encode(eventId)}"
}

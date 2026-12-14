package com.groupb.scpd.navigation

/** Route names for the top-level screens. Each area adds its own routes here. */
object Routes {
    const val HOME = "home"                     // Area A: the menu after sign-in. Its buttons depend on the user's role.
    const val SIGN_IN = "sign_in"               // Area A: the sign-in form
    const val STUDENT_HOME = "student_home"     // Area B: Discover events
    // Area B: My Bookings
    const val MY_BOOKINGS = "my_bookings"
    const val CLUB_HOME = "club_home"           // Area A: Manage events
    const val CLUB_VIEW = "club_view/{clubId}"  // Area A: president/VP view the club's proposals (read only)
    fun clubViewRoute(clubId: String) = "club_view/$clubId"
    const val PROPOSAL_FORM = "proposal_form"   // Area A: the event proposal form (C1)
    const val EVENT_TEAM = "event_team/{eventId}"   // Area A: manage an event's team (C3)
    const val NOTIFICATION_SETTINGS = "notification_settings"   // Area A: event reminders (S13)
    fun eventTeamRoute(eventId: String): String = "event_team/${android.net.Uri.encode(eventId)}"
    const val SCANNER_HOME = "scanner_home"     // Area D: Scanner
    const val PASS = "pass"                     // Area C: Pass QR screen
    const val POINTS = "points"                 // Area C: My SCPD points & attendance status
    const val REVIEWER = "reviewer"             // Area C: Reviewer screens

    const val SCAN = "scan/{eventId}"           // Area D: QR & paste-code scan screen
    fun scanRoute(eventId: String): String = "scan/${android.net.Uri.encode(eventId)}"

    const val MANUAL_ATTENDANCE = "manual_attendance/{eventId}" // Area D: Manual attendance request (C9)

    fun manualAttendanceRoute(eventId: String): String =
        "manual_attendance/${android.net.Uri.encode(eventId)}"
}
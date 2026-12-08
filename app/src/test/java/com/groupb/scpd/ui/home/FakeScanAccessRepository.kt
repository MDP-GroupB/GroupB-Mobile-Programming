package com.groupb.scpd.ui.home

import com.groupb.scpd.data.access.ScanAccessRepository
import java.io.IOException

/** In-memory ScanAccessRepository for tests. */
class FakeScanAccessRepository : ScanAccessRepository {
    val officers = mutableSetOf<String>()
    val teamMembers = mutableSetOf<String>()   // on a team (can scan)
    val teamReviewers = mutableSetOf<String>() // on a team with Can review
    var offline = false
    val asked = mutableListOf<String>()        // every email looked up

    private fun check(email: String) {
        asked += email
        if (offline) throw IOException("No connection")
    }

    override suspend fun isClubOfficer(email: String): Boolean { check(email); return email in officers }
    override suspend fun isOnAnyEventTeam(email: String): Boolean { check(email); return email in teamMembers }
    override suspend fun isReviewerOnAnyTeam(email: String): Boolean { check(email); return email in teamReviewers }
}
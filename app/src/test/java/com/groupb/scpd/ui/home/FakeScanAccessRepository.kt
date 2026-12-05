package com.groupb.scpd.ui.home

import com.groupb.scpd.data.access.ScanAccessRepository
import java.io.IOException

/** In-memory ScanAccessRepository for tests. */
class FakeScanAccessRepository : ScanAccessRepository {
    val officers = mutableSetOf<String>()
    val teamMembers = mutableSetOf<String>()
    var offline = false
    val asked = mutableListOf<String>()   // every email looked up

    override suspend fun isClubOfficer(email: String): Boolean {
        asked += email
        if (offline) throw IOException("No connection")
        return email in officers
    }

    override suspend fun isOnAnyEventTeam(email: String): Boolean {
        asked += email
        if (offline) throw IOException("No connection")
        return email in teamMembers
    }
}
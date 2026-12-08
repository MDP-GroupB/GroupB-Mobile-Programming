package com.groupb.scpd.ui.team

import com.groupb.scpd.data.team.TeamRepository
import com.groupb.scpd.domain.team.DirectoryEntry
import com.groupb.scpd.domain.team.TeamMember
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException

/** In-memory TeamRepository for tests: no Firebase, no internet. */
class FakeTeamRepository : TeamRepository {
    var offline = false
    var lookUps = 0                                        // how many times the directory was asked
    val directory = mutableMapOf(
        "student1@example.com" to DirectoryEntry("student1@example.com", "Student One", "203***11"),
    )
    val team = MutableStateFlow<List<TeamMember>>(emptyList())

    override suspend fun lookUp(email: String): DirectoryEntry? {
        lookUps++
        if (offline) throw IOException("No connection")
        return directory[email]
    }

    override fun members(eventId: String): Flow<List<TeamMember>> = team

    override fun add(eventId: String, entry: DirectoryEntry, canReview: Boolean, managerUid: String) {
        team.value = team.value + TeamMember(entry.email, entry.name, entry.maskedId, canReview)
    }

    override fun setCanReview(eventId: String, email: String, canReview: Boolean) {
        team.value = team.value.map { if (it.email == email) it.copy(canReview = canReview) else it }
    }

    override fun remove(eventId: String, email: String) {
        team.value = team.value.filterNot { it.email == email }
    }
}
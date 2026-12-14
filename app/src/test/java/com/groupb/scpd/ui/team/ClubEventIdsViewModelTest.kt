package com.groupb.scpd.ui.team

import com.groupb.scpd.data.access.ClubEvent
import com.groupb.scpd.data.access.ClubEventsRepository
import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class ClubEventIdsViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    /** Pretends Firestore: the robotics president sees their club's events, nobody else sees any. */
    private class FakeClubEvents(var offline: Boolean = false) : ClubEventsRepository {
        var askedEmail: String? = null
        override suspend fun approvedEventsOfMyClubs(email: String, managedClubId: String?): List<ClubEvent> {
            askedEmail = email
            if (offline) throw IOException("offline")
            return if (email == "president@example.com" || managedClubId == "robotics-club") {
                listOf(ClubEvent("aB3x9KqL2mPz", "Intro to Robotics Workshop", 1_800_000_000_000L))
            } else emptyList()
        }
    }

    private val president = UserProfile(name = "President", email = "President@Example.com")
    private val manager = UserProfile(name = "Manager", email = "manager@example.com", managedClubId = "robotics-club")
    private val committee = UserProfile(name = "Committee", email = "committee@example.com")

    @Test fun `the president sees the club's event IDs, with the email matched in lower case`() = runTest {
        val repo = FakeClubEvents()
        val vm = ClubEventIdsViewModel(repo)
        vm.start(president)
        assertEquals("president@example.com", repo.askedEmail)
        assertEquals(listOf("aB3x9KqL2mPz"), vm.events.value.map { it.id })
    }

    @Test fun `the event manager sees the club's event IDs`() = runTest {
        val vm = ClubEventIdsViewModel(FakeClubEvents())
        vm.start(manager)
        assertEquals(1, vm.events.value.size)
    }

    @Test fun `an ordinary committee member sees no IDs`() = runTest {
        val vm = ClubEventIdsViewModel(FakeClubEvents())
        vm.start(committee)
        assertTrue(vm.events.value.isEmpty())
    }

    @Test fun `offline shows nothing instead of crashing`() = runTest {
        val vm = ClubEventIdsViewModel(FakeClubEvents(offline = true))
        vm.start(president)
        assertTrue(vm.events.value.isEmpty())
    }
}
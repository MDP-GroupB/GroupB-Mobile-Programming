package com.groupb.scpd.ui.home

import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeScanAccessRepository()
    private fun student(email: String) = UserProfile(name = "S", email = email, maskedId = "203***11")
    private fun stateFor(profile: UserProfile): HomeUiState = HomeViewModel(repo).apply { start(profile) }.state.value

    @Test fun `event manager sees both tools without a lookup`() = runTest {
        assertEquals(HomeUiState(canScan = true, canReview = true),
            stateFor(UserProfile(email = "manager@example.com", managedClubId = "robotics-club")))
        assertTrue(repo.asked.isEmpty())
    }

    @Test fun `president or VP sees both tools`() = runTest {
        repo.officers += "president@example.com"
        assertEquals(HomeUiState(canScan = true, canReview = true), stateFor(student("president@example.com")))
    }

    @Test fun `team member without Can review sees only Committee tools`() = runTest {
        repo.teamMembers += "committee@example.com"
        assertEquals(HomeUiState(canScan = true, canReview = false), stateFor(student("committee@example.com")))
    }

    @Test fun `team member with Can review sees both tools`() = runTest {
        repo.teamMembers += "reviewer@example.com"
        repo.teamReviewers += "reviewer@example.com"
        assertEquals(HomeUiState(canScan = true, canReview = true), stateFor(student("reviewer@example.com")))
    }

    @Test fun `ordinary student sees neither tool`() = runTest {
        assertEquals(HomeUiState(), stateFor(student("student1@example.com")))
    }

    @Test fun `admin sees neither tool and nothing is looked up`() = runTest {
        assertEquals(HomeUiState(), stateFor(UserProfile(email = "admin@example.com", role = "admin")))
        assertTrue(repo.asked.isEmpty())
    }

    @Test fun `offline keeps both tools hidden`() = runTest {
        repo.officers += "president@example.com"
        repo.offline = true
        assertEquals(HomeUiState(), stateFor(student("president@example.com")))
    }

    @Test fun `offline lookup failure is not cached and retries once back online`() = runTest {
        repo.officers += "president@example.com"
        repo.offline = true
        val profile = student("president@example.com")
        val vm = HomeViewModel(repo)

        vm.start(profile)
        assertEquals(HomeUiState(), vm.state.value)

        repo.offline = false
        vm.start(profile)
        assertEquals(HomeUiState(canScan = true, canReview = true), vm.state.value)
    }

    @Test fun `email is lowercased before the lookup`() = runTest {
        repo.officers += "president@example.com"
        assertEquals(HomeUiState(canScan = true, canReview = true), stateFor(student(" President@Example.com ")))
        assertEquals("president@example.com", repo.asked.first())
    }
}
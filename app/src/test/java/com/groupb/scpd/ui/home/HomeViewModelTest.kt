package com.groupb.scpd.ui.home

import com.groupb.scpd.data.model.UserProfile
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeScanAccessRepository()
    private fun student(email: String) = UserProfile(name = "S", email = email, maskedId = "203***11")

    @Test fun `event manager sees Committee tools without a lookup`() = runTest {
        val vm = HomeViewModel(repo)
        vm.start(UserProfile(email = "manager@example.com", managedClubId = "robotics-club"))
        assertTrue(vm.state.value.canScan)
        assertTrue(repo.asked.isEmpty())
    }

    @Test fun `president or VP sees Committee tools`() = runTest {
        repo.officers += "president@example.com"
        val vm = HomeViewModel(repo)
        vm.start(student("president@example.com"))
        assertTrue(vm.state.value.canScan)
    }

    @Test fun `invited team member sees Committee tools`() = runTest {
        repo.teamMembers += "committee@example.com"
        val vm = HomeViewModel(repo)
        vm.start(student("committee@example.com"))
        assertTrue(vm.state.value.canScan)
    }

    @Test fun `ordinary student does not see Committee tools`() = runTest {
        val vm = HomeViewModel(repo)
        vm.start(student("student1@example.com"))
        assertFalse(vm.state.value.canScan)
    }

    @Test fun `admin never sees Committee tools`() = runTest {
        val vm = HomeViewModel(repo)
        vm.start(UserProfile(email = "admin@example.com", role = "admin"))
        assertFalse(vm.state.value.canScan)
        assertTrue(repo.asked.isEmpty())
    }

    @Test fun `offline keeps the button hidden`() = runTest {
        repo.officers += "president@example.com"
        repo.offline = true
        val vm = HomeViewModel(repo)
        vm.start(student("president@example.com"))
        assertFalse(vm.state.value.canScan)
    }

    @Test fun `email is lowercased before the lookup`() = runTest {
        repo.officers += "president@example.com"
        val vm = HomeViewModel(repo)
        vm.start(student(" President@Example.com "))
        assertTrue(vm.state.value.canScan)
        assertEquals("president@example.com", repo.asked.first())
    }
}
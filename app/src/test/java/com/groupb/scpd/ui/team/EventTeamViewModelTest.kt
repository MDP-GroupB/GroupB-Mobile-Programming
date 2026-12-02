package com.groupb.scpd.ui.team

import com.groupb.scpd.domain.team.TeamMember
import com.groupb.scpd.domain.team.TeamProblem
import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EventTeamViewModelTest {

    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repo = FakeTeamRepository()

    private fun newViewModel() = EventTeamViewModel(repo, currentUserId = { "manager-uid" }).apply {
        start("test-event-1")
    }

    @Test fun `finding a student shows them for confirmation`() = runTest {
        val vm = newViewModel()
        vm.onEmailChange(" Student1@example.com ")
        vm.findStudent()
        assertEquals("Student One", vm.state.value.found?.name)
    }

    @Test fun `an unknown email says no student was found`() = runTest {
        val vm = newViewModel()
        vm.onEmailChange("nobody@example.com")
        vm.findStudent()
        assertEquals(TeamProblem.NOT_FOUND.message, vm.state.value.problem)
        assertNull(vm.state.value.found)
    }

    @Test fun `adding puts the student on the team, as reviewer if ticked`() = runTest {
        val vm = newViewModel()
        vm.onEmailChange("student1@example.com")
        vm.findStudent()
        vm.onAddAsReviewerChange(true)
        vm.confirmAdd()
        val member = vm.state.value.members.single()
        assertEquals("student1@example.com", member.email)
        assertTrue(member.canReview)
        assertEquals("", vm.state.value.emailInput)
    }

    @Test fun `someone already on the team is refused without a lookup`() = runTest {
        repo.team.value = listOf(TeamMember("student1@example.com", "Student One", "203***11", false))
        val vm = newViewModel()
        vm.onEmailChange("student1@example.com")
        vm.findStudent()
        assertEquals(TeamProblem.ALREADY_ON_TEAM.message, vm.state.value.problem)
        assertEquals(0, repo.lookUps)
    }

    @Test fun `looking up offline says there is no connection`() = runTest {
        repo.offline = true
        val vm = newViewModel()
        vm.onEmailChange("student1@example.com")
        vm.findStudent()
        assertEquals(EventTeamViewModel.MSG_OFFLINE, vm.state.value.problem)
    }

    @Test fun `review permission can be switched and members removed`() = runTest {
        repo.team.value = listOf(TeamMember("student1@example.com", "Student One", "203***11", false))
        val vm = newViewModel()
        vm.setCanReview(vm.state.value.members.single(), true)
        assertTrue(vm.state.value.members.single().canReview)
        vm.remove(vm.state.value.members.single())
        assertTrue(vm.state.value.members.isEmpty())
    }
}
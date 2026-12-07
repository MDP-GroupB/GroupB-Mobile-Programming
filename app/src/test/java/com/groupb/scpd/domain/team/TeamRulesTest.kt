package com.groupb.scpd.domain.team

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TeamRulesTest {

    private val team = listOf(TeamMember("committee@example.com", "Committee Member", "203***44", false))

    @Test fun `emails are trimmed and lowercased`() =
        assertEquals("student1@example.com", TeamRules.normaliseEmail("  Student1@Example.com "))

    @Test fun `an empty email is refused`() =
        assertEquals(TeamProblem.MISSING_EMAIL, TeamRules.problemWithEmail("  ", team))

    @Test fun `an incomplete email is refused`() =
        assertEquals(TeamProblem.BAD_EMAIL, TeamRules.problemWithEmail("student1", team))

    @Test fun `someone already on the team is refused`() =
        assertEquals(TeamProblem.ALREADY_ON_TEAM, TeamRules.problemWithEmail("Committee@example.com", team))

    @Test fun `a new valid email can be looked up`() =
        assertNull(TeamRules.problemWithEmail("student1@example.com", team))
}
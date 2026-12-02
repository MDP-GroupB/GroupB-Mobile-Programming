package com.groupb.scpd.domain.team

/** A student found by email in the directory, shown to the manager before adding them. */
data class DirectoryEntry(val email: String, val name: String, val maskedId: String)

/** One member of an event's team (C3). Every member can scan; canReview adds review permission. */
data class TeamMember(val email: String, val name: String, val maskedId: String, val canReview: Boolean)

/** Each problem with a typed email, with the message the manager sees. */
enum class TeamProblem(val message: String) {
    MISSING_EMAIL("Enter the student's university email."),
    BAD_EMAIL("Enter a full email address, e.g. student1@example.com."),
    ALREADY_ON_TEAM("This student is already on the event team."),
    NOT_FOUND("No student found with this email. Check the spelling."),
}

object TeamRules {
    private val emailPattern = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    /** Emails are kept in lowercase with no spaces, because the team document ID is the email. */
    fun normaliseEmail(input: String): String = input.trim().lowercase()

    /** Checks the typed email before looking it up. Null means it can be looked up. */
    fun problemWithEmail(input: String, team: List<TeamMember>): TeamProblem? {
        val email = normaliseEmail(input)
        return when {
            email.isEmpty() -> TeamProblem.MISSING_EMAIL
            !emailPattern.matches(email) -> TeamProblem.BAD_EMAIL
            team.any { it.email == email } -> TeamProblem.ALREADY_ON_TEAM
            else -> null
        }
    }
}
package com.groupb.scpd.ui.signin

/**
 * DEBUG BUILDS ONLY (app/src/debug). The throwaway test accounts from the README, so testers can
 * fill the sign-in form with one tap. Release builds use app/src/release/.../TestAccounts.kt,
 * which is empty, so no password is ever shipped in a real app (Security lecture: no hard-coded
 * credentials). Do not reuse these passwords anywhere.
 */
object TestAccounts {
    private const val PASSWORD = "Test1234!"

    val all: List<TestAccount> = listOf(
        TestAccount("student1", "student1@example.com", PASSWORD),
        TestAccount("student2", "student2@example.com", PASSWORD),
        TestAccount("manager", "manager@example.com", PASSWORD),
        TestAccount("manager2", "manager2@example.com", PASSWORD),
        TestAccount("president", "president@example.com", PASSWORD),
        TestAccount("vp", "vp@example.com", PASSWORD),
        TestAccount("committee", "committee@example.com", PASSWORD),
        TestAccount("reviewer", "reviewer@example.com", PASSWORD),
        TestAccount("admin", "admin@example.com", PASSWORD),
    )
}
package com.groupb.scpd.ui.signin

import com.groupb.scpd.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class SignInViewModelTest {

    @get:Rule val mainRule = MainDispatcherRule()

    private val repo = FakeAuthRepository()
    // Created on first use, after MainDispatcherRule has swapped in the test dispatcher
    // (the ViewModel now checks for a remembered account as soon as it is created)
    private val vm by lazy { SignInViewModel(repo) }

    private fun fillIn() {
        vm.onEmailChange("student@test.com")
        vm.onPasswordChange("secret123")
    }

    @Test
    fun `empty fields show an error without calling Firebase`() = runTest {
        vm.signIn()
        assertEquals(SignInViewModel.MSG_WRONG_DETAILS, vm.state.value.error)
        assertEquals(0, repo.signInCalls)
    }

    @Test
    fun `correct details load the profile`() = runTest {
        fillIn()
        vm.signIn()
        val state = vm.state.value
        assertEquals(repo.profileToReturn, state.profile)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun `wrong password shows the S1 message`() = runTest {
        repo.errorToThrow = IllegalStateException("bad password")
        fillIn()
        vm.signIn()
        assertEquals(SignInViewModel.MSG_WRONG_DETAILS, vm.state.value.error)
        assertNull(vm.state.value.profile)
    }

    @Test
    fun `no internet shows the offline message`() = runTest {
        repo.errorToThrow = IOException("No connection")
        fillIn()
        vm.signIn()
        assertEquals(SignInViewModel.MSG_OFFLINE, vm.state.value.error)
    }

    @Test
    fun `double tap signs in only once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        fillIn()
        vm.signIn()
        vm.signIn()   // second tap while the first is still loading
        assertTrue(vm.state.value.loading)
        gate.complete(Unit)
        assertEquals(1, repo.signInCalls)
        assertNotNull(vm.state.value.profile)
    }

    @Test
    fun `typing clears an old error`() = runTest {
        vm.signIn()   // empty fields: error shown
        vm.onEmailChange("s")
        assertNull(vm.state.value.error)
    }

    @Test
    fun `sign out clears the profile`() = runTest {
        fillIn()
        vm.signIn()
        vm.signOut()
        assertNull(vm.state.value.profile)
        assertEquals(1, repo.signOutCalls)
    }


    @Test
    fun `sign out clears the downloaded roster before signing out`() = runTest {
        var signOutsWhenCleared = -1
        val cleaningVm = SignInViewModel(repo, clearLocalData = { signOutsWhenCleared = repo.signOutCalls })
        cleaningVm.signOut()
        assertEquals(0, signOutsWhenCleared)   // cleared first...
        assertEquals(1, repo.signOutCalls)     // ...then signed out
        assertNull(cleaningVm.state.value.profile)
    }

    @Test
    fun `sign out still happens if clearing fails`() = runTest {
        val cleaningVm = SignInViewModel(repo, clearLocalData = { throw IllegalStateException("disk error") })
        cleaningVm.signOut()
        assertEquals(1, repo.signOutCalls)
    }

    @Test
    fun `requestSignOut warns instead of signing out when unsynced scans exist`() = runTest {
        val vmWithPending = SignInViewModel(repo, countPendingUploads = { 3 })
        vmWithPending.requestSignOut()
        assertEquals(3, vmWithPending.state.value.pendingUploadsBeforeSignOut)
        assertEquals(0, repo.signOutCalls)

        vmWithPending.dismissSignOutWarning()
        assertNull(vmWithPending.state.value.pendingUploadsBeforeSignOut)
        assertEquals(0, repo.signOutCalls)
    }

    @Test
    fun `requestSignOut signs out immediately when no unsynced scans exist`() = runTest {
        val vmWithoutPending = SignInViewModel(repo, countPendingUploads = { 0 })
        vmWithoutPending.requestSignOut()
        assertNull(vmWithoutPending.state.value.pendingUploadsBeforeSignOut)
        assertEquals(1, repo.signOutCalls)
    }

    @Test
    fun `signing in enqueues pending uploads left from an earlier offline session`() = runTest {
        var enqueueCalls = 0
        val vmWithPending = SignInViewModel(
            repository = repo,
            countPendingUploads = { 2 },
            enqueuePendingUploads = { enqueueCalls++ }
        )
        vmWithPending.onEmailChange("committee@example.com")
        vmWithPending.onPasswordChange("Test1234!")
        vmWithPending.signIn()
        assertEquals(1, enqueueCalls)
    }

    // Stay signed in

    @Test
    fun `a remembered account goes straight to Home and resumes pending uploads`() = runTest {
        var enqueueCalls = 0
        repo.rememberedProfile = repo.profileToReturn
        val opened = SignInViewModel(
            repository = repo,
            countPendingUploads = { 1 },
            enqueuePendingUploads = { enqueueCalls++ }
        )
        assertEquals(repo.profileToReturn, opened.state.value.profile)
        assertFalse(opened.state.value.restoring)
        assertEquals(0, repo.signInCalls)   // no password needed
        assertEquals(1, enqueueCalls)
    }

    @Test
    fun `no remembered account shows the sign-in form`() = runTest {
        val opened = SignInViewModel(repo)
        assertNull(opened.state.value.profile)
        assertFalse(opened.state.value.restoring)
    }

    @Test
    fun `a failure while checking shows the sign-in form`() = runTest {
        repo.rememberError = IOException("offline")
        val opened = SignInViewModel(repo)
        assertNull(opened.state.value.profile)
        assertFalse(opened.state.value.restoring)
    }

    @Test
    fun `after sign out the form shows, not the loading spinner`() = runTest {
        repo.rememberedProfile = repo.profileToReturn
        val opened = SignInViewModel(repo)
        opened.signOut()
        assertNull(opened.state.value.profile)
        assertFalse(opened.state.value.restoring)
    }

    // Test-account buttons (debug builds)

    @Test
    fun `a test-account button fills both boxes without signing in`() = runTest {
        vm.signIn()   // empty: shows an error first
        vm.fillTestAccount(TestAccount("student1", "student1@example.com", "Test1234!"))
        val state = vm.state.value
        assertEquals("student1@example.com", state.email)
        assertEquals("Test1234!", state.password)
        assertNull(state.error)
        assertEquals(0, repo.signInCalls)   // the tester still taps Sign in
    }
}
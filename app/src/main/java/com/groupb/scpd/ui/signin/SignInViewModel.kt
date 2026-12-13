package com.groupb.scpd.ui.signin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.groupb.scpd.data.AuthRepository
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.groupb.scpd.ScpdApp
import com.groupb.scpd.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** Everything the sign-in screen shows. */
data class SignInUiState(
    val email: String = "",
    val password: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val profile: UserProfile? = null,   // set when sign-in succeeds
    val restoring: Boolean = true,      // checking for a remembered account when the app opens
    val pendingUploadsBeforeSignOut: Int? = null, // non-null when warning the user about unsynced scans
)

class SignInViewModel(
    private val repository: AuthRepository,
    // Clears data the last user downloaded (the scanner roster). Empty by default so tests stay simple.
    private val clearLocalData: suspend () -> Unit = {},
    private val countPendingUploads: suspend () -> Int = { 0 },
    private val enqueuePendingUploads: () -> Unit = {},
) : ViewModel() {

    private val _state = MutableStateFlow(SignInUiState())
    val state: StateFlow<SignInUiState> = _state.asStateFlow()

    init {
        // Stay signed in: if Firebase still remembers the account, go straight to Home
        viewModelScope.launch {
            val remembered = try {
                repository.currentProfile()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null   // anything unexpected: just show the sign-in form
            }
            _state.update { it.copy(restoring = false, profile = remembered ?: it.profile) }
            if (remembered != null) {
                val pending = runCatching { countPendingUploads() }.getOrDefault(0)
                if (pending > 0) {
                    enqueuePendingUploads()
                }
            }
        }
    }

    fun onEmailChange(value: String) = _state.update { it.copy(email = value, error = null) }
    /** Debug builds: a test-account button fills both boxes; the tester still taps Sign in. */
    fun fillTestAccount(account: TestAccount) {
        _state.update { it.copy(email = account.email, password = account.password, error = null) }
    }

    fun onPasswordChange(value: String) = _state.update { it.copy(password = value, error = null) }

    fun signIn() {
        val current = _state.value
        if (current.loading) return
        if (current.email.isBlank() || current.password.isBlank()) {
            _state.update { it.copy(error = MSG_WRONG_DETAILS) }
            return
        }
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val profile = repository.signIn(current.email, current.password)
                _state.update { it.copy(loading = false, profile = profile) }
                // Resume any offline scans left on this device from an earlier session by this scanner.
                val pending = runCatching { countPendingUploads() }.getOrDefault(0)
                if (pending > 0) {
                    enqueuePendingUploads()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                _state.update { it.copy(loading = false, error = MSG_OFFLINE) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = MSG_WRONG_DETAILS) }
            }
        }
    }

    /**
     * Checks for unsynced offline scans owned by the signed-in user before signing out.
     * Shows a confirmation warning if any exist; otherwise signs out immediately.
     */
    fun requestSignOut() {
        viewModelScope.launch {
            val pendingCount = try {
                countPendingUploads()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                0
            }
            if (pendingCount > 0) {
                _state.update { it.copy(pendingUploadsBeforeSignOut = pendingCount) }
            } else {
                signOut()
            }
        }
    }

    fun dismissSignOutWarning() {
        _state.update { it.copy(pendingUploadsBeforeSignOut = null) }
    }

    /** Clears the last user's downloaded roster first, then signs out (SQA fix). */
    fun signOut() {
        _state.update { it.copy(pendingUploadsBeforeSignOut = null) }
        viewModelScope.launch {
            try {
                clearLocalData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Clearing failed (e.g. disk error): still sign out, never leave the user stuck.
            }
            repository.signOut()
            _state.value = SignInUiState(restoring = false)   // show the form, not the loading spinner
        }
    }

    companion object {
        // The exact wording from Part 1 story S1.
        const val MSG_WRONG_DETAILS = "Check your university username and password."
        const val MSG_OFFLINE = "No internet connection. Connect and try again."
        // Builds the ViewModel with the repository and the sign-out clean-up from the AppContainer.
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ScpdApp
                SignInViewModel(
                    repository = app.container.authRepository,
                    clearLocalData = app.container.clearLocalDataOnSignOut,
                    countPendingUploads = app.container.countPendingUploadsForCurrentUser,
                    enqueuePendingUploads = app.container.enqueueAttendanceUpload,
                )
            }
        }
    }
}
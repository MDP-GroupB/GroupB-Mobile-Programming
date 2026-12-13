package com.groupb.scpd.ui.signin

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Shows the sign-in form. It only displays the state and reports what the user does. */
@Composable
fun SignInScreen(
    state: SignInUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSignIn: () -> Unit,
    onTestAccount: (TestAccount) -> Unit = {},
    testAccounts: List<TestAccount> = TestAccounts.all,   // empty in release builds
) {
    // After a successful sign-in, tell Android's password manager the form is done,
    // so it can offer "Save password?" (it decides; the app never stores the password itself)
    val autofill = LocalAutofillManager.current
    LaunchedEffect(state.profile) {
        if (state.profile != null) autofill?.commit()
    }

    // Scrolls when it doesn't fit (landscape, or the keyboard open with the test-account chips),
    // and stays centred when it does: the column is at least as tall as the space available.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("s-CPD", style = MaterialTheme.typography.headlineMedium)
            if (state.restoring) {
                // Checking for a remembered account: a short spinner instead of flashing the form
                CircularProgressIndicator()
            } else {
                Text("Sign in with your university account")
                OutlinedTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = { Text("University email") },
                    singleLine = true,
                    enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    // Lets Android's password manager recognise and fill this box
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Username },
                )
                OutlinedTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    singleLine = true,
                    enabled = !state.loading,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.Password },
                )
                state.error?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = onSignIn, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.loading) "Signing in…" else "Sign in")
                }
                if (state.loading) CircularProgressIndicator()

                // Debug builds only: one tap fills a test account from the README
                if (testAccounts.isNotEmpty()) {
                    Text(
                        "Test accounts (debug build only)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        testAccounts.forEach { account ->
                            SuggestionChip(
                                onClick = { onTestAccount(account) },
                                label = { Text(account.label) },
                                enabled = !state.loading,
                            )
                        }
                    }
                }
            }
        }
    }
}
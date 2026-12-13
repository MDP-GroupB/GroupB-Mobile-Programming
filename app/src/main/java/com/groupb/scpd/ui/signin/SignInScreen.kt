package com.groupb.scpd.ui.signin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.groupb.scpd.R
import com.groupb.scpd.ui.common.AppButton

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

    // A navy top with the app name, and a white sheet rising over the rest of the screen.
    // The whole page scrolls when it doesn't fit (landscape, or the keyboard open).
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary).imePadding(),
    ) {
        val heroHeight = max(235.dp, maxHeight * 0.34f)
        val sheetHeight = maxHeight - heroHeight   // at least fills the rest of the screen
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Hero(Modifier.height(heroHeight))
            Sheet(Modifier.heightIn(min = sheetHeight)) {
                if (state.restoring) {
                    // Checking for a remembered account: a short spinner instead of flashing the form
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                } else {
                    SignInForm(state, onEmailChange, onPasswordChange, onSignIn)
                    // Debug builds only: one tap fills a test account from the README
                    if (testAccounts.isNotEmpty()) {
                        TestAccountChips(testAccounts, enabled = !state.loading, onTestAccount)
                    }
                }
            }
        }
    }
}

/** The navy top: faint rings, the white badge, the club name and the university. */
@Composable
private fun Hero(modifier: Modifier = Modifier) {
    val onNavy = MaterialTheme.colorScheme.onPrimary
    Box(modifier.fillMaxWidth().clipToBounds(), contentAlignment = Alignment.Center) {
        Ring(208, onNavy.copy(alpha = 0.07f), Modifier.align(Alignment.TopStart).offset((-64).dp, (-64).dp))
        Ring(144, onNavy.copy(alpha = 0.05f), Modifier.align(Alignment.TopStart).offset((-32).dp, (-32).dp))
        Ring(224, onNavy.copy(alpha = 0.06f), Modifier.align(Alignment.BottomEnd).offset(56.dp, 80.dp))

        Column(Modifier.statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .shadow(12.dp, RoundedCornerShape(16.dp))
                    .background(onNavy, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_shield_check),
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text("SCPD Club", style = MaterialTheme.typography.headlineSmall, color = onNavy)
            Text(
                "University of Nottingham Malaysia",
                style = MaterialTheme.typography.labelMedium,
                color = onNavy.copy(alpha = 0.75f),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun Ring(diameter: Int, color: Color, modifier: Modifier) {
    Box(modifier.size(diameter.dp).border(1.dp, color, CircleShape))
}

/** The white sheet with rounded top corners and its small handle. */
@Composable
private fun Sheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding()
                .padding(start = 24.dp, top = 14.dp, end = 24.dp, bottom = 20.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

/** "Welcome back", the error box, the two fields and the Sign in button. */
@Composable
private fun SignInForm(
    state: SignInUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSignIn: () -> Unit,
) {
    var showPassword by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text("Welcome back", style = MaterialTheme.typography.titleLarge)
            Text(
                "Sign in with your university email",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        state.error?.let { ErrorBox(it) }

        LabelledField(
            label = "University Email",
            value = state.email,
            onValueChange = onEmailChange,
            placeholder = "student@nottingham.edu.my",
            icon = R.drawable.ic_mail,
            enabled = !state.loading,
            keyboardType = KeyboardType.Email,
            // Lets Android's password manager recognise and fill this box
            modifier = Modifier.semantics { contentType = ContentType.Username },
        )
        LabelledField(
            label = "Password",
            value = state.password,
            onValueChange = onPasswordChange,
            placeholder = "Enter your password",
            icon = R.drawable.ic_lock,
            enabled = !state.loading,
            keyboardType = KeyboardType.Password,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.semantics { contentType = ContentType.Password },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        painterResource(if (showPassword) R.drawable.ic_eye_off else R.drawable.ic_eye),
                        contentDescription = if (showPassword) "Hide password" else "Show password",
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
        )

        // Stays blue while signing in; the ViewModel ignores a second tap
        AppButton(onClick = onSignIn, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(if (state.loading) "Signing in…" else "Sign in")
            if (state.loading) {
                CircularProgressIndicator(
                    modifier = Modifier.padding(start = 8.dp).size(16.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

/** A text box with its name written above it and an icon inside. */
@Composable
private fun LabelledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    icon: Int,
    enabled: Boolean,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp)) },
            trailingIcon = trailingIcon,
            singleLine = true,
            enabled = enabled,
            visualTransformation = visualTransformation,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = modifier.fillMaxWidth(),
        )
    }
}

/** The red box explaining why sign-in failed. */
@Composable
private fun ErrorBox(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f)),
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_alert_circle), contentDescription = null, Modifier.size(16.dp))
            Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Debug builds only: the row of test-account shortcuts. */
@Composable
private fun TestAccountChips(accounts: List<TestAccount>, enabled: Boolean, onTestAccount: (TestAccount) -> Unit) {
    Column(Modifier.padding(top = 16.dp)) {
        Text(
            "Test accounts (debug build only)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            accounts.forEach { account ->
                SuggestionChip(
                    onClick = { onTestAccount(account) },
                    label = { Text(account.label) },
                    enabled = enabled,
                )
            }
        }
    }
}

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.cloud.EmailSignUpOutcome
import com.example.data.cloud.GoogleAuthHelper
import com.example.domain.EmailAuthMode
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.AppTheme
import com.example.ui.theme.FailRed
import com.example.ui.theme.FailRedContainer
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PassGreen
import com.example.ui.theme.PassGreenContainer
import com.example.ui.theme.SteelSecondary
import com.example.ui.theme.calmEnterOnce
import com.google.firebase.auth.AuthCredential

enum class LegalDocType(val title: String) {
    PRIVACY_POLICY("Privacy Policy"),
    TERMS_OF_SERVICE("Terms of Service"),
    SUPPORT("Support & Help"),
    DELETE_ACCOUNT("Delete Account & Data")
}

// =============================================================================
// 1. LOGIN / SIGN-UP FIRST SCREEN (Google Sign-In + E-mail & Password)
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    isOnline: Boolean = true,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("Signing in…") }
    var authError by remember { mutableStateOf<String?>(null) }
    var authInfo by remember { mutableStateOf<String?>(null) }

    var emailMode by remember { mutableStateOf(EmailAuthMode.SIGN_IN) }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Same-email collision & linking state (never creates a second account)
    var pendingGoogleCredToLink by remember { mutableStateOf<AuthCredential?>(null) }
    var signUpCollisionEmail by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        GoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { isCheckingAutoSignIn = false },
            onUnauthenticated = { isCheckingAutoSignIn = false }
        )
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
                    .padding(20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Branded Header Banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmEnterOnce(index = 0)
                            .clip(RoundedCornerShape(radii.xl))
                            .background(
                                Brush.linearGradient(listOf(NavyDark, NavyPrimary, SteelSecondary))
                            )
                            .padding(horizontal = 24.dp, vertical = 22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.size(60.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = "School Report Card",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "School Report Card",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Multi-School Report Cards, Marks & Staff Collaboration",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Sign-In / Sign-Up Card (BOTH Google & E-mail/Password)
                    GlassCard(
                        intensity = GlassIntensity.Prominent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmEnterOnce(index = 1)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = colors.primaryAccent
                                )
                                AdaptiveTitleText(
                                    text = "Sign in or create account",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.primaryAccent
                                )
                            }

                            if (!isOnline) {
                                OfflineActionNoticeBanner(
                                    message = "Internet connection required for first-time sign-in. Once signed in, the app works fully offline."
                                )
                            }

                            if (authError != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = FailRedContainer,
                                    border = BorderStroke(1.dp, FailRed.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_error_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = FailRed)
                                        Text(
                                            text = authError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FailRed
                                        )
                                    }
                                }
                            }

                            if (authInfo != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PassGreenContainer,
                                    border = BorderStroke(1.dp, PassGreen.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auth_info_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PassGreen)
                                        Text(
                                            text = authInfo.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PassGreen
                                        )
                                    }
                                }
                            }

                            // Guided linking banner if Google Sign-In collided with an existing password account
                            if (pendingGoogleCredToLink != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = AbsentAmberContainer,
                                    border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, tint = AbsentAmber)
                                        Text(
                                            text = "Link Google Account: Enter your existing password below once to sign in and link Google to the exact same account (single set of memberships).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }

                            if (isCheckingAutoSignIn || isBusy) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (isCheckingAutoSignIn) "Checking active session…" else busyLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary
                                    )
                                }
                            } else {
                                // 1) Continue with Google
                                GlassButton(
                                    text = "Continue with Google",
                                    onClick = {
                                        authError = null
                                        authInfo = null
                                        signUpCollisionEmail = null
                                        busyLabel = "Signing in with Google…"
                                        isBusy = true
                                        GoogleAuthHelper.onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onAuthSuccess = {
                                                isBusy = false
                                                pendingGoogleCredToLink = null
                                            },
                                            onCollisionNeedsPasswordLink = { cred, emailHint, msg ->
                                                isBusy = false
                                                pendingGoogleCredToLink = cred
                                                if (emailHint.isNotBlank()) email = emailHint
                                                emailMode = EmailAuthMode.SIGN_IN
                                                authError = msg
                                            },
                                            onAuthError = { msg ->
                                                isBusy = false
                                                authError = msg
                                            },
                                            onAuthCancelled = { isBusy = false }
                                        )
                                    },
                                    enabled = isOnline,
                                    leadingIcon = Icons.Default.VerifiedUser,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .testTag("google_sign_in_button")
                                )

                                // Divider between Google and E-mail/Password
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.solidBorder)
                                    Text(
                                        text = "OR USE E-MAIL",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textSecondary
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.solidBorder)
                                }

                                // 2) E-mail & Password Mode Selector (Sign In / Sign Up)
                                if (emailMode != EmailAuthMode.FORGOT_PASSWORD) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(EmailAuthMode.SIGN_IN, EmailAuthMode.SIGN_UP).forEach { tab ->
                                            GlassChip(
                                                label = tab.label,
                                                selected = emailMode == tab,
                                                onClick = {
                                                    emailMode = tab
                                                    authError = null
                                                    authInfo = null
                                                    signUpCollisionEmail = null
                                                },
                                                modifier = Modifier.testTag("auth_tab_${tab.name.lowercase()}")
                                            )
                                        }
                                    }
                                } else {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Reset Password",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.primaryAccent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                        GlassButton(
                                            text = "Back to Sign In",
                                            onClick = {
                                                emailMode = EmailAuthMode.SIGN_IN
                                                authError = null
                                                authInfo = null
                                            },
                                            variant = GlassButtonVariant.Text,
                                            modifier = Modifier.testTag("auth_back_to_sign_in")
                                        )
                                    }
                                }

                                // Sign-Up Full Name field
                                if (emailMode == EmailAuthMode.SIGN_UP) {
                                    GlassTextField(
                                        value = fullName,
                                        onValueChange = { fullName = it },
                                        label = "Full Name",
                                        leadingIcon = Icons.Default.Person,
                                        singleLine = true,
                                        modifier = Modifier.testTag("auth_name_input")
                                    )
                                }

                                // E-mail field (all 3 modes)
                                GlassTextField(
                                    value = email,
                                    onValueChange = {
                                        email = it
                                        if (signUpCollisionEmail != null) signUpCollisionEmail = null
                                    },
                                    label = "E-mail Address",
                                    leadingIcon = Icons.Default.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.testTag("auth_email_input")
                                )

                                // Password field (Sign In & Sign Up)
                                if (emailMode != EmailAuthMode.FORGOT_PASSWORD) {
                                    GlassTextField(
                                        value = password,
                                        onValueChange = { password = it },
                                        label = if (emailMode == EmailAuthMode.SIGN_UP) "Password (min. 6 characters)" else "Password",
                                        leadingIcon = Icons.Default.Lock,
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { showPassword = !showPassword },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                                )
                                            }
                                        },
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        singleLine = true,
                                        modifier = Modifier.testTag("auth_password_input")
                                    )
                                }

                                // Confirm Password field (Sign Up)
                                if (emailMode == EmailAuthMode.SIGN_UP) {
                                    GlassTextField(
                                        value = confirmPassword,
                                        onValueChange = { confirmPassword = it },
                                        label = "Confirm Password",
                                        leadingIcon = Icons.Default.Lock,
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        singleLine = true,
                                        modifier = Modifier.testTag("auth_confirm_password_input")
                                    )
                                }

                                // Forgot password link (Sign In mode)
                                if (emailMode == EmailAuthMode.SIGN_IN) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        GlassButton(
                                            text = "Forgot password?",
                                            onClick = {
                                                emailMode = EmailAuthMode.FORGOT_PASSWORD
                                                authError = null
                                                authInfo = null
                                            },
                                            variant = GlassButtonVariant.Text,
                                            modifier = Modifier.testTag("forgot_password_button")
                                        )
                                    }
                                }

                                // Primary E-mail Action Button
                                GlassButton(
                                    text = when (emailMode) {
                                        EmailAuthMode.SIGN_IN -> if (pendingGoogleCredToLink != null) {
                                            "Sign In & Link Google Account"
                                        } else {
                                            "Sign In with E-mail"
                                        }
                                        EmailAuthMode.SIGN_UP -> "Sign Up with E-mail"
                                        EmailAuthMode.FORGOT_PASSWORD -> "Send Reset Link"
                                    },
                                    onClick = {
                                        authError = null
                                        authInfo = null
                                        when (emailMode) {
                                            EmailAuthMode.SIGN_IN -> {
                                                busyLabel = if (pendingGoogleCredToLink != null) {
                                                    "Signing in & linking Google…"
                                                } else {
                                                    "Signing in…"
                                                }
                                                isBusy = true
                                                GoogleAuthHelper.signInWithEmailPassword(
                                                    context = context,
                                                    email = email,
                                                    password = password,
                                                    pendingGoogleCredentialToLink = pendingGoogleCredToLink,
                                                    scope = scope,
                                                    onSuccess = {
                                                        isBusy = false
                                                        pendingGoogleCredToLink = null
                                                    },
                                                    onError = { msg ->
                                                        isBusy = false
                                                        authError = msg
                                                    }
                                                )
                                            }

                                            EmailAuthMode.SIGN_UP -> {
                                                busyLabel = "Creating account & sending verification…"
                                                isBusy = true
                                                GoogleAuthHelper.signUpWithEmailPassword(
                                                    context = context,
                                                    fullName = fullName,
                                                    email = email,
                                                    password = password,
                                                    confirmPassword = confirmPassword,
                                                    scope = scope
                                                ) { outcome ->
                                                    isBusy = false
                                                    when (outcome) {
                                                        EmailSignUpOutcome.VerificationSent -> {
                                                            signUpCollisionEmail = null
                                                        }
                                                        is EmailSignUpOutcome.EmailAlreadyExists -> {
                                                            signUpCollisionEmail = outcome.email
                                                            authError = outcome.message
                                                        }
                                                        is EmailSignUpOutcome.Error -> {
                                                            authError = outcome.message
                                                        }
                                                    }
                                                }
                                            }

                                            EmailAuthMode.FORGOT_PASSWORD -> {
                                                busyLabel = "Sending password reset e-mail…"
                                                isBusy = true
                                                GoogleAuthHelper.sendPasswordResetEmail(
                                                    email = email,
                                                    scope = scope,
                                                    onSuccess = { msg ->
                                                        isBusy = false
                                                        authInfo = msg
                                                    },
                                                    onError = { msg ->
                                                        isBusy = false
                                                        authError = msg
                                                    }
                                                )
                                            }
                                        }
                                    },
                                    enabled = isOnline,
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Email,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("email_auth_submit_button")
                                )

                                // 1-tap Link Password to Existing Google Account (prevents duplicate accounts)
                                if (signUpCollisionEmail != null && emailMode == EmailAuthMode.SIGN_UP) {
                                    GlassButton(
                                        text = "Continue with Google & Link Password",
                                        onClick = {
                                            authError = null
                                            authInfo = null
                                            busyLabel = "Signing in with Google & linking password…"
                                            isBusy = true
                                            GoogleAuthHelper.signInWithGoogleAndLinkPassword(
                                                context = context,
                                                credentialManager = credentialManager,
                                                email = signUpCollisionEmail.orEmpty(),
                                                password = password,
                                                scope = scope,
                                                onSuccess = {
                                                    isBusy = false
                                                    signUpCollisionEmail = null
                                                },
                                                onError = { msg ->
                                                    isBusy = false
                                                    authError = msg
                                                },
                                                onCancelled = { isBusy = false }
                                            )
                                        },
                                        enabled = isOnline,
                                        leadingIcon = Icons.Default.Link,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .testTag("link_google_and_password_button")
                                    )
                                }
                            }

                            // Cloud Storage Notice
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Cloud Sync Notice: Sign in with Google or E-mail & Password. Same e-mail addresses stay linked to one account and one set of memberships, with 150 MB offline caching on this phone.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Footer: Privacy Policy & Terms
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GlassButton(
                        text = "Privacy Policy",
                        onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("auth_privacy_policy_link")
                    )
                    GlassButton(
                        text = "Terms of Service",
                        onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("auth_terms_link")
                    )
                }
            }
        }
    }
}

// =============================================================================
// 1B. E-MAIL VERIFICATION GATE (Blocks data screens until E-mail is verified)
// =============================================================================
@Composable
fun EmailVerificationGateScreen(
    email: String,
    isOnline: Boolean,
    onVerified: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    var isChecking by remember { mutableStateOf(false) }
    var isResending by remember { mutableStateOf(false) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                GlassCard(
                    intensity = GlassIntensity.Prominent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .calmEnterOnce(index = 0)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MarkEmailRead,
                                    contentDescription = "Verify e-mail",
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Text(
                            text = "Verify Your E-mail",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = "We sent a verification link to ${email.ifBlank { "your e-mail address" }}. Open the link in your inbox, then tap the button below to enter the app.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        if (!isOnline) {
                            OfflineActionNoticeBanner(
                                message = "Connect to the internet to check your e-mail verification status or resend the verification link."
                            )
                        }

                        if (errorMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = FailRedContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FailRed,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (infoMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PassGreenContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = infoMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PassGreen,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        GlassButton(
                            text = if (isChecking) "Checking…" else "I've Verified — Continue",
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                isChecking = true
                                GoogleAuthHelper.reloadAndCheckEmailVerified(scope) { verified, err ->
                                    isChecking = false
                                    when {
                                        err != null -> errorMessage = err
                                        verified -> onVerified()
                                        else -> errorMessage = "E-mail is not verified yet. Please click the verification link in your inbox and try again."
                                    }
                                }
                            },
                            enabled = isOnline && !isChecking && !isResending,
                            leadingIcon = if (isChecking) null else Icons.Default.CheckCircle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("verify_email_continue_button")
                        )

                        GlassButton(
                            text = if (isResending) "Sending…" else "Resend Verification E-mail",
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                isResending = true
                                GoogleAuthHelper.resendVerificationEmail(
                                    scope = scope,
                                    onSuccess = { msg ->
                                        isResending = false
                                        infoMessage = msg
                                    },
                                    onError = { msg ->
                                        isResending = false
                                        errorMessage = msg
                                    }
                                )
                            },
                            enabled = isOnline && !isChecking && !isResending,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Refresh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("resend_verification_button")
                        )

                        GlassButton(
                            text = "Sign Out / Use Another Account",
                            onClick = onSignOutClick,
                            variant = GlassButtonVariant.Text,
                            isDestructive = true,
                            leadingIcon = Icons.AutoMirrored.Filled.Logout,
                            modifier = Modifier.testTag("verify_email_sign_out_button")
                        )
                    }
                }
            }
        }
    }
}

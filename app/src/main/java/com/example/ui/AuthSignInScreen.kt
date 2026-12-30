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
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.cloud.EmailSignUpOutcome
import com.example.data.cloud.GoogleAuthHelper
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.EmailAuthMode
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.SchoolLogoBadge
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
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
    modifier: Modifier = Modifier,
    isHindi: Boolean? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val resolvedIsHindi = isHindi ?: remember(context) {
        OfflinePrefsStore(context.applicationContext).getHindiLabelsEnabled()
    }
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf(p10Label(resolvedIsHindi, "साइन इन हो रहा है…", "Signing in…")) }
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
                    Surface(
                        shape = RoundedCornerShape(radii.xl),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .calmEnterOnce(index = 0)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 22.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(radii.lg),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                modifier = Modifier.size(60.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.School,
                                        contentDescription = null, // decorative
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = p10Label(resolvedIsHindi, "स्कूल रिपोर्ट कार्ड", "School Report Card"),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = p10Label(
                                    resolvedIsHindi,
                                    "मार्कशीट, उपस्थिति, शुल्क और स्टाफ़ सहयोग",
                                    "Multi-School Report Cards, Marks & Staff Collaboration"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary,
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
                                    text = p10Label(resolvedIsHindi, "साइन इन करें या नया खाता बनाएँ", "Sign in or create account"),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = colors.primaryAccent
                                )
                            }

                            if (!isOnline) {
                                OfflineActionNoticeBanner(
                                    message = p10Label(
                                        resolvedIsHindi,
                                        "पहली बार साइन इन के लिए इंटरनेट आवश्यक है। साइन इन के बाद ऐप पूरी तरह ऑफ़लाइन काम करता है।",
                                        "Internet connection required for first-time sign-in. Once signed in, the app works fully offline."
                                    ),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }

                            if (authError != null) {
                                val localizedAuthError = when (authError) {
                                    "Please enter your e-mail address." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कृपया अपना ईमेल पता दर्ज करें।", "Please enter your e-mail address.")
                                    "Please enter a valid e-mail address." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कृपया सही ईमेल पता दर्ज करें।", "Please enter a valid e-mail address.")
                                    "Please enter your password." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कृपया अपना पासवर्ड दर्ज करें।", "Please enter your password.")
                                    "Password must be at least 6 characters." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "पासवर्ड कम से कम 6 अक्षरों का होना चाहिए।", "Password must be at least 6 characters.")
                                    "Please enter your full name (at least 2 characters)." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "कृपया अपना पूरा नाम दर्ज करें (कम से कम 2 अक्षर)।", "Please enter your full name (at least 2 characters).")
                                    "Passwords do not match." -> com.example.domain.i18n.suiteUiStr(resolvedIsHindi, "दोनों पासवर्ड मेल नहीं खा रहे हैं।", "Passwords do not match.")
                                    else -> authError.orEmpty()
                                }
                                StatusMessageBox(
                                    tone = StatusMessageTone.DANGER,
                                    message = localizedAuthError,
                                    icon = Icons.Default.ErrorOutline,
                                    modifier = Modifier
                                        .semantics { liveRegion = LiveRegionMode.Assertive }
                                        .testTag("auth_error_banner")
                                )
                            }

                            if (authInfo != null) {
                                StatusMessageBox(
                                    tone = StatusMessageTone.SUCCESS,
                                    message = authInfo.orEmpty(),
                                    icon = Icons.Default.CheckCircle,
                                    modifier = Modifier
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                        .testTag("auth_info_banner")
                                )
                            }

                            // Guided linking banner if Google Sign-In collided with an existing password account
                            if (pendingGoogleCredToLink != null) {
                                StatusMessageBox(
                                    tone = StatusMessageTone.WARNING,
                                    message = p10Label(
                                        resolvedIsHindi,
                                        "Google खाता जोड़ें: उसी खाते से Google जोड़ने के लिए नीचे अपना मौजूदा पासवर्ड एक बार दर्ज करें।",
                                        "Link Google Account: Enter your existing password below once to sign in and link Google to the exact same account (single set of memberships)."
                                    ),
                                    icon = Icons.Default.Link,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }

                            if (isCheckingAutoSignIn || isBusy) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    com.example.ui.designsystem.LogoLoadingInline(size = 26.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (isCheckingAutoSignIn) {
                                            p10Label(resolvedIsHindi, "सक्रिय सत्र जाँचा जा रहा है…", "Checking active session…")
                                        } else {
                                            busyLabel
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textSecondary
                                    )
                                }
                            } else {
                                // 1) Continue with Google
                                GlassButton(
                                    text = p10Label(resolvedIsHindi, "Google से जारी रखें", "Continue with Google"),
                                    onClick = {
                                        authError = null
                                        authInfo = null
                                        signUpCollisionEmail = null
                                        busyLabel = p10Label(resolvedIsHindi, "Google से साइन इन हो रहा है…", "Signing in with Google…")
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
                                        text = p10Label(resolvedIsHindi, "या ईमेल का उपयोग करें", "OR USE E-MAIL"),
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
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(EmailAuthMode.SIGN_IN, EmailAuthMode.SIGN_UP).forEach { tab ->
                                            val tabLabel = when (tab) {
                                                EmailAuthMode.SIGN_IN -> p10Label(resolvedIsHindi, "साइन इन", tab.label)
                                                EmailAuthMode.SIGN_UP -> p10Label(resolvedIsHindi, "नया खाता", tab.label)
                                                EmailAuthMode.FORGOT_PASSWORD -> p10Label(resolvedIsHindi, "पासवर्ड भूल गए", tab.label)
                                            }
                                            GlassChip(
                                                label = tabLabel,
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
                                            text = p10Label(resolvedIsHindi, "पासवर्ड रीसेट करें", "Reset Password"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.primaryAccent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                        GlassButton(
                                            text = p10Label(resolvedIsHindi, "साइन इन पर लौटें", "Back to Sign In"),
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
                                        label = p10Label(resolvedIsHindi, "पूरा नाम", "Full Name"),
                                        leadingIcon = Icons.Default.Person,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(
                                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                        ),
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
                                    label = p10Label(resolvedIsHindi, "ईमेल पता", "E-mail Address"),
                                    leadingIcon = Icons.Default.Email,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = if (emailMode == EmailAuthMode.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                        onDone = { focusManager.clearFocus() }
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.testTag("auth_email_input")
                                )

                                // Password field (Sign In & Sign Up)
                                if (emailMode != EmailAuthMode.FORGOT_PASSWORD) {
                                    GlassTextField(
                                        value = password,
                                        onValueChange = { password = it },
                                        label = if (emailMode == EmailAuthMode.SIGN_UP) {
                                            p10Label(resolvedIsHindi, "पासवर्ड (कम से कम 6 अक्षर)", "Password (min. 6 characters)")
                                        } else {
                                            p10Label(resolvedIsHindi, "पासवर्ड", "Password")
                                        },
                                        leadingIcon = Icons.Default.Lock,
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { showPassword = !showPassword },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showPassword) {
                                                        p10Label(resolvedIsHindi, "पासवर्ड छिपाएँ", "Hide password")
                                                    } else {
                                                        p10Label(resolvedIsHindi, "पासवर्ड दिखाएँ", "Show password")
                                                    }
                                                )
                                            }
                                        },
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = if (emailMode == EmailAuthMode.SIGN_UP) ImeAction.Next else ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                            onDone = { focusManager.clearFocus() }
                                        ),
                                        singleLine = true,
                                        modifier = Modifier.testTag("auth_password_input")
                                    )
                                }

                                // Confirm Password field (Sign Up)
                                if (emailMode == EmailAuthMode.SIGN_UP) {
                                    GlassTextField(
                                        value = confirmPassword,
                                        onValueChange = { confirmPassword = it },
                                        label = p10Label(resolvedIsHindi, "पासवर्ड की पुष्टि करें", "Confirm Password"),
                                        leadingIcon = Icons.Default.Lock,
                                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Password,
                                            imeAction = ImeAction.Done
                                        ),
                                        keyboardActions = KeyboardActions(
                                            onDone = { focusManager.clearFocus() }
                                        ),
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
                                            text = p10Label(resolvedIsHindi, "पासवर्ड भूल गए?", "Forgot password?"),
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
                                            p10Label(resolvedIsHindi, "साइन इन करें और Google खाता जोड़ें", "Sign In & Link Google Account")
                                        } else {
                                            p10Label(resolvedIsHindi, "ईमेल से साइन इन करें", "Sign In with E-mail")
                                        }
                                        EmailAuthMode.SIGN_UP -> p10Label(resolvedIsHindi, "ईमेल से नया खाता बनाएँ", "Sign Up with E-mail")
                                        EmailAuthMode.FORGOT_PASSWORD -> p10Label(resolvedIsHindi, "रीसेट लिंक भेजें", "Send Reset Link")
                                    },
                                    onClick = {
                                        authError = null
                                        authInfo = null
                                        when (emailMode) {
                                            EmailAuthMode.SIGN_IN -> {
                                                busyLabel = if (pendingGoogleCredToLink != null) {
                                                    p10Label(resolvedIsHindi, "साइन इन और Google लिंकिंग हो रही है…", "Signing in & linking Google…")
                                                } else {
                                                    p10Label(resolvedIsHindi, "साइन इन हो रहा है…", "Signing in…")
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
                                                busyLabel = p10Label(
                                                    resolvedIsHindi,
                                                    "खाता बन रहा है और सत्यापन ईमेल भेजी जा रही है…",
                                                    "Creating account & sending verification…"
                                                )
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
                                                busyLabel = p10Label(
                                                    resolvedIsHindi,
                                                    "पासवर्ड रीसेट ईमेल भेजी जा रही है…",
                                                    "Sending password reset e-mail…"
                                                )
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
                                        text = p10Label(
                                            resolvedIsHindi,
                                            "Google से जारी रखें और पासवर्ड जोड़ें",
                                            "Continue with Google & Link Password"
                                        ),
                                        onClick = {
                                            authError = null
                                            authInfo = null
                                            busyLabel = p10Label(
                                                resolvedIsHindi,
                                                "Google से साइन इन और पासवर्ड जोड़ा जा रहा है…",
                                                "Signing in with Google & linking password…"
                                            )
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
                                shape = RoundedCornerShape(radii.md),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudDone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = p10Label(
                                            resolvedIsHindi,
                                            "गोपनीयता और क्लाउड सिंक सूचना: अधिकृत विद्यालय स्टाफ़ भूमिका-आधारित पहुँच के अंतर्गत छात्रों और अभिभावकों का रिकॉर्ड सहेजता है। एक ही ईमेल हमेशा एक खाते से जुड़ी रहती है और इस फ़ोन पर 150 MB तक ऑफ़लाइन कैश सहेजा जाता है।",
                                            "Privacy & Cloud Sync Notice: Authorised school staff manage children's and guardians' school records under role-based access (optional read-only Parent app summaries require school linking). Same e-mail addresses stay linked to one account with 150 MB offline caching on this phone."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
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
                        text = p10Label(resolvedIsHindi, "गोपनीयता नीति", "Privacy Policy"),
                        onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("auth_privacy_policy_link")
                    )
                    GlassButton(
                        text = p10Label(resolvedIsHindi, "सेवा की शर्तें", "Terms of Service"),
                        onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("auth_terms_link")
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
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
    modifier: Modifier = Modifier,
    isHindi: Boolean? = null
) {
    val context = LocalContext.current
    val resolvedIsHindi = isHindi ?: remember(context) {
        OfflinePrefsStore(context.applicationContext).getHindiLabelsEnabled()
    }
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
                        GlassSurface(
                            shape = CircleShape,
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MarkEmailRead,
                                    contentDescription = p10Label(resolvedIsHindi, "ईमेल सत्यापित करें", "Verify e-mail"),
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Text(
                            text = p10Label(resolvedIsHindi, "अपना ईमेल सत्यापित करें", "Verify Your E-mail"),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )

                        Text(
                            text = if (resolvedIsHindi) {
                                "हमने ${email.ifBlank { "आपके ईमेल पते" }} पर एक सत्यापन लिंक भेजा है। अपने इनबॉक्स में जाकर लिंक खोलें, फिर ऐप में आगे बढ़ने के लिए नीचे दिया बटन दबाएँ।"
                            } else {
                                "We sent a verification link to ${email.ifBlank { "your e-mail address" }}. Open the link in your inbox, then tap the button below to enter the app."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        if (!isOnline) {
                            OfflineActionNoticeBanner(
                                message = p10Label(
                                    resolvedIsHindi,
                                    "ईमेल सत्यापन स्थिति जाँचने या सत्यापन लिंक फिर भेजने के लिए इंटरनेट से जुड़ें।",
                                    "Connect to the internet to check your e-mail verification status or resend the verification link."
                                ),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }

                        if (errorMessage != null) {
                            StatusMessageBox(
                                tone = StatusMessageTone.DANGER,
                                message = errorMessage.orEmpty(),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                            )
                        }

                        if (infoMessage != null) {
                            StatusMessageBox(
                                tone = StatusMessageTone.SUCCESS,
                                message = infoMessage.orEmpty(),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                        }

                        GlassButton(
                            text = if (isChecking) {
                                p10Label(resolvedIsHindi, "जाँचा जा रहा है…", "Checking…")
                            } else {
                                p10Label(resolvedIsHindi, "मैंने सत्यापित कर लिया — आगे बढ़ें", "I've Verified — Continue")
                            },
                            onClick = {
                                errorMessage = null
                                infoMessage = null
                                isChecking = true
                                GoogleAuthHelper.reloadAndCheckEmailVerified(scope) { verified, err ->
                                    isChecking = false
                                    when {
                                        err != null -> errorMessage = err
                                        verified -> onVerified()
                                        else -> errorMessage = p10Label(
                                            resolvedIsHindi,
                                            "ईमेल अभी सत्यापित नहीं हुआ है। कृपया अपने इनबॉक्स में भेजे गए सत्यापन लिंक पर क्लिक करके फिर प्रयास करें।",
                                            "E-mail is not verified yet. Please click the verification link in your inbox and try again."
                                        )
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
                            text = if (isResending) {
                                p10Label(resolvedIsHindi, "भेजा जा रहा है…", "Sending…")
                            } else {
                                p10Label(resolvedIsHindi, "सत्यापन ईमेल फिर से भेजें", "Resend Verification E-mail")
                            },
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
                            text = p10Label(resolvedIsHindi, "साइन आउट करें / दूसरा खाता उपयोग करें", "Sign Out / Use Another Account"),
                            onClick = onSignOutClick,
                            variant = GlassButtonVariant.Text,
                            isDestructive = true,
                            leadingIcon = Icons.AutoMirrored.Filled.Logout,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("verify_email_sign_out_button")
                        )
                    }
                }
            }
        }
    }
}

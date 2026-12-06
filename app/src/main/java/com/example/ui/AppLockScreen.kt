package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme
import com.example.util.AppLockUiState

/**
 * Full-screen privacy gate rendered when Optional App Lock is enabled and the session is locked.
 *
 * - Renders ONLY this screen (no organisation workspace, no dashboard/student/fee composables, no ad banner).
 * - Automatically triggers the system biometric / device credential prompt on first appear.
 * - Provides explicit "Unlock", "Use PIN / Pattern" retry on biometric hardware/lockout errors,
 *   and a "Sign out" escape hatch.
 * - Safe at 320dp width and fontScale 1.3 with minimum 48dp touch targets and TalkBack labels.
 */
@Composable
fun AppLockScreen(
    lockState: AppLockUiState,
    isHindi: Boolean,
    autoPromptOnAppear: Boolean = true,
    onUnlockClick: (preferDeviceCredentialOnly: Boolean) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var showSignOutConfirm by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (autoPromptOnAppear && lockState.isLocked && !lockState.isAuthenticating) {
            onUnlockClick(false)
        }
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_lock_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.lg, vertical = spacing.xl),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("app_lock_card"),
                intensity = GlassIntensity.Prominent
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    // App icon + lock badge
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .testTag("app_lock_badge_icon")
                            .semantics {
                                contentDescription = if (isHindi) {
                                    "School Report Card ऐप लॉक चिह्न"
                                } else {
                                    "School Report Card locked badge"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(22.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.School,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Text(
                        text = if (isHindi) {
                            "School Report Card लॉक है"
                        } else {
                            "School Report Card is Locked"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .testTag("app_lock_title")
                            .semantics { heading() }
                    )

                    Text(
                        text = if (isHindi) {
                            "स्कूल डेटा सुरक्षित रखने के लिए फ़ोन के फ़िंगरप्रिंट, फेस अनलॉक, पिन या पैटर्न से अनलॉक करें।"
                        } else {
                            "Unlock with your phone's fingerprint, face unlock, PIN, or pattern to access school records."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_lock_subtitle")
                    )

                    val errorMessage = if (isHindi) {
                        lockState.authErrorHi ?: lockState.authErrorEn
                    } else {
                        lockState.authErrorEn ?: lockState.authErrorHi
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_lock_error_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = colors.negativeAmountContainer,
                            border = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(spacing.xs))

                    // Primary Unlock button (>= 48dp touch target)
                    Button(
                        onClick = { onUnlockClick(false) },
                        enabled = !lockState.isAuthenticating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("app_lock_unlock_button")
                            .semantics {
                                contentDescription = if (isHindi) {
                                    "अनलॉक करें — फ़िंगरप्रिंट या फ़ोन लॉक का उपयोग करें"
                                } else {
                                    "Unlock with biometric or phone screen lock"
                                }
                            },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = if (lockState.isAuthenticating) {
                                    if (isHindi) "जांच हो रही है…" else "Verifying…"
                                } else {
                                    if (isHindi) "अनलॉक करें (Unlock)" else "Unlock"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Device credential retry button on hardware / sensor / cancel / lockout error
                    if (lockState.canRetryDeviceCredential) {
                        OutlinedButton(
                            onClick = { onUnlockClick(true) },
                            enabled = !lockState.isAuthenticating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("app_lock_use_pin_button")
                                .semantics {
                                    contentDescription = if (isHindi) {
                                        "फ़ोन पिन, पैटर्न या पासवर्ड से खोलें"
                                    } else {
                                        "Unlock using phone PIN, pattern, or password"
                                    }
                                },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Password,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = if (isHindi) {
                                        "पिन / पैटर्न से खोलें (Use PIN / Pattern)"
                                    } else {
                                        "Use PIN / Pattern"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Escape hatch: Sign out
                    TextButton(
                        onClick = { showSignOutConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("app_lock_sign_out_button")
                            .semantics {
                                contentDescription = if (isHindi) {
                                    "खाते से साइन आउट करें"
                                } else {
                                    "Sign out of current account"
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isHindi) "साइन आउट (Sign out)" else "Sign out",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            modifier = Modifier.testTag("app_lock_sign_out_confirm_dialog"),
            title = {
                Text(
                    text = if (isHindi) "साइन आउट करें?" else "Sign out of account?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = if (isHindi) {
                        "साइन आउट करने पर आप लॉगिन स्क्रीन पर वापस चले जाएँगे और दोबारा Google खाते से साइन इन कर सकेंगे।"
                    } else {
                        "Signing out will return to the sign-in screen so you can sign in again with your Google account."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOutClick()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_lock_sign_out_confirm_button")
                ) {
                    Text(if (isHindi) "साइन आउट करें" else "Sign out")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutConfirm = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_lock_sign_out_cancel_button")
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
            }
        )
    }
}

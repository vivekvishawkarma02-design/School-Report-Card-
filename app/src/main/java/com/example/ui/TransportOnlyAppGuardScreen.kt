package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.OrgRole
import com.example.ui.design.DesignTokens
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme

/**
 * Full-screen guard displayed when an active DRIVER or HELPER opens the main School Report Card app.
 * Prevents school data Firestore listeners from starting and directs transport staff to the
 * dedicated School Transport app.
 */
@Composable
fun TransportOnlyAppGuardScreen(
    role: OrgRole,
    schoolName: String,
    isHindi: Boolean,
    canSwitchOrganisation: Boolean,
    onSwitchOrganisation: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val displaySchool = schoolName.trim().ifBlank {
        if (isHindi) "आपके स्कूल" else "your school"
    }
    val roleLabelEn = if (role == OrgRole.HELPER) "Helper" else "Driver"
    val roleLabelHi = if (role == OrgRole.HELPER) "हेल्पर" else "ड्राइवर"

    val titleText = if (isHindi) {
        "School Transport ऐप का उपयोग करें"
    } else {
        "Use the School Transport App"
    }
    val primaryMessage = if (isHindi) {
        "आप $displaySchool के $roleLabelHi हैं। कृपया School Transport ऐप का उपयोग करें।"
    } else {
        "You are a $roleLabelEn of $displaySchool. Please use the School Transport app."
    }
    val secondaryMessage = if (isHindi) {
        "यह मुख्य School Report Card ऐप केवल स्कूल स्टाफ और शिक्षकों के लिए है। अपनी बस, लाइव ट्रिप और छात्र बोर्डिंग के लिए School Transport ऐप खोलें।"
    } else {
        "This main School Report Card app is for school office staff and teachers. Open the School Transport app for your bus route, live trips, and student boarding."
    }
    val appBadgeTitle = "School Transport"
    val appBadgeSubtitle = if (isHindi) {
        "बस ड्राइवर और हेल्पर ऐप"
    } else {
        "Official Bus Driver & Helper App"
    }
    val signOutLabel = if (isHindi) "साइन आउट करें" else "Sign Out"
    val switchOrgLabel = if (isHindi) "दूसरा संस्थान चुनें" else "Switch Organisation"

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("transport_only_guard_screen")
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
                intensity = GlassIntensity.Prominent,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = appBadgeTitle,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }

                    AdaptiveTitleText(
                        text = titleText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_guard_title")
                    )

                    Text(
                        text = primaryMessage,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_guard_message")
                    )

                    Text(
                        text = secondaryMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.button),
                        color = colors.solidSubtleSurface,
                        border = BorderStroke(1.dp, colors.solidBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_guard_app_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(DesignTokens.Radius.button),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsBus,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = appBadgeTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = appBadgeSubtitle,
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(DesignTokens.Spacing.xs))

                    if (canSwitchOrganisation) {
                        SecondaryButton(
                            text = switchOrgLabel,
                            onClick = onSwitchOrganisation,
                            leadingIcon = Icons.Default.SwapHoriz,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_guard_switch_org_button")
                        )
                    }

                    PrimaryButton(
                        text = signOutLabel,
                        onClick = onSignOut,
                        leadingIcon = Icons.AutoMirrored.Filled.Logout,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_guard_sign_out_button")
                    )
                }
            }
        }
    }
}

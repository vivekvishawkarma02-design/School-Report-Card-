package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.domain.LegalConfig
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SectionHeader
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

/**
 * Consolidated Help & Legal screen opened from the single "सहायता" / "Help" entry on Management.
 * Houses Help & Contact (support email appears here only), Report a problem diagnostics sheet,
 * Privacy Policy, Terms of Service, Account Deletion info, and App name + version.
 */
internal const val ROUTE_HELP_AND_LEGAL = "help_and_legal"

@Composable
fun HelpAndLegalScreen(
    isHindi: Boolean,
    onBack: () -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    modifier: Modifier = Modifier,
    diagnosticsContext: SupportDiagnosticsContext = SupportDiagnosticsContext()
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uriHandler = LocalUriHandler.current
    val feedbackController = LocalFeedbackController.current
    val scrollBottomPadding = rememberScrollBottomPadding()
    var showSupportReportSheet by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("help_and_legal_screen"),
        topBar = {
            AppTopBar(
                title = p10Label(isHindi, "सहायता", "Help"),
                onBack = onBack,
                backTestTag = "help_back_button",
                isHindi = isHindi
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .testTag("help_and_legal_list"),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = scrollBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            item(key = "help_contact_section") {
                SectionHeader(
                    title = p10Label(isHindi, "सहायता व संपर्क", "Help & Contact"),
                    isHindi = isHindi
                )
            }

            item(key = "help_chatbot_card") {
                SupportFaqChatbotCard(isHindi = isHindi)
            }

            item(key = "help_contact_card") {
                InfoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("help_contact_card")
                ) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "किसी भी तकनीकी सहायता, स्कूल सेटअप या खाते से जुड़े प्रश्न के लिए ईमेल करें:",
                            "For technical support, school setup help, or account questions, email us:"
                        ),
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodyMedium,
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                            .clickable {
                                runCatching {
                                    uriHandler.openUri("mailto:${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}")
                                }
                            }
                            .testTag("help_contact_email_link"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = LegalConfig.CONTACT_EMAIL_PLACEHOLDER,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            ),
                            color = colors.primaryAccent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            item(key = "help_report_problem_card") {
                InfoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("help_report_problem_card")
                ) {
                    Text(
                        text = p10Label(isHindi, "समस्या बताओ", "Report a problem"),
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "तकनीकी जाँच रिपोर्ट बनाएँ। इसमें कोई नाम, फ़ोन या फ़ीस की जानकारी नहीं जाती।",
                            "Create a safe diagnostics summary. No names, phone numbers, or fee details are included."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodyMedium,
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PrimaryButton(
                        text = p10Label(isHindi, "समस्या बताओ", "Report a problem"),
                        onClick = { showSupportReportSheet = true },
                        leadingIcon = Icons.Default.BugReport,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("help_report_problem_button")
                    )
                }
            }

            item(key = "help_support_guide") {
                GlassListItem(
                    headline = p10Label(isHindi, "सहायता मार्गदर्शन", "Support Guide"),
                    supportingText = p10Label(
                        isHindi,
                        "सामान्य समस्याएँ और समाधान पढ़ें",
                        "Read troubleshooting guide and contact instructions"
                    ),
                    leadingIcon = Icons.Default.HelpOutline,
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = { onOpenLegalDoc(LegalDocType.SUPPORT) },
                    modifier = Modifier.testTag("help_legal_support")
                )
            }

            item(key = "help_legal_header") {
                SectionHeader(
                    title = p10Label(isHindi, "कानूनी जानकारी", "Legal & Privacy"),
                    isHindi = isHindi,
                    modifier = Modifier.padding(top = spacing.xs)
                )
            }

            item(key = "help_legal_privacy") {
                GlassListItem(
                    headline = p10Label(isHindi, "गोपनीयता नीति", "Privacy Policy"),
                    supportingText = p10Label(
                        isHindi,
                        "डेटा सुरक्षा व ऑफ़लाइन स्टोरेज नीति",
                        "Data protection and offline storage policy"
                    ),
                    leadingIcon = Icons.Default.PrivacyTip,
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                    modifier = Modifier.testTag("help_legal_privacy")
                )
            }

            item(key = "help_legal_terms") {
                GlassListItem(
                    headline = p10Label(isHindi, "सेवा की शर्तें", "Terms of Service"),
                    supportingText = p10Label(
                        isHindi,
                        "उपयोग की शर्तें व नियम",
                        "Terms of use and organisation responsibilities"
                    ),
                    leadingIcon = Icons.Default.Gavel,
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                    modifier = Modifier.testTag("help_legal_terms")
                )
            }

            item(key = "help_legal_delete") {
                GlassListItem(
                    headline = p10Label(isHindi, "खाता हटाने की जानकारी", "Account Deletion Info"),
                    supportingText = p10Label(
                        isHindi,
                        "स्थायी खाता विलोपन प्रक्रिया देखें",
                        "Review permanent account deletion process"
                    ),
                    leadingIcon = Icons.Default.DeleteOutline,
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = { onOpenLegalDoc(LegalDocType.DELETE_ACCOUNT) },
                    modifier = Modifier.testTag("help_legal_delete")
                )
            }

            item(key = "help_app_version_card") {
                InfoCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("help_app_version_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                isHindi = isHindi
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = suiteUiFmt(isHindi, "संस्करण {0}", "Version {0}", BuildConfig.VERSION_NAME),
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.bodySmall,
                                isHindi = isHindi
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("help_app_version_text")
                        )
                    }
                }
            }
        }
    }

    if (showSupportReportSheet) {
        SupportReportBottomSheet(
            isHindi = isHindi,
            diagnosticsContext = diagnosticsContext,
            feedbackController = feedbackController,
            onDismissRequest = { showSupportReportSheet = false }
        )
    }
}

package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.LegalConfig
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

// =============================================================================
// 6. PRIVACY POLICY, SUPPORT, ACCOUNT DELETION & TERMS SCREEN (Play Store Readiness)
// =============================================================================
@Composable
fun PrivacyAndTermsScreen(
    docType: LegalDocType,
    onBack: () -> Unit,
    privacyProfile: com.example.domain.SchoolPrivacyProfile? = null,
    isHindi: Boolean = false,
    canManagePrivacyHub: Boolean = false,
    onOpenPrivacyHub: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val uriHandler = LocalUriHandler.current
    val colors = AppTheme.colors
    val externalUrl = when (docType) {
        LegalDocType.PRIVACY_POLICY -> LegalConfig.PRIVACY_POLICY_URL
        LegalDocType.SUPPORT -> LegalConfig.SUPPORT_URL
        LegalDocType.DELETE_ACCOUNT -> LegalConfig.DELETE_ACCOUNT_URL
        LegalDocType.TERMS_OF_SERVICE -> LegalConfig.PRIVACY_POLICY_URL
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassSurface(
                shape = RectangleShape,
                intensity = GlassIntensity.Prominent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBars
                                .union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("legal_doc_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isHindi) "वापस" else "Back",
                            tint = colors.textPrimary
                        )
                    }
                    AdaptiveTitleText(
                        text = docType.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.primaryAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .windowInsetsPadding(
                        WindowInsets.navigationBars
                            .union(WindowInsets.displayCutout)
                            .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (docType) {
                    LegalDocType.PRIVACY_POLICY -> {
                        if (privacyProfile != null && privacyProfile.hasGrievanceContact) {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("legal_doc_school_grievance_card"),
                                intensity = GlassIntensity.Regular
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isHindi) "स्कूल शिकायत अधिकारी संपर्क (Grievance Officer)" else "School Grievance Officer Contact",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.primaryAccent
                                    )
                                    val details = buildString {
                                        if (privacyProfile.dataControllerName.isNotBlank()) appendLine("School / Controller: ${privacyProfile.dataControllerName}")
                                        if (privacyProfile.grievanceOfficerName.isNotBlank()) appendLine("Officer: ${privacyProfile.grievanceOfficerName}")
                                        if (privacyProfile.grievanceOfficerPhone.isNotBlank()) appendLine("Phone: ${privacyProfile.grievanceOfficerPhone}")
                                        if (privacyProfile.grievanceOfficerEmail.isNotBlank()) appendLine("Email: ${privacyProfile.grievanceOfficerEmail}")
                                        if (privacyProfile.grievanceOfficeHours.isNotBlank()) appendLine("Office Hours: ${privacyProfile.grievanceOfficeHours}")
                                        if (privacyProfile.responseTimePromiseDays > 0) appendLine("Response Promise: ${privacyProfile.responseTimePromiseDays} day(s)")
                                        append("Notice v${privacyProfile.noticeVersion.ifBlank { "1.0" }}")
                                        if (privacyProfile.noticeEffectiveDateIso.isNotBlank()) append(" (${privacyProfile.noticeEffectiveDateIso})")
                                    }.trim()
                                    Text(
                                        text = details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                    if (privacyProfile.grievanceOfficerPhone.isNotBlank()) {
                                        GlassButton(
                                            text = if (isHindi) "कॉल करें: ${privacyProfile.grievanceOfficerPhone}" else "Call Grievance Officer",
                                            onClick = {
                                                val digits = privacyProfile.grievanceOfficerPhone.filter { it.isDigit() || it == '+' }
                                                if (digits.isNotBlank()) runCatching { uriHandler.openUri("tel:$digits") }
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("legal_doc_call_grievance_button")
                                        )
                                    }
                                    if (privacyProfile.grievanceOfficerEmail.isNotBlank()) {
                                        GlassButton(
                                            text = if (isHindi) "ईमेल: ${privacyProfile.grievanceOfficerEmail}" else "Email Grievance Officer",
                                            onClick = {
                                                runCatching { uriHandler.openUri("mailto:${privacyProfile.grievanceOfficerEmail.trim()}") }
                                            },
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("legal_doc_email_grievance_button")
                                        )
                                    }
                                    if (canManagePrivacyHub && onOpenPrivacyHub != null) {
                                        GlassButton(
                                            text = if (isHindi) "गोपनीयता और डेटा हब खोलें" else "Open Privacy & Data Hub",
                                            onClick = onOpenPrivacyHub,
                                            variant = GlassButtonVariant.Primary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("legal_doc_open_privacy_hub_button")
                                        )
                                    }
                                }
                            }
                        }
                        LegalSectionCard(
                            title = "1. What Data This App Collects / कौन-सा डेटा एकत्र होता है",
                            body = "Account details (name, email, Firebase user ID) and authorised school records entered by your staff: school info & logos, student profiles (including DOB for academic records & in-app birthday wishes), guardian & authorised pickup person names/relations/mobile numbers, optional compressed photos (<150 KB, including student/staff avatars, expense bills, class diary blackboard/homework photos, and optional authorised pickup person or visitor photos), attendance, exam marks, class diary entries, sensitive student remarks & Parent-Teacher Meeting (PTM) notes/decisions, early leave gate passes, visitor register entries, fee receipts, cash book & admission enquiries, and staff salary records (Owner/permitted staff only)."
                        )
                        LegalSectionCard(
                            title = "2. Storage, Sync & Local Cache / डेटा कहाँ सेव रहता है",
                            body = "Records are stored in Google Firebase (Firebase Authentication & Cloud Firestore) and cached on this phone for offline use. Signing out or deleting your account clears this phone's offline cache."
                        )
                        LegalSectionCard(
                            title = "3. Who Can See Data / डेटा कौन देख सकता है",
                            body = "Data is strictly isolated per organisation and role. Teachers only see schools, sections, and modules explicitly enabled by their Organisation Owner. We never sell or rent user or student data to third parties."
                        )
                        LegalSectionCard(
                            title = "4. Children's Data Note / बच्चों के डेटा की सूचना",
                            body = "This app is designed strictly for adult school staff (owners, principals, teachers, fee clerks)—not for children to use directly. Student academic records are managed exclusively by authorised school staff."
                        )
                        LegalSectionCard(
                            title = "5. Advertising, School Subscriptions & Consent / विज्ञापन, स्कूल सब्सक्रिप्शन और सहमति",
                            body = "Free organisations may see limited, workplace-safe Google AdMob ads only on Today home, organisation/school choosers, student list, teacher list, report list, and timetable view, plus an occasional interstitial (spaced at least 10 minutes apart) after finishing a task (closing a finished PDF preview or returning from a saved screen/list), an optional startup ad on app open when more than 30 minutes have passed, and optional rewarded ads for temporary ad-free time (विज्ञापन-रहित समय). Ads never appear on login, settings, subscription screen, account deletion, open PDF previews, printed/shared PDFs, or any data-entry, fee, salary, attendance-taking, marks, cash book, receipt, certificate, or transport screen. School Owners can optionally purchase a Google Play school subscription (school_ad_free / Set C plans) to remove all ads for every member; Google Play handles all payment details directly, and all school work features stay 100% free with or without a subscription. We never share student, guardian, staff, or school records, emails, names, phone numbers, or user IDs with the ad SDK. Manage consent anytime under Settings → Privacy and ad choices or Android Settings → Google → Ads."
                        )
                        LegalSectionCard(
                            title = "6. Optional App Lock & Privacy-Safe Crash Reports / ऐप लॉक और गोपनीयता-सुरक्षित क्रैश रिपोर्ट",
                            body = "• Optional App Lock (ऐप लॉक): You can optionally lock this app on your phone using Android's system fingerprint, face unlock, or phone PIN/pattern. Verification happens strictly inside Android OS (BiometricPrompt); the app never sees, stores, or uploads your fingerprint, face, or PIN.\n• Privacy-Safe Crash Diagnostics (क्रैश रिपोर्ट): To fix crashes and bugs quickly, the app uses Google Firebase Crashlytics to send scrubbed crash stack traces, basic device/OS info, an anonymous Crashlytics installation ID, and non-personal context (app version, screen name, theme, language, plan tier, role type, lock enabled status). A strict privacy scrubber removes emails, phone numbers, Aadhaar/PAN patterns, currency amounts, and IDs before any report is recorded—student, parent, staff, school, and financial records are NEVER sent to Crashlytics. You can turn crash reporting OFF or ON anytime under Settings → Data, Backup & Account → Share crash reports (क्रैश रिपोर्ट भेजें)."
                        )
                        LegalSectionCard(
                            title = "7. Retention, Deletion & Contact / संपर्क और डेटा हटाना",
                            body = "Last Updated / अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_EN} (${LegalConfig.LAST_UPDATED_HI})\nUse Settings → Account → Delete My Account anytime to delete your account. Contact email: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                        )
                    }

                    LegalDocType.SUPPORT -> {
                        LegalSectionCard(
                            title = "Support Contact / सहायता संपर्क",
                            body = "Last Updated / अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_EN} (${LegalConfig.LAST_UPDATED_HI})\nFor school onboarding, sign-in help, or account deletion requests (if you no longer have the app installed), email: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                        )
                        LegalSectionCard(
                            title = "Common Quick Fixes / सामान्य समाधान",
                            body = "• Offline saves: Marks, attendance, and fees save on this device first and upload automatically when internet reconnects.\n• Missing access: Ask your school's Owner to open Members and enable the required school/module permission.\n• Backup before big changes: Owners can export a full JSON + CSV backup from Home or Settings."
                        )
                    }

                    LegalDocType.DELETE_ACCOUNT -> {
                        LegalSectionCard(
                            title = "How to Delete In-App / ऐप से खाता कैसे हटाएँ",
                            body = "1. Open Settings → Account → Delete My Account (or Organisation Picker → Delete My Account).\n2. Review what will be deleted (your login, profile, memberships, teacher scopes, and device cache).\n3. Re-authenticate with your Password or Google Sign-In."
                        )
                        LegalSectionCard(
                            title = "Normal Member vs Organisation Owner",
                            body = "• Normal member (Teacher / Office Staff / Fee Clerk): School records you entered remain for school continuity, and your author name appears as \"deleted user\".\n• Only Owner of an organisation: Transfer ownership to another active member in Members first, OR explicitly tick whole-organisation deletion and type the organisation code to remove the entire organisation and all school data."
                        )
                        LegalSectionCard(
                            title = "Request by Email (If App Uninstalled)",
                            body = "Email ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER} from your registered account email with subject \"Delete Account Request\" and mention your Organisation Code."
                        )
                    }

                    LegalDocType.TERMS_OF_SERVICE -> {
                        LegalSectionCard(
                            title = "1. Intended Use",
                            body = "This application is intended for authorised school owners, office clerks, and teachers to manage school operations and academic report cards."
                        )
                        LegalSectionCard(
                            title = "2. Organisation Ownership & Backups",
                            body = "Organisation Owners are responsible for approving staff members, assigning module/school permissions accurately, and keeping periodic JSON backups."
                        )
                        LegalSectionCard(
                            title = "3. Offline Cache & Revocation",
                            body = "Last Updated / अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_EN} (${LegalConfig.LAST_UPDATED_HI})\nWhen the Owner removes a member, access is blocked immediately on Firebase servers and local cache clears when the member's phone connects to the internet."
                        )
                    }
                }

                GlassButton(
                    text = "Email Support (${LegalConfig.CONTACT_EMAIL_PLACEHOLDER})",
                    onClick = {
                        runCatching {
                            uriHandler.openUri("mailto:${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}")
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("legal_doc_contact_email_button")
                )

                if (LegalConfig.isConfiguredUrl(externalUrl)) {
                    GlassButton(
                        text = if (isHindi) "वेब पेज खोलें" else "Open Web Page",
                        onClick = { runCatching { uriHandler.openUri(externalUrl) } },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("legal_doc_open_web_button")
                    )
                } else {
                    Text(
                        text = if (isHindi) "वेब लिंक अभी उपलब्ध नहीं है।" else "Web page link not available.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("legal_doc_web_unavailable_text")
                    )
                }
                Spacer(modifier = Modifier.height(rememberScrollBottomPadding()))
            }
        }
    }
}

@Composable
private fun LegalSectionCard(title: String, body: String) {
    val colors = AppTheme.colors
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AdaptiveTitleText(title, style = MaterialTheme.typography.titleSmall, color = colors.primaryAccent)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        }
    }
}

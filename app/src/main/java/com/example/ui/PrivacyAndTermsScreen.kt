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
                    val localizedDocTitle = if (isHindi) {
                        when (docType) {
                            LegalDocType.PRIVACY_POLICY -> "गोपनीयता नीति"
                            LegalDocType.TERMS_OF_SERVICE -> "सेवा की शर्तें"
                            LegalDocType.SUPPORT -> "सहायता"
                            LegalDocType.DELETE_ACCOUNT -> "खाता और डेटा हटाएँ"
                        }
                    } else {
                        docType.title
                    }
                    AdaptiveTitleText(
                        text = localizedDocTitle,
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
                                        text = if (isHindi) "स्कूल शिकायत अधिकारी संपर्क" else "School Grievance Officer Contact",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.primaryAccent
                                    )
                                    val details = buildString {
                                        if (privacyProfile.dataControllerName.isNotBlank()) {
                                            appendLine(
                                                if (isHindi) "स्कूल / नियंत्रक: ${privacyProfile.dataControllerName}"
                                                else "School / Controller: ${privacyProfile.dataControllerName}"
                                            )
                                        }
                                        if (privacyProfile.grievanceOfficerName.isNotBlank()) {
                                            appendLine(
                                                if (isHindi) "अधिकारी: ${privacyProfile.grievanceOfficerName}"
                                                else "Officer: ${privacyProfile.grievanceOfficerName}"
                                            )
                                        }
                                        if (privacyProfile.grievanceOfficerPhone.isNotBlank()) {
                                            appendLine(
                                                if (isHindi) "फ़ोन: ${privacyProfile.grievanceOfficerPhone}"
                                                else "Phone: ${privacyProfile.grievanceOfficerPhone}"
                                            )
                                        }
                                        if (privacyProfile.grievanceOfficerEmail.isNotBlank()) {
                                            appendLine(
                                                if (isHindi) "ईमेल: ${privacyProfile.grievanceOfficerEmail}"
                                                else "Email: ${privacyProfile.grievanceOfficerEmail}"
                                            )
                                        }
                                        if (privacyProfile.grievanceOfficeHours.isNotBlank()) {
                                            appendLine(
                                                if (isHindi) "कार्यालय समय: ${privacyProfile.grievanceOfficeHours}"
                                                else "Office Hours: ${privacyProfile.grievanceOfficeHours}"
                                            )
                                        }
                                        if (privacyProfile.responseTimePromiseDays > 0) {
                                            appendLine(
                                                if (isHindi) "उत्तर अवधि: ${privacyProfile.responseTimePromiseDays} दिन"
                                                else "Response Promise: ${privacyProfile.responseTimePromiseDays} day(s)"
                                            )
                                        }
                                        val noticeVer = privacyProfile.noticeVersion.ifBlank { "1.0" }
                                        append(if (isHindi) "सूचना संस्करण $noticeVer" else "Notice v$noticeVer")
                                        if (privacyProfile.noticeEffectiveDateIso.isNotBlank()) {
                                            val formattedDate = com.example.ui.design.formatIstDateLocalized(
                                                privacyProfile.noticeEffectiveDateIso,
                                                isHindi
                                            )
                                            append(" ($formattedDate)")
                                        }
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
                            title = if (isHindi) "1. कौन-सा डेटा एकत्र होता है" else "1. What Data This App Collects",
                            body = if (isHindi) {
                                "खाता विवरण (नाम, ईमेल, उपयोगकर्ता आईडी) और आपके स्टाफ द्वारा दर्ज स्कूल रिकॉर्ड: स्कूल जानकारी व लोगो, छात्र प्रोफ़ाइल (जन्मतिथि सहित), अभिभावक व अधिकृत पिकअप व्यक्ति के नाम/संबंध/मोबाइल नंबर, वैकल्पिक संपीड़ित फ़ोटो (<150 KB), उपस्थिति, परीक्षा अंक, कक्षा डायरी, छात्र टिप्पणी व पीटीएम नोट्स, गेट पास, आगंतुक रजिस्टर, शुल्क रसीदें, कैश बुक व प्रवेश पूछताछ, तथा स्टाफ वेतन रिकॉर्ड (केवल अनुमति प्राप्त स्टाफ/स्वामी के लिए)।"
                            } else {
                                "Account details (name, email, Firebase user ID) and authorised school records entered by your staff: school info & logos, student profiles (including DOB for academic records & in-app birthday wishes), guardian & authorised pickup person names/relations/mobile numbers, optional compressed photos (<150 KB, including student/staff avatars, expense bills, class diary blackboard/homework photos, and optional authorised pickup person or visitor photos), attendance, exam marks, class diary entries, sensitive student remarks & Parent-Teacher Meeting (PTM) notes/decisions, early leave gate passes, visitor register entries, fee receipts, cash book & admission enquiries, and staff salary records (Owner/permitted staff only)."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "2. डेटा कहाँ सेव रहता है" else "2. Storage, Sync & Local Cache",
                            body = if (isHindi) {
                                "रिकॉर्ड Google Firebase (Authentication और Cloud Firestore) में सुरक्षित रहते हैं और ऑफ़लाइन उपयोग के लिए इस फ़ोन पर कैश होते हैं। साइन आउट करने या खाता हटाने पर इस फ़ोन का ऑफ़लाइन कैश हट जाता है।"
                            } else {
                                "Records are stored in Google Firebase (Firebase Authentication & Cloud Firestore) and cached on this phone for offline use. Signing out or deleting your account clears this phone's offline cache."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "3. डेटा कौन देख सकता है" else "3. Who Can See Data",
                            body = if (isHindi) {
                                "डेटा प्रत्येक संगठन और भूमिका के अनुसार पूरी तरह अलग रहता है। शिक्षक केवल उन्हीं स्कूलों, कक्षाओं और अनुभागों को देखते हैं जिनकी अनुमति संगठन स्वामी ने दी हो। हम उपयोगकर्ता या छात्र डेटा कभी बेचते या किराए पर नहीं देते।"
                            } else {
                                "Data is strictly isolated per organisation and role. Teachers only see schools, sections, and modules explicitly enabled by their Organisation Owner. We never sell or rent user or student data to third parties."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "4. बच्चों के डेटा की सूचना" else "4. Children's Data Note",
                            body = if (isHindi) {
                                "यह ऐप केवल वयस्क स्कूल स्टाफ (स्वामी, प्रधानाचार्य, शिक्षक, शुल्क क्लर्क) के लिए बनाया गया है—बच्चों के सीधे उपयोग के लिए नहीं। छात्र रिकॉर्ड केवल अधिकृत स्कूल स्टाफ द्वारा प्रबंधित होते हैं।"
                            } else {
                                "This app is designed strictly for adult school staff (owners, principals, teachers, fee clerks)—not for children to use directly. Student academic records are managed exclusively by authorised school staff."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "5. विज्ञापन, स्कूल सब्सक्रिप्शन और सहमति" else "5. Advertising, School Subscriptions & Consent",
                            body = if (isHindi) {
                                "मुफ़्त संगठनों को सीमित, कार्य-सुरक्षित Google AdMob विज्ञापन केवल आज होम, संगठन/स्कूल चयन, छात्र सूची, शिक्षक सूची, रिपोर्ट सूची और समय-सारणी पर, तथा कार्य पूरा होने पर कभी-कभी अंतराल विज्ञापन (कम से कम 10 मिनट के अंतराल पर) दिख सकते हैं। लॉगिन, सेटिंग्स, सब्सक्रिप्शन, खाता हटाने या डेटा-प्रविष्टि, शुल्क, वेतन, उपस्थिति, अंक, कैश बुक, रसीद, प्रमाणपत्र या परिवहन स्क्रीन पर विज्ञापन कभी नहीं दिखते। स्कूल स्वामी पूरे संगठन से विज्ञापन हटाने के लिए Google Play सब्सक्रिप्शन चुन सकते हैं।"
                            } else {
                                "Free organisations may see limited, workplace-safe Google AdMob ads only on Today home, organisation/school choosers, student list, teacher list, report list, and timetable view, plus an occasional interstitial (spaced at least 10 minutes apart) after finishing a task (closing a finished PDF preview or returning from a saved screen/list), an optional startup ad on app open when more than 30 minutes have passed, and optional rewarded ads for temporary ad-free time. Ads never appear on login, settings, subscription screen, account deletion, open PDF previews, printed/shared PDFs, or any data-entry, fee, salary, attendance-taking, marks, cash book, receipt, certificate, or transport screen. School Owners can optionally purchase a Google Play school subscription to remove all ads for every member; Google Play handles all payment details directly, and all school work features stay 100% free with or without a subscription. We never share student, guardian, staff, or school records, emails, names, phone numbers, or user IDs with the ad SDK. Manage consent anytime under Settings or Android Settings."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "6. ऐप लॉक और गोपनीयता-सुरक्षित क्रैश रिपोर्ट" else "6. Optional App Lock & Privacy-Safe Crash Reports",
                            body = if (isHindi) {
                                "• ऐप लॉक: आप चाहें तो फ़ोन के फ़िंगरप्रिंट, फेस अनलॉक या पिन/पैटर्न से इस ऐप को लॉक कर सकते हैं। सत्यापन पूरी तरह Android सिस्टम में होता है।\n• क्रैश रिपोर्ट: बग जल्दी ठीक करने के लिए Firebase Crashlytics केवल साफ़ की गई क्रैश जानकारी भेजता है; छात्र, अभिभावक, स्टाफ, स्कूल या वित्तीय डेटा कभी नहीं भेजा जाता। आप इसे सेटिंग्स से कभी भी बंद या चालू कर सकते हैं।"
                            } else {
                                "• Optional App Lock: You can optionally lock this app on your phone using Android's system fingerprint, face unlock, or phone PIN/pattern. Verification happens strictly inside Android OS (BiometricPrompt); the app never sees, stores, or uploads your fingerprint, face, or PIN.\n• Privacy-Safe Crash Diagnostics: To fix crashes and bugs quickly, the app uses Google Firebase Crashlytics to send scrubbed crash stack traces, basic device/OS info, an anonymous Crashlytics installation ID, and non-personal context (app version, screen name, theme, language, plan tier, role type, lock enabled status). A strict privacy scrubber removes emails, phone numbers, Aadhaar/PAN patterns, currency amounts, and IDs before any report is recorded—student, parent, staff, school, and financial records are NEVER sent to Crashlytics. You can turn crash reporting OFF or ON anytime under Settings."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "7. संपर्क और डेटा हटाना" else "7. Retention, Deletion & Contact",
                            body = if (isHindi) {
                                "अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_HI}\nखाता हटाने के लिए सेटिंग्स → खाता → मेरा खाता हटाएँ चुनें। संपर्क ईमेल: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                            } else {
                                "Last Updated: ${LegalConfig.LAST_UPDATED_EN}\nUse Settings → Account → Delete My Account anytime to delete your account. Contact email: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                            }
                        )
                    }

                    LegalDocType.SUPPORT -> {
                        LegalSectionCard(
                            title = if (isHindi) "सहायता संपर्क" else "Support Contact",
                            body = if (isHindi) {
                                "अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_HI}\nस्कूल सेटअप, साइन-इन सहायता या खाता हटाने के अनुरोध के लिए ईमेल करें: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                            } else {
                                "Last Updated: ${LegalConfig.LAST_UPDATED_EN}\nFor school onboarding, sign-in help, or account deletion requests (if you no longer have the app installed), email: ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}"
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "सामान्य समाधान" else "Common Quick Fixes",
                            body = if (isHindi) {
                                "• ऑफ़लाइन सेव: अंक, उपस्थिति और शुल्क पहले फ़ोन पर सेव होते हैं और इंटरनेट आते ही अपलोड हो जाते हैं।\n• अनुमति न होने पर: अपने स्कूल स्वामी से सदस्य अनुभाग में आवश्यक अनुमति चालू करने को कहें।\n• बड़े बदलाव से पहले बैकअप: स्वामी होम या सेटिंग्स से पूरा JSON + CSV बैकअप ले सकते हैं।"
                            } else {
                                "• Offline saves: Marks, attendance, and fees save on this device first and upload automatically when internet reconnects.\n• Missing access: Ask your school's Owner to open Members and enable the required school/module permission.\n• Backup before big changes: Owners can export a full JSON + CSV backup from Home or Settings."
                            }
                        )
                    }

                    LegalDocType.DELETE_ACCOUNT -> {
                        LegalSectionCard(
                            title = if (isHindi) "ऐप से खाता कैसे हटाएँ" else "How to Delete In-App",
                            body = if (isHindi) {
                                "1. सेटिंग्स → खाता → मेरा खाता हटाएँ खोलें।\n2. क्या-क्या हटेगा इसकी समीक्षा करें (लॉगिन, प्रोफ़ाइल, सदस्यता और स्थानीय कैश)।\n3. पासवर्ड या Google साइन-इन से पुनः सत्यापित करें।"
                            } else {
                                "1. Open Settings → Account → Delete My Account (or Organisation Picker → Delete My Account).\n2. Review what will be deleted (your login, profile, memberships, teacher scopes, and device cache).\n3. Re-authenticate with your Password or Google Sign-In."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "सामान्य सदस्य बनाम संगठन स्वामी" else "Normal Member vs Organisation Owner",
                            body = if (isHindi) {
                                "• सामान्य सदस्य: आपके द्वारा दर्ज स्कूल रिकॉर्ड स्कूल की निरंतरता के लिए सुरक्षित रहते हैं।\n• संगठन के एकमात्र स्वामी: पहले किसी अन्य सक्रिय सदस्य को स्वामित्व सौंपें, या पूरा संगठन व सभी डेटा हटाने का विकल्प चुनें।"
                            } else {
                                "• Normal member (Teacher / Office Staff / Fee Clerk): School records you entered remain for school continuity, and your author name appears as \"deleted user\".\n• Only Owner of an organisation: Transfer ownership to another active member in Members first, OR explicitly tick whole-organisation deletion and type the organisation code to remove the entire organisation and all school data."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "ईमेल द्वारा अनुरोध (ऐप अनइंस्टॉल होने पर)" else "Request by Email (If App Uninstalled)",
                            body = if (isHindi) {
                                "अपने पंजीकृत ईमेल से ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER} पर \"Delete Account Request\" विषय के साथ संगठन कोड भेजें।"
                            } else {
                                "Email ${LegalConfig.CONTACT_EMAIL_PLACEHOLDER} from your registered account email with subject \"Delete Account Request\" and mention your Organisation Code."
                            }
                        )
                    }

                    LegalDocType.TERMS_OF_SERVICE -> {
                        LegalSectionCard(
                            title = if (isHindi) "1. अपेक्षित उपयोग" else "1. Intended Use",
                            body = if (isHindi) {
                                "यह ऐप अधिकृत स्कूल स्वामियों, कार्यालय क्लर्कों और शिक्षकों के लिए स्कूल प्रबंधन और शैक्षणिक रिपोर्ट कार्ड हेतु बनाया गया है।"
                            } else {
                                "This application is intended for authorised school owners, office clerks, and teachers to manage school operations and academic report cards."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "2. संगठन स्वामित्व व बैकअप" else "2. Organisation Ownership & Backups",
                            body = if (isHindi) {
                                "स्टाफ सदस्यों को स्वीकृति देने, सही अनुमतियाँ तय करने और समय-समय पर JSON बैकअप रखने की ज़िम्मेदारी संगठन स्वामी की है।"
                            } else {
                                "Organisation Owners are responsible for approving staff members, assigning module/school permissions accurately, and keeping periodic JSON backups."
                            }
                        )
                        LegalSectionCard(
                            title = if (isHindi) "3. ऑफ़लाइन कैश व अनुमति समाप्ति" else "3. Offline Cache & Revocation",
                            body = if (isHindi) {
                                "अंतिम अपडेट: ${LegalConfig.LAST_UPDATED_HI}\nस्वामी द्वारा किसी सदस्य को हटाने पर सर्वर पर पहुँच तुरंत बंद हो जाती है और इंटरनेट जुड़ते ही फ़ोन का स्थानीय कैश भी हट जाता है।"
                            } else {
                                "Last Updated: ${LegalConfig.LAST_UPDATED_EN}\nWhen the Owner removes a member, access is blocked immediately on Firebase servers and local cache clears when the member's phone connects to the internet."
                            }
                        )
                    }
                }

                GlassButton(
                    text = if (isHindi) "सहायता ईमेल (${LegalConfig.CONTACT_EMAIL_PLACEHOLDER})" else "Email Support (${LegalConfig.CONTACT_EMAIL_PLACEHOLDER})",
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

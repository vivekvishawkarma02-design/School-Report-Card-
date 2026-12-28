package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.LocalAppLockController
import com.example.ads.findActivityOrNull
import com.example.data.FullBackupData
import com.example.data.LegacyBackupPayload
import com.example.data.cloud.AcademicDepthPrefsStore
import com.example.data.cloud.LocalMigrationSummary
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.RegionalLanguageFlags
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.AppModule
import com.example.domain.RegionalLanguageRegistry
import com.example.domain.SuiteUiPattern
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.SectionHeader
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.LocalAppearanceController
import com.example.util.AppLockController
import com.example.util.BiometricLockAuthenticator
import com.example.util.CrashReporter
import com.example.util.PdfExportHelper
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// =============================================================================
// GROUP 7: APPEARANCE & LANGUAGE
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAppearanceLanguageGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?
) {
    val context = LocalContext.current
    val appearanceController = LocalAppearanceController.current
        ?: remember(context) { AppearancePrefsStore(context.applicationContext) }
    val appearanceSettings by appearanceController.settings.collectAsStateWithLifecycle()
    val visionFlags by RegionalLanguageFlags.state.collectAsStateWithLifecycle()
    val depthPrefs = remember(context) { AcademicDepthPrefsStore(context) }
    var selectedLangCode by remember(visionFlags.regionalLanguagesEnabled) {
        mutableStateOf(depthPrefs.getSelectedLanguageCode())
    }
    var showBeginnerGuideDialog by remember { mutableStateOf(false) }
    val hi = uiState.phase10HindiLabels

    SectionHeader(
        title = if (hi) "दिखावट" else "Appearance",
        subtitle = if (hi) {
            "डार्क मोड और लिक्विड ग्लास को तुरंत चालू या बंद करें।"
        } else {
            "Toggle Dark mode and Liquid glass surfaces instantly."
        }
    )

    InstitutionModeAndBatchCard(
        uiState = uiState,
        isHindi = hi
    )

    AppearanceSettingsCard(
        settings = appearanceSettings,
        onDarkModeChange = appearanceController::setDarkMode,
        onLiquidGlassChange = appearanceController::setLiquidGlass,
        isHindi = hi
    )

    SuiteUiPatternSelectorCard(
        activePattern = appearanceSettings.uiPattern,
        onSelectPattern = { chosen ->
            appearanceController.setUiPattern(chosen)
            val prefs = OfflinePrefsStore(context)
            val cur = prefs.loadOwnerSuiteControlPolicy(uiState.activeOrgId)
            val nextPolicy = cur.copy(uiPattern = chosen)
            prefs.saveOwnerSuiteControlPolicy(uiState.activeOrgId, nextPolicy)
        },
        orgId = uiState.activeOrgId,
        isOwner = uiState.isOwner,
        actorName = uiState.accessProfile?.role?.name ?: "OWNER",
        isHindi = hi
    )

    val orgId = uiState.activeOrgId
    val modulePrefs = remember(context) { OfflinePrefsStore(context) }
    val moduleSyncScope = rememberCoroutineScope()
    val moduleSyncRepo = remember { com.example.data.cloud.SuiteLiveSyncRepository() }
    var activeModules by remember(orgId) {
        mutableStateOf(modulePrefs.loadOrgModuleToggles(orgId))
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_module_toggles_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdaptiveTitleText(
                text = if (hi) "मॉड्यूल कस्टमाइज़ेशन (${activeModules.size}/${com.example.domain.SuiteFeatureModule.entries.size})" else "Custom Active Suite Modules (${activeModules.size}/${com.example.domain.SuiteFeatureModule.entries.size})",
                style = MaterialTheme.typography.titleSmall,
                color = AppTheme.colors.primaryAccent
            )
            Text(
                text = if (hi) {
                    "अपने स्कूल, एकेडमिक या कोचिंग के अनुसार सक्रिय मॉड्यूल चुनें।"
                } else {
                    "Enable or customize modules tailored for your School, Coaching, or Academic setup."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                com.example.domain.SuiteFeatureModule.entries.forEach { mod ->
                    val enabled = mod in activeModules
                    GlassChip(
                        label = if (hi) mod.labelHi else mod.labelEn,
                        selected = enabled,
                        onClick = {
                            val updated = if (enabled && activeModules.size > 1) {
                                activeModules - mod
                            } else {
                                activeModules + mod
                            }
                            activeModules = updated
                            modulePrefs.saveOrgModuleToggles(orgId, updated)
                            val curPolicy = modulePrefs.loadOwnerSuiteControlPolicy(orgId)
                            val syncedPolicy = curPolicy.copy(
                                allowParentOnlineFeeGateway = com.example.domain.SuiteFeatureModule.FEES_UPI in updated,
                                allowParentVideoPtm = com.example.domain.SuiteFeatureModule.CALLS_LIVE_CLASS in updated,
                                allowParentCommunityAccess = com.example.domain.SuiteFeatureModule.MESSENGER_SOCIAL in updated,
                                allowTransportCommunityChat = com.example.domain.SuiteFeatureModule.TRANSPORT_SHUTTLE in updated,
                                studyToolsEnabled = com.example.domain.SuiteFeatureModule.HOMEWORK_DPP in updated
                            )
                            modulePrefs.saveOwnerSuiteControlPolicy(orgId, syncedPolicy)
                            if (orgId.isNotBlank() && uiState.isOwner) {
                                val actor = uiState.accessProfile?.role?.name ?: "OWNER"
                                moduleSyncScope.launch {
                                    moduleSyncRepo.saveSuitePolicy(orgId, syncedPolicy, actor).onFailure { err ->
                                        viewModel?.feedbackController?.showError(
                                            if (hi) "मॉड्यूल नीति सिंक विफल: ${err.message ?: "ऑफ़लाइन"}" else "Module policy sync failed: ${err.message ?: "Offline"}"
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("settings_module_chip_${mod.wireKey}")
                    )
                }
            }
        }
    }

    SectionHeader(
        title = if (hi) "ऐप प्रदर्शन भाषा" else "App Display Language",
        subtitle = if (hi) {
            "नेविगेशन बार, सेक्शन होम और मॉड्यूल स्क्रीन के लेबल हिंदी या अंग्रेज़ी में देखें।"
        } else {
            "Switch navigation bars, section cards, and module screens between Hindi and English labels."
        }
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_language_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = if (hi) "भाषा चुनें" else "Display Language",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (hi) {
                    "यह सेटिंग केवल इस फ़ोन पर लेबल भाषा बदलती है; आपका स्कूल डेटा सुरक्षित रहता है।"
                } else {
                    "Changes label language across navigation and screens on this device without altering your saved school data."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassChip(
                    label = "English",
                    selected = !uiState.phase10HindiLabels && (!visionFlags.regionalLanguagesEnabled || selectedLangCode == "en"),
                    leadingIcon = if (!uiState.phase10HindiLabels && (!visionFlags.regionalLanguagesEnabled || selectedLangCode == "en")) Icons.Default.Check else null,
                    onClick = {
                        if (visionFlags.regionalLanguagesEnabled) {
                            selectedLangCode = "en"
                            depthPrefs.setSelectedLanguageCode("en")
                            RegionalLanguageRegistry.setActiveLanguageCode("en")
                        }
                        if (uiState.phase10HindiLabels) {
                            viewModel?.toggleHindiLabels()
                        }
                    },
                    modifier = Modifier.testTag("settings_language_chip_en")
                )
                GlassChip(
                    label = "हिंदी",
                    selected = uiState.phase10HindiLabels || (visionFlags.regionalLanguagesEnabled && selectedLangCode == "hi"),
                    leadingIcon = if (uiState.phase10HindiLabels || (visionFlags.regionalLanguagesEnabled && selectedLangCode == "hi")) Icons.Default.Check else null,
                    onClick = {
                        if (visionFlags.regionalLanguagesEnabled) {
                            selectedLangCode = "hi"
                            depthPrefs.setSelectedLanguageCode("hi")
                            RegionalLanguageRegistry.setActiveLanguageCode("hi")
                        }
                        if (!uiState.phase10HindiLabels) {
                            viewModel?.toggleHindiLabels()
                        }
                    },
                    modifier = Modifier.testTag("settings_language_chip_hi")
                )
            }

            if (visionFlags.regionalLanguagesEnabled) {
                HorizontalDivider()
                RegionalLanguagePickerSection(
                    selectedCode = selectedLangCode,
                    isHindiFallback = uiState.phase10HindiLabels,
                    onSelectLanguage = { code ->
                        val norm = RegionalLanguageRegistry.normalizeCode(code)
                        selectedLangCode = norm
                        depthPrefs.setSelectedLanguageCode(norm)
                        RegionalLanguageRegistry.setActiveLanguageCode(norm)
                        if (norm == "hi" && !uiState.phase10HindiLabels) {
                            viewModel?.toggleHindiLabels()
                        } else if (norm == "en" && uiState.phase10HindiLabels) {
                            viewModel?.toggleHindiLabels()
                        }
                    }
                )
            }
        }
    }

    if (visionFlags.beginnerGuideV2Enabled) {
        BeginnerGuideQuickEntryCard(
            languageCode = selectedLangCode,
            isHindi = hi,
            onOpenGuide = { showBeginnerGuideDialog = true }
        )
        if (showBeginnerGuideDialog) {
            BeginnerQuickGuideDialog(
                languageCode = selectedLangCode,
                isHindi = hi,
                onDismiss = { showBeginnerGuideDialog = false }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SuiteUiPatternSelectorCard(
    activePattern: SuiteUiPattern,
    onSelectPattern: (SuiteUiPattern) -> Unit,
    orgId: String,
    isOwner: Boolean,
    actorName: String,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val feedback = LocalFeedbackController.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSync = remember { SuiteLiveSyncRepository() }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_suite_ui_pattern_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isHindi) "सूट UI स्टाइल पैटर्न" else "Suite UI Pattern",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            Text(
                text = if (isHindi) {
                    "सभी स्क्रीन और कार्ड के लिए तीन स्टाइल विकल्पों में से चुनें।"
                } else {
                    "Pick from 3 visual layout patterns for cards and borders across the app."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SuiteUiPattern.entries.forEach { pattern ->
                    val selected = activePattern == pattern
                    GlassChip(
                        label = if (isHindi) pattern.labelHi else pattern.labelEn,
                        selected = selected,
                        leadingIcon = if (selected) Icons.Default.Check else null,
                        onClick = { onSelectPattern(pattern) },
                        modifier = Modifier.testTag("suite_ui_pattern_chip_${pattern.wireValue}")
                    )
                }
            }
            Text(
                text = if (isHindi) activePattern.subtitleHi else activePattern.subtitleEn,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            if (isOwner && orgId.isNotBlank()) {
                GlassButton(
                    text = if (isHindi) "अन्य ऐप्स पर पैटर्न सिंक करें" else "Broadcast Pattern to Parent & Transport",
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val policy = offlinePrefs.loadOwnerSuiteControlPolicy(orgId)
                            .copy(uiPattern = activePattern)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                        scope.launch {
                            liveSync.saveSuitePolicy(orgId, policy, actorName).onSuccess {
                                feedback.showSuccess(
                                    if (isHindi) "UI पैटर्न लाइव सिंक हो गया।" else "UI pattern synced across connected apps."
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

// =============================================================================
// GROUP 8: DATA, BACKUP & ACCOUNT
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsDataBackupAccountGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    localMigrationSummary: LocalMigrationSummary,
    onOpenLocalMigration: () -> Unit,
    onSwitchOrganisation: () -> Unit,
    onLeaveOrganisation: () -> Unit,
    onDeleteOrganisationClick: () -> Unit,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    onOpenSubscriptionScreen: () -> Unit,
    onOpenZipBackupExport: () -> Unit,
    onOpenPrivacyDataHub: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccountClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val fragmentActivity = activity as? FragmentActivity
    val fallbackAdsFlow = remember { MutableStateFlow(AdsUiState()) }
    val fallbackImportFlow = remember { MutableStateFlow<FullBackupData?>(null) }
    val fallbackLegacyFlow = remember { MutableStateFlow<LegacyBackupPayload?>(null) }
    val adsUiState by (viewModel?.adsUiState ?: fallbackAdsFlow).collectAsStateWithLifecycle()
    val pendingImport by (viewModel?.pendingImportBackup ?: fallbackImportFlow).collectAsStateWithLifecycle()
    val pendingLegacyImport by (viewModel?.pendingLegacyBackup ?: fallbackLegacyFlow).collectAsStateWithLifecycle()
    var confirmLocalWipeOnSignOut by remember { mutableStateOf(false) }
    val isHindi = uiState.phase10HindiLabels
    val settings = uiState.settings
    val activeSchool = uiState.activeSchool
    val canEditSettings = uiState.canEdit(AppModule.SETTINGS)
    val canImportMarksCsv = canEditSettings || uiState.canEdit(AppModule.MARKS)
    val feedbackController = LocalFeedbackController.current
    val offlinePrefs = remember(context) { viewModel?.offlinePrefs ?: OfflinePrefsStore(context.applicationContext) }
    val appLockController = LocalAppLockController.current ?: remember(context) {
        AppLockController(
            prefsStore = offlinePrefs,
            authenticator = BiometricLockAuthenticator(context.applicationContext)
        )
    }

    var backupAllSchools by remember { mutableStateOf(true) }
    var showMarksCsvDialog by remember { mutableStateOf(false) }
    var confirmClearSample by remember { mutableStateOf(false) }
    var confirmLeaveOrg by remember { mutableStateOf(false) }
    var showPrivacyAdChoicesDialog by remember { mutableStateOf(false) }
    var privacyFeedback by remember { mutableStateOf<String?>(null) }
    var showDebugTestCrashConfirm by remember { mutableStateOf(false) }
    var showParentLinkSelfTestDialog by remember { mutableStateOf(false) }
    val isOwnerOrAdminForParentCheck = remember(uiState.accessProfile) {
        com.example.domain.ParentBridgeAccessPolicy.isOwnerOrAdmin(uiState.accessProfile)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel?.exportBackupToUri(uri, allSchools = backupAllSchools)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel?.prepareBackupImportFromUri(uri)
    }

    SettingsParentDataSyncCard(
        uiState = uiState,
        viewModel = viewModel,
        isHindi = isHindi,
        onOpenParentLinkCheck = if (isOwnerOrAdminForParentCheck) {
            { showParentLinkSelfTestDialog = true }
        } else null
    )

    PromotionParentRepairCard(
        uiState = uiState,
        viewModel = viewModel,
        hi = isHindi
    )

    if (uiState.canManagePrivacyHub) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_privacy_data_hub_card"),
            intensity = GlassIntensity.Subtle
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isHindi) "गोपनीयता और डेटा (DPDP तैयारी)" else "Privacy & Data (DPDP Readiness)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = if (isHindi) {
                        "स्कूल गोपनीयता सूचना, शिकायत अधिकारी, सहमति रजिस्टर, डेटा अनुरोध, अवधि नियम, छात्र विलोपन व घटना लॉग प्रबंधित करें।"
                    } else {
                        "Manage school privacy notice, grievance officer, consent register, data requests, retention rules, erasure & incident log."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassButton(
                    text = if (isHindi) "गोपनीयता और डेटा खोलें" else "Open Privacy & Data",
                    onClick = onOpenPrivacyDataHub,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.PrivacyTip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_open_privacy_data_hub_button")
                )
            }
        }
    }

    SectionHeader(
        title = if (isHindi) "डेटा बैकअप व स्प्रेडशीट आयात/निर्यात" else "Data Backups & Spreadsheet Import/Export",
        subtitle = if (isHindi) {
            "JSON ऑफ़लाइन बैकअप, अंक CSV इम्पोर्ट और पूर्ण ZIP/CSV निर्यात अलग-अलग स्पष्ट कार्ड में।"
        } else {
            "Clearly separated tools for JSON Offline Backup, Marks CSV Import, and Full ZIP / CSV Export."
        }
    )

    // 1. JSON Offline Backup & Restore
    if (canEditSettings) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_backup_section_card"),
            intensity = GlassIntensity.Subtle
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isHindi) "1. ऑफ़लाइन बैकअप व रीस्टोर (JSON)" else "1. Offline Backup & Restore (JSON)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val lastBackupLabel = if (settings.lastBackupEpochMs > 0L) {
                    val formatted = com.example.ui.design.formatIstDateTime(settings.lastBackupEpochMs, isHindi)
                    if (isHindi) "अंतिम बैकअप: $formatted" else "Last backup: $formatted"
                } else {
                    if (isHindi) "अंतिम बैकअप: अभी तक कोई बैकअप नहीं" else "Last backup: Never backed up yet"
                }

                com.example.ui.designsystem.StatusMessageBox(
                    tone = if (uiState.isBackupOverdue) {
                        com.example.ui.designsystem.StatusMessageTone.WARNING
                    } else {
                        com.example.ui.designsystem.StatusMessageTone.INFO
                    },
                    title = lastBackupLabel,
                    message = if (isHindi) {
                        "बैकअप में स्कूल, लोगो, कक्षाएँ, विषय, छात्र, अंक, उपस्थिति और सेटिंग्स शामिल होती हैं।"
                    } else {
                        "Backups include schools, logos, classes, subjects, students, marks, attendance, and settings."
                    },
                    icon = if (uiState.isBackupOverdue) Icons.Default.WarningAmber else null,
                    cornerRadius = AppTheme.radii.sm,
                    contentPadding = 10.dp
                )

                com.example.ui.designsystem.StatusMessageBox(
                    tone = com.example.ui.designsystem.StatusMessageTone.WARNING,
                    message = if (isHindi) {
                        com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_HI
                    } else {
                        com.example.domain.PrivacyDpdpNotices.EXPORT_PERSONAL_DATA_REMINDER_EN
                    },
                    cornerRadius = AppTheme.radii.sm,
                    contentPadding = 10.dp,
                    modifier = Modifier.testTag("json_backup_personal_data_reminder")
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        label = "All Schools (${uiState.schools.size})",
                        selected = backupAllSchools,
                        onClick = { backupAllSchools = true },
                        modifier = Modifier.testTag("backup_scope_all_schools")
                    )
                    GlassChip(
                        label = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi),
                        selected = !backupAllSchools,
                        onClick = { backupAllSchools = false },
                        modifier = Modifier.testTag("backup_scope_active_school")
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassButton(
                        text = "Save JSON",
                        onClick = {
                            AppLockController.notifyGlobalOverlaySheetLaunched("export_json_document_picker")
                            val name = viewModel?.suggestedBackupFileName(backupAllSchools) ?: "school_backup.json"
                            exportBackupLauncher.launch(name)
                        },
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.Download,
                        modifier = Modifier.testTag("export_backup_button")
                    )

                    GlassButton(
                        text = "Share JSON",
                        onClick = {
                            viewModel?.createShareableBackupFile(allSchools = backupAllSchools) { file ->
                                PdfExportHelper.shareFile(
                                    context = context,
                                    file = file,
                                    mimeType = "application/json",
                                    chooserTitle = "Share School Report Card Backup"
                                )
                            }
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.Share,
                        modifier = Modifier.testTag("share_backup_button")
                    )
                }

                GlassButton(
                    text = "Import Backup JSON (v3 or Older Backup)",
                    onClick = {
                        AppLockController.notifyGlobalOverlaySheetLaunched("import_json_document_picker")
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Restore,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_backup_button")
                )
            }
        }
    }

    // 2. Marks CSV Import & Sample Template (Separated from JSON Backup!)
    if (canImportMarksCsv) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_marks_csv_card"),
            intensity = GlassIntensity.Subtle
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi) "2. अंक CSV इम्पोर्ट व सैंपल टेम्पलेट" else "2. Marks CSV Import & Sample Template",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (isHindi) {
                        "स्प्रेडशीट (CSV) से छात्रों के परीक्षा अंक इम्पोर्ट करें या सैंपल अंक CSV टेम्पलेट डाउनलोड करें।"
                    } else {
                        "Bulk import student exam scores from a CSV spreadsheet, or download the sample Marks CSV template."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassButton(
                    text = "Import Marks from CSV / Download Template",
                    onClick = { showMarksCsvDialog = true },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.UploadFile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_import_marks_csv_button")
                )
            }
        }
    }

    // 3. Full ZIP Backup & CSV Export Screen Link
    if (uiState.canUseBackupExport) {
        GlassListItem(
            headline = if (isHindi) "3. पूर्ण ZIP बैकअप व पठनीय CSV निर्यात" else "3. Full ZIP Backup & Human-Readable CSV Exports",
            supportingText = if (isHindi) {
                "backup.json के साथ 10 पठनीय CSV स्प्रेडशीट (छात्र, शुल्क, रोकड़, उपस्थिति, अंक) वाला ZIP बनाएँ या रीस्टोर करें।"
            } else {
                "Create or restore a full ZIP archive containing backup.json plus 10 human-readable CSV spreadsheets."
            },
            overlineText = if (uiState.backupReminderStatus.isOverdue30Days) {
                if (isHindi) "बैकअप लंबित" else "Backup overdue"
            } else null,
            onClick = onOpenZipBackupExport,
            leadingContent = {
                Icon(
                    imageVector = Icons.Default.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingContent = {
                GlassChip(
                    label = if (isHindi) "खोलें" else "Open",
                    selected = true,
                    onClick = onOpenZipBackupExport
                )
            },
            modifier = Modifier.testTag("settings_open_zip_backup_export_card")
        )
    }

    // 4. Organisation & Cloud Account Card
    SectionHeader(
        title = if (isHindi) "संगठन व खाता नियंत्रण" else "Organisation & Account Controls",
        subtitle = if (isHindi) {
            "लॉगिन खाता, संगठन बदलें, साइन आउट या संगठन छोड़ें/हटाएँ।"
        } else {
            "Signed-in account details, organisation switching, sign out, and organisation membership actions."
        }
    )

    val activeOrg = uiState.activeOrg
    val member = uiState.currentMember
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_org_account_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = com.example.ui.designsystem.SchoolIdentityLabels.labelledOrganisationName(activeOrg, isHindi),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        if (activeOrg != null) append("@${activeOrg.code}")
                        if (member != null) {
                            if (isNotEmpty()) append("  •  ")
                            append(member.orgRole.label)
                        }
                    }
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SyncStatusChip(status = uiState.syncStatus)
            }

            if (member != null) {
                Text(
                    text = "Signed in as ${member.name.ifBlank { member.email }} (${member.email})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (localMigrationSummary.hasDataToUpload && uiState.isAdmin) {
                GlassButton(
                    text = "Upload This Phone's Data (${localMigrationSummary.studentCount} students)",
                    onClick = onOpenLocalMigration,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.CloudUpload,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_upload_local_data_button")
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassButton(
                    text = "Switch Org",
                    onClick = onSwitchOrganisation,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.SwapHoriz,
                    modifier = Modifier.testTag("settings_switch_org_button")
                )
                GlassButton(
                    text = "Sign Out",
                    onClick = {
                        if (localMigrationSummary.hasDataToUpload) {
                            confirmLocalWipeOnSignOut = true
                        } else {
                            onSignOut()
                        }
                    },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.AutoMirrored.Filled.Logout,
                    modifier = Modifier.testTag("settings_sign_out_button")
                )
            }

            if (confirmLocalWipeOnSignOut) {
                GlassDialog(
                    onDismissRequest = { confirmLocalWipeOnSignOut = false },
                    title = if (isHindi) "लोकल डेटा मिटने की चेतावनी" else "Local Phone Data Will Be Cleared",
                    subtitle = if (isHindi) {
                        "इस फ़ोन पर अभी ${localMigrationSummary.studentCount} अपलोड न हुए छात्र रिकॉर्ड हैं। साइन आउट करने पर स्थानीय ऑफ़लाइन डेटा साफ़ हो जाएगा।"
                    } else {
                        "This phone still has ${localMigrationSummary.studentCount} un-uploaded local student record(s). Signing out clears local offline tables on this device."
                    },
                    confirmLabel = if (isHindi) "फिर भी साइन आउट करें" else "Sign Out & Clear",
                    isDestructiveConfirm = true,
                    confirmTestTag = "confirm_sign_out_wipe_button",
                    onConfirm = {
                        confirmLocalWipeOnSignOut = false
                        onSignOut()
                    },
                    dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
                    onDismiss = { confirmLocalWipeOnSignOut = false }
                ) {
                    Text(
                        text = if (isHindi) {
                            "सलाह: पहले 'Upload This Phone's Data' या बैकअप एक्सपोर्ट पूरा करें।"
                        } else {
                            "Tip: Cancel and run 'Upload This Phone's Data' or export a backup first if you still need this local data."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassButton(
                    text = "Privacy Policy",
                    onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                    variant = GlassButtonVariant.Text,
                    leadingIcon = Icons.Default.PrivacyTip,
                    modifier = Modifier.testTag("settings_privacy_policy_button")
                )
                GlassButton(
                    text = "Terms",
                    onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                    variant = GlassButtonVariant.Text,
                    leadingIcon = Icons.Default.Gavel,
                    modifier = Modifier.testTag("settings_terms_button")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (activeOrg != null && !uiState.isOwner) {
                GlassButton(
                    text = "Leave Organisation",
                    onClick = { confirmLeaveOrg = true },
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    leadingIcon = Icons.AutoMirrored.Filled.ExitToApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_leave_org_button")
                )
            }

            if (activeOrg != null && uiState.isOwner) {
                GlassButton(
                    text = "Delete Organisation (Requires Backup)",
                    onClick = onDeleteOrganisationClick,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    leadingIcon = Icons.Default.DeleteForever,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_delete_org_button")
                )
            }

            GlassButton(
                text = "Delete My Account",
                onClick = onDeleteAccountClick,
                variant = GlassButtonVariant.Text,
                isDestructive = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_delete_account_button")
            )

            Text(
                text = "Cloud sync & cache: Your organisation's records are stored securely in Google Cloud Firestore and cached on-device for offline use. Signing out clears the local cloud cache on this phone.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 5. Subscription, Remove Ads & Privacy Choices
    SectionHeader(
        title = if (isHindi) "सदस्यता, विज्ञापन-मुक्त पास व गोपनीयता" else "Subscription, Ad-Free Pass & Privacy Choices",
        subtitle = if (isHindi) {
            "स्कूल के लिए विज्ञापन हटाएँ या गोपनीयता विकल्प देखें।"
        } else {
            "Manage ad-free plans for this school or review privacy and ad consent settings."
        }
    )

    RemoveAdsForEveryoneCard(
        effectiveSubscription = adsUiState.effectiveSubscription,
        isOwner = uiState.isOwner,
        isHindi = isHindi,
        onOpenSubscriptionScreen = onOpenSubscriptionScreen,
        planStatus = uiState.orgPlanStatus,
        rewardedOfferStatus = adsUiState.rewardedOfferStatus
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_privacy_choices_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PrivacyTip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = p10Label(isHindi, "गोपनीयता और विज्ञापन विकल्प", "Privacy and ad choices"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = p10Label(
                    isHindi,
                    "विज्ञापन सहमति विकल्प बदलें या अपने फोन की सेटिंग्स से व्यक्तिगत विज्ञापन बंद करें। कोई भी स्कूल या छात्र डेटा विज्ञापन SDK को नहीं भेजा जाता।",
                    "Manage your ad consent choices or opt out of personalised ads in device settings. No school or student data is ever sent to the ad SDK."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            privacyFeedback?.takeIf { it.isNotBlank() }?.let { fb ->
                Text(
                    text = fb,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Medium
                )
            }
            GlassButton(
                text = p10Label(isHindi, "गोपनीयता और विज्ञापन विकल्प", "Privacy and ad choices"),
                onClick = { showPrivacyAdChoicesDialog = true },
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.PrivacyTip,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_privacy_ad_choices_button")
            )
        }
    }

    // 6. Security & Crash Diagnostics (App Lock + Privacy-Safe Crashlytics)
    SectionHeader(
        title = if (isHindi) "सुरक्षा और क्रैश रिपोर्ट" else "Security & Crash Diagnostics",
        subtitle = if (isHindi) {
            "इस फ़ोन पर वैकल्पिक ऐप लॉक (फ़िंगरप्रिंट/पिन) और गोपनीयता-सुरक्षित क्रैश रिपोर्ट।"
        } else {
            "Optional device-local App Lock (fingerprint / phone PIN) and privacy-safe crash diagnostics."
        }
    )

    SettingsSecurityAndCrashDiagnosticsCard(
        appLockController = appLockController,
        offlinePrefs = offlinePrefs,
        fragmentActivity = fragmentActivity,
        feedbackController = feedbackController,
        isHindi = isHindi
    )

    // 7. About & Legal Card
    SettingsAboutAndLegalCard(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE,
        onOpenLegalDoc = onOpenLegalDoc,
        isHindi = isHindi,
        onOpenParentLinkCheck = if (isOwnerOrAdminForParentCheck) {
            { showParentLinkSelfTestDialog = true }
        } else null
    )

    if (showParentLinkSelfTestDialog) {
        ParentLinkSelfTestDialog(
            uiState = uiState,
            viewModel = viewModel,
            onDismiss = { showParentLinkSelfTestDialog = false }
        )
    }

    // 8. Debug-only developer tools (Strictly excluded from production release builds)
    if (BuildConfig.DEBUG) {
        SectionHeader(
            title = "Developer Debug Tools (Debug Build Only)",
            subtitle = "Automatically stripped from production release builds."
        )

        DebugAdsSimulationSection(
            isHindi = isHindi,
            currentSimulation = adsUiState.debugSimulation,
            bypassInstallGrace = adsUiState.debugBypassInstallGrace,
            onSimulationChanged = { viewModel?.setDebugSubscriptionSimulation(it) },
            onBypassInstallGraceChanged = { viewModel?.setDebugBypassInstallGrace(it) }
        )

        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_debug_crash_card"),
            intensity = GlassIntensity.Subtle
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    AdaptiveTitleText(
                        text = if (isHindi) "क्रैश रिपोर्ट परीक्षण (केवल डीबग)" else "Crash Reporting Verification (Debug Only)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = if (isHindi) {
                        "Firebase Crashlytics सत्यापन के लिए परीक्षण क्रैश ट्रिगर करें। केवल डीबग बिल्ड में उपलब्ध।"
                    } else {
                        "Trigger a controlled test crash to verify Firebase Crashlytics symbolication and privacy-safe scrubbing. Available in debug builds only."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassButton(
                    text = if (isHindi) "टेस्ट क्रैश" else "Test crash",
                    onClick = { showDebugTestCrashConfirm = true },
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    leadingIcon = Icons.Default.BugReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_debug_test_crash_button")
                )
            }
        }

        if (canEditSettings) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_debug_sample_data_card"),
                intensity = GlassIntensity.Subtle
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdaptiveTitleText(
                        text = "Sample Preview Data (Debug Only)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (uiState.sampleStudentCount > 0)
                            "${uiState.sampleStudentCount} sample student(s) (Nursery, 2nd, 6th) are loaded for quick report card preview."
                        else
                            "No sample students currently loaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uiState.sampleStudentCount > 0) {
                        GlassButton(
                            text = "Clear Sample Data",
                            onClick = { confirmClearSample = true },
                            variant = GlassButtonVariant.Secondary,
                            isDestructive = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_sample_data_button")
                        )
                    } else {
                        GlassButton(
                            text = "Load Sample Data into ${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi)}",
                            onClick = { viewModel?.restoreSampleData() },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("load_sample_data_button")
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (showDebugTestCrashConfirm) {
        GlassDialog(
            onDismissRequest = { showDebugTestCrashConfirm = false },
            title = if (isHindi) "टेस्ट क्रैश ट्रिगर करें?" else "Trigger Test Crash?",
            confirmLabel = if (isHindi) "क्रैश ट्रिगर करें" else "Trigger Crash Now",
            onConfirm = {
                showDebugTestCrashConfirm = false
                CrashReporter.triggerDebugTestCrash()
            },
            isDestructiveConfirm = true,
            dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
            onDismiss = { showDebugTestCrashConfirm = false },
            modifier = Modifier.testTag("settings_debug_test_crash_confirm_dialog")
        ) {
            Text(
                text = if (isHindi) {
                    "यह तुरंत एक परीक्षण RuntimeException फेंकेगा ताकि आप क्रैश हैंडलर और Crashlytics की जाँच कर सकें। कोई भी स्कूल डेटा शामिल नहीं है।"
                } else {
                    "This immediately throws a synthetic RuntimeException to verify the crash handler and Firebase Crashlytics pipeline. Zero school or personal data is included."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary
            )
        }
    }

    if (showPrivacyAdChoicesDialog) {
        PrivacyAndAdChoicesDialog(
            isHindi = isHindi,
            isPrivacyOptionsRequired = adsUiState.isPrivacyOptionsRequired,
            onDismiss = { showPrivacyAdChoicesDialog = false },
            onFeedback = { privacyFeedback = it }
        )
    }

    if (confirmLeaveOrg) {
        ConfirmDangerDialog(
            title = "Leave '${com.example.ui.designsystem.SchoolIdentityLabels.organisationDisplayName(uiState.activeOrg, isHindi)}'?",
            message = "You will lose access to this organisation's schools and records unless the Owner invites or approves you again.",
            confirmLabel = "Leave Organisation",
            onConfirm = {
                confirmLeaveOrg = false
                onLeaveOrganisation()
            },
            onDismiss = { confirmLeaveOrg = false }
        )
    }

    if (viewModel != null) {
        MarksCsvImportController(
            uiState = uiState,
            viewModel = viewModel,
            showSetupDialog = showMarksCsvDialog,
            onDismissSetupDialog = { showMarksCsvDialog = false }
        )
    }

    if (confirmClearSample) {
        ConfirmDangerDialog(
            title = "Clear Sample Data?",
            message = "Remove all ${uiState.sampleStudentCount} sample preview student(s) and their sample marks? Your real student records will not be touched.",
            confirmLabel = "Clear Sample Data",
            onConfirm = {
                viewModel?.clearSampleData()
                confirmClearSample = false
            },
            onDismiss = { confirmClearSample = false }
        )
    }

    pendingImport?.let { backup ->
        GlassDialog(
            onDismissRequest = { viewModel?.cancelPendingBackupImport() },
            title = if (isHindi) "क्लाउड संगठन में बैकअप मर्ज करें" else "Merge Backup Into Cloud",
            confirmLabel = if (isHindi) "क्लाउड में मर्ज करें" else "Merge Into Cloud",
            onConfirm = { viewModel?.confirmBackupImport(replaceAll = false) },
            isDestructiveConfirm = false,
            dismissLabel = if (isHindi) "रद्द करें" else "Cancel",
            onDismiss = { viewModel?.cancelPendingBackupImport() },
            modifier = Modifier.testTag("merge_cloud_backup_dialog")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val schoolNames = backup.schools.joinToString(", ") { it.name }.ifEmpty { "None" }
                Text(
                    text = if (isHindi) {
                        "बैकअप में ${backup.schools.size} स्कूल ($schoolNames), ${backup.students.size} छात्र, ${backup.marks.size} अंक प्रविष्टियाँ और ${backup.subjects.size} विषय शामिल हैं।"
                    } else {
                        "Backup contains ${backup.schools.size} school(s) ($schoolNames), ${backup.students.size} student(s), ${backup.marks.size} mark entries, and ${backup.subjects.size} subjects."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textPrimary
                )
                Text(
                    text = if (isHindi) {
                        "यह बैकअप को आपके सक्रिय Cloud Firestore संगठन में मर्ज करता है। समान स्कूल नाम व प्रवेश संख्या वाले मौजूदा रिकॉर्ड सुरक्षित रूप से अपडेट होते हैं और अन्य क्लाउड डेटा बना रहता है।"
                    } else {
                        "This merges the backup into your active Cloud Firestore organisation. Existing records with matching school names and Admission Nos. are merged safely without wiping other cloud data."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colors.textSecondary
                )
            }
        }
    }

    pendingLegacyImport?.let { legacy ->
        LegacyBackupMigrationDialog(
            payload = legacy,
            existingSchools = uiState.schools,
            onConfirm = { target -> viewModel?.confirmLegacyBackupImport(target) },
            onDismiss = { viewModel?.cancelPendingLegacyBackupImport() }
        )
    }
}

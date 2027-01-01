package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.example.ui.theme.UiPatternMiniMockup
import com.example.util.AppLockController
import com.example.util.BiometricLockAuthenticator
import com.example.util.CrashReporter
import com.example.util.PdfExportHelper
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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
        title = suiteUiStr(hi, "दिखावट", "Appearance"),
        subtitle = suiteUiStr(hi, "डार्क मोड और लिक्विड ग्लास को तुरंत चालू या बंद करें।", "Toggle Dark mode and Liquid glass surfaces instantly.")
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
    val moduleSyncRepo = remember(context) {
        com.example.data.cloud.SuiteLiveSyncRepository(
            dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) }
        )
    }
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
                text = suiteUiFmt(hi, "मॉड्यूल कस्टमाइज़ेशन ({0}/{1})", "Custom Active Suite Modules ({0}/{1})", activeModules.size, com.example.domain.SuiteFeatureModule.entries.size),
                style = MaterialTheme.typography.titleSmall,
                color = AppTheme.colors.primaryAccent
            )
            Text(
                text = suiteUiStr(hi, "अपने स्कूल, एकेडमिक या कोचिंग के अनुसार सक्रिय मॉड्यूल चुनें।", "Enable or customize modules tailored for your School, Coaching, or Academic setup."),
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
                        label = suiteUiStr(hi, mod.labelHi, mod.labelEn),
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
                                            p10Fmt(
                                                hi,
                                                "मॉड्यूल नीति सिंक विफल: {0}",
                                                "Module policy sync failed: {0}",
                                                err.message ?: p10Label(hi, "ऑफ़लाइन", "Offline")
                                            )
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
        title = suiteUiStr(hi, "ऐप प्रदर्शन भाषा", "App Display Language"),
        subtitle = suiteUiStr(hi, "नेविगेशन बार, सेक्शन होम और मॉड्यूल स्क्रीन के लेबल हिंदी या अंग्रेज़ी में देखें।", "Switch navigation bars, section cards, and module screens between Hindi and English labels.")
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_language_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = suiteUiStr(hi, "भाषा चुनें", "Display Language"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = suiteUiStr(hi, "यह सेटिंग केवल इस फ़ोन पर लेबल भाषा बदलती है; आपका स्कूल डेटा सुरक्षित रहता है।", "Changes label language across navigation and screens on this device without altering your saved school data."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Unified 13-language selector (English + Hindi + 11 Indian regional languages in one place)
            RegionalLanguagePickerSection(
                selectedCode = if (uiState.phase10HindiLabels && selectedLangCode == "en") "hi" else selectedLangCode,
                isHindiFallback = uiState.phase10HindiLabels,
                onSelectLanguage = { code ->
                    val norm = RegionalLanguageRegistry.normalizeCode(code)
                    selectedLangCode = norm
                    depthPrefs.setSelectedLanguageCode(norm)
                    RegionalLanguageRegistry.setActiveLanguageCode(norm)
                    if (norm == "hi" && !uiState.phase10HindiLabels) {
                        viewModel?.toggleHindiLabels()
                    } else if (norm != "hi" && uiState.phase10HindiLabels) {
                        viewModel?.toggleHindiLabels()
                    }
                }
            )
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
    val liveSync = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_suite_ui_pattern_card"),
        intensity = GlassIntensity.Regular
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = suiteUiStr(isHindi, "सूट UI स्टाइल पैटर्न", "Suite UI Pattern"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryAccent
            )
            Text(
                text = suiteUiStr(isHindi, "सभी स्क्रीन और कार्ड के लिए 5 अलग थीम पैटर्न में से चुनें।", "Pick from 5 distinct themes for cards, borders & layout across all 3 apps."),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SuiteUiPattern.flagshipPatterns.chunked(2).forEach { rowPatterns ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPatterns.forEach { pattern ->
                            val selected = activePattern == pattern
                            GlassChip(
                                label = suiteUiStr(isHindi, pattern.labelHi, pattern.labelEn),
                                selected = selected,
                                leadingIcon = if (selected) Icons.Default.Check else null,
                                onClick = { onSelectPattern(pattern) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("suite_ui_pattern_chip_${pattern.wireValue}")
                            )
                        }
                        if (rowPatterns.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            Text(
                text = suiteUiStr(isHindi, activePattern.subtitleHi, activePattern.subtitleEn),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            UiPatternMiniMockup(
                pattern = activePattern,
                darkMode = colors.isDark,
                isHindi = isHindi
            )
            if (isOwner && orgId.isNotBlank()) {
                GlassButton(
                    text = suiteUiStr(isHindi, "अन्य ऐप्स पर पैटर्न सिंक करें", "Broadcast Pattern to Parent & Transport"),
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val policy = offlinePrefs.loadOwnerSuiteControlPolicy(orgId)
                            .copy(uiPattern = activePattern)
                        offlinePrefs.saveOwnerSuiteControlPolicy(orgId, policy)
                        scope.launch {
                            liveSync.saveSuitePolicy(orgId, policy, actorName).onSuccess {
                                feedback.showSuccess(
                                    suiteUiStr(isHindi, "UI पैटर्न लाइव सिंक हो गया।", "UI pattern synced across connected apps."))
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

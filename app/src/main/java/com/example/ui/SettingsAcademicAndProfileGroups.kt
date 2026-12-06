package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.SubjectEntity
import com.example.data.cloud.LocalMigrationSummary
import com.example.domain.AppModule
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AbsentAmber
import com.example.ui.theme.AbsentAmberContainer
import com.example.ui.theme.calmEnterOnce
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun SettingsGroupDetailScreen(
    group: SettingsGroupId,
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    onBack: () -> Unit,
    onExecuteAction: (SettingsJumpAction) -> Unit = {},
    onManageSchools: () -> Unit = { onExecuteAction(SettingsJumpAction.OPEN_SCHOOLS) },
    initialOpenSignaturesAndSeal: Boolean = false,
    onInitialSignaturesConsumed: () -> Unit = {},
    localMigrationSummary: LocalMigrationSummary = LocalMigrationSummary(),
    onOpenLocalMigration: () -> Unit = {},
    onSwitchOrganisation: () -> Unit = {},
    onLeaveOrganisation: () -> Unit = {},
    onDeleteOrganisationClick: () -> Unit = {},
    onOpenLegalDoc: (LegalDocType) -> Unit = {},
    onOpenSubscriptionScreen: () -> Unit = { onExecuteAction(SettingsJumpAction.OPEN_SUBSCRIPTION) },
    onOpenZipBackupExport: () -> Unit = { onExecuteAction(SettingsJumpAction.OPEN_ZIP_BACKUP_EXPORT) },
    onSignOut: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (viewModel != null) {
        when (group) {
            SettingsGroupId.SCHOOL_PROFILE -> RequireModuleDemand(viewModel, ModuleKey.SIGNATURE)
            SettingsGroupId.MEMBERS_PERMISSIONS -> RequireModuleDemand(
                viewModel,
                ModuleKey.MEMBERS_ADMIN,
                ModuleKey.DELETED_USERS
            )
            SettingsGroupId.CLASSES_SUBJECTS -> RequireModuleDemand(viewModel, ModuleKey.TIMETABLE_ADMIN)
            SettingsGroupId.ACADEMIC_YEAR,
            SettingsGroupId.EXAMS_ATTENDANCE_REPORTS -> RequireModuleDemand(viewModel, ModuleKey.CO_SCHOLASTIC_TERM)
            else -> Unit
        }
    }

    var showingSignaturesAndSeal by remember(group, initialOpenSignaturesAndSeal) {
        mutableStateOf(group == SettingsGroupId.SCHOOL_PROFILE && initialOpenSignaturesAndSeal)
    }

    if (group == SettingsGroupId.SCHOOL_PROFILE && showingSignaturesAndSeal) {
        SignaturesScreen(
            uiState = uiState,
            viewModel = viewModel,
            onBack = {
                showingSignaturesAndSeal = false
                if (initialOpenSignaturesAndSeal) {
                    onInitialSignaturesConsumed()
                    onBack()
                }
            },
            modifier = modifier
        )
        return
    }

    BackHandler(onBack = onBack)
    val hi = uiState.phase10HindiLabels
    val canEditGroup = group.canEdit(uiState)

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_group_detail_${group.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = if (hi) group.titleHi else group.titleEn,
                subtitle = if (hi) group.descriptionHi else group.descriptionEn,
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onNavigationClick = onBack,
                navigationContentDescription = if (hi) "वापस" else "Back",
                applyStatusBarInsets = false,
                actions = {
                    val badge = group.statusBadge(uiState)
                    if (!badge.isNullOrBlank()) {
                        GlassChip(
                            label = badge,
                            selected = true,
                            onClick = {}
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!canEditGroup) {
                    SettingsViewOnlyBanner(isHindi = hi)
                }

                when (group) {
                    SettingsGroupId.SCHOOL_PROFILE -> SettingsSchoolProfileGroupContent(
                        uiState = uiState,
                        onManageSchools = onManageSchools,
                        onOpenSignaturesAndSeal = {
                            showingSignaturesAndSeal = true
                        }
                    )
                    SettingsGroupId.ACADEMIC_YEAR -> SettingsAcademicYearGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExecuteAction = onExecuteAction
                    )
                    SettingsGroupId.CLASSES_SUBJECTS -> SettingsClassesSubjectsGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExecuteAction = onExecuteAction
                    )
                    SettingsGroupId.MEMBERS_PERMISSIONS -> SettingsMembersPermissionsGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExecuteAction = onExecuteAction
                    )
                    SettingsGroupId.FEES_MONEY_TRANSPORT -> SettingsFeesMoneyTransportGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExecuteAction = onExecuteAction
                    )
                    SettingsGroupId.EXAMS_ATTENDANCE_REPORTS -> SettingsExamsAttendanceReportsGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onExecuteAction = onExecuteAction
                    )
                    SettingsGroupId.APPEARANCE_LANGUAGE -> SettingsAppearanceLanguageGroupContent(
                        uiState = uiState,
                        viewModel = viewModel
                    )
                    SettingsGroupId.DATA_BACKUP_ACCOUNT -> SettingsDataBackupAccountGroupContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        localMigrationSummary = localMigrationSummary,
                        onOpenLocalMigration = onOpenLocalMigration,
                        onSwitchOrganisation = onSwitchOrganisation,
                        onLeaveOrganisation = onLeaveOrganisation,
                        onDeleteOrganisationClick = onDeleteOrganisationClick,
                        onOpenLegalDoc = onOpenLegalDoc,
                        onOpenSubscriptionScreen = onOpenSubscriptionScreen,
                        onOpenZipBackupExport = onOpenZipBackupExport,
                        onSignOut = onSignOut,
                        onDeleteAccountClick = onDeleteAccountClick
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
internal fun SettingsViewOnlyBanner(isHindi: Boolean) {
    Surface(
        color = AbsentAmberContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AbsentAmber.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_view_only_banner")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = AbsentAmber,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (isHindi) {
                    "केवल देखने की अनुमति (View-only): आप इन सेटिंग्स को देख सकते हैं। बदलाव करने के लिए स्कूल स्वामी (Owner) अनुमति आवश्यक है।"
                } else {
                    "View-only access: You can inspect these settings, but only the Owner or authorized staff with Edit access can modify them."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF4E2D00)
            )
        }
    }
}

@Composable
internal fun ScatteredConfigLinkList(
    entries: List<SettingsEntryMeta>,
    uiState: SchoolUiState,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        entries.forEachIndexed { idx, entry ->
            val canEditEntry = entry.canEdit(uiState)
            GlassListItem(
                headline = if (hi) entry.titleHi else entry.titleEn,
                supportingText = if (hi) entry.helperHi else entry.helperEn,
                overlineText = if (!canEditEntry) {
                    if (hi) "केवल देखें (View only)" else "View only"
                } else null,
                onClick = { onExecuteAction(entry.action) },
                leadingContent = {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                trailingContent = {
                    GlassChip(
                        label = if (canEditEntry) {
                            if (hi) "खोलें" else "Open"
                        } else {
                            if (hi) "देखें" else "View"
                        },
                        selected = canEditEntry,
                        onClick = { onExecuteAction(entry.action) }
                    )
                },
                modifier = Modifier
                    .calmEnterOnce(index = idx)
                    .testTag(entry.testTag)
            )
        }
    }
}

// =============================================================================
// GROUP 1: SCHOOL PROFILE
// =============================================================================

@Composable
internal fun SettingsSchoolProfileGroupContent(
    uiState: SchoolUiState,
    onManageSchools: () -> Unit,
    onOpenSignaturesAndSeal: () -> Unit = {}
) {
    val hi = uiState.phase10HindiLabels
    val canEditSettings = uiState.canEdit(AppModule.SETTINGS)
    val activeSchool = uiState.activeSchool
    val activeSchoolSignaturesCount = remember(uiState.schoolSignatures, uiState.activeSchoolDocId) {
        uiState.schoolSignatures.count { it.schoolId == uiState.activeSchoolDocId && it.active }
    }

    SectionHeader(
        title = if (hi) "स्कूल, लोगो, पता व संपर्क विवरण" else "Schools, Logos, Address & Contact Info",
        subtitle = if (hi) {
            "रिपोर्ट कार्ड, शुल्क रसीद और प्रमाणपत्रों पर छपने वाला स्कूल विवरण।"
        } else {
            "School details printed on report cards, fee receipts, and certificates."
        }
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_active_school_summary_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SchoolLogoAvatar(school = activeSchool, size = 50.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hi) "स्कूल, लोगो व शाखाएँ" else "Schools, Logos & Classes",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Active: ${activeSchool.name}  •  ${uiState.activeSchools.size} active / ${uiState.schools.size} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = if (hi) {
                    "प्रत्येक स्कूल शाखा के लिए अपना नाम, पता, मोबाइल, ईमेल, लोगो (<200 KB) और कस्टम कक्षाएँ जोड़ें या बदलें।"
                } else {
                    "Add any number of schools with their own name, address, mobile, email, logo (<200 KB), and custom classes (such as 9th or 10th)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            uiState.schools.forEach { school ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${school.name}${if (school.id == activeSchool.id) " (Active)" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val meta = listOfNotNull(
                            school.address.takeIf { it.isNotBlank() },
                            school.mobile.takeIf { it.isNotBlank() },
                            school.email.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (canEditSettings) {
                GlassButton(
                    text = if (hi) "स्कूल, लोगो व कक्षाएँ प्रबंधित करें" else "Manage Schools & Classes",
                    onClick = onManageSchools,
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Apartment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_manage_schools_button")
                )
            }
        }
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_signatures_and_seal_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = if (hi) "हस्ताक्षर और स्कूल मुहर" else "Signatures & Seal",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (hi) {
                            "${activeSchool.name} • $activeSchoolSignaturesCount सक्रिय हस्ताक्षर/मुहर"
                        } else {
                            "${activeSchool.name} • $activeSchoolSignaturesCount active signature(s)/seal"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GlassChip(
                    label = "$activeSchoolSignaturesCount active",
                    selected = activeSchoolSignaturesCount > 0,
                    onClick = onOpenSignaturesAndSeal
                )
            }
            Text(
                text = if (hi) {
                    "प्रधानाचार्य, निदेशक, परीक्षा प्रभारी, शुल्क लिपिक, कक्षा शिक्षक के हस्ताक्षर और स्कूल की गोल मुहर एक बार अपलोड करें (या उंगली से बनाएं) और शुल्क रसीद, रिपोर्ट कार्ड, टीसी/प्रमाणपत्र, प्रवेश पत्र, आईडी कार्ड, वेतन पर्ची व प्रवेश फॉर्म पर स्वतः छापें।"
                } else {
                    "Upload Principal, Director/Owner, Exam In-Charge, Fee Clerk, Class Teacher signatures and the round School Seal once (with auto background removal or finger draw) and print them automatically on Fee Receipts, Report Cards, Certificates (including TC), Admit Cards, ID Cards, Salary Slips, and Admission Forms."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GlassButton(
                text = if (hi) "हस्ताक्षर और स्कूल मुहर (Signatures & Seal)" else "Signatures & Seal",
                onClick = onOpenSignaturesAndSeal,
                variant = GlassButtonVariant.Primary,
                leadingIcon = Icons.Default.Edit,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_signatures_seal_button")
            )
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val offlinePrefs = remember(context) { com.example.data.cloud.OfflinePrefsStore(context) }
    val schoolKey = uiState.activeSchoolDocId.ifBlank { activeSchool.id.toString() }
    SettingsIdCardConfigurationCard(
        schoolKey = schoolKey,
        session = uiState.filter.session,
        offlinePrefs = offlinePrefs,
        isOwner = uiState.isOwner,
        isHindi = hi
    )
}

// =============================================================================
// GROUP 2: ACADEMIC YEAR
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAcademicYearGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val canEditSettings = uiState.canEdit(AppModule.SETTINGS)
    val settings = uiState.settings
    var showAddSessionDialog by remember { mutableStateOf(false) }

    SectionHeader(
        title = if (hi) "सक्रिय शैक्षणिक सत्र" else "Active Academic Session",
        subtitle = if (hi) {
            "सक्रिय सत्र बदलने पर छात्र रजिस्टर, शुल्क, उपस्थिति और अंक उसी सत्र के दिखेंगे।"
        } else {
            "Switching the active session updates student lists, fees, attendance, and marks across the app."
        }
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_academic_sessions_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val fontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                val titleCol: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod) {
                        AdaptiveTitleText(
                            text = if (hi) "शैक्षणिक सत्र (Academic Sessions)" else "Academic Sessions",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (hi) {
                                "वर्तमान सत्र चुनें (${uiState.filter.session}) या नया सत्र जोड़ें।"
                            } else {
                                "Select the active session (currently ${uiState.filter.session}) or add a new academic year."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isTight || !canEditSettings) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleCol(Modifier.fillMaxWidth())
                        if (canEditSettings) {
                            GlassButton(
                                text = if (hi) "नया सत्र" else "New Session",
                                onClick = { showAddSessionDialog = true },
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier.testTag("settings_add_session_button")
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleCol(Modifier.weight(1f))
                        GlassButton(
                            text = if (hi) "नया सत्र" else "New Session",
                            onClick = { showAddSessionDialog = true },
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Default.Add,
                            modifier = Modifier.testTag("settings_add_session_button")
                        )
                    }
                }
            }

            CompactDropdownSelector(
                label = if (hi) "सक्रिय सत्र" else "Active Session",
                selectedValue = uiState.filter.session,
                options = settings.sessionsList(),
                onSelect = { sess ->
                    if (canEditSettings) {
                        viewModel?.selectSession(sess)
                        viewModel?.updateSettings(settings.copy(currentSession = sess), "Active session: $sess")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                settings.sessionsList().forEach { session ->
                    val isCurrent = session == uiState.filter.session
                    GlassChip(
                        label = session,
                        selected = isCurrent,
                        enabled = canEditSettings,
                        leadingIcon = if (isCurrent) Icons.Default.Check else null,
                        onClick = {
                            if (canEditSettings) {
                                viewModel?.selectSession(session)
                                viewModel?.updateSettings(settings.copy(currentSession = session), "Active session: $session")
                            }
                        },
                        modifier = Modifier.testTag("session_chip_$session")
                    )
                }
            }
        }
    }

    val linkedEntries = remember(uiState) {
        SettingsCatalog.entriesForGroup(SettingsGroupId.ACADEMIC_YEAR, uiState)
            .filter { it.action != SettingsJumpAction.OPEN_GROUP_PAGE }
    }
    if (linkedEntries.isNotEmpty()) {
        SectionHeader(
            title = if (hi) "कैलेंडर, कार्य दिवस व नया सत्र प्रमोशन" else "Calendar, Term Working Days & Promotion Wizard",
            subtitle = if (hi) {
                "संबंधित मॉड्यूल की सेटिंग्स सीधे खोलने के लिए किसी कार्ड पर टैप करें।"
            } else {
                "Tap any entry below to open the corresponding academic year setup screen."
            }
        )
        ScatteredConfigLinkList(
            entries = linkedEntries,
            uiState = uiState,
            onExecuteAction = onExecuteAction
        )
    }

    if (showAddSessionDialog) {
        SingleInputDialog(
            title = "Add Academic Session",
            label = "Session (e.g. 2027-2028)",
            initialValue = "",
            confirmLabel = "Add",
            onConfirm = {
                viewModel?.addSession(it)
                showAddSessionDialog = false
            },
            onDismiss = { showAddSessionDialog = false }
        )
    }
}

// =============================================================================
// GROUP 3: CLASSES & SUBJECTS
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsClassesSubjectsGroupContent(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onExecuteAction: (SettingsJumpAction) -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val canEditSettings = uiState.canEdit(AppModule.SETTINGS)
    val isAdmin = uiState.isAdmin
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val schoolRec = uiState.schoolRecordsByDocId[activeSchoolDocId]
    val aliasSet = uiState.aliasSetForSchool(activeSchoolDocId)
    val schoolGroups = uiState.activeSchoolGroups
    val propagationState by (viewModel?.propagationState ?: remember { MutableStateFlow(PropagationProgressState()) })
        .collectAsStateWithLifecycle()

    var selectedGroupId by remember(activeSchool.id, schoolGroups) {
        mutableLongStateOf(schoolGroups.firstOrNull()?.id ?: 0L)
    }
    val selectedGroup = schoolGroups.firstOrNull { it.id == selectedGroupId } ?: schoolGroups.firstOrNull()
    val groupSubjects = selectedGroup?.let { uiState.subjectsForGroupId(it.id) }.orEmpty()

    var showAddGroupDialog by remember { mutableStateOf(false) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var renamingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var deletingSubject by remember { mutableStateOf<SubjectEntity?>(null) }
    var activePropagationAlias by remember { mutableStateOf<RenameAliasRecord?>(null) }

    val linkedEntries = remember(uiState) {
        SettingsCatalog.entriesForGroup(SettingsGroupId.CLASSES_SUBJECTS, uiState)
            .filter { it.action != SettingsJumpAction.OPEN_GROUP_PAGE }
    }
    if (linkedEntries.isNotEmpty()) {
        SectionHeader(
            title = if (hi) "कक्षा क्रम, विषय नियम, असाइनमेंट व पीरियड समय" else "Class Order, Subject Rules, Assignments & Periods",
            subtitle = if (hi) {
                "समय-सारिणी और प्रमोशन के लिए कक्षा व विषय नियम सीधे खोलें।"
            } else {
                "Open class promotion order, weekly subject rules, teacher assignments, and bell timings."
            }
        )
        ScatteredConfigLinkList(
            entries = linkedEntries,
            uiState = uiState,
            onExecuteAction = onExecuteAction
        )
    }

    SectionHeader(
        title = if (hi) "कक्षा समूह के अनुसार विषय" else "Subjects by Class Group",
        subtitle = if (hi) {
            "अंक प्रविष्टि और रिपोर्ट कार्ड के लिए प्रत्येक कक्षा समूह के विषय प्रबंधित करें।"
        } else {
            "Configure the subjects shown in Marks Entry and printed on Report Cards for each class group."
        }
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_subjects_by_class_group_card"),
        intensity = GlassIntensity.Subtle
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val subjectsFontScale = LocalDensity.current.fontScale
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, subjectsFontScale)
                val titleCol: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod) {
                        AdaptiveTitleText(
                            text = "Subjects (${activeSchool.name})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (hi) {
                                "समूह जोड़ें या विषयों के नाम व क्रम बदलें"
                            } else {
                                "Add groups or edit, rename & reorder subjects"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val actionButtons: @Composable () -> Unit = {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassButton(
                            text = "Group",
                            onClick = { showAddGroupDialog = true },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Add,
                            modifier = Modifier.testTag("settings_add_class_group_button")
                        )
                        if (selectedGroup != null && selectedGroup.templateKey.isNotEmpty()) {
                            GlassButton(
                                text = "Defaults",
                                onClick = { viewModel?.resetGroupSubjects(selectedGroup) },
                                variant = GlassButtonVariant.Text,
                                leadingIcon = Icons.Default.Refresh,
                                modifier = Modifier.testTag("settings_reset_subjects_button")
                            )
                        }
                    }
                }
                if (isTight || !canEditSettings) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleCol(Modifier.fillMaxWidth())
                        if (canEditSettings) actionButtons()
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleCol(Modifier.weight(1f))
                        actionButtons()
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                schoolGroups.forEach { grp ->
                    GlassChip(
                        label = grp.shortLabel,
                        selected = selectedGroup?.id == grp.id,
                        onClick = { selectedGroupId = grp.id },
                        modifier = Modifier.testTag("subject_group_chip_${grp.id}")
                    )
                }
            }

            if (groupSubjects.isEmpty()) {
                Text(
                    text = if (hi) "इस समूह में अभी कोई विषय नहीं है।" else "No subjects configured in this group yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                groupSubjects.forEachIndexed { idx, subject ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${idx + 1}.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(24.dp)
                        )
                        Text(
                            text = subject.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                selectedGroup?.let { viewModel?.moveSubject(it.id, subject.id, moveUp = true) }
                            },
                            enabled = canEditSettings && idx > 0
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                selectedGroup?.let { viewModel?.moveSubject(it.id, subject.id, moveUp = false) }
                            },
                            enabled = canEditSettings && idx < groupSubjects.lastIndex
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { renamingSubject = subject },
                            enabled = canEditSettings && isAdmin
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename subject", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { deletingSubject = subject },
                            enabled = canEditSettings && isAdmin
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "Delete subject",
                                tint = if (isAdmin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < groupSubjects.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            if (selectedGroup != null && canEditSettings) {
                GlassButton(
                    text = "Add Subject to ${selectedGroup.shortLabel}",
                    onClick = { showAddSubjectDialog = true },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Add,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_add_subject_button")
                )
            }
            if (isAdmin && schoolRec?.renameAliases?.isNotEmpty() == true) {
                HorizontalDivider()
                Text(
                    text = "Saved Class / Section / Subject Aliases (${schoolRec.renameAliases.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                schoolRec.renameAliases.takeLast(5).reversed().forEach { al ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${al.targetType.label}: ${al.oldName} → ${al.newName}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        GlassButton(
                            text = "Sync Session",
                            onClick = {
                                viewModel?.clearPropagationState()
                                activePropagationAlias = al
                            },
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
            }
        }
    }

    if (showAddGroupDialog) {
        AddClassGroupDialog(
            schoolName = activeSchool.name,
            onSave = { name, shortLabel, subs, onResult ->
                viewModel?.addClassGroup(activeSchool.id, name, shortLabel, subs, onResult)
            },
            onDismiss = { showAddGroupDialog = false }
        )
    }

    if (showAddSubjectDialog && selectedGroup != null) {
        SingleInputDialog(
            title = "Add Subject",
            label = "Subject Name",
            initialValue = "",
            confirmLabel = "Add",
            onConfirm = {
                viewModel?.addSubject(activeSchool.id, selectedGroup.id, it)
                showAddSubjectDialog = false
            },
            onDismiss = { showAddSubjectDialog = false }
        )
    }

    renamingSubject?.let { sub ->
        SafeRenameAliasDialog(
            title = "Rename Subject Safely",
            entityLabel = "Subject",
            oldName = sub.name,
            targetType = RenameTargetType.SUBJECT,
            existingCurrentNames = groupSubjects.map { it.name },
            aliasSet = aliasSet,
            uppercaseResult = true,
            isAdmin = isAdmin,
            onConfirmRename = { newName ->
                viewModel?.renameSubjectWithAlias(sub, newName) { ok, _, savedAlias ->
                    if (ok) {
                        renamingSubject = null
                        if (savedAlias != null) {
                            viewModel.clearPropagationState()
                            activePropagationAlias = savedAlias
                        }
                    }
                }
            },
            onDismiss = { renamingSubject = null }
        )
    }

    deletingSubject?.let { sub ->
        val summary = remember(sub, uiState.allMarks, uiState.subjectRules, uiState.classAssignments, uiState.timetableCells) {
            viewModel?.previewSubjectDeletion(sub)
        }
        if (summary != null) {
            EntitySafeDeleteDialog(
                summary = summary,
                isAdmin = isAdmin,
                onConfirmHardDelete = {
                    viewModel?.confirmDeleteSubject(sub)
                    deletingSubject = null
                },
                onDismiss = { deletingSubject = null }
            )
        }
    }

    activePropagationAlias?.let { alias ->
        val vm = viewModel
        if (vm != null) {
            val plan = remember(
                alias,
                uiState.allStudents,
                uiState.allMarks,
                uiState.feeStructures,
                uiState.classAssignments,
                uiState.subjectRules,
                uiState.timetableCells,
                uiState.substitutions,
                uiState.studentAttendanceSheets,
                uiState.examSchedules,
                uiState.allTeacherScopes,
                uiState.filter.session
            ) {
                vm.buildCurrentSessionPropagationPlan(alias)
            }
            PropagationOfferAndRunDialog(
                alias = alias,
                plan = plan,
                propagationState = propagationState,
                isAdmin = isAdmin,
                onExportBackupUri = { uri -> vm.exportBackupToUri(uri, allSchools = true) },
                onStartPropagation = { vm.runCurrentSessionPropagation(plan) },
                onDismiss = {
                    vm.clearPropagationState()
                    activePropagationAlias = null
                }
            )
        }
    }
}

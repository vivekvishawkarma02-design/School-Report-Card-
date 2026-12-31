package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.R
import com.example.data.LegacyBackupPayload
import com.example.data.LegacyImportTarget
import com.example.data.SchoolEntity
import com.example.data.cloud.LocalMigrationSummary
import com.example.domain.LegalConfig
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.design.ListItemRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassListItem
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.ui.theme.AppearancePrefsStore
import com.example.ui.theme.LocalAppearanceController
import com.example.ui.theme.calmEnterOnce
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    focusBackupSection: Boolean = false,
    onBackupFocusConsumed: () -> Unit = {},
    onOpenGroup: ((SettingsGroupId) -> Unit)? = null,
    onExecuteJumpAction: ((SettingsJumpAction) -> Unit)? = null,
    onManageSchools: () -> Unit = {},
    localMigrationSummary: LocalMigrationSummary = LocalMigrationSummary(),
    onOpenLocalMigration: () -> Unit = {},
    onSwitchOrganisation: () -> Unit = {},
    onLeaveOrganisation: () -> Unit = {},
    onDeleteOrganisationClick: () -> Unit = {},
    onOpenLegalDoc: (LegalDocType) -> Unit = {},
    onOpenSubscriptionScreen: () -> Unit = {},
    onOpenZipBackupExport: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hi = uiState.phase10HindiLabels
    var searchQuery by remember { mutableStateOf("") }
    var internalSelectedGroup by remember { mutableStateOf<SettingsGroupId?>(null) }

    val handleOpenGroup: (SettingsGroupId) -> Unit = { group ->
        if (onOpenGroup != null) {
            onOpenGroup(group)
        } else {
            internalSelectedGroup = group
        }
    }

    val handleJumpAction: (SettingsJumpAction) -> Unit = { action ->
        when {
            onExecuteJumpAction != null -> onExecuteJumpAction(action)
            action == SettingsJumpAction.OPEN_SCHOOLS -> onManageSchools()
            action == SettingsJumpAction.OPEN_SUBSCRIPTION -> onOpenSubscriptionScreen()
            action == SettingsJumpAction.OPEN_ZIP_BACKUP_EXPORT -> onOpenZipBackupExport()
            else -> {}
        }
    }

    LaunchedEffect(focusBackupSection) {
        if (focusBackupSection) {
            handleOpenGroup(SettingsGroupId.DATA_BACKUP_ACCOUNT)
            onBackupFocusConsumed()
        }
    }

    // Fallback inline rendering when SettingsScreen is hosted standalone in unit tests without NavHost
    val activeInlineGroup = internalSelectedGroup
    if (activeInlineGroup != null && onOpenGroup == null) {
        SettingsGroupDetailScreen(
            group = activeInlineGroup,
            uiState = uiState,
            viewModel = viewModel,
            onBack = { internalSelectedGroup = null },
            onExecuteAction = handleJumpAction,
            onManageSchools = onManageSchools,
            localMigrationSummary = localMigrationSummary,
            onOpenLocalMigration = onOpenLocalMigration,
            onSwitchOrganisation = onSwitchOrganisation,
            onLeaveOrganisation = onLeaveOrganisation,
            onDeleteOrganisationClick = onDeleteOrganisationClick,
            onOpenLegalDoc = onOpenLegalDoc,
            onOpenSubscriptionScreen = onOpenSubscriptionScreen,
            onOpenZipBackupExport = onOpenZipBackupExport,
            onSignOut = onSignOut,
            onDeleteAccountClick = onDeleteAccountClick,
            modifier = modifier
        )
        return
    }

    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val visibleGroups = remember(uiState) {
        SettingsCatalog.visibleGroups(uiState)
    }
    val matchingEntries = remember(searchQuery, uiState) {
        SettingsCatalog.searchEntries(searchQuery, uiState)
    }

    GlassBackdropCanvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_home_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = suiteUiStr(hi, "सेटिंग्स व खाता", "Settings & Account"),
                subtitle = suiteUiFmt(hi, "{0} • {1}", "{0} • Session {1}", uiState.activeSchool.name, uiState.filter.session),
                navigationIcon = if (onBack != null) Icons.AutoMirrored.Filled.ArrowBack else null,
                onNavigationClick = onBack,
                navigationContentDescription = suiteUiStr(hi, "वापस", "Back"),
                applyStatusBarInsets = false,
                actions = {
                    SyncStatusChip(syncUiState = com.example.domain.SyncUiState(status = uiState.syncStatus), isHindi = hi)
                }
            )

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = com.example.ui.designsystem.AdaptiveLayoutRules.TABLET_CONTENT_MAX_WIDTH)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 16.dp,
                            top = 12.dp,
                            end = 16.dp,
                            bottom = scrollBottomPadding
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = suiteUiStr(hi, "सेटिंग खोजें", "Search settings"),
                    placeholder = suiteUiStr(hi, "जैसे: शुल्क, वेतन, कैलेंडर, विषय, बैकअप, थीम...", "e.g. Fee structure, Salary, Calendar, Subjects, Backup, Theme..."),
                    singleLine = true,
                    leadingIcon = Icons.Default.Search,
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("settings_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = suiteUiStr(hi, "साफ़ करें", "Clear search"))
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_search_input")
                )

                if (searchQuery.isNotBlank()) {
                    SectionHeader(
                        title = suiteUiFmt(hi, "खोज परिणाम ({0})", "Search Results ({0})", matchingEntries.size),
                        subtitle = suiteUiStr(hi, "सीधे उस सेटिंग या मॉड्यूल स्क्रीन पर जाने के लिए टैप करें।", "Tap any result to jump straight to that setting or config screen.")
                    )

                    if (matchingEntries.isEmpty()) {
                        EmptyState(
                            title = suiteUiStr(hi, "कोई सेटिंग नहीं मिली", "No matching settings"),
                            message = suiteUiFmt(hi, "'{0}' के लिए कोई अनुमति प्राप्त सेटिंग नहीं मिली।", "No accessible setting matched '{0}'.", searchQuery),
                            icon = Icons.Default.Search,
                            modifier = Modifier.testTag("settings_search_empty_state")
                        )
                    } else {
                        matchingEntries.forEach { entry ->
                            val canEditEntry = entry.canEdit(uiState)
                            val groupTitle = suiteUiStr(hi, entry.group.titleHi, entry.group.titleEn)
                            val overline = if (!canEditEntry) {
                                suiteUiFmt(hi, "{0} • केवल देखें", "{0} • View only", groupTitle)
                            } else {
                                groupTitle
                            }
                            GlassListItem(
                                headline = suiteUiStr(hi, entry.titleHi, entry.titleEn),
                                supportingText = suiteUiStr(hi, entry.helperHi, entry.helperEn),
                                overlineText = overline,
                                onClick = {
                                    if (entry.action == SettingsJumpAction.OPEN_GROUP_PAGE) {
                                        handleOpenGroup(entry.group)
                                    } else {
                                        handleJumpAction(entry.action)
                                    }
                                },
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
                                            suiteUiStr(hi, "खोलें", "Open")
                                        } else {
                                            suiteUiStr(hi, "देखें", "View")
                                        },
                                        selected = canEditEntry,
                                        onClick = {
                                            if (entry.action == SettingsJumpAction.OPEN_GROUP_PAGE) {
                                                handleOpenGroup(entry.group)
                                            } else {
                                                handleJumpAction(entry.action)
                                            }
                                        }
                                    )
                                },
                                modifier = Modifier.testTag("search_result_${entry.id}")
                            )
                        }
                    }
                } else {
                    val settingsContext = LocalContext.current
                    val appearanceController = LocalAppearanceController.current
                        ?: remember(settingsContext) { AppearancePrefsStore(settingsContext.applicationContext) }
                    val appearanceSettings by appearanceController.settings.collectAsStateWithLifecycle()
                    val depthPrefs = remember(settingsContext) {
                        com.example.data.cloud.AcademicDepthPrefsStore(settingsContext)
                    }
                    val activeLangCode by com.example.domain.RegionalLanguageRegistry.activeLanguageCode.collectAsStateWithLifecycle()
                    val activeLangOption = remember(activeLangCode) {
                        com.example.domain.RegionalLanguageRegistry.optionFor(activeLangCode)
                    }
                    val regFlags by com.example.data.cloud.RegionalLanguageFlags.state.collectAsStateWithLifecycle()

                    SectionHeader(
                        title = suiteUiStr(hi, "भाषा व अनुभव", "Language & Feedback"),
                        subtitle = suiteUiStr(hi, "ऐप भाषा यहीं से या सभी 13 भारतीय भाषाओं में बदलें; बदलाव तुरंत लागू होता है।", "Switch between English (default), Hindi, or 11 Indian regional languages anytime.")
                    )

                    GlassCard(
                        onClick = { handleOpenGroup(SettingsGroupId.APPEARANCE_LANGUAGE) },
                        intensity = com.example.ui.designsystem.GlassIntensity.Subtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_home_language_row")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Translate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = suiteUiStr(hi, "ऐप भाषा", "App Language"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (activeLangOption.code != "en" && activeLangOption.code != "hi") {
                                        "${activeLangOption.nativeLabel} (${activeLangOption.englishName})"
                                    } else suiteUiStr(hi, "वर्तमान: हिंदी", "Current: English"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = "EN",
                                selected = !hi && activeLangCode == "en",
                                leadingIcon = if (!hi && activeLangCode == "en") Icons.Default.Check else null,
                                onClick = {
                                    depthPrefs.setSelectedLanguageCode("en")
                                    com.example.domain.RegionalLanguageRegistry.setActiveLanguageCode("en")
                                    if (hi) viewModel?.toggleHindiLabels()
                                },
                                modifier = Modifier.testTag("settings_home_language_chip_en")
                            )
                            GlassChip(
                                label = "हिंदी",
                                selected = hi || activeLangCode == "hi",
                                leadingIcon = if (hi || activeLangCode == "hi") Icons.Default.Check else null,
                                onClick = {
                                    depthPrefs.setSelectedLanguageCode("hi")
                                    com.example.domain.RegionalLanguageRegistry.setActiveLanguageCode("hi")
                                    if (!hi) viewModel?.toggleHindiLabels()
                                },
                                modifier = Modifier.testTag("settings_home_language_chip_hi")
                            )
                        }
                    }

                    ListItemRow(
                        headline = suiteUiStr(hi, "वाइब्रेशन फ़ीडबैक", "Vibration feedback"),
                        supportingText = suiteUiStr(hi, "सहेजने या त्रुटि पर हल्का हैप्टिक स्पर्श।", "Light tactile feedback on save confirmation and errors."),
                        leadingIcon = Icons.Default.Vibration,
                        isHindi = hi,
                        trailingContent = {
                            Switch(
                                checked = appearanceSettings.vibrationFeedback,
                                onCheckedChange = { enabled ->
                                    appearanceController.setVibrationFeedback(enabled)
                                },
                                modifier = Modifier.testTag("settings_vibration_feedback_switch")
                            )
                        },
                        onClick = {
                            appearanceController.setVibrationFeedback(!appearanceSettings.vibrationFeedback)
                        },
                        modifier = Modifier.testTag("settings_vibration_feedback_row")
                    )

                    SectionHeader(
                        title = suiteUiFmt(hi, "सेटिंग समूह ({0})", "Settings Groups ({0})", visibleGroups.size),
                        subtitle = suiteUiStr(hi, "स्कूल, सत्र, विषय, शुल्क, परीक्षा, थीम, सुरक्षा, सहायता और बैकअप की सभी सेटिंग्स।", "All school, session, class, fee, exam, appearance, security, help, and account settings in clear groups.")
                    )

                    visibleGroups.forEachIndexed { index, group ->
                        val canEditGroup = group.canEdit(uiState)
                        val badge = group.statusBadge(uiState)
                        val overline = if (!canEditGroup) {
                            suiteUiStr(hi, "केवल देखें", "View only")
                        } else null

                        GlassListItem(
                            headline = suiteUiStr(hi, group.titleHi, group.titleEn),
                            supportingText = suiteUiStr(hi, group.descriptionHi, group.descriptionEn),
                            overlineText = overline,
                            badgeText = badge,
                            onClick = { handleOpenGroup(group) },
                            leadingContent = {
                                Icon(
                                    imageVector = group.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            modifier = Modifier
                                .calmEnterOnce(index)
                                .testTag(group.testTag)
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
internal fun LegacyBackupMigrationDialog(
    payload: LegacyBackupPayload,
    existingSchools: List<SchoolEntity>,
    onConfirm: (LegacyImportTarget) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val suggested = payload.suggestedSchools.firstOrNull()
    var createNewSchool by remember { mutableStateOf(true) }
    var newSchoolName by remember { mutableStateOf(suggested?.suggestedName ?: p10Label(isHindi, "आयातित स्कूल", "Imported School")) }
    var newSchoolAddress by remember { mutableStateOf(suggested?.address ?: "") }
    var newSchoolMobile by remember { mutableStateOf(suggested?.mobile ?: "") }
    var newSchoolEmail by remember { mutableStateOf(suggested?.email ?: "") }
    var selectedExistingSchoolId by remember {
        mutableLongStateOf(existingSchools.firstOrNull()?.id ?: 0L)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "पुराना बैकअप प्रारूप आयात करें", "Import Older Backup Format"),
        confirmLabel = p10Label(isHindi, "सभी डेटा आयात करें", "Import All Data"),
        onConfirm = {
            val target = if (createNewSchool) {
                LegacyImportTarget.CreateNewSchool(
                    name = newSchoolName.trim(),
                    address = newSchoolAddress.trim(),
                    mobile = newSchoolMobile.trim(),
                    email = newSchoolEmail.trim(),
                    logoBase64 = payload.suggestedSchools.firstOrNull {
                        it.suggestedName == newSchoolName.trim()
                    }?.logoBase64 ?: suggested?.logoBase64.orEmpty()
                )
            } else {
                LegacyImportTarget.ExistingSchool(selectedExistingSchoolId)
            }
            onConfirm(target)
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmEnabled = !createNewSchool || newSchoolName.isNotBlank(),
        confirmTestTag = "confirm_legacy_backup_import_button"
    ) {
        Text(
            text = p10Fmt(isHindi, "यह बैकअप मल्टी-स्कूल समर्थन से पहले का है ({0} छात्र, {1} अंक, {2} उपस्थिति रिकॉर्ड)। चुनें कि ये छात्र किस स्कूल के हैं:", "This backup was created before multi-school support ({0} student(s), {1} marks, {2} attendance records). Choose which school these students belong to:", payload.students.size, payload.marks.size, payload.termInfos.size),
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colors.textSecondary
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { createNewSchool = true },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = createNewSchool, onClick = { createNewSchool = true })
            Text(
                p10Label(isHindi, "बैकअप से नया स्कूल बनाएँ", "Create a new school from backup"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colors.textPrimary
            )
        }

        if (createNewSchool) {
            if (payload.suggestedSchools.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    payload.suggestedSchools.forEach { preset ->
                        GlassChip(
                            label = preset.suggestedName,
                            selected = newSchoolName == preset.suggestedName,
                            onClick = {
                                newSchoolName = preset.suggestedName
                                newSchoolAddress = preset.address
                                newSchoolMobile = preset.mobile
                                newSchoolEmail = preset.email
                            }
                        )
                    }
                }
            }
            GlassTextField(
                value = newSchoolName,
                onValueChange = { newSchoolName = it },
                label = p10Label(isHindi, "नए स्कूल का नाम*", "New School Name*"),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("legacy_school_name_input")
            )
            GlassTextField(
                value = newSchoolAddress,
                onValueChange = { newSchoolAddress = it },
                label = p10Label(isHindi, "पता", "Address"),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (existingSchools.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { createNewSchool = false },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = !createNewSchool, onClick = { createNewSchool = false })
                Text(
                    p10Label(isHindi, "मौजूदा स्कूल से जोड़ें", "Attach to an existing school"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = AppTheme.colors.textPrimary
                )
            }

            if (!createNewSchool) {
                val currentName = existingSchools.firstOrNull { it.id == selectedExistingSchoolId }?.name
                    ?: existingSchools.first().name
                CompactDropdownSelector(
                    label = p10Label(isHindi, "लक्ष्य स्कूल", "Target School"),
                    selectedValue = currentName,
                    options = existingSchools.map { it.name },
                    onSelect = { chosen ->
                        existingSchools.firstOrNull { it.name == chosen }?.let {
                            selectedExistingSchoolId = it.id
                        }
                    }
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsAboutAndLegalCard(
    versionName: String = "",
    versionCode: Int = 0,
    onOpenLegalDoc: (LegalDocType) -> Unit,
    modifier: Modifier = Modifier,
    isHindi: Boolean = false,
    onOpenParentLinkCheck: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val uriHandler = LocalUriHandler.current

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_about_card")
    ) {
        AdaptiveTitleText(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_about_app_name")
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable {
                    runCatching {
                        uriHandler.openUri("mailto:${LegalConfig.CONTACT_EMAIL_PLACEHOLDER}")
                    }
                }
                .testTag("settings_about_contact_email_link"),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = LegalConfig.CONTACT_EMAIL_PLACEHOLDER,
                style = MaterialTheme.typography.bodySmall.copy(
                    textDecoration = TextDecoration.Underline
                ),
                color = colors.primaryAccent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (onOpenParentLinkCheck != null) {
                GlassListItem(
                    headline = suiteUiStr(isHindi, "अभिभावक-लिंक जाँच", "Parent link check"),
                    supportingText = suiteUiStr(isHindi, "7-चरण अभिभावक-लिंक और डेटा सत्यापन जाँच", "7-step parent-link rules & payload self-test"),
                    leadingIcon = Icons.Default.FactCheck,
                    trailingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    },
                    onClick = onOpenParentLinkCheck,
                    modifier = Modifier.testTag("settings_about_parent_link_check_button")
                )
            }
            GlassListItem(
                headline = suiteUiStr(isHindi, "गोपनीयता नीति", "Privacy Policy"),
                leadingIcon = Icons.Default.PrivacyTip,
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                onClick = { onOpenLegalDoc(LegalDocType.PRIVACY_POLICY) },
                modifier = Modifier.testTag("settings_about_privacy_button")
            )
            GlassListItem(
                headline = suiteUiStr(isHindi, "सहायता व समर्थन", "Support & Help"),
                leadingIcon = Icons.Default.HelpOutline,
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                onClick = { onOpenLegalDoc(LegalDocType.SUPPORT) },
                modifier = Modifier.testTag("settings_about_support_button")
            )
            GlassListItem(
                headline = suiteUiStr(isHindi, "सेवा की शर्तें", "Terms of Service"),
                leadingIcon = Icons.Default.Gavel,
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                onClick = { onOpenLegalDoc(LegalDocType.TERMS_OF_SERVICE) },
                modifier = Modifier.testTag("settings_about_terms_button")
            )
            GlassListItem(
                headline = suiteUiStr(isHindi, "खाता हटाने की जानकारी", "Delete Account Info"),
                leadingIcon = Icons.Default.DeleteOutline,
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary
                    )
                },
                onClick = { onOpenLegalDoc(LegalDocType.DELETE_ACCOUNT) },
                modifier = Modifier.testTag("settings_about_delete_account_button")
            )
        }

        if (com.example.BuildConfig.DEBUG) {
            DebugAdsDiagnosticsSection(isHindi = isHindi)
        }
    }
}

@Composable
internal fun SingleInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    var value by remember { mutableStateOf(initialValue) }
    GlassDialog(
        onDismissRequest = onDismiss,
        title = title,
        confirmLabel = confirmLabel,
        onConfirm = { if (value.isNotBlank()) onConfirm(value.trim()) },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        confirmEnabled = value.isNotBlank()
    ) {
        GlassTextField(
            value = value,
            onValueChange = { value = it },
            label = label,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

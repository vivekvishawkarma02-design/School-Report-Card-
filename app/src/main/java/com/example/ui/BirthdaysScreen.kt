package com.example.ui

import androidx.activity.compose.BackHandler
import com.example.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdayPersonType
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.util.WhatsAppIntentLauncher
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

// =============================================================================
// BIRTHDAYS & WISHES SCREEN
// =============================================================================

private enum class BirthdaysTab(val en: String, val hi: String) {
    UPCOMING("Today & Next 7 Days", "आज और अगले 7 दिन"),
    SETTINGS("Settings & Exclusions", "सेटिंग्स और छूट")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BirthdaysScreen(
    viewModel: SchoolViewModel,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hi = uiState.phase10HindiLabels
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    var birthdayQueueState by remember { mutableStateOf<WhatsAppBulkQueueState?>(null) }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    if (!uiState.canViewBirthdays) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = p10Label(hi, "जन्मदिन व शुभकामनाएँ", "Birthdays & Wishes"),
                    onNavigationClick = onBack,
                    backTestTag = "birthdays_back_btn"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "No Access",
                                tint = semanticColorsFor(StatusTone.ERROR).content,
                                modifier = Modifier.size(48.dp)
                            )
                            AdaptiveTitleText(
                                text = p10Label(hi, "जन्मदिन सूची देखने की अनुमति नहीं है", "No Access to Birthdays"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "जन्मदिन देखने के लिए छात्र रजिस्टर या शिक्षक मॉड्यूल की अनुमति आवश्यक है।",
                                    "Birthdays are visible to anyone with access to the Student Register or Teachers module."
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                                color = colors.textSecondary
                            )
                            PrimaryButton(
                                text = p10Label(hi, "वापस जाएँ", "Go Back"),
                                onClick = onBack,
                                isHindi = hi,
                                modifier = Modifier.testTag("birthdays_no_access_back_btn")
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = uiState.filter.session)
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val bdayConfig = uiState.activeSchoolBirthdayConfig
    val summary = remember(
        uiState.allStudents,
        uiState.effectivePhase12Teachers,
        uiState.schoolBirthdayConfigs,
        uiState.birthdayWishes,
        activeSchoolDocId,
        todayIso,
        hi
    ) {
        uiState.birthdaySummaryForActiveSchool(todayIso, activeSchoolDocId)
    }

    val visibleTabs = remember(uiState.canManageBirthdaySettings) {
        if (uiState.canManageBirthdaySettings) {
            BirthdaysTab.entries
        } else {
            listOf(BirthdaysTab.UPCOMING)
        }
    }
    var selectedTabIndex by remember {
        mutableIntStateOf((initialTabIndex ?: 0).coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)))
    }
    LaunchedEffect(initialTabIndex, visibleTabs.size) {
        if (initialTabIndex != null) {
            selectedTabIndex = initialTabIndex.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
            onInitialJumpConsumed()
        }
    }
    val currentTab = visibleTabs.getOrElse(selectedTabIndex) { BirthdaysTab.UPCOMING }

    var cardDialogItem by remember { mutableStateOf<BirthdayOccurrenceItem?>(null) }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "जन्मदिन व शुभकामनाएँ", "Birthdays & Wishes"),
                subtitle = p10Label(hi, "आज: ${summary.todayItems.size} • अगले 7 दिन: ${summary.upcoming7DaysItems.size}", "Today: ${summary.todayItems.size} • Next 7 Days: ${summary.upcoming7DaysItems.size}"),
                onNavigationClick = onBack,
                backTestTag = "birthdays_back_btn"
            )

            if (visibleTabs.size > 1) {
                GlassScrollableTabStrip(
                    selectedTabIndex = selectedTabIndex.coerceIn(0, visibleTabs.lastIndex),
                    tabs = visibleTabs.map { tab ->
                        p10Label(hi, tab.hi, tab.en) to "birthdays_tab_${tab.name.lowercase()}"
                    },
                    onSelectTab = { selectedTabIndex = it }
                )
            }

            val scrollBottomPadding = rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = DesignTokens.Spacing.screenHorizontal,
                    end = DesignTokens.Spacing.screenHorizontal,
                    top = DesignTokens.Spacing.md,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
            ) {
                if (uiState.activeSchools.size > 1) {
                    item {
                        CompactDropdownSelector(
                            label = p10Label(hi, "स्कूल चुनें", "Select School"),
                            selectedValue = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, hi),
                            options = uiState.activeSchools.map { it.name },
                            onSelect = { name ->
                                uiState.activeSchools.firstOrNull { it.name == name }?.let {
                                    viewModel.selectSchool(it.id)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                when (currentTab) {
                    BirthdaysTab.UPCOMING -> {
                        if (!bdayConfig.birthdayWishesEnabled) {
                            item {
                                val warnPalette = semanticColorsFor(StatusTone.WARNING)
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                                    tintOverride = warnPalette.container,
                                    borderOverride = BorderStroke(1.dp, warnPalette.border)
                                ) {
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "इस स्कूल के लिए जन्मदिन शुभकामनाएँ बंद हैं",
                                            "Birthday wishes are turned off for this school"
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = hi),
                                        fontWeight = FontWeight.Bold,
                                        color = warnPalette.content
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "यदि जन्मतिथि डेटा अधूरा है तो स्कूल इसे बंद रख सकता है।",
                                            "Schools where DOB data is incomplete can keep birthday wishes turned off."
                                        ),
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                                        color = colors.textPrimary
                                    )
                                    if (uiState.canManageBirthdaySettings) {
                                        PrimaryButton(
                                            text = p10Label(hi, "जन्मदिन शुभकामनाएँ चालू करें", "Turn On Birthday Wishes"),
                                            onClick = {
                                                viewModel.saveSchoolBirthdayConfig(
                                                    bdayConfig.copy(birthdayWishesEnabled = true)
                                                )
                                            },
                                            isHindi = hi,
                                            modifier = Modifier.testTag("birthdays_enable_school_btn")
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                KeyNumberSummaryCard(
                                    title = p10Label(hi, "आज के जन्मदिन", "Today's Birthdays"),
                                    keyValue = "${summary.todayItems.size}",
                                    leadingIcon = Icons.Default.Cake,
                                    subtitle = p10Label(
                                        hi,
                                        "केवल सक्रिय छात्र और स्टाफ दिखाए जाते हैं (29 फरवरी गैर-लीप वर्ष में 28 फरवरी को मनाया जाता है)।",
                                        "Active students & staff only (29 Feb birthdays celebrated on 28 Feb in non-leap years)."
                                    ),
                                    details = listOf(
                                        SummaryDetailMetric(
                                            label = p10Label(hi, "अगले 7 दिन", "Next 7 Days"),
                                            value = "${summary.upcoming7DaysItems.size}",
                                            accentColor = colors.primaryAccent
                                        )
                                    ),
                                    extraContent = if (summary.todayItems.isNotEmpty()) {
                                        {
                                            PrimaryButton(
                                                text = p10Label(
                                                    hi,
                                                    "आज के जन्मदिन कतार (${summary.todayItems.size})",
                                                    "Guided Birthday Queue (${summary.todayItems.size})"
                                                ),
                                                onClick = {
                                                    val items = summary.todayItems.map { bItem ->
                                                        val docId = if (bItem.personType == BirthdayPersonType.STUDENT) {
                                                            bItem.personId
                                                        } else {
                                                            "staff_${bItem.personId}"
                                                        }
                                                        WhatsAppBulkQueueItem(
                                                            id = "${bItem.personType}_${bItem.personId}",
                                                            studentDocId = docId,
                                                            studentName = bItem.name,
                                                            classSection = if (bItem.className.isNotBlank()) "${bItem.className}-${bItem.section}" else "Staff",
                                                            guardianName = bItem.fatherOrSubtitle,
                                                            rawMobile = bItem.mobile,
                                                            messageType = WhatsAppMessageType.BIRTHDAY_WISH,
                                                            contextKey = LeaveSubDateUtils.todayIso(),
                                                            messageText = bItem.formattedWishMessage,
                                                            alreadySentBeforeStart = bItem.isWished
                                                        )
                                                    }
                                                    birthdayQueueState = WhatsAppBulkQueueEngine.startQueue(
                                                        titleEn = "Today's Birthday Wishes",
                                                        titleHi = "आज के जन्मदिन की शुभकामनाएँ",
                                                        items = items,
                                                        skipAlreadySent = true
                                                    )
                                                },
                                                leadingIcon = Icons.AutoMirrored.Filled.Send,
                                                isHindi = hi,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("birthdays_guided_queue_btn")
                                            )
                                        }
                                    } else null
                                )
                            }

                            if (summary.todayItems.isEmpty() && summary.upcoming7DaysItems.isEmpty()) {
                                item {
                                    DesignEmptyState(
                                        title = p10Label(hi, "कोई जन्मदिन नहीं", "No upcoming birthdays"),
                                        message = p10Label(
                                            hi,
                                            "आज या अगले 7 दिनों में किसी सक्रिय छात्र या स्टाफ का जन्मदिन नहीं है।",
                                            "No birthdays today or in the next 7 days for active students or staff with recorded DOBs."
                                        ),
                                        icon = Icons.Default.Cake,
                                        isHindi = hi
                                    )
                                }
                            } else {
                                summary.groupedByClass.forEach { (classGroup, itemsInClass) ->
                                    item(key = "header_$classGroup") {
                                        GlassSurface(
                                            shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                                            tintOverride = colors.secondaryContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (classGroup == "Staff / Teachers") {
                                                        p10Label(hi, "स्टाफ / शिक्षक", "Staff / Teachers")
                                                    } else {
                                                        "${p10Label(hi, "कक्षा", "Class")} $classGroup"
                                                    },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.onSecondaryContainer
                                                )
                                                Text(
                                                    text = "${itemsInClass.size}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.onSecondaryContainer
                                                )
                                            }
                                        }
                                    }

                                    items(itemsInClass, key = { "${it.personType}_${it.personId}" }) { item ->
                                        val resolvedDisplayItem = remember(item, entityLookup) {
                                            if (item.personType == BirthdayPersonType.STUDENT) {
                                                val rStu = entityLookup.resolveStudent(
                                                    studentIdOrKey = item.personId,
                                                    storedName = item.name,
                                                    storedClassName = item.className,
                                                    storedSection = item.section,
                                                    storedAdmNo = item.admissionNo,
                                                    storedGuardianName = item.guardianName,
                                                    storedMobile = item.mobile
                                                )
                                                item.copy(
                                                    name = rStu.displayNameWithStatus,
                                                    className = rStu.className.ifBlank { item.className },
                                                    section = rStu.section.ifBlank { item.section },
                                                    fatherOrSubtitle = rStu.guardianName.ifBlank { item.fatherOrSubtitle },
                                                    rawMobile = rStu.mobile.ifBlank { item.rawMobile }
                                                )
                                            } else {
                                                val rTch = entityLookup.resolveTeacher(
                                                    teacherId = item.personId,
                                                    storedName = item.name
                                                )
                                                item.copy(name = rTch.displayNameWithStatus)
                                            }
                                        }
                                        BirthdayPersonCard(
                                            item = resolvedDisplayItem,
                                            hi = hi,
                                            canManageExclusions = uiState.canManageBirthdaySettings,
                                            onSendWhatsApp = {
                                                val docId = if (resolvedDisplayItem.personType == BirthdayPersonType.STUDENT) {
                                                    resolvedDisplayItem.personId
                                                } else {
                                                    "staff_${resolvedDisplayItem.personId}"
                                                }
                                                waController.share(
                                                    WhatsAppShareRequest(
                                                        schoolDocId = activeSchoolDocId,
                                                        studentDocId = docId,
                                                        studentName = resolvedDisplayItem.name,
                                                        className = resolvedDisplayItem.className,
                                                        section = resolvedDisplayItem.section,
                                                        guardianName = resolvedDisplayItem.fatherOrSubtitle,
                                                        rawMobile = resolvedDisplayItem.mobile,
                                                        messageType = WhatsAppMessageType.BIRTHDAY_WISH,
                                                        contextDetail = LeaveSubDateUtils.todayIso(),
                                                        initialMessage = resolvedDisplayItem.formattedWishMessage,
                                                        allowDirectShareWithoutPhone = true,
                                                        onSentRecorded = {
                                                            viewModel.markBirthdayPersonWished(resolvedDisplayItem, "WHATSAPP")
                                                        }
                                                    )
                                                )
                                            },
                                            onCopyMessage = {
                                                WhatsAppIntentLauncher.copyToClipboard(context, "Birthday Wish", resolvedDisplayItem.formattedWishMessage)
                                                viewModel.feedbackController.showSuccess(
                                                    if (hi) R.string.feedback_birthday_wish_copied_hi else R.string.feedback_birthday_wish_copied_en
                                                )
                                            },
                                            onOpenCardDialog = { cardDialogItem = resolvedDisplayItem },
                                            onToggleWished = {
                                                if (resolvedDisplayItem.isWished) {
                                                    viewModel.unmarkBirthdayPersonWished(resolvedDisplayItem)
                                                } else {
                                                    viewModel.markBirthdayPersonWished(resolvedDisplayItem, "MANUAL")
                                                }
                                            },
                                            onExclude = {
                                                if (resolvedDisplayItem.personType == BirthdayPersonType.STUDENT) {
                                                    val stu = uiState.sessionStudents.firstOrNull {
                                                        it.id.toString() == resolvedDisplayItem.personId || it.admNo == resolvedDisplayItem.admissionNo
                                                    }
                                                    if (stu != null) {
                                                        viewModel.toggleStudentBirthdayExclusion(stu, exclude = true)
                                                    }
                                                } else {
                                                    viewModel.toggleTeacherBirthdayExclusion(resolvedDisplayItem.personId, exclude = true)
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            val schoolWishes = uiState.birthdayWishes
                                .filter { it.schoolId == activeSchoolDocId }
                                .sortedByDescending { it.wishedAtMs }
                            if (schoolWishes.isNotEmpty()) {
                                item(key = "sent_birthday_wishes_log") {
                                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                                        AdaptiveTitleText(
                                            text = p10Label(
                                                hi,
                                                "भेजी गई जन्मदिन शुभकामनाएँ (${schoolWishes.size})",
                                                "Sent Birthday Wishes (${schoolWishes.size})"
                                            ),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.textPrimary
                                        )
                                        schoolWishes.forEach { wish ->
                                            val displayLabel = if (wish.personType == BirthdayPersonType.STUDENT) {
                                                val rStu = entityLookup.resolveStudent(
                                                    studentIdOrKey = wish.personId,
                                                    storedName = wish.personName,
                                                    storedClassName = wish.className
                                                )
                                                rStu.fullLabel
                                            } else {
                                                val rTch = entityLookup.resolveTeacher(
                                                    teacherId = wish.personId,
                                                    storedName = wish.personName
                                                )
                                                "${rTch.displayNameWithStatus} (Staff)"
                                            }
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = displayLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                                Text(
                                                    text = "${wish.celebrationDateIso} • ${wish.channel} • by ${wish.wishedByName}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    BirthdaysTab.SETTINGS -> {
                        item {
                            BirthdaySettingsAndExclusionsSection(
                                uiState = uiState,
                                viewModel = viewModel,
                                hi = hi
                            )
                        }
                    }
                }
            }
        }
    }

    // Birthday Card Image / PDF Chooser Dialog
    cardDialogItem?.let { item ->
        BirthdayCardPreviewDialog(
            item = item,
            activeSchool = activeSchool,
            hi = hi,
            context = context,
            viewModel = viewModel,
            onShareCardPng = { pngFile ->
                val docId = if (item.personType == BirthdayPersonType.STUDENT) {
                    item.personId
                } else {
                    "staff_${item.personId}"
                }
                waController.share(
                    WhatsAppShareRequest(
                        schoolDocId = activeSchoolDocId,
                        studentDocId = docId,
                        studentName = item.name,
                        className = item.className,
                        section = item.section,
                        guardianName = item.fatherOrSubtitle,
                        rawMobile = item.mobile,
                        messageType = WhatsAppMessageType.BIRTHDAY_WISH,
                        contextDetail = "card_${LeaveSubDateUtils.todayIso()}",
                        initialMessage = item.formattedWishMessage,
                        attachmentFile = pngFile,
                        attachmentMimeType = "image/png",
                        attachmentLabel = pngFile.name,
                        allowDirectShareWithoutPhone = true,
                        onSentRecorded = {
                            viewModel.markBirthdayPersonWished(item, "CARD")
                        }
                    )
                )
            },
            onDismiss = { cardDialogItem = null }
        )
    }

    val activeBdayQueue = birthdayQueueState
    if (activeBdayQueue != null && activeBdayQueue.isActive) {
        WhatsAppBulkQueueDialog(
            queueState = activeBdayQueue,
            sentLogs = uiState.feeMessageSentLogs,
            isHindi = hi,
            onUpdateState = { birthdayQueueState = it },
            onMarkItemSent = { qItem, finalText ->
                summary.todayItems.firstOrNull { "${it.personType}_${it.personId}" == qItem.id }?.let { bItem ->
                    viewModel.markBirthdayPersonWished(bItem, "WHATSAPP")
                }
                viewModel.logWhatsAppMessageSent(
                    schoolDocId = activeSchoolDocId,
                    studentDocId = qItem.studentDocId,
                    studentName = qItem.studentName,
                    className = qItem.classSection.substringBefore("-"),
                    section = qItem.classSection.substringAfter("-", ""),
                    guardianName = qItem.guardianName,
                    rawMobile = qItem.rawMobile,
                    messageType = qItem.messageType,
                    contextDetail = qItem.contextKey,
                    messageText = finalText
                )
            },
            onDismiss = { birthdayQueueState = null }
        )
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BirthdayPersonCard(
    item: BirthdayOccurrenceItem,
    hi: Boolean,
    canManageExclusions: Boolean,
    onSendWhatsApp: () -> Unit,
    onCopyMessage: () -> Unit,
    onOpenCardDialog: () -> Unit,
    onToggleWished: () -> Unit,
    onExclude: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isToday = item.daysUntil == 0

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("birthday_item_card_${item.personId}"),
        shape = RoundedCornerShape(DesignTokens.Radius.card),
        borderOverride = if (isToday) BorderStroke(1.5.dp, colors.primaryAccent) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    Text(
                        text = item.name,
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleMedium, isHindi = hi),
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    StatusChip(
                        label = if (isToday) {
                            p10Label(hi, "आज!", "TODAY!")
                        } else {
                            val dateLabel = com.example.ui.design.formatIstDateLocalized(item.celebrationDateIso, hi)
                            p10Label(hi, "${item.daysUntil} दिन बाद ($dateLabel)", "In ${item.daysUntil}d ($dateLabel)")
                        },
                        tone = if (isToday) StatusTone.INFO else StatusTone.NEUTRAL,
                        isHindi = hi
                    )
                }

                Text(
                    text = buildString {
                        append(item.classGroupLabel)
                        if (item.admissionNo.isNotBlank()) append(" • ${p10Label(hi, "प्रवेश", "Adm")}: ${item.admissionNo}")
                        if (item.guardianName.isNotBlank()) append(" • ${p10Label(hi, "अभि.", "C/o")} ${item.guardianName}")
                        append(" • ${p10Label(hi, "जन्मतिथि", "DOB")}: ${com.example.ui.design.formatIstDateLocalized(item.dobIso, hi)}")
                        val age = item.turningAge ?: 0
                        if (age > 0) append(" (${p10Label(hi, "$age वर्ष", "$age yrs")})")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                if (item.isFeb29CelebratedOnFeb28) {
                    Text(
                        text = p10Label(
                            hi,
                            "★ 29 फरवरी जन्मतिथि (गैर-लीप वर्ष में 28 फरवरी को मनाया गया)",
                            "★ 29 Feb Birthday (celebrated on 28 Feb in non-leap year)"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryAccent,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        GlassChip(
            label = if (item.isWished) {
                p10Label(hi, "✓ बधाई दी गई", "✓ Wished")
            } else {
                p10Label(hi, "बधाई चिह्नित करें", "Mark Wished")
            },
            selected = item.isWished,
            onClick = onToggleWished,
            modifier = Modifier.testTag("birthday_wished_btn_${item.personId}")
        )

        val wishRec = item.wishedRecord
        if (item.isWished && wishRec != null) {
            GlassSurface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                tintOverride = colors.positiveAmountContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = p10Label(
                        hi,
                        "✓ ${wishRec.wishedByName} द्वारा शुभकामना भेजी गई (${wishRec.channel})",
                        "✓ Wished by ${wishRec.wishedByName} (${wishRec.channel})"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.positiveAmount,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        AdaptiveActionRow(
            actions = buildList {
                add(
                    AdaptiveActionItem(
                        id = "bday_wa_${item.personId}",
                        label = if (item.normalizedMobile.isNotBlank()) {
                            p10Label(hi, "व्हाट्सएप बधाई", "WhatsApp Wishes")
                        } else {
                            p10Label(hi, "बधाई भेजें", "Share Wishes")
                        },
                        icon = Icons.AutoMirrored.Filled.Send,
                        testTag = "birthday_whatsapp_btn_${item.personId}",
                        onClick = onSendWhatsApp
                    )
                )
                add(
                    AdaptiveActionItem(
                        id = "bday_copy_${item.personId}",
                        label = p10Label(hi, "संदेश कॉपी करें", "Copy"),
                        icon = Icons.Default.ContentCopy,
                        testTag = "birthday_copy_btn_${item.personId}",
                        onClick = onCopyMessage
                    )
                )
                add(
                    AdaptiveActionItem(
                        id = "bday_card_${item.personId}",
                        label = p10Label(hi, "जन्मदिन कार्ड", "Card"),
                        icon = Icons.Default.Cake,
                        testTag = "birthday_card_btn_${item.personId}",
                        onClick = onOpenCardDialog
                    )
                )
                if (canManageExclusions) {
                    add(
                        AdaptiveActionItem(
                            id = "bday_exclude_${item.personId}",
                            label = p10Label(hi, "सूची से हटाएँ", "Exclude"),
                            testTag = "birthday_exclude_btn_${item.personId}",
                            onClick = onExclude
                        )
                    )
                }
            },
            collapseToOverflowWhenTight = false
        )
    }
}

@Composable
private fun BirthdaySettingsAndExclusionsSection(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    hi: Boolean
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val config = uiState.activeSchoolBirthdayConfig
    var enabled by remember(config.schoolId, config.birthdayWishesEnabled) {
        mutableStateOf(config.birthdayWishesEnabled)
    }
    var templateEn by remember(config.schoolId, config.wishTemplateEn) {
        mutableStateOf(config.wishTemplateEn)
    }
    var templateHi by remember(config.schoolId, config.wishTemplateHi) {
        mutableStateOf(config.wishTemplateHi)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        InfoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        enabled = !enabled
                        viewModel.saveSchoolBirthdayConfig(config.copy(birthdayWishesEnabled = enabled))
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = p10Label(hi, "इस स्कूल के लिए जन्मदिन शुभकामनाएँ", "Birthday Wishes for This School"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = p10Label(
                            hi,
                            "यदि जन्मतिथि डेटा तैयार नहीं है तो इसे बंद रखें।",
                            "Turn off for schools where DOB data is not ready."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        viewModel.saveSchoolBirthdayConfig(config.copy(birthdayWishesEnabled = it))
                    },
                    modifier = Modifier.testTag("birthday_settings_enable_switch")
                )
            }

            HorizontalDivider(color = colors.glassSubtleBorder)

            Text(
                text = p10Label(
                    hi,
                    "शुभकामना संदेश टेम्पलेट ({name}, {school}, {class}, {age} का उपयोग करें):",
                    "Editable Wish Template (use {name}, {school}, {class}, {age}):"
                ),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            GlassTextField(
                value = templateEn,
                onValueChange = { templateEn = it },
                label = "English Wish Template",
                singleLine = false,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_template_en_input")
            )

            GlassTextField(
                value = templateHi,
                onValueChange = { templateHi = it },
                label = p10Label(hi, "हिंदी शुभकामना टेम्पलेट", "Hindi Wish Template"),
                singleLine = false,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_template_hi_input")
            )

            val samplePreview = remember(templateEn, templateHi, hi, uiState.activeSchool.name) {
                DiaryAndBirthdayEngine.formatBirthdayWishMessage(
                    template = if (hi) templateHi else templateEn,
                    personName = "Aarav Sharma",
                    schoolName = uiState.activeSchool.name,
                    className = "5th-A",
                    turningAge = 10,
                    isHindi = hi
                )
            }
            GlassSurface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${p10Label(hi, "उदाहरण", "Live Preview")}: $samplePreview",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }

            PrimaryButton(
                text = p10Label(hi, "टेम्पलेट व सेटिंग्स सेव करें", "Save Birthday Settings"),
                onClick = {
                    viewModel.saveSchoolBirthdayConfig(
                        config.copy(
                            birthdayWishesEnabled = enabled,
                            templateEn = templateEn.ifBlank { DiaryAndBirthdayEngine.DEFAULT_BIRTHDAY_TEMPLATE_EN },
                            templateHi = templateHi.ifBlank { DiaryAndBirthdayEngine.DEFAULT_BIRTHDAY_TEMPLATE_HI }
                        )
                    ) { ok, msg ->
                        viewModel.feedbackController.showResult(ok, msg)
                    }
                },
                leadingIcon = Icons.Default.Save,
                isHindi = hi,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_save_settings_btn")
            )
        }

        val schoolTeachers = remember(uiState.effectivePhase12Teachers, uiState.activeSchoolDocId) {
            uiState.effectivePhase12Teachers.filter {
                it.active && (it.schoolIds.isEmpty() || uiState.activeSchoolDocId in it.schoolIds)
            }
        }
        if (schoolTeachers.isNotEmpty()) {
            InfoCard(modifier = Modifier.fillMaxWidth()) {
                AdaptiveTitleText(
                    text = p10Label(
                        hi,
                        "शिक्षक / स्टाफ जन्मतिथि व छूट",
                        "Staff / Teachers DOB & Birthday Inclusion"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary
                )
                schoolTeachers.forEach { t ->
                    val currentDob = t.dob.ifBlank { config.staffDobByTeacherId[t.id].orEmpty() }
                    var dobDraft by remember(t.id, currentDob) { mutableStateOf(currentDob) }
                    val isExcluded = t.id in config.excludedTeacherIds
                    GlassSurface(
                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(DesignTokens.Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            Text(
                                text = t.name,
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            com.example.ui.design.AppDatePickerField(
                                isoDateValue = dobDraft,
                                onIsoDateSelected = { dobDraft = it },
                                label = p10Label(hi, "जन्मतिथि", "Date of Birth"),
                                isHindi = hi,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SecondaryButton(
                                    text = p10Label(hi, "सेव", "Save"),
                                    onClick = {
                                        viewModel.setTeacherBirthdayDob(t.id, dobDraft)
                                        viewModel.feedbackController.showSuccess(
                                            if (hi) R.string.feedback_teacher_dob_saved_hi else R.string.feedback_teacher_dob_saved_en,
                                            t.name
                                        )
                                    },
                                    isHindi = hi
                                )
                                GlassChip(
                                    label = if (isExcluded) p10Label(hi, "छूट", "Excluded") else p10Label(hi, "शामिल", "Included"),
                                    selected = !isExcluded,
                                    onClick = {
                                        viewModel.toggleTeacherBirthdayExclusion(t.id, exclude = !isExcluded)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val entityLookupSettings = rememberEntityLookup(uiState)
        val excludedEntries = remember(uiState.sessionStudents, config.excludedStudentKeys, entityLookupSettings) {
            config.excludedStudentKeys.map { rawKey ->
                rawKey to entityLookupSettings.resolveStudent(studentIdOrKey = rawKey)
            }.distinctBy { (_, resolved) ->
                resolved.student?.id?.toString() ?: resolved.studentId
            }
        }
        InfoCard(modifier = Modifier.fillMaxWidth()) {
            AdaptiveTitleText(
                text = p10Label(
                    hi,
                    "जन्मदिन सूची से हटाए गए छात्र (${excludedEntries.size})",
                    "Excluded Students (${excludedEntries.size})"
                ),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            if (excludedEntries.isEmpty()) {
                Text(
                    text = p10Label(
                        hi,
                        "कोई छात्र हटाया नहीं गया है। किसी छात्र की जन्मतिथि अनिश्चित होने पर जन्मदिन कार्ड पर 'सूची से हटाएँ' दबाएँ।",
                        "No students are excluded. You can exclude any student with missing or unsure DOB from the birthday card or below."
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = hi),
                    color = colors.textSecondary
                )
            } else {
                excludedEntries.forEach { (_, resolvedStu) ->
                    val st = resolvedStu.student
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = buildString {
                                append(resolvedStu.displayNameWithStatus)
                                if (resolvedStu.classSectionLabel.isNotBlank() || resolvedStu.admNo.isNotBlank()) {
                                    append(" (")
                                    if (resolvedStu.classSectionLabel.isNotBlank()) {
                                        append("${resolvedStu.className}-${resolvedStu.section}")
                                        if (resolvedStu.admNo.isNotBlank()) append(" • ")
                                    }
                                    if (resolvedStu.admNo.isNotBlank()) {
                                        append("Adm: ${resolvedStu.admNo}")
                                    }
                                    append(")")
                                }
                            },
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (st != null) {
                            TextActionButton(
                                text = p10Label(hi, "वापस शामिल करें", "Re-include"),
                                onClick = {
                                    viewModel.toggleStudentBirthdayExclusion(st, exclude = false)
                                },
                                isHindi = hi
                            )
                        }
                    }
                }
            }
        }
    }
}

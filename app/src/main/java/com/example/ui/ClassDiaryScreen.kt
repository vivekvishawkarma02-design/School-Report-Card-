package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import com.example.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.SuiteLiveSyncRepository
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OnlineClassLinkHelper
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.WhatsAppMessageType
import java.util.UUID
import com.example.util.WhatsAppIntentLauncher
import com.example.ui.design.DesignTokens
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils
import com.example.domain.i18n.suiteUiFmt

// =============================================================================
// CLASS DIARY SCREEN
// =============================================================================

private enum class ClassDiaryTab(val en: String, val hi: String) {
    DAILY("Daily Diary", "दैनिक डायरी"),
    WEEKLY("Weekly & PDF", "साप्ताहिक व PDF"),
    NOT_WRITTEN("Not Written Today", "आज नहीं लिखी गई"),
    HISTORY("History", "इतिहास")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassDiaryScreen(
    viewModel: SchoolViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hi = uiState.phase10HindiLabels
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val coroutineScope = rememberCoroutineScope()
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val liveSyncRepo = remember(context) {
        SuiteLiveSyncRepository(dbProvider = { com.example.data.cloud.FirestoreProvider.getDatabase(context) })
    }
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    if (!uiState.canViewClassDiary) {
        GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                GlassTopBar(
                    title = p10Label(hi, "कक्षा डायरी", "Class Diary"),
                    onNavigationClick = onBack,
                    backTestTag = "class_diary_back_btn"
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
                                contentDescription = p10Label(hi, "अनुमति नहीं", "No Access"),
                                tint = semanticColorsFor(StatusTone.ERROR).content,
                                modifier = Modifier.size(48.dp)
                            )
                            AdaptiveTitleText(
                                text = p10Label(hi, "कक्षा डायरी की अनुमति नहीं है", "No Access to Class Diary"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "कृपया स्कूल स्वामी से कक्षा डायरी अनुमति या अपनी कक्षा/विषय असाइनमेंट जाँचने के लिए कहें।",
                                    "Please ask your school Owner to grant Class Diary access or assign your class/subject."
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = hi),
                                color = colors.textSecondary
                            )
                            PrimaryButton(
                                text = p10Label(hi, "वापस जाएँ", "Go Back"),
                                onClick = onBack,
                                isHindi = hi,
                                modifier = Modifier.testTag("class_diary_no_access_back_btn")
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
    val session = uiState.filter.session
    val todayIso = remember { LeaveSubDateUtils.todayIso() }

    val allClasses = remember(uiState.activeSchoolClassNames, uiState.ownTeacherScope, uiState.accessProfile, activeSchoolDocId) {
        uiState.activeSchoolClassNames.ifEmpty { listOf("1st", "2nd", "3rd", "4th", "5th") }
    }

    var selectedClass by remember(activeSchool.id, allClasses) {
        mutableStateOf(
            uiState.effectiveClassName.takeIf { it in allClasses }
                ?: allClasses.firstOrNull().orEmpty()
        )
    }

    val sectionsForClass = remember(activeSchool.id, selectedClass, uiState.allStudents, uiState.classAssignments) {
        uiState.sectionsForSchoolClass(activeSchool.id, selectedClass).ifEmpty { listOf("A") }
    }

    var selectedSection by remember(selectedClass, sectionsForClass) {
        mutableStateOf(
            uiState.filter.section.takeIf { it in sectionsForClass }
                ?: sectionsForClass.firstOrNull() ?: "A"
        )
    }

    var selectedDateIso by remember { mutableStateOf(todayIso) }

    val availableSubjects = remember(
        activeSchoolDocId,
        selectedClass,
        selectedSection,
        uiState.subjects,
        uiState.classAssignments,
        uiState.ownTeacherScope
    ) {
        viewModel.availableDiarySubjectsForClassSection(
            schoolDocId = activeSchoolDocId,
            className = selectedClass,
            section = selectedSection
        ).ifEmpty { listOf("Hindi", "English", "Mathematics", "EVS / Science", "Social Science") }
    }

    var selectedSubject by remember(selectedClass, selectedSection, availableSubjects) {
        mutableStateOf(availableSubjects.firstOrNull().orEmpty())
    }

    var classworkText by remember { mutableStateOf("") }
    var homeworkText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var meetLinkText by remember { mutableStateOf("") }
    var photoBase64 by remember { mutableStateOf("") }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    val launchFlags by com.example.data.cloud.LaunchSuiteFeatureFlags.state.collectAsStateWithLifecycle()

    val entriesForClassDate = remember(
        uiState.classDiaryEntries,
        activeSchoolDocId,
        session,
        selectedDateIso,
        selectedClass,
        selectedSection
    ) {
        DiaryAndBirthdayEngine.entriesForClassAndDate(
            allEntries = uiState.classDiaryEntries,
            schoolId = activeSchoolDocId,
            session = session,
            dateIso = selectedDateIso,
            className = selectedClass,
            section = selectedSection
        )
    }

    LaunchedEffect(selectedClass, selectedSection, selectedDateIso, selectedSubject) {
        val existing = entriesForClassDate.firstOrNull {
            it.subjectName.equals(selectedSubject, ignoreCase = true)
        }
        if (existing != null && viewModel.canEditOrDeleteDiaryEntry(existing)) {
            editingEntryId = existing.id
            classworkText = existing.classwork
            homeworkText = existing.homework
            noteText = OnlineClassLinkHelper.stripMeetingLine(existing.note)
            meetLinkText = OnlineClassLinkHelper.extractMeetingUrl(existing.note).orEmpty()
            photoBase64 = existing.photoBase64
        } else if (editingEntryId != null) {
            editingEntryId = null
            classworkText = ""
            homeworkText = ""
            noteText = ""
            meetLinkText = ""
            photoBase64 = ""
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (!encoded.isNullOrBlank()) {
                photoBase64 = encoded
                viewModel.feedbackController.showSuccess(
                    p10ResId(R.string.feedback_diary_photo_attached, R.string.feedback_diary_photo_attached_hi, R.string.feedback_diary_photo_attached_en, hi)
                )
            } else {
                viewModel.feedbackController.showError(
                    p10ResId(R.string.feedback_diary_photo_failed, R.string.feedback_diary_photo_failed_hi, R.string.feedback_diary_photo_failed_en, hi)
                )
            }
        }
    }

    var photoZoomBase64 by remember { mutableStateOf<String?>(null) }
    var entryPendingDelete by remember { mutableStateOf<ClassDiaryEntryRecord?>(null) }

    val visibleTabs = remember(uiState.canViewDiaryNotWrittenToday) {
        if (uiState.canViewDiaryNotWrittenToday) {
            ClassDiaryTab.entries
        } else {
            listOf(ClassDiaryTab.DAILY, ClassDiaryTab.WEEKLY, ClassDiaryTab.HISTORY)
        }
    }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val currentTab = visibleTabs.getOrElse(selectedTabIndex) { ClassDiaryTab.DAILY }

    val shareTextForDay = remember(
        activeSchool.name,
        selectedClass,
        selectedSection,
        selectedDateIso,
        entriesForClassDate,
        hi
    ) {
        DiaryAndBirthdayEngine.buildShareMessageForClassDate(
            schoolName = activeSchool.name,
            className = selectedClass,
            section = selectedSection,
            dateIso = selectedDateIso,
            entries = entriesForClassDate,
            hindiLabels = hi
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = p10Label(hi, "कक्षा डायरी", "Class Diary"),
                subtitle = "$session • ${p10Label(hi, "कक्षा", "Class")} $selectedClass-$selectedSection",
                onNavigationClick = onBack,
                backTestTag = "class_diary_back_btn",
                adaptiveActions = listOf(
                    AdaptiveActionItem(
                        id = "diary_share",
                        label = p10Label(hi, "संदेश भेजें", "Share Message"),
                        icon = Icons.Default.Share,
                        testTag = "diary_share_message_btn",
                        onClick = {
                            waController.share(
                                WhatsAppShareRequest(
                                    schoolDocId = activeSchoolDocId,
                                    studentName = "Class $selectedClass-$selectedSection Diary",
                                    className = selectedClass,
                                    section = selectedSection,
                                    messageType = WhatsAppMessageType.DIARY_HOMEWORK,
                                    contextDetail = "${selectedClass}_${selectedSection}_$selectedDateIso",
                                    initialMessage = shareTextForDay,
                                    allowDirectShareWithoutPhone = true,
                                    promptSentConfirmation = false
                                )
                            )
                        }
                    ),
                    AdaptiveActionItem(
                        id = "diary_weekly_pdf",
                        label = p10Label(hi, "साप्ताहिक PDF", "Weekly PDF"),
                        icon = Icons.Default.PictureAsPdf,
                        testTag = "diary_weekly_pdf_btn",
                        onClick = {
                            viewModel.previewWeeklyClassDiaryPdf(
                                schoolDocId = activeSchoolDocId,
                                session = session,
                                className = selectedClass,
                                section = selectedSection,
                                anyDateInWeekIso = selectedDateIso
                            )
                        }
                    )
                ),
                collapseActionsToOverflowWhenTight = true
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTabIndex.coerceIn(0, visibleTabs.lastIndex),
                tabs = visibleTabs.map { tab ->
                    val missingCount = if (tab == ClassDiaryTab.NOT_WRITTEN) {
                        uiState.diaryNotWrittenTodayForActiveSchool(todayIso).size
                    } else 0
                    val baseLabel = p10Label(hi, tab.hi, tab.en)
                    val badge = if (missingCount > 0) " ($missingCount)" else ""
                    (baseLabel + badge) to "class_diary_tab_${tab.name.lowercase()}"
                },
                onSelectTab = { selectedTabIndex = it }
            )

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
                // Class, Section, and Date Selector Card
                item {
                    InfoCard(modifier = Modifier.fillMaxWidth()) {
                        if (uiState.activeSchools.size > 1) {
                            CompactDropdownSelector(
                                label = p10Label(hi, "स्कूल", "School"),
                                selectedValue = activeSchool.name,
                                options = uiState.activeSchools.map { it.name },
                                onSelect = { name ->
                                    uiState.activeSchools.firstOrNull { it.name == name }?.let {
                                        viewModel.selectSchool(it.id)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "कक्षा", "Class"),
                                        selectedValue = selectedClass,
                                        options = allClasses,
                                        onSelect = { cls ->
                                            selectedClass = cls
                                            viewModel.selectClass(cls)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "सेक्शन", "Section"),
                                        selectedValue = selectedSection,
                                        options = sectionsForClass,
                                        onSelect = { sec ->
                                            selectedSection = sec
                                            viewModel.selectSection(sec)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "कक्षा", "Class"),
                                        selectedValue = selectedClass,
                                        options = allClasses,
                                        onSelect = { cls ->
                                            selectedClass = cls
                                            viewModel.selectClass(cls)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "सेक्शन", "Section"),
                                        selectedValue = selectedSection,
                                        options = sectionsForClass,
                                        onSelect = { sec ->
                                            selectedSection = sec
                                            viewModel.selectSection(sec)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            SecondaryButton(
                                text = "-1d",
                                onClick = {
                                    selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(selectedDateIso, -1)
                                },
                                isHindi = hi,
                                modifier = Modifier.testTag("diary_prev_day_btn")
                            )
                            GlassSurface(
                                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(selectedDateIso),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = DiaryAndBirthdayEngine.dayOfWeekShortLabel(selectedDateIso, hi),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primaryAccent
                                    )
                                }
                            }
                            if (selectedDateIso != todayIso) {
                                TextActionButton(
                                    text = p10Label(hi, "आज", "Today"),
                                    onClick = { selectedDateIso = todayIso },
                                    isHindi = hi,
                                    modifier = Modifier.testTag("diary_today_btn")
                                )
                            }
                            SecondaryButton(
                                text = "+1d",
                                onClick = {
                                    selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(selectedDateIso, 1)
                                },
                                isHindi = hi,
                                modifier = Modifier.testTag("diary_next_day_btn")
                            )
                        }
                    }
                }
                when (currentTab) {
                    ClassDiaryTab.DAILY -> {
                        val canWriteCurrentSubject = viewModel.canWriteDiaryForSubject(
                            schoolDocId = activeSchoolDocId,
                            className = selectedClass,
                            section = selectedSection,
                            subjectName = selectedSubject
                        )

                        item {
                            InfoCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    AdaptiveTitleText(
                                        text = if (editingEntryId != null) {
                                            p10Label(hi, "डायरी प्रविष्टि संपादित करें", "Edit Subject Diary Entry")
                                        } else {
                                            p10Label(hi, "विषय डायरी लिखें (< 1 मिनट)", "Write Subject Diary (< 1 min)")
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.primaryAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (editingEntryId != null) {
                                        TextActionButton(
                                            text = p10Label(hi, "नया लिखें", "Clear / New"),
                                            onClick = {
                                                editingEntryId = null
                                                classworkText = ""
                                                homeworkText = ""
                                                noteText = ""
                                                meetLinkText = ""
                                                photoBase64 = ""
                                            },
                                            isHindi = hi
                                        )
                                    }
                                }

                                Text(
                                    text = p10Label(hi, "विषय चुनें:", "Pick Subject:"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                ) {
                                    availableSubjects.forEach { subj ->
                                        val hasEntryForSubj = entriesForClassDate.any {
                                            it.subjectName.equals(subj, ignoreCase = true)
                                        }
                                        val isSelected = selectedSubject.equals(subj, ignoreCase = true)
                                        GlassChip(
                                            label = if (hasEntryForSubj) "$subj ✓" else subj,
                                            selected = isSelected,
                                            onClick = { selectedSubject = subj },
                                            modifier = Modifier.testTag("diary_subject_chip_${subj.lowercase().replace(" ", "_")}")
                                        )
                                    }
                                }

                                if (!canWriteCurrentSubject) {
                                    GlassSurface(
                                        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md),
                                        tintOverride = colors.warningMoneyDueContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = suiteUiFmt(hi, "आप केवल अपनी आवंटित कक्षा और विषय ({0}-{1} • {2}) के लिए डायरी लिख सकते हैं।", "You have view-only access for {0}-{1} ({2}). Assigned teachers or the Owner can write entries.", selectedClass, selectedSection, selectedSubject),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.warningMoneyDue,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    GlassTextField(
                                        value = classworkText,
                                        onValueChange = { classworkText = it },
                                        label = p10Label(
                                            hi,
                                            "आज क्या पढ़ाया गया",
                                            "What was taught today (Classwork)"
                                        ),
                                        placeholder = p10Label(
                                            hi,
                                            "उदा. पाठ 4 समझाया और प्रश्न 1-3 कराए",
                                            "e.g. Explained Ch 4 fractions & solved Ex 4.1 Q1-Q3"
                                        ),
                                        singleLine = false,
                                        maxLines = 4,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("diary_classwork_input")
                                    )

                                    androidx.compose.runtime.key(activeSchool.id, selectedClass, selectedSection, selectedDateIso, selectedSubject) {
                                        com.example.voice.VoiceInput(hi) {
                                            homeworkText = com.example.voice.appendDictation(homeworkText, it)
                                        }
                                    }
                                    GlassTextField(
                                        value = homeworkText,
                                        onValueChange = { homeworkText = it },
                                        label = p10Label(hi, "गृहकार्य", "Homework"),
                                        placeholder = p10Label(
                                            hi,
                                            "उदा. प्रश्न 4-6 कॉपी में पूरे करें",
                                            "e.g. Complete Ex 4.1 Q4-Q6 in fair notebook"
                                        ),
                                        singleLine = false,
                                        maxLines = 4,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("diary_homework_input")
                                    )

                                    GlassTextField(
                                        value = noteText,
                                        onValueChange = { noteText = it },
                                        label = p10Label(hi, "विशेष नोट (वैकल्पिक)", "Optional Note"),
                                        placeholder = p10Label(
                                            hi,
                                            "उदा. कल टेस्ट होगा / ग्राफ पेपर लाएँ",
                                            "e.g. Bring geometry box tomorrow"
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("diary_note_input")
                                    )

                                    if (launchFlags.liveClassLinksEnabled) {
                                        GlassTextField(
                                            value = meetLinkText,
                                            onValueChange = { meetLinkText = it },
                                            label = p10Label(hi, "ऑनलाइन कक्षा लिंक (वैकल्पिक HTTPS)", "Online Class Link (Optional HTTPS)"),
                                            placeholder = "https://meet.google.com/...",
                                            leadingIcon = Icons.Default.Videocam,
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("diary_meet_link_input")
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                                    ) {
                                        SecondaryButton(
                                            text = if (photoBase64.isBlank()) {
                                                p10Label(hi, "फोटो जोड़ें (वैकल्पिक)", "Attach Photo")
                                            } else {
                                                p10Label(hi, "फोटो बदलें", "Change Photo")
                                            },
                                            onClick = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            leadingIcon = Icons.Default.AddPhotoAlternate,
                                            isHindi = hi,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("diary_attach_photo_btn")
                                        )

                                        if (photoBase64.isNotBlank()) {
                                            val thumbBmp = remember(photoBase64) {
                                                ImageUtils.decodeBase64ToBitmap(photoBase64)
                                            }
                                            if (thumbBmp != null) {
                                                Image(
                                                    bitmap = thumbBmp.asImageBitmap(),
                                                    contentDescription = p10Label(hi, "संलग्न ब्लैकबोर्ड फोटो", "Attached blackboard photo"),
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm))
                                                        .clickable { photoZoomBase64 = photoBase64 }
                                                )
                                            }
                                            IconButton(
                                                onClick = { photoBase64 = "" },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(48.dp)
                                                    .testTag("diary_remove_photo_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = p10Label(hi, "फोटो हटाएँ", "Remove photo"),
                                                    tint = semanticColorsFor(StatusTone.ERROR).content
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = p10Label(
                                            hi,
                                            "सेव करने पर यह डायरी और गृहकार्य जुड़े हुए अभिभावकों के Parent App में भी स्वतः दिखता है।",
                                            "Once saved, homework & diary entries automatically sync to linked parents in the Parent App."
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )

                                    val appFeedback = com.example.ui.design.LocalAppFeedbackHost.current
                                    PrimaryButton(
                                        text = if (editingEntryId != null) {
                                            suiteUiFmt(hi, "{0} डायरी अपडेट करें", "Update {0} Entry", selectedSubject)
                                        } else {
                                            suiteUiFmt(hi, "{0} डायरी सेव करें", "Save {0} Entry", selectedSubject)
                                        },
                                        onClick = {
                                            viewModel.saveClassDiaryEntry(
                                                schoolDocId = activeSchoolDocId,
                                                session = session,
                                                dateIso = selectedDateIso,
                                                className = selectedClass,
                                                section = selectedSection,
                                                subjectName = selectedSubject,
                                                classwork = classworkText,
                                                homework = homeworkText,
                                                note = if (launchFlags.liveClassLinksEnabled) {
                                                    OnlineClassLinkHelper.mergeNoteAndMeetingUrl(noteText, meetLinkText)
                                                } else {
                                                    noteText
                                                },
                                                photoBase64 = photoBase64,
                                                existingEntryId = editingEntryId
                                            ) { ok, msg ->
                                                if (appFeedback != null) {
                                                    if (ok) appFeedback.showSuccess(msg) else appFeedback.showError(msg)
                                                } else {
                                                    viewModel.feedbackController.showResult(ok, msg)
                                                }
                                                if (ok) {
                                                    val nextSubj = availableSubjects.firstOrNull { cand ->
                                                        !cand.equals(selectedSubject, ignoreCase = true) &&
                                                            entriesForClassDate.none { it.subjectName.equals(cand, ignoreCase = true) }
                                                    }
                                                    if (nextSubj != null && editingEntryId == null) {
                                                        selectedSubject = nextSubj
                                                        classworkText = ""
                                                        homeworkText = ""
                                                        noteText = ""
                                                        meetLinkText = ""
                                                        photoBase64 = ""
                                                    }
                                                }
                                            }
                                        },
                                        leadingIcon = Icons.Default.Save,
                                        isHindi = hi,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("diary_save_entry_btn")
                                    )
                                }
                            }
                        }

                        // One-Tap Share / Copy Class Message Preview Card
                        item {
                            val infoPalette = semanticColorsFor(StatusTone.INFO)
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(DesignTokens.Radius.card),
                                tintOverride = infoPalette.container,
                                borderOverride = BorderStroke(1.dp, infoPalette.border)
                            ) {
                                AdaptiveTitleText(
                                    text = suiteUiFmt(hi, "व्हाट्सएप समूह संदेश ({0}-{1} • {2} विषय)", "Class WhatsApp Message ({0}-{1} • {2} subject(s))", selectedClass, selectedSection, entriesForClassDate.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = shareTextForDay,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                                AdaptiveActionRow(
                                    actions = listOf(
                                        AdaptiveActionItem(
                                            id = "diary_copy_msg",
                                            label = p10Label(hi, "कॉपी करें", "Copy Message"),
                                            icon = Icons.Default.ContentCopy,
                                            testTag = "diary_copy_message_btn",
                                            onClick = {
                                                WhatsAppIntentLauncher.copyToClipboard(context, "Class Diary", shareTextForDay)
                                                viewModel.feedbackController.showSuccess(
                                                    p10ResId(R.string.feedback_diary_message_copied, R.string.feedback_diary_message_copied_hi, R.string.feedback_diary_message_copied_en, hi)
                                                )
                                            }
                                        ),
                                        AdaptiveActionItem(
                                            id = "diary_share_msg",
                                            label = p10Label(hi, "शेयर करें", "Share as Message"),
                                            icon = Icons.Default.Share,
                                            testTag = "diary_share_card_btn",
                                            onClick = {
                                                waController.share(
                                                    WhatsAppShareRequest(
                                                        schoolDocId = activeSchoolDocId,
                                                        studentName = "Class $selectedClass-$selectedSection Diary",
                                                        className = selectedClass,
                                                        section = selectedSection,
                                                        messageType = WhatsAppMessageType.DIARY_HOMEWORK,
                                                        contextDetail = "${selectedClass}_${selectedSection}_$selectedDateIso",
                                                        initialMessage = shareTextForDay,
                                                        allowDirectShareWithoutPhone = true,
                                                        promptSentConfirmation = false
                                                    )
                                                )
                                            }
                                        )
                                    ),
                                    collapseToOverflowWhenTight = false
                                )
                            }
                        }

                        classDiaryEntriesSection(
                            entriesForClassDate = entriesForClassDate,
                            selectedDateIso = selectedDateIso,
                            hi = hi,
                            deletedUserUids = uiState.deletedUserUids,
                            liveClassLinksEnabled = launchFlags.liveClassLinksEnabled,
                            canEditOrDelete = { viewModel.canEditOrDeleteDiaryEntry(it) },
                            onZoomPhoto = { photoZoomBase64 = it },
                            onEditEntry = { entry ->
                                selectedSubject = entry.subjectName
                                editingEntryId = entry.id
                                classworkText = entry.classwork
                                homeworkText = entry.homework
                                noteText = OnlineClassLinkHelper.stripMeetingLine(entry.note)
                                meetLinkText = OnlineClassLinkHelper.extractMeetingUrl(entry.note).orEmpty()
                                photoBase64 = entry.photoBase64
                            },
                            onDeleteEntry = { entryPendingDelete = it },
                            onPublishToParentApp = if (uiState.activeOrgId.isNotBlank()) {
                                { entry ->
                                    val bodyText = buildString {
                                        if (entry.homework.isNotBlank()) append(entry.homework.trim())
                                        if (entry.classwork.isNotBlank()) {
                                            if (isNotEmpty()) append("\n")
                                            append("Classwork: ${entry.classwork.trim()}")
                                        }
                                    }.trim().take(450)
                                    if (bodyText.isBlank()) {
                                        viewModel.feedbackController.showError(
                                            p10Label(hi, "प्रकाशित करने से पहले गृहकार्य या कक्षा कार्य लिखें।", "Add homework or classwork before publishing.")
                                        )
                                    } else {
                                        val classTag = listOf(entry.className, entry.section).filter { it.isNotBlank() }.joinToString("-").ifBlank { "General" }
                                        val resource = SuiteStudyResource(
                                            id = UUID.randomUUID().toString().take(8),
                                            kind = SuiteStudyResourceKind.STUDY_CARD,
                                            title = "${entry.subjectName} — ${entry.dateIso.ifBlank { selectedDateIso }}",
                                            subjectOrRoute = classTag,
                                            targetAudience = SuiteTargetAudience.PARENT,
                                            body = bodyText,
                                            quizOptions = emptyList(),
                                            correctOptionIdx = -1,
                                            createdByName = entry.authorName.ifBlank { "Teacher" },
                                            createdAtMs = System.currentTimeMillis()
                                        )
                                        val updated = (listOf(resource) + offlinePrefs.loadStudyResources(uiState.activeOrgId)).take(30)
                                        offlinePrefs.saveStudyResources(uiState.activeOrgId, updated)
                                        coroutineScope.launch {
                                            liveSyncRepo.publishStudyResource(uiState.activeOrgId, resource)
                                                .onSuccess {
                                                    viewModel.feedbackController.showSuccess(
                                                        p10Label(hi, "होमवर्क अभिभावक ऐप पर प्रकाशित हुआ!", "Homework published to Parent App!")
                                                    )
                                                }
                                                .onFailure { err ->
                                                    viewModel.feedbackController.showError(
                                                        p10Label(hi, "प्रकाशन विफल: ${err.message ?: "ऑफ़लाइन"}", "Publish failed: ${err.message ?: "Offline"}")
                                                    )
                                                }
                                        }
                                    }
                                }
                            } else null
                        )
                    }

                    ClassDiaryTab.WEEKLY -> {
                        val weeklyBundle = viewModel.buildWeeklyDiaryBundle(
                            schoolDocId = activeSchoolDocId,
                            session = session,
                            className = selectedClass,
                            section = selectedSection,
                            anyDateInWeekIso = selectedDateIso
                        )
                        classDiaryWeeklySection(
                            weeklyBundle = weeklyBundle,
                            todayIso = todayIso,
                            hi = hi,
                            onShiftWeek = { days ->
                                selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(weeklyBundle.weekStartIso, days)
                            },
                            onExportWeeklyPdf = {
                                viewModel.previewWeeklyClassDiaryPdf(
                                    schoolDocId = activeSchoolDocId,
                                    session = session,
                                    className = selectedClass,
                                    section = selectedSection,
                                    anyDateInWeekIso = selectedDateIso
                                )
                            },
                            onOpenDay = { dayIso ->
                                selectedDateIso = dayIso
                                selectedTabIndex = 0
                            }
                        )
                    }

                    ClassDiaryTab.NOT_WRITTEN -> {
                        val missingSections = uiState.diaryNotWrittenTodayForActiveSchool(todayIso)
                        classDiaryNotWrittenSection(
                            missingSections = missingSections,
                            todayIso = todayIso,
                            hi = hi,
                            onWriteForSection = { missing ->
                                selectedClass = missing.className
                                selectedSection = missing.section
                                selectedDateIso = todayIso
                                selectedTabIndex = 0
                            }
                        )
                    }

                    ClassDiaryTab.HISTORY -> {
                        val historyForClass = uiState.classDiaryHistory.filter {
                            it.schoolId == activeSchoolDocId &&
                                it.className.equals(selectedClass, ignoreCase = true) &&
                                it.section.equals(selectedSection, ignoreCase = true)
                        }.sortedByDescending { it.timestampMs }

                        classDiaryHistorySection(
                            historyForClass = historyForClass,
                            selectedClass = selectedClass,
                            selectedSection = selectedSection,
                            deletedUserUids = uiState.deletedUserUids,
                            hi = hi,
                            totalLoadedCount = uiState.classDiaryHistory.size,
                            hasMoreFromServer = uiState.hasMoreClassDiaryHistory,
                            isLoadingMore = uiState.isLoadingMoreClassDiaryHistory,
                            pagesLoaded = uiState.classDiaryHistoryPagesLoaded,
                            exhausted = uiState.classDiaryHistoryExhausted,
                            isOnline = uiState.isOnline,
                            onLoadOlder = { viewModel.loadMoreClassDiaryHistory() }
                        )
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    entryPendingDelete?.let { entry ->
        DiaryDeleteEntryDialog(
            entry = entry,
            hi = hi,
            viewModel = viewModel,
            onDismiss = { entryPendingDelete = null }
        )
    }

    // Photo Zoom Dialog
    photoZoomBase64?.let { b64 ->
        DiaryPhotoZoomDialog(
            photoBase64 = b64,
            hi = hi,
            onDismiss = { photoZoomBase64 = null }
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

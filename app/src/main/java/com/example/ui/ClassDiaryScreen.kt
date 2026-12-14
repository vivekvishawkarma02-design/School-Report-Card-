package com.example.ui

import android.content.Intent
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AuthorDisplayHelper
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdayPersonType
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.WhatsAppMessageType
import com.example.util.WhatsAppIntentLauncher
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import com.example.util.BirthdayCardRenderBundle
import com.example.util.DiaryAndBirthdayPdfGenerator
import com.example.util.ImageUtils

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
    val clipboard = LocalClipboardManager.current
    val hi = uiState.phase10HindiLabels
    val waController = rememberWhatsAppShareController(uiState, viewModel)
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
                    title = p10Label(hi, "कक्षा डायरी (Class Diary)", "Class Diary"),
                    onNavigationClick = onBack,
                    backTestTag = "class_diary_back_btn"
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.xl),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "No Access",
                                tint = colors.negativeAmount,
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
                                    "कृपया स्कूल स्वामी (Owner) से 'Class Diary' अनुमति या अपनी कक्षा/विषय असाइनमेंट जाँचने के लिए कहें।",
                                    "Please ask your school Owner to grant Class Diary access or assign your class/subject."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                            GlassButton(
                                text = p10Label(hi, "वापस जाएँ", "Go Back"),
                                onClick = onBack,
                                variant = GlassButtonVariant.Primary,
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
    var photoBase64 by remember { mutableStateOf("") }
    var editingEntryId by remember { mutableStateOf<String?>(null) }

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
            noteText = existing.note
            photoBase64 = existing.photoBase64
        } else if (editingEntryId != null) {
            editingEntryId = null
            classworkText = ""
            homeworkText = ""
            noteText = ""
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
                    if (hi) R.string.feedback_diary_photo_attached_hi else R.string.feedback_diary_photo_attached_en
                )
            } else {
                viewModel.feedbackController.showError(
                    if (hi) R.string.feedback_diary_photo_failed_hi else R.string.feedback_diary_photo_failed_en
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
                title = p10Label(hi, "कक्षा डायरी (Class Diary)", "Class Diary"),
                subtitle = "${activeSchool.name} • $session • $selectedClass-$selectedSection",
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

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                // Class, Section, and Date Selector Card
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                                        label = p10Label(hi, "कक्षा (Class)", "Class"),
                                        selectedValue = selectedClass,
                                        options = allClasses,
                                        onSelect = { cls ->
                                            selectedClass = cls
                                            viewModel.selectClass(cls)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "सेक्शन (Section)", "Section"),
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
                                        label = p10Label(hi, "कक्षा (Class)", "Class"),
                                        selectedValue = selectedClass,
                                        options = allClasses,
                                        onSelect = { cls ->
                                            selectedClass = cls
                                            viewModel.selectClass(cls)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactDropdownSelector(
                                        label = p10Label(hi, "सेक्शन (Section)", "Section"),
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
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = "-1d",
                                onClick = {
                                    selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(selectedDateIso, -1)
                                },
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier.testTag("diary_prev_day_btn")
                            )
                            GlassSurface(
                                shape = RoundedCornerShape(10.dp),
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
                                GlassButton(
                                    text = p10Label(hi, "आज", "Today"),
                                    onClick = { selectedDateIso = todayIso },
                                    variant = GlassButtonVariant.Text,
                                    modifier = Modifier.testTag("diary_today_btn")
                                )
                            }
                            GlassButton(
                                text = "+1d",
                                onClick = {
                                    selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(selectedDateIso, 1)
                                },
                                variant = GlassButtonVariant.Secondary,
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
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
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
                                        GlassButton(
                                            text = p10Label(hi, "नया लिखें", "Clear / New"),
                                            onClick = {
                                                editingEntryId = null
                                                classworkText = ""
                                                homeworkText = ""
                                                noteText = ""
                                                photoBase64 = ""
                                            },
                                            variant = GlassButtonVariant.Text
                                        )
                                    }
                                }

                                Text(
                                    text = p10Label(hi, "विषय चुनें (Subject):", "Pick Subject:"),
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
                                        shape = RoundedCornerShape(10.dp),
                                        tintOverride = colors.warningMoneyDueContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "आप केवल अपनी आवंटित कक्षा और विषय ($selectedClass-$selectedSection • $selectedSubject) के लिए डायरी लिख सकते हैं।",
                                                "You have view-only access for $selectedClass-$selectedSection ($selectedSubject). Assigned teachers or the Owner can write entries."
                                            ),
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
                                            "आज क्या पढ़ाया गया (Classwork)",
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

                                    GlassTextField(
                                        value = homeworkText,
                                        onValueChange = { homeworkText = it },
                                        label = p10Label(hi, "गृहकार्य (Homework)", "Homework"),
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
                                        label = p10Label(hi, "विशेष नोट (Optional Note)", "Optional Note"),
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

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                    ) {
                                        GlassButton(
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
                                            variant = GlassButtonVariant.Secondary,
                                            leadingIcon = Icons.Default.AddPhotoAlternate,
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
                                                    contentDescription = "Attached blackboard photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(RoundedCornerShape(8.dp))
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
                                                    contentDescription = "Remove photo",
                                                    tint = colors.negativeAmount
                                                )
                                            }
                                        }
                                    }

                                    val appFeedback = com.example.ui.design.LocalAppFeedbackHost.current
                                    GlassButton(
                                        text = if (editingEntryId != null) {
                                            p10Label(hi, "$selectedSubject डायरी अपडेट करें", "Update $selectedSubject Entry")
                                        } else {
                                            p10Label(hi, "$selectedSubject डायरी सेव करें", "Save $selectedSubject Entry")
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
                                                note = noteText,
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
                                                        photoBase64 = ""
                                                    }
                                                }
                                            }
                                        },
                                        leadingIcon = Icons.Default.Save,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("diary_save_entry_btn")
                                    )
                                }
                            }
                        }

                        // One-Tap Share / Copy Class Message Preview Card
                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                tintOverride = colors.secondaryContainer.copy(alpha = 0.55f)
                            ) {
                                AdaptiveTitleText(
                                    text = p10Label(
                                        hi,
                                        "व्हाट्सएप समूह संदेश ($selectedClass-$selectedSection • ${entriesForClassDate.size} विषय)",
                                        "Class WhatsApp Message ($selectedClass-$selectedSection • ${entriesForClassDate.size} subject(s))"
                                    ),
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
                                                    if (hi) R.string.feedback_diary_message_copied_hi else R.string.feedback_diary_message_copied_en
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

                        // Entries List for Selected Class & Date
                        item {
                            AdaptiveTitleText(
                                text = p10Label(
                                    hi,
                                    "$selectedDateIso की डायरी प्रविष्टियाँ (${entriesForClassDate.size})",
                                    "Diary Entries for $selectedDateIso (${entriesForClassDate.size})"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }

                        if (entriesForClassDate.isEmpty()) {
                            item {
                                EmptyState(
                                    title = p10Label(hi, "कोई डायरी नहीं", "No diary entries yet"),
                                    message = p10Label(
                                        hi,
                                        "इस तारीख के लिए अभी तक कोई डायरी नहीं लिखी गई है। ऊपर विषय चुनकर लिखें।",
                                        "No diary entries written for this class and date yet."
                                    ),
                                    icon = Icons.Default.MenuBook
                                )
                            }
                        } else {
                            items(entriesForClassDate, key = { it.id }) { entry ->
                                val canModify = viewModel.canEditOrDeleteDiaryEntry(entry)
                                val authorDisplay = AuthorDisplayHelper.resolveAuthorName(
                                    authorUid = entry.authorUid,
                                    storedName = entry.authorName,
                                    deletedUserUids = uiState.deletedUserUids
                                )
                                val subjSlug = entry.subjectName.lowercase().replace(" ", "_")
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("diary_entry_card_$subjSlug")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = entry.subjectName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.primaryAccent,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (entry.editHistory.isNotEmpty()) {
                                            Surface(
                                                color = colors.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = p10Label(
                                                        hi,
                                                        "${entry.editHistory.size} बार संशोधित",
                                                        "Edited ${entry.editHistory.size}x"
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (entry.classwork.isNotBlank()) {
                                        Text(
                                            text = "${p10Label(hi, "कक्षा कार्य (CW)", "Classwork")}: ${entry.classwork}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textPrimary
                                        )
                                    }
                                    if (entry.homework.isNotBlank()) {
                                        Text(
                                            text = "${p10Label(hi, "गृहकार्य (HW)", "Homework")}: ${entry.homework}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textPrimary
                                        )
                                    }
                                    if (entry.note.isNotBlank()) {
                                        Text(
                                            text = "${p10Label(hi, "नोट", "Note")}: ${entry.note}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.secondaryAccent
                                        )
                                    }

                                    if (entry.photoBase64.isNotBlank()) {
                                        val entryBmp = remember(entry.photoBase64) {
                                            ImageUtils.decodeBase64ToBitmap(entry.photoBase64)
                                        }
                                        if (entryBmp != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { photoZoomBase64 = entry.photoBase64 }
                                                    .padding(vertical = 4.dp)
                                            ) {
                                                Image(
                                                    bitmap = entryBmp.asImageBitmap(),
                                                    contentDescription = "Blackboard or homework photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                )
                                                Text(
                                                    text = p10Label(
                                                        hi,
                                                        "ब्लैकबोर्ड/होमवर्क फोटो बड़ा देखने के लिए टैप करें",
                                                        "Tap to view blackboard/homework photo"
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = colors.primaryAccent
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = colors.glassSubtleBorder)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = p10Label(hi, "लेखक: $authorDisplay", "By: $authorDisplay"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!canModify) {
                                            Text(
                                                text = p10Label(hi, "केवल लेखक/स्वामी बदल सकते हैं", "Author/Owner only"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }

                                    if (canModify) {
                                        AdaptiveActionRow(
                                            actions = listOf(
                                                AdaptiveActionItem(
                                                    id = "diary_edit_$subjSlug",
                                                    label = p10Label(hi, "बदलें", "Edit"),
                                                    icon = Icons.Default.Edit,
                                                    testTag = "diary_edit_btn_$subjSlug",
                                                    onClick = {
                                                        selectedSubject = entry.subjectName
                                                        editingEntryId = entry.id
                                                        classworkText = entry.classwork
                                                        homeworkText = entry.homework
                                                        noteText = entry.note
                                                        photoBase64 = entry.photoBase64
                                                    }
                                                ),
                                                AdaptiveActionItem(
                                                    id = "diary_del_$subjSlug",
                                                    label = p10Label(hi, "हटाएँ", "Delete"),
                                                    icon = Icons.Default.Delete,
                                                    isDestructive = true,
                                                    testTag = "diary_delete_btn_$subjSlug",
                                                    onClick = { entryPendingDelete = entry }
                                                )
                                            ),
                                            collapseToOverflowWhenTight = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ClassDiaryTab.WEEKLY -> {
                        val weeklyBundle = viewModel.buildWeeklyDiaryBundle(
                            schoolDocId = activeSchoolDocId,
                            session = session,
                            className = selectedClass,
                            section = selectedSection,
                            anyDateInWeekIso = selectedDateIso
                        )

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                AdaptiveActionRow(
                                    actions = listOf(
                                        AdaptiveActionItem(
                                            id = "diary_prev_week",
                                            label = p10Label(hi, "◀ पिछला सप्ताह", "◀ Prev Week"),
                                            onClick = {
                                                selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(weeklyBundle.weekStartIso, -7)
                                            }
                                        ),
                                        AdaptiveActionItem(
                                            id = "diary_next_week",
                                            label = p10Label(hi, "अगला सप्ताह ▶", "Next Week ▶"),
                                            onClick = {
                                                selectedDateIso = DiaryAndBirthdayEngine.shiftDateIso(weeklyBundle.weekStartIso, 7)
                                            }
                                        )
                                    ),
                                    collapseToOverflowWhenTight = false
                                )
                                Text(
                                    text = "${weeklyBundle.weekStartIso} – ${weeklyBundle.weekEndIso}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                GlassButton(
                                    text = p10Label(
                                        hi,
                                        "साप्ताहिक डायरी A4 PDF (${weeklyBundle.totalEntries})",
                                        "Weekly Diary A4 PDF (${weeklyBundle.totalEntries})"
                                    ),
                                    onClick = {
                                        viewModel.previewWeeklyClassDiaryPdf(
                                            schoolDocId = activeSchoolDocId,
                                            session = session,
                                            className = selectedClass,
                                            section = selectedSection,
                                            anyDateInWeekIso = selectedDateIso
                                        )
                                    },
                                    leadingIcon = Icons.Default.PictureAsPdf,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("diary_weekly_tab_pdf_btn")
                                )
                            }
                        }

                        items(weeklyBundle.daysByDate.entries.toList(), key = { it.key }) { (dayIso, dayEntries) ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderOverride = if (dayIso == todayIso) {
                                    BorderStroke(1.5.dp, colors.primaryAccent)
                                } else null
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$dayIso (${DiaryAndBirthdayEngine.dayOfWeekShortLabel(dayIso, hi)})",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlassButton(
                                        text = p10Label(hi, "इस दिन खोलें", "Open Day"),
                                        onClick = {
                                            selectedDateIso = dayIso
                                            selectedTabIndex = 0
                                        },
                                        variant = GlassButtonVariant.Text
                                    )
                                }
                                if (dayEntries.isEmpty()) {
                                    Text(
                                        text = p10Label(hi, "कोई डायरी प्रविष्टि नहीं", "No diary entries"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                } else {
                                    dayEntries.forEach { e ->
                                        GlassSurface(
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "${e.subjectName} • ${e.authorName}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary
                                                )
                                                if (e.classwork.isNotBlank()) {
                                                    Text(
                                                        text = "CW: ${e.classwork}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textPrimary
                                                    )
                                                }
                                                if (e.homework.isNotBlank()) {
                                                    Text(
                                                        text = "HW: ${e.homework}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = colors.textPrimary
                                                    )
                                                }
                                                if (e.note.isNotBlank()) {
                                                    Text(
                                                        text = "Note: ${e.note}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.secondaryAccent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ClassDiaryTab.NOT_WRITTEN -> {
                        val missingSections = uiState.diaryNotWrittenTodayForActiveSchool(todayIso)
                        item {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                tintOverride = if (missingSections.isEmpty()) {
                                    colors.positiveAmountContainer
                                } else {
                                    colors.warningMoneyDueContainer
                                }
                            ) {
                                Text(
                                    text = if (missingSections.isEmpty()) {
                                        p10Label(hi, "✓ आज सभी कक्षाओं की डायरी लिखी जा चुकी है!", "✓ All classes have diary entries written today ($todayIso)!")
                                    } else {
                                        p10Label(
                                            hi,
                                            "आज ($todayIso) ${missingSections.size} कक्षा/सेक्शन में डायरी नहीं लिखी गई है",
                                            "Diary not written today ($todayIso) in ${missingSections.size} class-section(s)"
                                        )
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (missingSections.isEmpty()) colors.positiveAmount else colors.warningMoneyDue
                                )
                                Text(
                                    text = p10Label(
                                        hi,
                                        "केवल स्कूल स्वामी (Owner) को यह सूची दिखाई देती है। किसी कक्षा पर टैप करके तुरंत डायरी खोलें।",
                                        "Visible to the school Owner. Tap any class below to open its diary for today."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        items(missingSections, key = { "${it.className}_${it.section}" }) { missing ->
                            val ctName = missing.classTeacherName
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("diary_missing_card_${missing.className}_${missing.section}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${missing.className}-${missing.section}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = buildString {
                                                append(
                                                    p10Label(
                                                        hi,
                                                        "${missing.activeStudentCount} सक्रिय छात्र",
                                                        "${missing.activeStudentCount} active students"
                                                    )
                                                )
                                                if (ctName.isNotBlank()) {
                                                    append(" • CT: $ctName")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(spacing.sm))
                                    GlassButton(
                                        text = p10Label(hi, "डायरी लिखें", "Write Diary"),
                                        onClick = {
                                            selectedClass = missing.className
                                            selectedSection = missing.section
                                            selectedDateIso = todayIso
                                            selectedTabIndex = 0
                                        }
                                    )
                                }
                            }
                        }
                    }

                    ClassDiaryTab.HISTORY -> {
                        val historyForClass = uiState.classDiaryHistory.filter {
                            it.schoolId == activeSchoolDocId &&
                                it.className.equals(selectedClass, ignoreCase = true) &&
                                it.section.equals(selectedSection, ignoreCase = true)
                        }.sortedByDescending { it.timestampMs }

                        item {
                            AdaptiveTitleText(
                                text = p10Label(
                                    hi,
                                    "$selectedClass-$selectedSection का डायरी संशोधन इतिहास (${historyForClass.size})",
                                    "Diary Revision & Deletion History for $selectedClass-$selectedSection (${historyForClass.size})"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary
                            )
                        }

                        if (historyForClass.isEmpty()) {
                            item {
                                EmptyState(
                                    title = p10Label(hi, "कोई इतिहास नहीं", "No history yet"),
                                    message = p10Label(
                                        hi,
                                        "इस कक्षा के लिए अभी तक कोई डायरी इतिहास रिकॉर्ड नहीं है।",
                                        "No diary history records for this class-section yet."
                                    ),
                                    icon = Icons.Default.MenuBook
                                )
                            }
                        } else {
                            items(historyForClass, key = { it.id }) { h ->
                                val actorDisplay = AuthorDisplayHelper.resolveAuthorName(
                                    authorUid = h.actorUid,
                                    storedName = h.actorName,
                                    deletedUserUids = uiState.deletedUserUids
                                )
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(h.dateIso, hi)} • ${h.subjectName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            color = when (h.action) {
                                                "DELETED" -> colors.negativeAmountContainer
                                                "EDITED" -> colors.warningMoneyDueContainer
                                                else -> colors.positiveAmountContainer
                                            },
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = h.action,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = when (h.action) {
                                                    "DELETED" -> colors.negativeAmount
                                                    "EDITED" -> colors.warningMoneyDue
                                                    else -> colors.positiveAmount
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (h.classwork.isNotBlank()) {
                                        Text("CW: ${h.classwork}", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                    }
                                    if (h.homework.isNotBlank()) {
                                        Text("HW: ${h.homework}", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
                                    }
                                    if (h.previousClasswork.isNotBlank() || h.previousHomework.isNotBlank()) {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "पहले: CW='${h.previousClasswork}' | HW='${h.previousHomework}'",
                                                "Previous: CW='${h.previousClasswork}' | HW='${h.previousHomework}'"
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Text(
                                        text = p10Label(hi, "द्वारा: $actorDisplay", "By: $actorDisplay"),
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

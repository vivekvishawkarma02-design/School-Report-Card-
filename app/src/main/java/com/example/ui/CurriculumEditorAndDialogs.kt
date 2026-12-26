package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.ChapterStatus
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumCsvImportResult
import com.example.domain.CurriculumDateMath
import com.example.domain.CurriculumLimits
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumTemplateRecord
import com.example.domain.CurriculumThresholdSettings
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.util.UUID

// =============================================================================
// CHAPTER PROGRESS DIALOG (Teacher & Manager)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumChapterProgressDialog(
    plan: CurriculumPlanRecord,
    chapter: CurriculumChapter,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (ChapterStatus, String, String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var status by remember(chapter.id) { mutableStateOf(chapter.status) }
    var completedDate by remember(chapter.id) {
        mutableStateOf(
            chapter.actualCompletedDate.ifBlank { CurriculumDateMath.todayIstIso() }
        )
    }
    var teacherNote by remember(chapter.id) { mutableStateOf(chapter.teacherNote) }

    val dateValid = status != ChapterStatus.COMPLETED ||
        CurriculumDateMath.isDateWithinSession(completedDate.trim(), plan.session)

    GlassDialog(
        onDismissRequest = onDismiss,
        title = "${chapter.order}. ${chapter.title}",
        subtitle = "Class ${plan.className} • ${plan.subjectName}",
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = dateValid,
        confirmTestTag = "curriculum_progress_save_btn",
        onConfirm = {
            onSave(
                status,
                if (status == ChapterStatus.COMPLETED) completedDate.trim() else "",
                teacherNote.trim().take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text(
                text = p10Label(isHindi, "अध्याय की स्थिति", "Chapter Status"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                ChapterStatus.entries.forEach { st ->
                    GlassChip(
                        label = p10Label(isHindi, st.labelHi, st.labelEn),
                        selected = status == st,
                        onClick = { status = st }
                    )
                }
            }

            if (status == ChapterStatus.COMPLETED) {
                GlassTextField(
                    value = completedDate,
                    onValueChange = { completedDate = it },
                    label = p10Label(isHindi, "पूर्ण होने की तिथि", "Completed Date"),
                    placeholder = CurriculumDateMath.todayIstIso(),
                    isError = !dateValid,
                    supportingText = if (!dateValid) {
                        p10Label(
                            isHindi,
                            "सत्र ${plan.session} के भीतर मान्य तिथि दर्ज करें",
                            "Enter a valid date within session ${plan.session}"
                        )
                    } else null
                )
            }

            GlassTextField(
                value = teacherNote,
                onValueChange = { teacherNote = it.take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH) },
                label = p10Label(
                    isHindi,
                    "शिक्षक नोट (${teacherNote.length}/${CurriculumLimits.MAX_TEACHER_NOTE_LENGTH})",
                    "Teacher Note (${teacherNote.length}/${CurriculumLimits.MAX_TEACHER_NOTE_LENGTH})"
                ),
                singleLine = false,
                maxLines = 3
            )
        }
    }
}

// =============================================================================
// CREATE NEW PLAN DIALOG
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumCreatePlanDialog(
    schoolDocId: String,
    session: String,
    availableClasses: List<String>,
    subjectsForClass: (String) -> List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var className by remember { mutableStateOf(availableClasses.firstOrNull().orEmpty()) }
    var subjectName by remember { mutableStateOf("") }
    val classSubjects = remember(className) {
        if (className.isBlank()) emptyList() else subjectsForClass(className)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "नई पाठ्यक्रम योजना", "New Curriculum Plan"),
        subtitle = "${p10Label(isHindi, "सत्र", "Session")} $session",
        confirmLabel = p10Label(isHindi, "बनाएँ / खोलें", "Create / Open"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = className.isNotBlank() && subjectName.isNotBlank(),
        onConfirm = { onCreate(className.trim(), subjectName.trim()) }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (availableClasses.isNotEmpty()) {
                Text(
                    text = p10Label(isHindi, "कक्षा चुनें", "Select Class"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    availableClasses.forEach { cls ->
                        GlassChip(
                            label = cls,
                            selected = className == cls,
                            onClick = { className = cls }
                        )
                    }
                }
            }
            GlassTextField(
                value = className,
                onValueChange = { className = it.take(80) },
                label = p10Label(isHindi, "कक्षा का नाम (कोई भी बोर्ड/वर्ग)", "Class Name (any board/grade)")
            )

            if (classSubjects.isNotEmpty()) {
                Text(
                    text = p10Label(isHindi, "विषय चुनें", "Select Subject"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    classSubjects.forEach { sub ->
                        GlassChip(
                            label = sub,
                            selected = subjectName == sub,
                            onClick = { subjectName = sub }
                        )
                    }
                }
            }
            GlassTextField(
                value = subjectName,
                onValueChange = { subjectName = it.take(80) },
                label = p10Label(isHindi, "विषय का नाम", "Subject Name")
            )
        }
    }
}

// =============================================================================
// ADD / EDIT CHAPTER DIALOG
// =============================================================================

@Composable
fun CurriculumChapterEditDialog(
    existingChapter: CurriculumChapter?,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (CurriculumChapter) -> Unit
) {
    val spacing = AppTheme.spacing
    var title by remember(existingChapter?.id) { mutableStateOf(existingChapter?.title.orEmpty()) }
    var topicsRaw by remember(existingChapter?.id) {
        mutableStateOf(existingChapter?.topics?.joinToString("; ").orEmpty())
    }
    var startDate by remember(existingChapter?.id) { mutableStateOf(existingChapter?.plannedStartDate.orEmpty()) }
    var endDate by remember(existingChapter?.id) { mutableStateOf(existingChapter?.plannedEndDate.orEmpty()) }
    var periodsRaw by remember(existingChapter?.id) {
        val planned = existingChapter?.plannedPeriods ?: 0
        mutableStateOf(if (planned > 0) planned.toString() else "")
    }

    val startOk = startDate.isBlank() || CurriculumDateMath.isValidIsoDate(startDate.trim())
    val endOk = endDate.isBlank() || CurriculumDateMath.isValidIsoDate(endDate.trim())
    val orderOk = startDate.isBlank() || endDate.isBlank() ||
        ((CurriculumDateMath.parseIsoToEpochDay(startDate.trim()) ?: 0L) <=
            (CurriculumDateMath.parseIsoToEpochDay(endDate.trim()) ?: Long.MAX_VALUE))
    val periodsVal = periodsRaw.trim().toIntOrNull() ?: 0
    val periodsOk = periodsRaw.isBlank() || (periodsVal in 0..CurriculumLimits.MAX_PLANNED_PERIODS)
    val canSave = title.isNotBlank() && startOk && endOk && orderOk && periodsOk

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (existingChapter == null) {
            p10Label(isHindi, "नया अध्याय जोड़ें", "Add Chapter / Unit")
        } else {
            p10Label(isHindi, "अध्याय संपादित करें", "Edit Chapter / Unit")
        },
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = canSave,
        onConfirm = {
            val topics = topicsRaw
                .split(';', '\n')
                .map { it.trim().take(CurriculumLimits.MAX_TOPIC_LENGTH) }
                .filter { it.isNotBlank() }
                .take(CurriculumLimits.MAX_TOPICS_PER_CHAPTER)
            val base = existingChapter ?: CurriculumChapter(
                id = "ch_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                order = 1,
                title = title.trim()
            )
            onSave(
                base.copy(
                    title = title.trim().take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH),
                    topics = topics,
                    plannedStartDate = startDate.trim(),
                    plannedEndDate = endDate.trim(),
                    plannedPeriods = periodsVal.coerceIn(0, CurriculumLimits.MAX_PLANNED_PERIODS)
                ).normalized(base.order)
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = title,
                onValueChange = { title = it.take(CurriculumLimits.MAX_CHAPTER_TITLE_LENGTH) },
                label = p10Label(isHindi, "अध्याय / इकाई का नाम *", "Chapter / Unit Title *")
            )
            GlassTextField(
                value = topicsRaw,
                onValueChange = { topicsRaw = it },
                label = p10Label(isHindi, "उप-विषय (; से अलग, अधिकतम 20)", "Topics (separate with ; max 20)"),
                singleLine = false,
                maxLines = 3
            )
            GlassTextField(
                value = startDate,
                onValueChange = { startDate = it },
                label = p10Label(isHindi, "प्रारंभ तिथि (वैकल्पिक)", "Planned Start (optional)"),
                placeholder = CurriculumDateMath.todayIstIso(),
                isError = !startOk
            )
            GlassTextField(
                value = endDate,
                onValueChange = { endDate = it },
                label = p10Label(isHindi, "समाप्ति तिथि (वैकल्पिक)", "Planned End (optional)"),
                placeholder = CurriculumDateMath.todayIstIso(),
                isError = !endOk || !orderOk,
                supportingText = if (!orderOk) {
                    p10Label(isHindi, "समाप्ति तिथि प्रारंभ तिथि के बाद होनी चाहिए", "End date must be on or after start date")
                } else null
            )
            GlassTextField(
                value = periodsRaw,
                onValueChange = { periodsRaw = it.filter { ch -> ch.isDigit() }.take(3) },
                label = p10Label(isHindi, "अनुमानित कालांश", "Planned Periods (optional)"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = !periodsOk
            )
        }
    }
}

// =============================================================================
// COPY PLAN / "COPY LAST YEAR" DIALOG
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumCopyPlanDialog(
    allPlans: List<CurriculumPlanRecord>,
    preselectedPlan: CurriculumPlanRecord?,
    activeSession: String,
    availableClasses: List<String>,
    subjectsForClass: (String) -> List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onCopy: (CurriculumPlanRecord, String, String, String, Int, Int) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var sourcePlan by remember(preselectedPlan) {
        mutableStateOf(preselectedPlan ?: allPlans.firstOrNull())
    }
    var targetSession by remember { mutableStateOf(activeSession) }
    var targetClass by remember(sourcePlan) {
        mutableStateOf(sourcePlan?.className ?: availableClasses.firstOrNull().orEmpty())
    }
    var targetSubject by remember(sourcePlan) {
        mutableStateOf(sourcePlan?.subjectName.orEmpty())
    }
    var shiftYearsRaw by remember { mutableStateOf("1") }
    var shiftDaysRaw by remember { mutableStateOf("0") }

    val canCopy = sourcePlan != null &&
        targetSession.isNotBlank() &&
        targetClass.isNotBlank() &&
        targetSubject.isNotBlank()

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "योजना कॉपी करें (पिछला वर्ष / अन्य कक्षा)", "Copy Curriculum Plan"),
        subtitle = p10Label(
            isHindi,
            "तिथियाँ स्वतः शिफ्ट होंगी और प्रगति नए सत्र के लिए रीसेट होगी।",
            "Planned dates shift automatically; completion progress starts fresh."
        ),
        confirmLabel = p10Label(isHindi, "कॉपी बनाएँ", "Copy Plan"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = canCopy,
        onConfirm = {
            val src = sourcePlan ?: return@GlassDialog
            onCopy(
                src,
                targetSession.trim(),
                targetClass.trim(),
                targetSubject.trim(),
                shiftYearsRaw.toIntOrNull() ?: 0,
                shiftDaysRaw.toIntOrNull() ?: 0
            )
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (allPlans.isEmpty()) {
                Text(
                    text = p10Label(isHindi, "कॉपी करने के लिए कोई मौजूदा योजना नहीं है।", "No existing plans available to copy."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                Text(
                    text = p10Label(isHindi, "स्रोत योजना चुनें", "Source Plan"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    allPlans.take(12).forEach { p ->
                        GlassChip(
                            label = "${p.className} ${p.subjectName} (${p.session})",
                            selected = sourcePlan?.id == p.id,
                            onClick = {
                                sourcePlan = p
                                targetClass = p.className
                                targetSubject = p.subjectName
                            }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "+1 वर्ष (पिछले वर्ष से)", "+1 Year (Copy last year)"),
                        selected = shiftYearsRaw == "1" && shiftDaysRaw == "0",
                        onClick = {
                            shiftYearsRaw = "1"
                            shiftDaysRaw = "0"
                        }
                    )
                    GlassChip(
                        label = p10Label(isHindi, "समान तिथियाँ (0)", "Keep Same Dates (0)"),
                        selected = shiftYearsRaw == "0" && shiftDaysRaw == "0",
                        onClick = {
                            shiftYearsRaw = "0"
                            shiftDaysRaw = "0"
                        }
                    )
                }

                GlassTextField(
                    value = targetSession,
                    onValueChange = { targetSession = it },
                    label = p10Label(isHindi, "लक्ष्य सत्र (जैसे 2026-27)", "Target Session (e.g. 2026-27)")
                )
                GlassTextField(
                    value = targetClass,
                    onValueChange = { targetClass = it },
                    label = p10Label(isHindi, "लक्ष्य कक्षा", "Target Class")
                )
                GlassTextField(
                    value = targetSubject,
                    onValueChange = { targetSubject = it },
                    label = p10Label(isHindi, "लक्ष्य विषय", "Target Subject")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Column(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = shiftYearsRaw,
                            onValueChange = { shiftYearsRaw = it.filter { c -> c.isDigit() || c == '-' }.take(3) },
                            label = p10Label(isHindi, "वर्ष शिफ्ट", "Shift Years")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = shiftDaysRaw,
                            onValueChange = { shiftDaysRaw = it.filter { c -> c.isDigit() || c == '-' }.take(4) },
                            label = p10Label(isHindi, "दिन शिफ्ट", "Shift Days")
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// CSV IMPORT DIALOG (UTF-8 BOM, Hindi, RFC-4180, Row Errors, Idempotent)
// =============================================================================

@Composable
fun CurriculumCsvImportDialog(
    session: String,
    isHindi: Boolean,
    onPreview: (String) -> CurriculumCsvImportResult,
    onImport: (CurriculumCsvImportResult, (Int, String?) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var rawCsv by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<CurriculumCsvImportResult?>(null) }
    var importBusy by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    rawCsv = text
                    preview = onPreview(text)
                    importError = null
                }
            }.onFailure { err ->
                importError = err.message ?: "Could not read selected file."
            }
        }
    }

    val sampleCsv = remember {
        "class,subject,chapter_order,chapter_title,topics,planned_start,planned_end,planned_periods\n" +
            "Class 6,Mathematics,1,Whole Numbers,\"Place value; Number line; Properties\",2026-04-06,2026-04-20,10\n" +
            "Class 6,हिन्दी,1,भाषा और व्याकरण,\"वर्णमाला; संज्ञा; सर्वनाम\",2026-04-06,2026-04-18,8"
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "CSV से पाठ्यक्रम इम्पोर्ट", "Import Curriculum CSV"),
        subtitle = p10Label(
            isHindi,
            "सत्र $session • दोबारा इम्पोर्ट करने पर शिक्षक की प्रगति सुरक्षित रहती है।",
            "Session $session • Re-importing preserves existing teacher progress."
        ),
        confirmLabel = if (importBusy) {
            p10Label(isHindi, "इम्पोर्ट हो रहा है…", "Importing…")
        } else {
            p10Label(isHindi, "मान्य पंक्तियाँ इम्पोर्ट करें", "Import Valid Rows")
        },
        dismissLabel = p10Label(isHindi, "बंद करें", "Close"),
        confirmEnabled = !importBusy && (preview?.plans?.isNotEmpty() == true),
        onConfirm = {
            val res = preview ?: return@GlassDialog
            importBusy = true
            importError = null
            onImport(res) { savedCount, err ->
                importBusy = false
                if (err != null) importError = err
                else if (savedCount == 0) importError = "No plans imported."
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                GlassButton(
                    text = p10Label(isHindi, "CSV फ़ाइल चुनें", "Pick CSV File"),
                    onClick = { filePicker.launch(arrayOf("text/*", "text/csv", "application/octet-stream")) },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.UploadFile
                )
                GlassButton(
                    text = p10Label(isHindi, "उदाहरण भरें", "Load Sample"),
                    onClick = {
                        rawCsv = sampleCsv
                        preview = onPreview(sampleCsv)
                        importError = null
                    },
                    variant = GlassButtonVariant.Text
                )
            }

            GlassTextField(
                value = rawCsv,
                onValueChange = {
                    rawCsv = it
                    preview = if (it.isBlank()) null else onPreview(it)
                    importError = null
                },
                label = p10Label(
                    isHindi,
                    "CSV टेक्स्ट पेस्ट करें (हिन्दी समर्थित)",
                    "Paste CSV content (UTF-8 & Hindi supported)"
                ),
                singleLine = false,
                maxLines = 5
            )

            importError?.let { err ->
                StatusMessageBox(tone = StatusMessageTone.DANGER, message = err)
            }

            preview?.let { res ->
                StatusMessageBox(
                    tone = if (res.errors.isEmpty()) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                    title = p10Label(
                        isHindi,
                        "मान्य: ${res.plans.size} योजनाएँ (${res.validChapterCount} अध्याय) • त्रुटियाँ: ${res.errors.size}",
                        "Valid: ${res.plans.size} plan(s) (${res.validChapterCount} chapters) • Errors: ${res.errors.size}"
                    ),
                    message = if (res.preservedProgressCount > 0) {
                        p10Label(
                            isHindi,
                            "${res.preservedProgressCount} मौजूदा अध्यायों की प्रगति सुरक्षित रखी जाएगी।",
                            "Progress preserved on ${res.preservedProgressCount} existing chapter(s)."
                        )
                    } else null
                )
                if (res.errors.isNotEmpty()) {
                    res.errors.take(6).forEach { e ->
                        Text(
                            text = "Row ${e.rowNumber}: ${p10Label(isHindi, e.messageHi, e.messageEn)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.negativeAmount
                        )
                    }
                    if (res.errors.size > 6) {
                        Text(
                            text = "+ ${res.errors.size - 6} more error(s)…",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// SCHOOL TEMPLATES DIALOG & SAVE TEMPLATE DIALOG
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculumTemplatesDialog(
    templates: List<CurriculumTemplateRecord>,
    availableClasses: List<String>,
    subjectsForClass: (String) -> List<String>,
    isHindi: Boolean,
    onApply: (CurriculumTemplateRecord, String, String, (Boolean, String?) -> Unit) -> Unit,
    onDelete: (CurriculumTemplateRecord) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedTemplate by remember { mutableStateOf<CurriculumTemplateRecord?>(null) }
    var targetClass by remember { mutableStateOf(availableClasses.firstOrNull().orEmpty()) }
    var targetSubject by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्कूल पाठ्यक्रम टेम्पलेट", "School Curriculum Templates"),
        subtitle = p10Label(
            isHindi,
            "आपके स्कूल द्वारा सहेजे गए टेम्पलेट (कोई हार्डकोडेड बोर्ड सिलेबस नहीं)।",
            "Templates saved by your school (no pre-loaded board syllabus)."
        ),
        confirmLabel = if (selectedTemplate != null) {
            p10Label(isHindi, "लागू करें", "Apply Template")
        } else {
            p10Label(isHindi, "ठीक है", "Done")
        },
        dismissLabel = if (selectedTemplate != null) p10Label(isHindi, "रद्द करें", "Cancel") else null,
        confirmEnabled = selectedTemplate == null || (targetClass.isNotBlank() && targetSubject.isNotBlank()),
        onConfirm = {
            val tpl = selectedTemplate
            if (tpl == null) {
                onDismiss()
            } else {
                onApply(tpl, targetClass.trim(), targetSubject.trim()) { ok, err ->
                    if (ok) {
                        selectedTemplate = null
                        statusText = p10Label(isHindi, "टेम्पलेट लागू हुआ!", "Template applied!")
                    } else {
                        statusText = err
                    }
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            statusText?.let { msg ->
                StatusMessageBox(tone = StatusMessageTone.INFO, message = msg)
            }
            if (templates.isEmpty()) {
                Text(
                    text = p10Label(
                        isHindi,
                        "अभी कोई स्कूल टेम्पलेट नहीं सहेजा गया है। किसी भी योजना के भीतर 'टेम्पलेट सहेजें' पर टैप करें।",
                        "No school templates saved yet. Open any curriculum plan and tap 'Save Template'."
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                templates.forEach { tpl ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tpl.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${tpl.chapters.size} ${p10Label(isHindi, "अध्याय", "chapters")}" +
                                    if (tpl.subjectName.isNotBlank()) " • ${tpl.subjectName}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        GlassChip(
                            label = if (selectedTemplate?.id == tpl.id) {
                                p10Label(isHindi, "चयनित", "Selected")
                            } else {
                                p10Label(isHindi, "चुनें", "Use")
                            },
                            selected = selectedTemplate?.id == tpl.id,
                            onClick = {
                                selectedTemplate = if (selectedTemplate?.id == tpl.id) null else tpl
                                if (targetSubject.isBlank() && tpl.subjectName.isNotBlank()) {
                                    targetSubject = tpl.subjectName
                                }
                            }
                        )
                        IconButton(
                            onClick = { onDelete(tpl) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = p10Label(isHindi, "हटाएँ", "Delete Template"),
                                tint = colors.negativeAmount
                            )
                        }
                    }
                    HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.35f))
                }
            }

            if (selectedTemplate != null) {
                GlassTextField(
                    value = targetClass,
                    onValueChange = { targetClass = it },
                    label = p10Label(isHindi, "लक्ष्य कक्षा", "Target Class")
                )
                GlassTextField(
                    value = targetSubject,
                    onValueChange = { targetSubject = it },
                    label = p10Label(isHindi, "लक्ष्य विषय", "Target Subject")
                )
            }
        }
    }
}

@Composable
fun CurriculumSaveTemplateDialog(
    plan: CurriculumPlanRecord,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    var name by remember(plan.id) { mutableStateOf("${plan.className} ${plan.subjectName}") }
    var description by remember(plan.id) { mutableStateOf("") }
    var keepDates by remember(plan.id) { mutableStateOf(false) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "स्कूल टेम्पलेट के रूप में सहेजें", "Save as School Template"),
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = name.isNotBlank(),
        onConfirm = { onSave(name.trim(), description.trim(), keepDates) }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = name,
                onValueChange = { name = it.take(CurriculumLimits.MAX_TEMPLATE_NAME_LENGTH) },
                label = p10Label(isHindi, "टेम्पलेट का नाम *", "Template Name *")
            )
            GlassTextField(
                value = description,
                onValueChange = { description = it.take(CurriculumLimits.MAX_TEACHER_NOTE_LENGTH) },
                label = p10Label(isHindi, "विवरण (वैकल्पिक)", "Description (optional)")
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Checkbox(
                    checked = keepDates,
                    onCheckedChange = { keepDates = it }
                )
                Text(
                    text = p10Label(isHindi, "योजना की तिथियाँ भी सहेजें", "Keep planned dates in template"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }
    }
}

// =============================================================================
// EDITABLE PACE THRESHOLD SETTINGS DIALOG
// =============================================================================

@Composable
fun CurriculumThresholdsDialog(
    current: CurriculumThresholdSettings,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (Int, Int) -> Unit
) {
    val spacing = AppTheme.spacing
    var slightRaw by remember(current) { mutableStateOf(current.slightlyBehindPct.toString()) }
    var behindRaw by remember(current) { mutableStateOf(current.behindPct.toString()) }

    val slight = slightRaw.toIntOrNull()
    val behind = behindRaw.toIntOrNull()
    val valid = slight != null && behind != null && slight in 1..90 && behind in (slight + 1)..100

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "प्रगति थ्रेशोल्ड सेटिंग्स", "Pace Threshold Settings"),
        subtitle = p10Label(
            isHindi,
            "डिफ़ॉल्ट: 10% थोड़ा पीछे, 25% पीछे।",
            "Defaults: 10% slightly behind, 25% behind."
        ),
        confirmLabel = p10Label(isHindi, "सहेजें", "Save"),
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        confirmEnabled = valid,
        onConfirm = {
            if (slight != null && behind != null) onSave(slight, behind)
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            GlassTextField(
                value = slightRaw,
                onValueChange = { slightRaw = it.filter { c -> c.isDigit() }.take(2) },
                label = p10Label(isHindi, "'थोड़ा पीछे' अंतर % (1-90)", "'Slightly behind' lag % (1-90)"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = slight == null || slight !in 1..90
            )
            GlassTextField(
                value = behindRaw,
                onValueChange = { behindRaw = it.filter { c -> c.isDigit() }.take(3) },
                label = p10Label(isHindi, "'पीछे' अंतर % (थोड़ा पीछे से अधिक)", "'Behind' lag % (greater than slightly behind)"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = !valid
            )
        }
    }
}

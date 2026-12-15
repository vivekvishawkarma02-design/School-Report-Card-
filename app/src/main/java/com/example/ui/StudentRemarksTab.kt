package com.example.ui

import androidx.compose.foundation.BorderStroke
import com.example.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AuthorDisplayHelper
import com.example.domain.DefaultRemarkCategory
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.SchoolRemarkCategoryConfig
import com.example.domain.StudentRemarkRecord
import com.example.domain.StudentRemarkStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// TAB 1: STUDENT REMARKS & HISTORY + TAB 2: FOLLOW-UPS DUE
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentRemarksMainTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    activeSchoolLongId: Long,
    session: String,
    todayIso: String,
    visibleClasses: List<String>,
    allCategories: List<String>,
    categoryConfig: SchoolRemarkCategoryConfig,
    visibleRemarks: List<StudentRemarkRecord>,
    onRequestCancelRemark: (StudentRemarkRecord) -> Unit,
    onRequestFollowUpToggle: (StudentRemarkRecord) -> Unit,
    onOpenCategorySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = session)

    var addClass by remember(visibleClasses) {
        mutableStateOf(visibleClasses.firstOrNull().orEmpty())
    }
    val sectionsForAddClass = remember(uiState.allStudents, activeSchoolLongId, addClass, activeSchoolDocId) {
        val raw = uiState.allStudents
            .filter {
                it.schoolId == activeSchoolLongId &&
                    it.className.trim().equals(addClass, ignoreCase = true) &&
                    com.example.domain.StudentLifecycle.isActive(it)
            }
            .map { it.section.trim().uppercase(Locale.US).ifBlank { "A" } }
            .distinct()
            .sorted()
            .ifEmpty { listOf("A") }
        raw.filter { sec ->
            viewModel.canViewStudentRemarksForClassSection(activeSchoolDocId, addClass, sec)
        }.ifEmpty { raw }
    }
    var addSection by remember(sectionsForAddClass) {
        mutableStateOf(sectionsForAddClass.firstOrNull() ?: "A")
    }
    val studentsForAddClassSection = remember(
        uiState.allStudents,
        activeSchoolLongId,
        session,
        addClass,
        addSection
    ) {
        uiState.allStudents
            .filter {
                it.schoolId == activeSchoolLongId &&
                    it.session == session &&
                    com.example.domain.StudentLifecycle.isActive(it) &&
                    it.className.trim().equals(addClass, ignoreCase = true) &&
                    it.section.trim().ifBlank { "A" }.equals(addSection, ignoreCase = true)
            }
            .sortedWith(compareBy({ if (it.rollNo > 0) it.rollNo else Int.MAX_VALUE }, { it.name.lowercase(Locale.US) }))
    }
    var selectedStudentId by remember(studentsForAddClassSection) {
        mutableStateOf(studentsForAddClassSection.firstOrNull()?.id ?: 0L)
    }
    val selectedStudent = remember(studentsForAddClassSection, selectedStudentId) {
        studentsForAddClassSection.firstOrNull { it.id == selectedStudentId }
            ?: studentsForAddClassSection.firstOrNull()
    }
    var remarkDateIso by remember { mutableStateOf(todayIso) }
    var selectedCategory by remember(allCategories) {
        mutableStateOf(allCategories.firstOrNull() ?: DefaultRemarkCategory.PRAISE.labelEn)
    }
    var remarkNote by remember { mutableStateOf("") }
    var followUpDateIso by remember { mutableStateOf("") }

    val canEditSelectedClassSection = remember(
        activeSchoolDocId,
        addClass,
        addSection,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        viewModel.canEditStudentRemarksForClassSection(activeSchoolDocId, addClass, addSection)
    }

    var filterClass by remember { mutableStateOf("ALL") }
    var filterCategory by remember { mutableStateOf("ALL") }
    var filterStudentOnly by remember { mutableStateOf(false) }
    var filterFromDateIso by remember { mutableStateOf("") }
    var filterToDateIso by remember { mutableStateOf("") }
    var showCancelledInAudit by remember { mutableStateOf(true) }

    val filteredRemarks = remember(
        visibleRemarks,
        filterClass,
        filterCategory,
        filterStudentOnly,
        selectedStudent,
        filterFromDateIso,
        filterToDateIso,
        showCancelledInAudit,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        RemarksPtmAndGateEngine.filterRemarksForViewer(
            allRemarks = visibleRemarks,
            member = uiState.accessProfile,
            teacherScope = uiState.effectiveOwnTeacherScope,
            schoolId = activeSchoolDocId,
            session = session,
            studentIdFilter = if (filterStudentOnly && selectedStudent != null) uiState.resolveStudentDocKey(selectedStudent) else null,
            classFilter = filterClass,
            categoryFilter = filterCategory,
            fromDateIso = filterFromDateIso,
            toDateIso = filterToDateIso,
            includeCancelled = showCancelledInAudit
        )
    }

    val categoryCounts = remember(filteredRemarks, allCategories) {
        RemarksPtmAndGateEngine.computeCategoryCounts(filteredRemarks, allCategories)
    }

    val scrollBottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = scrollBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        // 1. Sensitive Remarks Access Banner
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                tintOverride = colors.secondaryContainer.copy(alpha = 0.72f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.RateReview,
                        contentDescription = null,
                        tint = colors.onSecondaryContainer
                    )
                    Text(
                        text = p10Label(
                            hi,
                            "गोपनीयता नियम: केवल उस छात्र के कक्षा शिक्षक (Class Teacher), स्कूल स्वामी (Owner) और अनुमति प्राप्त सदस्य ही टिप्पणियाँ देख/लिख सकते हैं। कोई भी टिप्पणी चुपचाप हटाई नहीं जा सकती (कारण सहित रद्द होकर ऑडिट लॉग में रहती है)।",
                            "Privacy Rule: By default only the student's Class Teacher and the Owner can read/write remarks. Remarks cannot be silently deleted — cancelling requires a reason and stays in the audit log."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSecondaryContainer
                    )
                }
            }
        }

        // 2. Quick Add Student Remark Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AdaptiveTitleText(
                        text = p10Label(hi, "नई छात्र टिप्पणी जोड़ें", "Add Student Remark"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.isAdmin) {
                        GlassButton(
                            text = p10Label(hi, "श्रेणियाँ बदलें", "Categories"),
                            onClick = onOpenCategorySettings,
                            variant = GlassButtonVariant.Text,
                            leadingIcon = Icons.Default.Edit
                        )
                    }
                }

                Text(
                    text = p10Label(hi, "कक्षा चुनें:", "Select Class:"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    visibleClasses.forEach { cls ->
                        GlassChip(
                            label = cls,
                            selected = addClass.equals(cls, ignoreCase = true),
                            onClick = { addClass = cls },
                            modifier = Modifier.testTag("remark_class_chip_$cls")
                        )
                    }
                }

                if (sectionsForAddClass.size > 1) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = p10Label(hi, "सेक्शन:", "Section:"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        sectionsForAddClass.forEach { sec ->
                            GlassChip(
                                label = sec,
                                selected = addSection.equals(sec, ignoreCase = true),
                                onClick = { addSection = sec }
                            )
                        }
                    }
                }

                Text(
                    text = p10Label(
                        hi,
                        "छात्र चुनें (${studentsForAddClassSection.size}):",
                        "Select Student (${studentsForAddClassSection.size}):"
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                if (studentsForAddClassSection.isEmpty()) {
                    Text(
                        text = p10Label(
                            hi,
                            "इस कक्षा में कोई सक्रिय छात्र नहीं मिला।",
                            "No active students found in this class-section."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        studentsForAddClassSection.forEach { st ->
                            val isSel = selectedStudent?.id == st.id
                            val rollPrefix = if (st.rollNo > 0) "#${st.rollNo} " else ""
                            GlassChip(
                                label = "$rollPrefix${st.name}",
                                selected = isSel,
                                onClick = { selectedStudentId = st.id },
                                modifier = Modifier.testTag("remark_student_chip_${st.id}")
                            )
                        }
                    }
                }

                Text(
                    text = p10Label(hi, "श्रेणी (Category):", "Category:"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    allCategories.forEach { cat ->
                        val hiLabel = DefaultRemarkCategory.entries.firstOrNull {
                            it.labelEn.equals(cat, ignoreCase = true)
                        }?.labelHi ?: cat
                        GlassChip(
                            label = if (hi) hiLabel else cat,
                            selected = selectedCategory.equals(cat, ignoreCase = true),
                            onClick = { selectedCategory = cat },
                            modifier = Modifier.testTag("remark_cat_chip_${cat.lowercase(Locale.US)}")
                        )
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            GlassTextField(
                                value = remarkDateIso,
                                onValueChange = { remarkDateIso = it },
                                label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Date (YYYY-MM-DD)"),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remark_date_input")
                            )
                            GlassTextField(
                                value = followUpDateIso,
                                onValueChange = { followUpDateIso = it },
                                label = p10Label(hi, "फॉलो-अप तारीख (वैकल्पिक)", "Follow-up Date (Optional)"),
                                placeholder = "YYYY-MM-DD",
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remark_followup_date_input")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassTextField(
                                value = remarkDateIso,
                                onValueChange = { remarkDateIso = it },
                                label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Date (YYYY-MM-DD)"),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("remark_date_input")
                            )
                            GlassTextField(
                                value = followUpDateIso,
                                onValueChange = { followUpDateIso = it },
                                label = p10Label(hi, "फॉलो-अप तारीख (वैकल्पिक)", "Follow-up Date (Optional)"),
                                placeholder = "YYYY-MM-DD",
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("remark_followup_date_input")
                            )
                        }
                    }
                }

                GlassTextField(
                    value = remarkNote,
                    onValueChange = { remarkNote = it },
                    label = p10Label(hi, "संक्षिप्त टिप्पणी (Short Note)", "Short Note"),
                    placeholder = p10Label(
                        hi,
                        "उदा. गणित टेस्ट में उत्कृष्ट प्रदर्शन / गृहकार्य अधूरा",
                        "e.g. Excellent improvement in Maths / Homework incomplete twice"
                    ),
                    singleLine = false,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("remark_note_input")
                )

                if (canEditSelectedClassSection) {
                    GlassButton(
                        text = p10Label(
                            hi,
                            "टिप्पणी सहेजें (${selectedStudent?.name ?: ""})",
                            "Save Remark (${selectedStudent?.name ?: ""})"
                        ),
                        onClick = {
                            val st = selectedStudent
                            if (st == null) {
                                viewModel.feedbackController.showError(
                                    if (hi) R.string.feedback_select_student_hi else R.string.feedback_select_student_en
                                )
                                return@GlassButton
                            }
                            viewModel.addStudentRemark(
                                schoolDocId = activeSchoolDocId,
                                session = session,
                                student = st,
                                dateIso = remarkDateIso,
                                category = selectedCategory,
                                note = remarkNote,
                                followUpDateIso = followUpDateIso
                            ) { ok, msg ->
                                viewModel.feedbackController.showResult(ok, msg)
                                if (ok) {
                                    remarkNote = ""
                                    followUpDateIso = ""
                                }
                            }
                        },
                        enabled = selectedStudent != null && remarkNote.trim().isNotBlank(),
                        leadingIcon = Icons.Default.Save,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remark_save_btn")
                    )
                } else {
                    Text(
                        text = p10Label(
                            hi,
                            "केवल देखने की अनुमति (View Only) — टिप्पणी जोड़ने के लिए कक्षा शिक्षक या संपादन अनुमति आवश्यक है।",
                            "View Only — Class Teacher or Student Remarks edit permission is required to add remarks."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        // 3. Filters, Category Counts & Printable A4 Summary
        item {
            CollapsibleGlassSection(
                title = p10Label(
                    hi,
                    "फ़िल्टर व श्रेणी गणना (${filteredRemarks.size})",
                    "Filters & Category Counts (${filteredRemarks.size})"
                ),
                subtitle = if (filterClass == "ALL" && filterCategory == "ALL") {
                    p10Label(hi, "सभी कक्षाएँ और श्रेणियाँ", "All classes and categories")
                } else {
                    "$filterClass • $filterCategory"
                },
                initiallyExpanded = true
            ) {
                if (uiState.canPrintStudentRemarkSummaryPdf) {
                    GlassButton(
                        text = p10Label(hi, "A4 सारांश PDF (स्वामी)", "A4 Summary PDF (Owner)"),
                        onClick = {
                            viewModel.previewStudentRemarkSummaryPdf(
                                schoolDocId = activeSchoolDocId,
                                session = session,
                                student = if (filterStudentOnly) selectedStudent else null,
                                classFilterLabel = if (filterClass == "ALL") "All Classes" else filterClass,
                                remarks = filteredRemarks,
                                configuredCategories = allCategories
                            )
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.PictureAsPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("remark_print_a4_summary_btn")
                    )
                } else if (!categoryConfig.hideSummaryPdfFromNonAdmins) {
                    Text(
                        text = p10Label(
                            hi,
                            "A4 सारांश PDF केवल स्वामी (Owner) के लिए",
                            "A4 Summary PDF: Owner only"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(hi, "सभी कक्षाएँ", "All Classes"),
                        selected = filterClass == "ALL",
                        onClick = { filterClass = "ALL" }
                    )
                    visibleClasses.forEach { cls ->
                        GlassChip(
                            label = cls,
                            selected = filterClass.equals(cls, ignoreCase = true),
                            onClick = { filterClass = cls }
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    val totalActive = filteredRemarks.count { it.isActive }
                    GlassChip(
                        label = p10Label(hi, "सभी श्रेणियाँ ($totalActive)", "All ($totalActive)"),
                        selected = filterCategory == "ALL",
                        onClick = { filterCategory = "ALL" }
                    )
                    allCategories.forEach { cat ->
                        val cnt = categoryCounts[cat] ?: 0
                        GlassChip(
                            label = "$cat ($cnt)",
                            selected = filterCategory.equals(cat, ignoreCase = true),
                            onClick = { filterCategory = cat }
                        )
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            GlassTextField(
                                value = filterFromDateIso,
                                onValueChange = { filterFromDateIso = it },
                                label = p10Label(hi, "से (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            GlassTextField(
                                value = filterToDateIso,
                                onValueChange = { filterToDateIso = it },
                                label = p10Label(hi, "तक (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassTextField(
                                value = filterFromDateIso,
                                onValueChange = { filterFromDateIso = it },
                                label = p10Label(hi, "से (YYYY-MM-DD)", "From Date"),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            GlassTextField(
                                value = filterToDateIso,
                                onValueChange = { filterToDateIso = it },
                                label = p10Label(hi, "तक (YYYY-MM-DD)", "To Date"),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(
                            hi,
                            "केवल चयनित छात्र (${selectedStudent?.name ?: "-"})",
                            "Selected Student (${selectedStudent?.name ?: "-"})"
                        ),
                        selected = filterStudentOnly,
                        onClick = { filterStudentOnly = !filterStudentOnly }
                    )
                    GlassChip(
                        label = p10Label(hi, "रद्द टिप्पणियाँ (ऑडिट)", "Show Cancelled (Audit)"),
                        selected = showCancelledInAudit,
                        onClick = { showCancelledInAudit = !showCancelledInAudit }
                    )
                }
            }
        }

        // 4. Remark List Cards
        if (filteredRemarks.isEmpty()) {
            item {
                DesignEmptyState(
                    title = p10Label(hi, "कोई टिप्पणी नहीं", "No remarks found"),
                    message = p10Label(
                        hi,
                        "चयनित फ़िल्टर के लिए कोई छात्र टिप्पणी नहीं मिली।",
                        "No student remarks found for the selected filters."
                    ),
                    icon = Icons.Default.RateReview,
                    isHindi = hi
                )
            }
        } else {
            items(filteredRemarks, key = { it.id }) { remark ->
                val resolvedStu = entityLookup.resolveStudent(
                    studentIdOrKey = remark.studentId,
                    storedName = remark.studentName,
                    storedClassName = remark.className,
                    storedSection = remark.section,
                    storedRollNo = remark.rollNo,
                    storedAdmNo = remark.studentAdmNo
                )
                RemarkHistoryItemCard(
                    remark = remark,
                    hi = hi,
                    canEdit = viewModel.canEditStudentRemarksForClassSection(
                        activeSchoolDocId,
                        remark.className,
                        remark.section
                    ),
                    deletedUserUids = uiState.deletedUserUids,
                    resolvedStudentDisplayName = resolvedStu.displayNameWithStatus,
                    resolvedClassName = resolvedStu.className,
                    resolvedSection = resolvedStu.section,
                    onCancelClick = { onRequestCancelRemark(remark) },
                    onToggleFollowUpClick = { onRequestFollowUpToggle(remark) }
                )
            }
        }
    }
}

@Composable
internal fun RemarkHistoryItemCard(
    remark: StudentRemarkRecord,
    hi: Boolean,
    canEdit: Boolean,
    deletedUserUids: Set<String> = emptySet(),
    resolvedStudentDisplayName: String = remark.studentName,
    resolvedClassName: String = remark.className,
    resolvedSection: String = remark.section,
    onCancelClick: () -> Unit,
    onToggleFollowUpClick: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isCancelled = remark.status == StudentRemarkStatus.CANCELLED
    val isPraise = remark.category.equals(DefaultRemarkCategory.PRAISE.labelEn, ignoreCase = true)
    val badgeBg = when {
        isCancelled -> colors.negativeAmountContainer
        isPraise -> colors.positiveAmountContainer
        else -> colors.warningMoneyDueContainer
    }
    val badgeFg = when {
        isCancelled -> colors.negativeAmount
        isPraise -> colors.positiveAmount
        else -> colors.warningMoneyDue
    }
    val timeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }
    val createdLabel = remember(remark.createdAtMs, remark.dateIso, hi) {
        if (remark.createdAtMs > 0L) timeFmt.format(Date(remark.createdAtMs))
        else com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(remark.dateIso, hi)
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("remark_item_card_${remark.id}"),
        borderOverride = if (isCancelled) BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.5f)) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$resolvedStudentDisplayName ($resolvedClassName-$resolvedSection)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "${p10Label(hi, "दिनांक", "Date")}: ${com.example.ui.designsystem.AppDateFormatter.formatDisplayDate(remark.dateIso, hi)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            Spacer(Modifier.width(spacing.sm))
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm)
            ) {
                Text(
                    text = if (isCancelled) "${remark.category} • CANCELLED" else remark.category,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Text(
            text = remark.note,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary
        )

        if (remark.followUpDateIso.isNotBlank()) {
            GlassSurface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                tintOverride = if (remark.followUpCompleted) colors.positiveAmountContainer else colors.warningMoneyDueContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (remark.followUpCompleted) {
                                p10Label(
                                    hi,
                                    "फॉलो-अप पूर्ण (${remark.followUpDateIso})",
                                    "Follow-up Completed (${remark.followUpDateIso})"
                                )
                            } else {
                                p10Label(
                                    hi,
                                    "फॉलो-अप देय: ${remark.followUpDateIso}",
                                    "Follow-up Due: ${remark.followUpDateIso}"
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (remark.followUpCompleted) colors.positiveAmount else colors.warningMoneyDue
                        )
                        if (remark.followUpCompletedNote.isNotBlank()) {
                            Text(
                                text = remark.followUpCompletedNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                    if (canEdit && !isCancelled) {
                        GlassButton(
                            text = if (remark.followUpCompleted) {
                                p10Label(hi, "पुनः खोलें", "Reopen")
                            } else {
                                p10Label(hi, "पूर्ण करें", "Mark Done")
                            },
                            onClick = onToggleFollowUpClick,
                            variant = GlassButtonVariant.Text
                        )
                    }
                }
            }
        }

        if (isCancelled) {
            GlassSurface(
                shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.sm),
                tintOverride = colors.negativeAmountContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                val cancelledAtStr = if (remark.cancelledAtMs > 0L) {
                    timeFmt.format(Date(remark.cancelledAtMs))
                } else ""
                Text(
                    text = p10Label(
                        hi,
                        "ऑडिट लॉग (रद्द): कारण = \"${remark.cancelledReason}\" • द्वारा: ${remark.cancelledByName} ($cancelledAtStr)",
                        "Audit Log (Cancelled): Reason = \"${remark.cancelledReason}\" • By: ${remark.cancelledByName} ($cancelledAtStr)"
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.negativeAmount,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        HorizontalDivider(color = colors.glassSubtleBorder)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val authorStr = AuthorDisplayHelper.resolveAuthorName(
                authorUid = remark.authorUid,
                storedName = remark.authorName,
                deletedUserUids = deletedUserUids,
                fallback = "Teacher"
            )
            Text(
                text = p10Label(
                    hi,
                    "लेखक: $authorStr • $createdLabel",
                    "By: $authorStr • $createdLabel"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f)
            )

            if (canEdit && !isCancelled) {
                GlassButton(
                    text = p10Label(hi, "रद्द करें (ऑडिट)", "Cancel (Audit)"),
                    onClick = onCancelClick,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    leadingIcon = Icons.Default.Block,
                    modifier = Modifier.testTag("remark_cancel_btn_${remark.id}")
                )
            }
        }
    }
}

@Composable
internal fun FollowUpsDueTab(
    hi: Boolean,
    todayIso: String,
    dueFollowUps: List<StudentRemarkRecord>,
    deletedUserUids: Set<String> = emptySet(),
    canEditRemark: (StudentRemarkRecord) -> Boolean = { true },
    onMarkDoneClick: (StudentRemarkRecord) -> Unit,
    onCancelClick: (StudentRemarkRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = AppTheme.spacing
    var showOnlyDueUpToToday by remember { mutableStateOf(false) }
    val shownList = remember(dueFollowUps, showOnlyDueUpToToday, todayIso) {
        if (showOnlyDueUpToToday) {
            dueFollowUps.filter { it.followUpDateIso <= todayIso }
        } else {
            dueFollowUps
        }
    }

    val followUpsBottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            end = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            bottom = followUpsBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            KeyNumberSummaryCard(
                title = p10Label(hi, "बकाया फॉलो-अप सूची", "Follow-ups Due"),
                keyValue = "${shownList.size}",
                subtitle = p10Label(hi, "आज की तारीख: $todayIso", "Today: $todayIso"),
                trailingAction = {
                    GlassChip(
                        label = p10Label(hi, "केवल आज तक", "Due Today"),
                        selected = showOnlyDueUpToToday,
                        onClick = { showOnlyDueUpToToday = !showOnlyDueUpToToday }
                    )
                }
            )
        }

        if (shownList.isEmpty()) {
            item {
                DesignEmptyState(
                    title = p10Label(hi, "कोई बकाया फॉलो-अप नहीं", "No pending follow-ups"),
                    message = p10Label(
                        hi,
                        "कोई बकाया फॉलो-अप नहीं है।",
                        "No pending follow-ups due."
                    ),
                    icon = Icons.Default.RateReview,
                    isHindi = hi
                )
            }
        } else {
            items(shownList, key = { it.id }) { remark ->
                RemarkHistoryItemCard(
                    remark = remark,
                    hi = hi,
                    canEdit = canEditRemark(remark),
                    deletedUserUids = deletedUserUids,
                    onCancelClick = { onCancelClick(remark) },
                    onToggleFollowUpClick = { onMarkDoneClick(remark) }
                )
            }
        }
    }
}

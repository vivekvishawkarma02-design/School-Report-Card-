package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import com.example.domain.ClassBroadsheet
import com.example.domain.ClassBroadsheetEngine
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultAnalysisBundle
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.ResultAnalysisScopedData
import com.example.domain.TieBreakRule
import com.example.ui.design.DesignTokens
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.designsystem.GlassDialog
import com.example.ui.theme.AppTheme
import com.example.util.BlankAwardListPdfGenerator
import com.example.util.BlankAwardListPdfRequest
import com.example.util.BlankAwardListSubjectSpec
import com.example.util.ClassBroadsheetPdfGenerator
import com.example.util.ClassBroadsheetPdfRequest
import com.example.util.PdfExportHelper
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Resolves the ordered list of subjects + max marks for the currently scoped single class-section
 * without inventing or re-computing any marks math.
 */
internal fun resolveSingleSectionSubjects(
    scopedData: ResultAnalysisScopedData,
    bundle: ResultAnalysisBundle,
    className: String,
    section: String
): List<BlankAwardListSubjectSpec> {
    val cleanCls = className.trim().lowercase(Locale.US)
    val cleanSec = section.trim().ifBlank { "A" }.uppercase(Locale.US)
    val fromScoped = scopedData.subjectsByClassSection[cleanCls to cleanSec]
        ?: scopedData.subjectsByClassSection.entries.firstOrNull { (k, _) ->
            k.first.equals(cleanCls, ignoreCase = true) && k.second.equals(cleanSec, ignoreCase = true)
        }?.value
        ?: emptyList()

    val maxBySubjectLower = HashMap<String, Int>()
    for (eval in bundle.evaluatedStudents) {
        for (metric in eval.subjects) {
            maxBySubjectLower.putIfAbsent(metric.subjectName.trim().lowercase(Locale.US), metric.maxMarks)
        }
    }

    val orderedNames = if (fromScoped.isNotEmpty()) {
        fromScoped
    } else {
        bundle.evaluatedStudents
            .flatMap { it.subjects }
            .map { it.subjectName }
            .distinctBy { it.trim().lowercase(Locale.US) }
    }
    return orderedNames.map { name ->
        BlankAwardListSubjectSpec(
            subjectName = name,
            maxMarks = maxBySubjectLower[name.trim().lowercase(Locale.US)] ?: bundle.examFilter.maxPerSubject
        )
    }
}

@Composable
internal fun ResultAnalysisBroadsheetSection(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSession: String,
    selectedClass: String,
    selectedSection: String,
    selectedExam: ResultAnalysisExamFilter,
    bundle: ResultAnalysisBundle,
    scopedData: ResultAnalysisScopedData,
    tieRule: TieBreakRule
) {
    val hi = uiState.phase10HindiLabels
    val isSingleClassSectionSelected = selectedClass != "ALL" && selectedSection != "ALL"
    var showAwardListPicker by remember { mutableStateOf(false) }
    var showBroadsheetCsvDialog by remember { mutableStateOf(false) }

    val saveBroadsheetCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && isSingleClassSectionSelected) {
            viewModel.exportClassBroadsheetCsvToUri(
                destinationUri = uri,
                session = selectedSession,
                className = selectedClass,
                section = selectedSection,
                bundle = bundle,
                scopedData = scopedData,
                tieRule = tieRule
            )
        }
    }

    BroadsheetAndAwardActionBar(
        isHindi = hi,
        canViewResultAnalysis = uiState.canViewResultAnalysis,
        canExportCsv = uiState.canExportResultAnalysisCsv,
        isSingleClassSectionSelected = isSingleClassSectionSelected,
        onOpenBroadsheetPdf = {
            viewModel.generateClassBroadsheetPdfAndPreview(
                session = selectedSession,
                className = selectedClass,
                section = selectedSection,
                bundle = bundle,
                scopedData = scopedData,
                tieRule = tieRule
            )
        },
        onOpenBroadsheetCsv = {
            if (bundle.overview.totalStudents == 0) {
                viewModel.feedbackController.showError(
                    p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
                )
            } else {
                showBroadsheetCsvDialog = true
            }
        },
        onOpenAwardListPicker = {
            if (bundle.overview.totalStudents == 0) {
                viewModel.feedbackController.showError(
                    p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
                )
            } else {
                showAwardListPicker = true
            }
        }
    )

    if (showAwardListPicker && isSingleClassSectionSelected) {
        val awardSubjects = remember(scopedData, bundle, selectedClass, selectedSection) {
            resolveSingleSectionSubjects(scopedData, bundle, selectedClass, selectedSection)
        }
        BlankAwardListPickerDialog(
            isHindi = hi,
            className = selectedClass,
            section = selectedSection,
            examFilter = selectedExam,
            subjects = awardSubjects,
            onPickAllSubjects = {
                viewModel.generateBlankAwardListPdfAndPreview(
                    session = selectedSession,
                    className = selectedClass,
                    section = selectedSection,
                    examFilter = selectedExam,
                    subjects = awardSubjects,
                    bundle = bundle
                )
            },
            onPickSubject = { spec ->
                viewModel.generateBlankAwardListPdfAndPreview(
                    session = selectedSession,
                    className = selectedClass,
                    section = selectedSection,
                    examFilter = selectedExam,
                    subjects = listOf(spec),
                    bundle = bundle
                )
            },
            onDismiss = { showAwardListPicker = false }
        )
    }

    if (showBroadsheetCsvDialog && isSingleClassSectionSelected && uiState.canExportResultAnalysisCsv) {
        BroadsheetCsvDialog(
            isHindi = hi,
            className = selectedClass,
            section = selectedSection,
            onSaveToDevice = {
                val suggestedName = ClassBroadsheetEngine.buildBroadsheetCsvFileName(
                    className = selectedClass,
                    section = selectedSection,
                    examFilter = bundle.examFilter
                )
                saveBroadsheetCsvLauncher.launch(suggestedName)
            },
            onShareCsv = {
                viewModel.shareClassBroadsheetCsv(
                    session = selectedSession,
                    className = selectedClass,
                    section = selectedSection,
                    bundle = bundle,
                    scopedData = scopedData,
                    tieRule = tieRule
                )
            },
            onDismiss = { showBroadsheetCsvDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BroadsheetAndAwardActionBar(
    isHindi: Boolean,
    canViewResultAnalysis: Boolean,
    canExportCsv: Boolean,
    isSingleClassSectionSelected: Boolean,
    onOpenBroadsheetPdf: () -> Unit,
    onOpenBroadsheetCsv: () -> Unit,
    onOpenAwardListPicker: () -> Unit
) {
    if (!canViewResultAnalysis) return
    val colors = AppTheme.colors

    if (!isSingleClassSectionSelected) {
        Text(
            text = p10Label(
                isHindi,
                "ब्रॉडशीट के लिए एक कक्षा-सेक्शन चुनें",
                "Select a single class-section for Broadsheet"
            ),
            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
            color = colors.textSecondary,
            maxLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = DesignTokens.Spacing.xs)
                .testTag("d5a_broadsheet_scope_hint")
        )
        return
    }

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = DesignTokens.Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SecondaryButton(
            text = p10Label(isHindi, "ब्रॉडशीट (PDF)", "Broadsheet (PDF)"),
            onClick = onOpenBroadsheetPdf,
            leadingIcon = Icons.Default.TableChart,
            isHindi = isHindi,
            modifier = Modifier.testTag("d5a_broadsheet_pdf_btn")
        )
        if (canExportCsv) {
            SecondaryButton(
                text = p10Label(isHindi, "ब्रॉडशीट (CSV)", "Broadsheet (CSV)"),
                onClick = onOpenBroadsheetCsv,
                leadingIcon = Icons.Default.Download,
                isHindi = isHindi,
                modifier = Modifier.testTag("d5a_broadsheet_csv_btn")
            )
        }
        SecondaryButton(
            text = p10Label(isHindi, "खाली अवॉर्ड-लिस्ट (PDF)", "Blank Award List (PDF)"),
            onClick = onOpenAwardListPicker,
            leadingIcon = Icons.Default.EditNote,
            isHindi = isHindi,
            modifier = Modifier.testTag("d5a_award_list_pdf_btn")
        )
    }
}

@Composable
internal fun BlankAwardListPickerDialog(
    isHindi: Boolean,
    className: String,
    section: String,
    examFilter: ResultAnalysisExamFilter,
    subjects: List<BlankAwardListSubjectSpec>,
    onPickAllSubjects: () -> Unit,
    onPickSubject: (BlankAwardListSubjectSpec) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val examLabel = if (isHindi) examFilter.labelHi else examFilter.labelEn

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "खाली अवॉर्ड-लिस्ट (PDF)", "Blank Award List (PDF)"),
        subtitle = "$className-$section • $examLabel",
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        lazyContent = {
            item(key = "award_picker_hint") {
                Text(
                    text = p10Label(
                        isHindi,
                        "हस्तलिखित अंक भरने के लिए विषय चुनें (इसमें कोई अंक नहीं छपेंगे):",
                        "Choose a subject to print a blank marks-entry sheet (no marks included):"
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                    color = colors.textSecondary
                )
            }
            if (subjects.isEmpty()) {
                item(key = "award_picker_empty") {
                    Text(
                        text = p10Label(isHindi, "इस कक्षा के लिए कोई विषय नहीं मिला।", "No subjects configured for this class."),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi),
                        color = colors.negativeAmount
                    )
                }
            } else {
                if (subjects.size > 1) {
                    item(key = "award_picker_all") {
                        PrimaryButton(
                            text = p10Label(
                                isHindi,
                                "सभी विषय एक साथ (${subjects.size})",
                                "All Subjects Combined (${subjects.size})"
                            ),
                            onClick = {
                                onPickAllSubjects()
                                onDismiss()
                            },
                            leadingIcon = Icons.Default.PictureAsPdf,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("d5a_award_all_subjects_btn")
                        )
                    }
                }
                items(
                    items = subjects,
                    key = { it.subjectName.lowercase(Locale.US) }
                ) { spec ->
                    val maxSuffix = p10Label(isHindi, "अधिकतम ${spec.maxMarks}", "Max ${spec.maxMarks}")
                    SecondaryButton(
                        text = "${spec.subjectName} ($maxSuffix)",
                        onClick = {
                            onPickSubject(spec)
                            onDismiss()
                        },
                        leadingIcon = Icons.Default.PictureAsPdf,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("d5a_award_subject_${spec.subjectName.lowercase(Locale.US)}")
                    )
                }
            }
        }
    )
}

@Composable
internal fun BroadsheetCsvDialog(
    isHindi: Boolean,
    className: String,
    section: String,
    onSaveToDevice: () -> Unit,
    onShareCsv: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "ब्रॉडशीट (CSV)", "Broadsheet CSV Export"),
        subtitle = "$className-$section",
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null,
        lazyContent = {
            item(key = "broadsheet_csv_desc") {
                Text(
                    text = p10Label(
                        isHindi,
                        "इस कक्षा-सेक्शन की पूरी अंक-तालिका (UTF-8) सेव या शेयर करें।",
                        "Save or share the complete class tabulation register as a spreadsheet-ready UTF-8 CSV."
                    ),
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                    color = colors.textSecondary
                )
            }
            item(key = "broadsheet_csv_save") {
                PrimaryButton(
                    text = p10Label(isHindi, "फ़ोन में सेव करें (.csv)", "Save CSV to Device"),
                    onClick = {
                        onSaveToDevice()
                        onDismiss()
                    },
                    leadingIcon = Icons.Default.Download,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("d5a_broadsheet_csv_save_btn")
                )
            }
            item(key = "broadsheet_csv_share") {
                SecondaryButton(
                    text = p10Label(isHindi, "CSV शेयर करें", "Share CSV"),
                    onClick = {
                        onShareCsv()
                        onDismiss()
                    },
                    leadingIcon = Icons.Default.Share,
                    isHindi = isHindi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("d5a_broadsheet_csv_share_btn")
                )
            }
        }
    )
}

fun SchoolViewModel.generateClassBroadsheetPdfAndPreview(
    session: String,
    className: String,
    section: String,
    bundle: ResultAnalysisBundle,
    scopedData: ResultAnalysisScopedData,
    tieRule: TieBreakRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!ResultAnalysisAccessEvaluator.canViewResultAnalysis(state.accessProfile, state.activeSchoolDocId)) {
        feedbackController.showError(
            p10Label(
                hi,
                "आपके पास 'रिज़ल्ट विश्लेषण' देखने की अनुमति नहीं है।",
                "You do not have access to Result Analysis."
            )
        )
        return
    }
    if (className.isBlank() || className.equals("ALL", ignoreCase = true) ||
        section.isBlank() || section.equals("ALL", ignoreCase = true)
    ) {
        feedbackController.showError(
            p10Label(
                hi,
                "ब्रॉडशीट के लिए एक कक्षा-सेक्शन चुनें",
                "Select a single class-section for Broadsheet"
            )
        )
        return
    }

    val broadsheet: ClassBroadsheet = ClassBroadsheetEngine.buildBroadsheet(
        bundle = bundle,
        className = className,
        section = section,
        tieRule = tieRule,
        marks = scopedData.scopedMarks,
        isHindi = hi
    )
    if (broadsheet.rows.isEmpty()) {
        feedbackController.showError(
            p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
        )
        return
    }

    val school = state.activeSchoolCloudRecord?.toSchoolEntity() ?: state.activeSchool
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember?.email.orEmpty() }.orEmpty()
    val request = ClassBroadsheetPdfRequest(
        school = school,
        session = session,
        broadsheet = broadsheet,
        generatedByName = actorName,
        isHindi = hi
    )
    val title = p10Label(
        hi,
        "कक्षा ब्रॉडशीट • $className-$section",
        "Class Broadsheet • $className-$section"
    )
    launchDocumentPdfJob(
        title = title,
        sizeLabel = "A4 Landscape",
        isLandscape = true
    ) {
        ClassBroadsheetPdfGenerator.generatePdf(appContext, request)
    }
}

fun SchoolViewModel.generateBlankAwardListPdfAndPreview(
    session: String,
    className: String,
    section: String,
    examFilter: ResultAnalysisExamFilter,
    subjects: List<BlankAwardListSubjectSpec>,
    bundle: ResultAnalysisBundle
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!ResultAnalysisAccessEvaluator.canViewResultAnalysis(state.accessProfile, state.activeSchoolDocId)) {
        feedbackController.showError(
            p10Label(
                hi,
                "आपके पास 'रिज़ल्ट विश्लेषण' देखने की अनुमति नहीं है।",
                "You do not have access to Result Analysis."
            )
        )
        return
    }
    if (className.isBlank() || className.equals("ALL", ignoreCase = true) ||
        section.isBlank() || section.equals("ALL", ignoreCase = true)
    ) {
        feedbackController.showError(
            p10Label(
                hi,
                "ब्रॉडशीट के लिए एक कक्षा-सेक्शन चुनें",
                "Select a single class-section first"
            )
        )
        return
    }
    val studentsInScope = bundle.evaluatedStudents.map { it.student }
    if (studentsInScope.isEmpty()) {
        feedbackController.showError(
            p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
        )
        return
    }
    if (subjects.isEmpty()) {
        feedbackController.showError(
            p10Label(hi, "इस कक्षा के लिए कोई विषय नहीं मिला।", "No subjects configured for this class.")
        )
        return
    }

    val school = state.activeSchoolCloudRecord?.toSchoolEntity() ?: state.activeSchool
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember?.email.orEmpty() }.orEmpty()
    val request = BlankAwardListPdfRequest(
        school = school,
        session = session,
        examFilter = examFilter,
        className = className,
        section = section,
        subjects = subjects,
        students = studentsInScope,
        generatedByName = actorName,
        isHindi = hi
    )
    val subjectTitle = if (subjects.size == 1) subjects.first().subjectName else p10Label(hi, "सभी विषय", "All Subjects")
    launchDocumentPdfJob(
        title = p10Label(
            hi,
            "खाली अवॉर्ड-लिस्ट • $className-$section ($subjectTitle)",
            "Blank Award List • $className-$section ($subjectTitle)"
        ),
        sizeLabel = "A4 Portrait",
        isLandscape = false
    ) {
        BlankAwardListPdfGenerator.generatePdf(appContext, request)
    }
}

fun SchoolViewModel.exportClassBroadsheetCsvToUri(
    destinationUri: Uri,
    session: String,
    className: String,
    section: String,
    bundle: ResultAnalysisBundle,
    scopedData: ResultAnalysisScopedData,
    tieRule: TieBreakRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!ResultAnalysisAccessEvaluator.canExportCsv(state.accessProfile) ||
        !ResultAnalysisAccessEvaluator.canViewResultAnalysis(state.accessProfile, state.activeSchoolDocId)
    ) {
        feedbackController.showError(
            p10Label(hi, "केवल Owner ही CSV एक्सपोर्ट कर सकते हैं।", "Only the Owner can export CSV.")
        )
        return
    }
    val broadsheet = ClassBroadsheetEngine.buildBroadsheet(
        bundle = bundle,
        className = className,
        section = section,
        tieRule = tieRule,
        marks = scopedData.scopedMarks,
        isHindi = hi
    )
    if (broadsheet.rows.isEmpty()) {
        feedbackController.showError(
            p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
        )
        return
    }
    val schoolName = state.activeSchool.name.ifBlank { "School" }
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val csv = ClassBroadsheetEngine.buildBroadsheetCsv(broadsheet, schoolName, session, isHindi = hi)
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        if (ok) {
            feedbackController.showSuccess(
                p10Label(hi, "ब्रॉडशीट CSV सेव हो गई।", "Class Broadsheet CSV saved successfully.")
            )
        } else {
            feedbackController.showError(
                p10Label(hi, "CSV सेव नहीं हो सकी।", "Could not save CSV file.")
            )
        }
    }
}

fun SchoolViewModel.shareClassBroadsheetCsv(
    session: String,
    className: String,
    section: String,
    bundle: ResultAnalysisBundle,
    scopedData: ResultAnalysisScopedData,
    tieRule: TieBreakRule = TieBreakRule.COMPETITION_INCLUDE_ALL_TIED
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!ResultAnalysisAccessEvaluator.canExportCsv(state.accessProfile) ||
        !ResultAnalysisAccessEvaluator.canViewResultAnalysis(state.accessProfile, state.activeSchoolDocId)
    ) {
        feedbackController.showError(
            p10Label(hi, "केवल Owner ही CSV एक्सपोर्ट कर सकते हैं।", "Only the Owner can export CSV.")
        )
        return
    }
    val broadsheet = ClassBroadsheetEngine.buildBroadsheet(
        bundle = bundle,
        className = className,
        section = section,
        tieRule = tieRule,
        marks = scopedData.scopedMarks,
        isHindi = hi
    )
    if (broadsheet.rows.isEmpty()) {
        feedbackController.showError(
            p10Label(hi, "चयनित फ़िल्टर में कोई छात्र नहीं मिला।", "No students match the selected filters.")
        )
        return
    }
    val schoolName = state.activeSchool.name.ifBlank { "School" }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            val csv = ClassBroadsheetEngine.buildBroadsheetCsv(broadsheet, schoolName, session, isHindi = hi)
            val dir = File(appContext.cacheDir, "reports").apply { mkdirs() }
            val fileName = ClassBroadsheetEngine.buildBroadsheetCsvFileName(
                className = className,
                section = section,
                examFilter = bundle.examFilter
            )
            val out = File(dir, fileName)
            out.writeText(csv, Charsets.UTF_8)
            out
        }
        PdfExportHelper.shareFile(
            appContext,
            file,
            "text/csv",
            p10Label(hi, "ब्रॉडशीट CSV शेयर करें", "Share Class Broadsheet CSV")
        )
    }
}

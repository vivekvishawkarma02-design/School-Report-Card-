package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.AppModule
import com.example.domain.ClassReportReadinessResult
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.SignatureDocumentType
import com.example.domain.SlipLayoutMode
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.theme.AppTheme
import com.example.util.PdfExportHelper

private enum class PendingBatchAction {
    COMBINED_PDF,
    CLASS_ZIP
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    onOpenMarksheetRegister: ((String?, String?) -> Unit)? = null,
    onOpenUdiseExport: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val isHindi = uiState.phase10HindiLabels
    val pdfState by viewModel.pdfState.collectAsStateWithLifecycle()
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()
    val reportPrintSignaturesOverride by viewModel.reportPrintSignaturesOverride.collectAsStateWithLifecycle()

    var selectedReportType by remember { mutableStateOf(ReportType.ANNUAL) }
    var batchWholeClass by remember { mutableStateOf(false) }
    var slipLayoutMode by remember { mutableStateOf(SlipLayoutMode.TWO_PER_PAGE) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var readinessWarningDialog by remember { mutableStateOf<Pair<ClassReportReadinessResult, PendingBatchAction>?>(null) }
    var showIssueMarksheetConfirm by remember { mutableStateOf(false) }

    val resolvedReportSignatures = remember(
        uiState.activeSchoolDocId,
        uiState.effectiveClassName,
        uiState.filter.section,
        uiState.schoolSignatures,
        uiState.schoolSignaturePrintConfigs,
        reportPrintSignaturesOverride
    ) {
        uiState.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.REPORT_CARD,
            documentDateIso = LeaveSubDateUtils.todayIso(),
            schoolDocId = uiState.activeSchoolDocId,
            className = uiState.effectiveClassName,
            section = uiState.filter.section,
            printEnabledOverride = reportPrintSignaturesOverride,
            decodeBitmaps = false
        )
    }

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }

    LaunchedEffect(pdfState.previewPages.size) {
        currentPageIndex = 0
    }

    LaunchedEffect(selectedReportType) {
        if (selectedReportType != ReportType.HALF_YEARLY && slipLayoutMode == SlipLayoutMode.PAIR_UT_HY) {
            slipLayoutMode = SlipLayoutMode.TWO_PER_PAGE
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.saveGeneratedPdfToUri(uri)
        }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.saveGeneratedZipToUri(uri)
        }
    }

    val students = uiState.filteredStudents
    val selectedStudent = uiState.selectedStudent
    val activeSchool = uiState.activeSchool
    val activeClassName = uiState.effectiveClassName
    val availableSlipModes = remember(selectedReportType) {
        if (selectedReportType == ReportType.HALF_YEARLY) {
            listOf(SlipLayoutMode.TWO_PER_PAGE, SlipLayoutMode.ONE_PER_PAGE, SlipLayoutMode.PAIR_UT_HY)
        } else {
            listOf(SlipLayoutMode.TWO_PER_PAGE, SlipLayoutMode.ONE_PER_PAGE)
        }
    }

    GlassBackdropCanvas(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "A4 Report Cards & Export",
                subtitle = "${com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi)} • Class ${activeClassName.ifBlank { "—" }}-${uiState.filter.section}",
                onNavigationClick = onBack,
                backTestTag = "reports_back_button",
                applyStatusBarInsets = false,
                actions = {
                    if (uiState.canAccessMarksheetRegister && onOpenMarksheetRegister != null) {
                        IconButton(
                            onClick = { onOpenMarksheetRegister(null, null) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reports_topbar_marksheet_register_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = p10Label(
                                    isHindi,
                                    stringResource(R.string.marksheet_register_title),
                                    stringResource(R.string.marksheet_register_title_en)
                                ),
                                tint = colors.primaryAccent
                            )
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md)
            ) {
                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SchoolLogoAvatar(school = activeSchool, size = 46.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Session ${uiState.filter.session} • Class ${activeClassName.ifBlank { "—" }}-${uiState.filter.section} (${students.size} students)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        if (onOpenUdiseExport != null && (uiState.isOwner || uiState.canEditStudentRegister || uiState.canEdit(AppModule.STUDENTS))) {
                            Spacer(modifier = Modifier.height(10.dp))
                            GlassButton(
                                text = if (isHindi) "UDISE+ छात्र CSV निर्यात" else "UDISE+ Student CSV Export",
                                onClick = onOpenUdiseExport,
                                variant = GlassButtonVariant.Secondary,
                                leadingIcon = Icons.Default.TableView,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reports_open_udise_export_btn")
                            )
                        }
                    }
                }

                item {
                    CollapsibleGlassSection(
                        title = "Scope & Student",
                        subtitle = if (batchWholeClass) "Whole Class (${students.size})" else (selectedStudent?.name ?: "One Student"),
                        initiallyExpanded = true
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SessionClassSectionBar(
                                uiState = uiState,
                                onSessionSelected = viewModel::selectSession,
                                onClassSelected = viewModel::selectClass,
                                onSectionSelected = viewModel::selectSection
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassChip(
                                    label = "One Student",
                                    selected = !batchWholeClass,
                                    onClick = { batchWholeClass = false },
                                    modifier = Modifier.testTag("scope_single")
                                )
                                GlassChip(
                                    label = "Whole Class (${students.size})",
                                    selected = batchWholeClass,
                                    onClick = { batchWholeClass = true },
                                    modifier = Modifier.testTag("scope_batch")
                                )
                            }

                            if (!batchWholeClass) {
                                val options = students.map { "Roll ${it.rollNo} • ${it.name}" }
                                val currentLabel = selectedStudent?.let { "Roll ${it.rollNo} • ${it.name}" }
                                    ?: "No students in section"
                                CompactDropdownSelector(
                                    label = "Student",
                                    selectedValue = currentLabel,
                                    options = options.ifEmpty { listOf("No students in section") },
                                    onSelect = { chosen ->
                                        val idx = options.indexOf(chosen)
                                        if (idx in students.indices) viewModel.selectStudent(students[idx].id)
                                    }
                                )
                            } else {
                                Text(
                                    text = "Export all ${students.size} student(s) in Roll No. order as one combined A4 PDF or a Class ZIP (1 PDF per student).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryAccent,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                item {
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Select Report Type",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent
                            )

                            ReportType.entries.forEach { type ->
                                val selected = selectedReportType == type
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = if (selected) GlassIntensity.Regular else GlassIntensity.Subtle,
                                    tintOverride = if (selected) colors.primaryAccent.copy(alpha = 0.14f) else null,
                                    borderOverride = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) colors.primaryAccent else colors.solidBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { selectedReportType = type }
                                        .testTag("report_type_${type.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Description,
                                            contentDescription = null,
                                            tint = if (selected) colors.primaryAccent else colors.textSecondary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = type.label,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = type.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            if (selectedReportType.isLandscape) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "A4 Landscape Slip Layout",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.primaryAccent
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    availableSlipModes.forEach { mode ->
                                        GlassChip(
                                            label = mode.label,
                                            selected = slipLayoutMode == mode,
                                            onClick = { slipLayoutMode = mode },
                                            modifier = Modifier.testTag("slip_layout_${mode.name}")
                                        )
                                    }
                                }
                                Text(
                                    text = slipLayoutMode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }

                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                borderOverride = BorderStroke(1.dp, colors.solidBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reports_print_signatures_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = "Print signatures and seal",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = "हस्ताक्षर और स्कूल मुहर छापें",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Switch(
                                            checked = resolvedReportSignatures.printEnabled,
                                            onCheckedChange = { enabled ->
                                                viewModel.setReportPrintSignaturesOverride(enabled)
                                                if (pdfState.generatedFile != null && !pdfState.isGenerating) {
                                                    viewModel.generatePdfReport(
                                                        reportType = selectedReportType,
                                                        batchWholeClass = batchWholeClass,
                                                        slipLayoutMode = slipLayoutMode
                                                    )
                                                }
                                            },
                                            enabled = !pdfState.isGenerating,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("reports_print_signatures_switch")
                                        )
                                    }
                                    Text(
                                        text = resolvedReportSignatures.summaryLine(uiState.phase10HindiLabels),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (resolvedReportSignatures.printEnabled) colors.primaryAccent else colors.textSecondary,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.testTag("reports_print_signatures_summary")
                                    )
                                }
                            }

                            if (pdfState.isGenerating) {
                                val progress = if (pdfState.progressTotal > 0) {
                                    pdfState.progressCurrent.toFloat() / pdfState.progressTotal.toFloat()
                                } else 0f
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = colors.primaryAccent,
                                        trackColor = colors.solidSubtleSurface
                                    )
                                    Text(
                                        text = "${pdfState.statusLabel.ifEmpty { "Rendering" }} (${pdfState.progressCurrent} of ${pdfState.progressTotal})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            val generatedZip = pdfState.generatedZipFile
                            if (generatedZip != null && !pdfState.isGenerating) {
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.md),
                                    intensity = GlassIntensity.Subtle,
                                    tintOverride = colors.secondaryContainer,
                                    borderOverride = BorderStroke(1.dp, colors.secondaryAccent.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Class ZIP Ready: ${generatedZip.name}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        AdaptiveActionRow(
                                            actions = listOf(
                                                AdaptiveActionItem(
                                                    id = "save_zip",
                                                    label = "Save ZIP",
                                                    icon = Icons.Default.Download,
                                                    variant = GlassButtonVariant.Primary,
                                                    onClick = { saveZipLauncher.launch(generatedZip.name) },
                                                    testTag = "save_zip_button"
                                                ),
                                                AdaptiveActionItem(
                                                    id = "whatsapp_zip",
                                                    label = "WhatsApp",
                                                    icon = Icons.Default.Share,
                                                    variant = GlassButtonVariant.Secondary,
                                                    onClick = {
                                                        waController.share(
                                                            WhatsAppShareRequest(
                                                                schoolDocId = uiState.activeSchoolDocId,
                                                                studentName = "Class ${activeClassName.ifBlank { "" }}-${uiState.filter.section} Report Cards",
                                                                className = activeClassName,
                                                                section = uiState.filter.section,
                                                                messageType = WhatsAppMessageType.RESULT_MARKSHEET_READY,
                                                                contextDetail = "zip_${selectedReportType.name}",
                                                                initialMessage = "${activeSchool.name}: Class ${activeClassName}-${uiState.filter.section} ${selectedReportType.label} Report Cards (${generatedZip.name})",
                                                                attachmentFile = generatedZip,
                                                                attachmentMimeType = "application/zip",
                                                                allowDirectShareWithoutPhone = true,
                                                                promptSentConfirmation = false
                                                            )
                                                        )
                                                    },
                                                    testTag = "whatsapp_zip_button"
                                                ),
                                                AdaptiveActionItem(
                                                    id = "share_zip",
                                                    label = "Share ZIP",
                                                    icon = Icons.Default.Share,
                                                    variant = GlassButtonVariant.Secondary,
                                                    onClick = {
                                                        PdfExportHelper.shareFile(
                                                            context = context,
                                                            file = generatedZip,
                                                            mimeType = "application/zip",
                                                            chooserTitle = "Share Class Report Cards ZIP"
                                                        )
                                                    },
                                                    testTag = "share_zip_button"
                                                )
                                            ),
                                            collapseToOverflowWhenTight = false,
                                            testTagPrefix = "reports_zip"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uiState.canAccessMarksheetRegister && !batchWholeClass && selectedStudent != null) {
                    item(key = "marksheet_issue_register_card") {
                        val driftedIds = remember(
                            uiState.marksheetRegisters,
                            uiState.allStudents,
                            uiState.allMarks,
                            uiState.schoolClasses,
                            uiState.subjects,
                            uiState.studentDocIdByLongId
                        ) {
                            uiState.driftedMarksheetRecordIds()
                        }
                        val latestIssued = remember(
                            uiState.marksheetRegisters,
                            selectedStudent,
                            selectedReportType,
                            uiState.studentDocIdByLongId
                        ) {
                            uiState.latestIssuedMarksheetForStudent(selectedStudent, selectedReportType)
                        }
                        val isLatestDrifted = latestIssued != null && latestIssued.isIssued && latestIssued.id in driftedIds

                        GlassCard(
                            intensity = GlassIntensity.Regular,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reports_marksheet_issue_card")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "आधिकारिक मार्कशीट जारी व रजिस्टर",
                                        "Official Marksheet Issue & Register"
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.primaryAccent
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "PDF पूर्वावलोकन से मार्कशीट जारी नहीं होती। सीरियल नंबर व स्थायी स्नैपशॉट दर्ज करने के लिए 'मार्कशीट जारी करें' दबाएँ।",
                                        "Previewing a PDF does not issue a marksheet. Tap 'Issue marksheet' to allocate an MS-... serial and freeze a snapshot."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )

                                if (latestIssued != null) {
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "नवीनतम: ${latestIssued.serial} (${if (latestIssued.isCancelled) "रद्द" else "जारी"}) • ${ReportCalculations.formatPercent(latestIssued.percentage)}%",
                                            "Latest: ${latestIssued.serial} (${latestIssued.status.labelEn}) • ${ReportCalculations.formatPercent(latestIssued.percentage)}%"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (latestIssued.isCancelled) colors.negativeAmount else colors.positiveAmount
                                    )
                                }

                                if (isLatestDrifted) {
                                    GlassSurface(
                                        shape = RoundedCornerShape(radii.sm),
                                        intensity = GlassIntensity.Subtle,
                                        tintOverride = colors.warningMoneyDue.copy(alpha = 0.14f),
                                        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reports_marksheet_drift_warning")
                                    ) {
                                        Text(
                                            text = p10Label(
                                                isHindi,
                                                stringResource(R.string.marksheet_marks_changed_badge),
                                                stringResource(R.string.marksheet_marks_changed_badge_en)
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.warningMoneyDue,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassButton(
                                        text = p10Label(
                                            isHindi,
                                            stringResource(R.string.marksheet_issue_action),
                                            stringResource(R.string.marksheet_issue_action_en)
                                        ),
                                        onClick = { showIssueMarksheetConfirm = true },
                                        leadingIcon = Icons.Default.Verified,
                                        variant = GlassButtonVariant.Primary,
                                        modifier = Modifier.testTag("reports_issue_marksheet_btn")
                                    )
                                    if (onOpenMarksheetRegister != null) {
                                        GlassButton(
                                            text = p10Label(
                                                isHindi,
                                                stringResource(R.string.marksheet_register_title),
                                                stringResource(R.string.marksheet_register_title_en)
                                            ),
                                            onClick = {
                                                val docKey = uiState.studentDocIdFor(selectedStudent.id).ifBlank { selectedStudent.id.toString() }
                                                onOpenMarksheetRegister(docKey, "${selectedStudent.name} (${selectedStudent.className})")
                                            },
                                            leadingIcon = Icons.Default.Description,
                                            variant = GlassButtonVariant.Secondary,
                                            modifier = Modifier.testTag("reports_open_marksheet_register_btn")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val generatedFile = pdfState.generatedFile
                if (generatedFile != null && pdfState.previewPages.isNotEmpty()) {
                    item {
                        val isLandscapePreview = pdfState.reportType.isLandscape
                        GlassCard(intensity = GlassIntensity.Regular) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isLandscapePreview) "A4 Landscape Print Preview" else "A4 Portrait Print Preview",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.primaryAccent
                                        )
                                        Text(
                                            text = "${pdfState.reportType.label} • ${pdfState.totalPages} A4 page(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }

                                    if (pdfState.previewPages.size > 1) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { if (currentPageIndex > 0) currentPageIndex-- },
                                                enabled = currentPageIndex > 0,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous page")
                                            }
                                            Text(
                                                text = "${currentPageIndex + 1}/${pdfState.previewPages.size}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            IconButton(
                                                onClick = { if (currentPageIndex < pdfState.previewPages.lastIndex) currentPageIndex++ },
                                                enabled = currentPageIndex < pdfState.previewPages.lastIndex,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next page")
                                            }
                                        }
                                    }
                                }

                                val pageBitmap = pdfState.previewPages.getOrNull(currentPageIndex)
                                if (pageBitmap != null && !pageBitmap.isRecycled) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.White,
                                        shadowElevation = 4.dp,
                                        border = BorderStroke(1.dp, colors.solidBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(if (isLandscapePreview) 842f / 595f else 595f / 842f)
                                    ) {
                                        Image(
                                            bitmap = pageBitmap.asImageBitmap(),
                                            contentDescription = "A4 report preview page ${currentPageIndex + 1}",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                AdaptiveActionRow(
                                    actions = listOf(
                                        AdaptiveActionItem(
                                            id = "print",
                                            label = "Print",
                                            icon = Icons.Default.Print,
                                            variant = GlassButtonVariant.Primary,
                                            onClick = {
                                                PdfExportHelper.printPdfFile(
                                                    context = context,
                                                    file = generatedFile,
                                                    jobName = generatedFile.nameWithoutExtension,
                                                    isLandscape = isLandscapePreview
                                                )
                                            },
                                            testTag = "print_pdf_button"
                                        ),
                                        AdaptiveActionItem(
                                            id = "save",
                                            label = "Save",
                                            icon = Icons.Default.Download,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = { savePdfLauncher.launch(generatedFile.name) },
                                            testTag = "save_pdf_button"
                                        ),
                                        AdaptiveActionItem(
                                            id = "whatsapp",
                                            label = "WhatsApp",
                                            icon = Icons.Default.Share,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = {
                                                val stu = if (!batchWholeClass) selectedStudent else null
                                                val templates = uiState.feeStructureForSchool(
                                                    uiState.activeSchoolDocId,
                                                    uiState.filter.session
                                                ).messageTemplates
                                                val caption = if (stu != null) {
                                                    WhatsAppTemplateRenderer.renderForType(
                                                        templates = templates,
                                                        type = WhatsAppMessageType.RESULT_MARKSHEET_READY,
                                                        values = WhatsAppTemplateValues(
                                                            student = stu.name,
                                                            guardian = stu.fatherName.ifBlank { stu.motherName },
                                                            classSection = "${stu.className}-${stu.section}",
                                                            section = stu.section,
                                                            school = activeSchool.name
                                                        ),
                                                        isHindi = isHindi
                                                    )
                                                } else {
                                                    "${activeSchool.name}: Class ${activeClassName}-${uiState.filter.section} ${selectedReportType.label} Report Cards"
                                                }
                                                waController.share(
                                                    WhatsAppShareRequest(
                                                        schoolDocId = uiState.activeSchoolDocId,
                                                        studentDocId = stu?.let { uiState.studentDocIdFor(it.id) }.orEmpty(),
                                                        studentName = stu?.name ?: "Class ${activeClassName}-${uiState.filter.section}",
                                                        className = stu?.className ?: activeClassName,
                                                        section = stu?.section ?: uiState.filter.section,
                                                        guardianName = stu?.let { it.fatherName.ifBlank { it.motherName } }.orEmpty(),
                                                        rawMobile = stu?.let { it.mobile.ifBlank { it.secondMobile } }.orEmpty(),
                                                        messageType = WhatsAppMessageType.RESULT_MARKSHEET_READY,
                                                        contextDetail = selectedReportType.name,
                                                        initialMessage = caption,
                                                        attachmentFile = generatedFile,
                                                        attachmentMimeType = "application/pdf",
                                                        allowDirectShareWithoutPhone = true,
                                                        promptSentConfirmation = stu != null
                                                    )
                                                )
                                            },
                                            testTag = "whatsapp_pdf_button"
                                        ),
                                        AdaptiveActionItem(
                                            id = "share",
                                            label = "Share",
                                            icon = Icons.Default.Share,
                                            variant = GlassButtonVariant.Secondary,
                                            onClick = {
                                                PdfExportHelper.shareFile(
                                                    context = context,
                                                    file = generatedFile,
                                                    mimeType = "application/pdf",
                                                    chooserTitle = "Share Report Card PDF"
                                                )
                                            },
                                            testTag = "share_pdf_button"
                                        )
                                    ),
                                    collapseToOverflowWhenTight = false,
                                    testTagPrefix = "reports_preview"
                                )
                            }
                        }
                    }
                }
            }

            StickyGlassActionBar(
                summaryText = selectedReportType.label,
                summaryValue = if (batchWholeClass) "${students.size} students" else (selectedStudent?.name ?: "—"),
                applyNavigationBarInsets = false
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(
                        text = if (pdfState.isGenerating) {
                            pdfState.statusLabel.ifEmpty { "Generating A4 PDF…" }
                        } else if (batchWholeClass) {
                            "Generate Combined Class PDF"
                        } else {
                            "Generate & Preview A4 PDF"
                        },
                        onClick = {
                            if (batchWholeClass && uiState.activeSchoolCheckReportReady) {
                                val check = uiState.checkCurrentClassReportReadiness(selectedReportType)
                                if (!check.isReady) {
                                    readinessWarningDialog = check to PendingBatchAction.COMBINED_PDF
                                    return@GlassButton
                                }
                            }
                            viewModel.generatePdfReport(
                                reportType = selectedReportType,
                                batchWholeClass = batchWholeClass,
                                slipLayoutMode = slipLayoutMode
                            )
                        },
                        enabled = !pdfState.isGenerating && students.isNotEmpty(),
                        variant = GlassButtonVariant.Primary,
                        leadingIcon = Icons.Default.PictureAsPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_pdf_button")
                    )

                    if (batchWholeClass) {
                        GlassButton(
                            text = "Generate Class ZIP (1 PDF per Student)",
                            onClick = {
                                if (uiState.activeSchoolCheckReportReady) {
                                    val check = uiState.checkCurrentClassReportReadiness(selectedReportType)
                                    if (!check.isReady) {
                                        readinessWarningDialog = check to PendingBatchAction.CLASS_ZIP
                                        return@GlassButton
                                    }
                                }
                                viewModel.generateBatchClassZip(
                                    reportType = selectedReportType,
                                    slipLayoutMode = slipLayoutMode,
                                    onReady = {}
                                )
                            },
                            enabled = !pdfState.isGenerating && students.isNotEmpty(),
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.FolderZip,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("generate_class_zip_button")
                        )
                    }
                }
            }
        }
    }

    readinessWarningDialog?.let { (result, action) ->
        GlassDialog(
            onDismissRequest = { readinessWarningDialog = null },
            title = "Report Cards Not Ready (${result.issues.size} of ${result.totalStudents})",
            icon = Icons.Default.WarningAmber,
            confirmLabel = "Export Anyway",
            onConfirm = {
                readinessWarningDialog = null
                when (action) {
                    PendingBatchAction.COMBINED_PDF -> viewModel.generatePdfReport(
                        reportType = selectedReportType,
                        batchWholeClass = true,
                        slipLayoutMode = slipLayoutMode
                    )
                    PendingBatchAction.CLASS_ZIP -> viewModel.generateBatchClassZip(
                        reportType = selectedReportType,
                        slipLayoutMode = slipLayoutMode,
                        onReady = {}
                    )
                }
            },
            dismissLabel = "Cancel",
            onDismiss = { readinessWarningDialog = null },
            confirmTestTag = "readiness_export_anyway_button",
            dismissTestTag = "readiness_cancel_button"
        ) {
            Text(
                text = "${result.readyStudents} student(s) ready, ${result.issues.size} student(s) in Class ${result.className}-${result.section} are missing data for ${result.reportType.label}:",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            HorizontalDivider(color = colors.solidBorder)
            result.issues.forEach { issue ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Roll ${issue.rollNo} • ${issue.studentName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = issue.summaryLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount
                    )
                }
                HorizontalDivider(color = colors.solidBorder)
            }
        }
    }

    if (showIssueMarksheetConfirm && selectedStudent != null && uiState.canAccessMarksheetRegister) {
        GlassDialog(
            onDismissRequest = { showIssueMarksheetConfirm = false },
            title = p10Label(
                isHindi,
                stringResource(R.string.marksheet_issue_confirm_title),
                stringResource(R.string.marksheet_issue_confirm_title_en)
            ),
            subtitle = "${selectedStudent.name} • ${selectedReportType.label} (${uiState.filter.session})",
            icon = Icons.Default.Verified,
            confirmLabel = p10Label(
                isHindi,
                stringResource(R.string.marksheet_issue_action),
                stringResource(R.string.marksheet_issue_action_en)
            ),
            onConfirm = {
                showIssueMarksheetConfirm = false
                viewModel.issueMarksheetForStudent(selectedStudent, selectedReportType)
            },
            dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
            onDismiss = { showIssueMarksheetConfirm = false },
            confirmTestTag = "reports_issue_marksheet_confirm_btn",
            dismissTestTag = "reports_issue_marksheet_cancel_btn"
        ) {
            Text(
                text = p10Label(
                    isHindi,
                    stringResource(R.string.marksheet_issue_confirm_body),
                    stringResource(R.string.marksheet_issue_confirm_body_en)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.ParentInviteSlipPlanResult
import com.example.domain.ParentInviteSlipPlanner
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme
import com.example.util.ParentInviteSlipPdfGenerator
import com.example.util.PdfExportHelper
import com.example.util.PdfTypographyAndMoneyHelper
import java.io.File

/**
 * TASK D6-3 — Printable class/section Parent App link-code slips dialog (text-only PDF, NO QR).
 *
 * Uses [GlassDialog] (zero AlertDialog). All user-facing labels are strictly single-language via
 * [p10Label]. Student names never appear in logs.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentInviteSlipsDialog(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onDismiss: () -> Unit
) {
    val hi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val context = LocalContext.current
    val schoolDocId = uiState.activeSchoolDocId
    val flagEnabled = PromotionContinuityFlags.isInviteSlipsEnabled()
    val permitted = shouldShowParentInviteSlipsEntry(
        flagEnabled = flagEnabled,
        accessProfile = uiState.accessProfile,
        schoolDocId = schoolDocId
    )

    val activeSession = remember(uiState.activeOrg, uiState.settings) {
        uiState.activeOrg?.settings?.currentSession?.ifBlank { uiState.settings.currentSession }
            ?: uiState.settings.currentSession
    }
    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id) {
        uiState.allStudents.filter { it.schoolId == uiState.activeSchool.id }
    }
    val availableClasses = remember(schoolStudents, uiState.studentDocIdByLongId, uiState.schoolCertificates, schoolDocId, activeSession) {
        ParentInviteSlipPlanner.availableClassNames(
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            certificates = uiState.schoolCertificates,
            schoolDocId = schoolDocId,
            activeSession = activeSession
        )
    }

    var selectedClass by remember(availableClasses) {
        mutableStateOf(availableClasses.firstOrNull().orEmpty())
    }
    val availableSections = remember(schoolStudents, uiState.studentDocIdByLongId, uiState.schoolCertificates, schoolDocId, activeSession, selectedClass) {
        ParentInviteSlipPlanner.availableSections(
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            certificates = uiState.schoolCertificates,
            schoolDocId = schoolDocId,
            activeSession = activeSession,
            className = selectedClass
        )
    }
    var selectedSection by remember(availableSections) {
        mutableStateOf(availableSections.firstOrNull().orEmpty())
    }

    var isPreviewLoading by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var previewResult by remember { mutableStateOf<ParentInviteSlipPlanResult?>(null) }
    var generationResult by remember { mutableStateOf<ParentInviteSlipsGenerationResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val readyPlan = previewResult as? ParentInviteSlipPlanResult.Ready
    val legacyLongCodeWarning = remember(uiState.activeOrg?.code, uiState.activeOrg?.aliasCode) {
        ParentInviteSlipPlanner.isLegacyLongSchoolCode(
            uiState.activeOrg?.code.orEmpty(),
            uiState.activeOrg?.aliasCode.orEmpty()
        )
    }

    val confirmLabel = when {
        generationResult != null -> p10Label(hi, "बंद करें", "Close")
        readyPlan != null && readyPlan.candidatesToProcess.isNotEmpty() ->
            p10Label(hi, "PDF बनाएँ", "Generate PDF")
        else -> p10Label(hi, "पूर्वावलोकन देखें", "Preview")
    }

    GlassDialog(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        title = p10Label(hi, "कक्षा की लिंक-पर्चियाँ छापें", "Print Class Link Slips"),
        subtitle = p10Label(
            hi,
            "एक पन्ने पर 4 पर्चियाँ। कोई QR नहीं, केवल स्पष्ट कोड।",
            "4 slips per A4 page. Text codes only, no QR."
        ),
        icon = Icons.Default.PictureAsPdf,
        confirmLabel = confirmLabel,
        confirmEnabled = permitted && !isPreviewLoading && !isGenerating &&
            (generationResult != null || selectedClass.isNotBlank()),
        dismissLabel = if (generationResult != null) null else p10Label(hi, "रद्द करें", "Cancel"),
        onDismiss = if (isGenerating) null else onDismiss,
        confirmTestTag = "parent_invite_slips_confirm_btn",
        dismissTestTag = "parent_invite_slips_cancel_btn",
        onConfirm = {
            if (!permitted || viewModel == null) {
                errorMessage = p10Label(
                    hi,
                    "अनुमति नहीं है या यह सुविधा बंद है।",
                    "Permission denied or feature is disabled."
                )
                return@GlassDialog
            }
            if (generationResult != null) {
                onDismiss()
                return@GlassDialog
            }
            if (readyPlan != null && readyPlan.candidatesToProcess.isNotEmpty()) {
                isGenerating = true
                errorMessage = null
                progressDone = 0
                progressTotal = readyPlan.candidatesToProcess.size
                viewModel.generateParentInviteSlipsPdf(
                    plan = readyPlan,
                    writePdfToFile = { slips, summary, classSectionLabel, nowMs, isHindi ->
                        runCatching {
                            val safeClassSlug = classSectionLabel
                                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                                .ifBlank { "class" }
                            val fileName = "parent_link_slips_${safeClassSlug}_${PdfTypographyAndMoneyHelper.istFileStamp(nowMs)}.pdf"
                            val outFile = File(File(context.cacheDir, "shared_pdfs"), fileName)
                            val stats = ParentInviteSlipPdfGenerator.generateToFile(
                                context = context,
                                outputFile = outFile,
                                slips = slips,
                                isHindi = isHindi,
                                classSectionLabel = classSectionLabel,
                                summary = summary,
                                generatedAtMs = nowMs
                            )
                            outFile to stats.totalPageCount
                        }
                    },
                    onProgress = { done, total ->
                        progressDone = done
                        progressTotal = total
                    },
                    onResult = { res ->
                        isGenerating = false
                        when (res) {
                            is ParentInviteSlipsActionResult.Success -> {
                                generationResult = res.result
                            }
                            is ParentInviteSlipsActionResult.Refused -> {
                                errorMessage = p10Label(hi, res.reasonHi, res.reasonEn)
                            }
                            is ParentInviteSlipsActionResult.Error -> {
                                errorMessage = p10Label(hi, res.messageHi, res.messageEn)
                            }
                        }
                    }
                )
            } else {
                isPreviewLoading = true
                errorMessage = null
                previewResult = null
                viewModel.previewParentInviteSlips(
                    selectedClassName = selectedClass,
                    selectedSection = selectedSection
                ) { plan ->
                    isPreviewLoading = false
                    previewResult = plan
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("parent_invite_slips_dialog_content"),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (!permitted) {
                Text(
                    text = p10Label(
                        hi,
                        "इस भूमिका को अभिभावक लिंक पर्चियाँ बनाने की अनुमति नहीं है।",
                        "Your role is not allowed to generate parent link slips."
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount,
                    modifier = Modifier.testTag("parent_invite_slips_denied_text")
                )
            } else {
                // Non-blocking privacy warning for legacy long school codes (> 20 chars)
                if (legacyLongCodeWarning) {
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        tintOverride = colors.secondaryContainer.copy(alpha = 0.6f),
                        borderOverride = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_invite_slips_legacy_code_warning")
                    ) {
                        Text(
                            text = p10Label(
                                hi,
                                "आपका पुराना स्कूल कोड लंबा है और इसमें निजी जानकारी हो सकती है। पर्चियाँ छापने से पहले नया छोटा कोड अपनाने पर विचार करें।",
                                "Your legacy school code is long and may contain private details. Consider switching to a short generated code before distributing slips."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }

                if (availableClasses.isEmpty()) {
                    Text(
                        text = p10Label(
                            hi,
                            "इस सत्र में कोई सक्रिय कक्षा नहीं मिली।",
                            "No active classes found in the current session."
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                } else if (generationResult == null) {
                    Text(
                        text = p10Label(hi, "कक्षा चुनें", "Select Class"),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableClasses.forEach { cls ->
                            GlassChip(
                                label = cls,
                                selected = selectedClass == cls,
                                onClick = {
                                    if (!isGenerating && selectedClass != cls) {
                                        selectedClass = cls
                                        previewResult = null
                                        errorMessage = null
                                    }
                                },
                                modifier = Modifier.testTag("parent_invite_slips_class_$cls")
                            )
                        }
                    }

                    if (availableSections.isNotEmpty()) {
                        Text(
                            text = p10Label(hi, "सेक्शन चुनें", "Select Section"),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableSections.forEach { sec ->
                                GlassChip(
                                    label = sec,
                                    selected = selectedSection == sec,
                                    onClick = {
                                        if (!isGenerating && selectedSection != sec) {
                                            selectedSection = sec
                                            previewResult = null
                                            errorMessage = null
                                        }
                                    },
                                    modifier = Modifier.testTag("parent_invite_slips_section_$sec")
                                )
                            }
                        }
                    }
                }

                if (isPreviewLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = p10Label(hi, "अनलिंक्ड छात्रों की जाँच हो रही है...", "Checking unlinked students..."),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                if (isGenerating) {
                    val progress = if (progressTotal > 0) progressDone.toFloat() / progressTotal.toFloat() else 0f
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = p10Label(
                            hi,
                            "पर्चियाँ बन रही हैं: $progressDone / $progressTotal",
                            "Generating slips: $progressDone / $progressTotal"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                when (val plan = previewResult) {
                    is ParentInviteSlipPlanResult.Ready -> {
                        if (generationResult == null) {
                            GlassCard(
                                intensity = GlassIntensity.Regular,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parent_invite_slips_preview_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "पूर्वावलोकन: कक्षा ${plan.classSectionLabel}",
                                            "Preview: Class ${plan.classSectionLabel}"
                                        ),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "अनलिंक्ड छात्र: ${plan.totalUnlinkedCount} • पहले से जुड़े: ${plan.alreadyLinkedCount}",
                                            "Unlinked: ${plan.totalUnlinkedCount} • Already linked: ${plan.alreadyLinkedCount}"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = p10Label(
                                            hi,
                                            "वैध कोड पुनः उपयोग: ${plan.reuseCount} • नए कोड बनेंगे: ${plan.newCodeCount}",
                                            "Reuse valid codes: ${plan.reuseCount} • New codes to issue: ${plan.newCodeCount}"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                    if (plan.deferredOverCapCount > 0) {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "एक बार में अधिकतम 200 छात्र। ${plan.deferredOverCapCount} अगले बैच में बनेंगे।",
                                                "Max 200 students per batch. ${plan.deferredOverCapCount} deferred to next batch."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.negativeAmount
                                        )
                                    }
                                    if (plan.candidatesToProcess.isEmpty()) {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "इस चयन में सभी सिंक किए गए छात्र पहले से अभिभावक से जुड़े हैं।",
                                                "All synced students in this selection are already linked."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    } else {
                                        Text(
                                            text = p10Label(
                                                hi,
                                                "प्रत्येक कोड 7 दिनों तक वैध रहेगा। कृपया पर्चियाँ जल्द बाँटें।",
                                                "Each code stays valid for 7 days. Please distribute slips promptly."
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is ParentInviteSlipPlanResult.Denied -> {
                        Text(
                            text = p10Label(hi, plan.reasonHi, plan.reasonEn),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.negativeAmount
                        )
                    }
                    is ParentInviteSlipPlanResult.FlagDisabled -> {
                        Text(
                            text = p10Label(hi, plan.reasonHi, plan.reasonEn),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    null -> Unit
                }

                val done = generationResult
                if (done != null) {
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_invite_slips_done_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Text(
                                text = p10Label(
                                    hi,
                                    "PDF तैयार: ${done.slips.size} पर्चियाँ (${done.totalPageCount} पृष्ठ)",
                                    "PDF ready: ${done.slips.size} slips (${done.totalPageCount} pages)"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = p10Label(
                                    hi,
                                    "नए कोड: ${done.summary.newlyIssuedCount} • पुनः उपयोग: ${done.summary.reusedCount} • असफल: ${done.summary.failures.size}",
                                    "New codes: ${done.summary.newlyIssuedCount} • Reused: ${done.summary.reusedCount} • Failed: ${done.summary.failures.size}"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                            val pdfFile = done.pdfFile
                            if (pdfFile != null) {
                                GlassButton(
                                    text = p10Label(hi, "PDF साझा करें या सहेजें", "Share or Save PDF"),
                                    onClick = {
                                        PdfExportHelper.shareFile(
                                            context = context,
                                            file = pdfFile,
                                            mimeType = "application/pdf",
                                            chooserTitle = p10Label(hi, "लिंक पर्चियाँ साझा करें", "Share Link Slips")
                                        )
                                    },
                                    variant = GlassButtonVariant.Primary,
                                    leadingIcon = Icons.Default.Share,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("parent_invite_slips_share_btn")
                                )
                                GlassButton(
                                    text = p10Label(hi, "सीधे प्रिंट करें", "Print Directly"),
                                    onClick = {
                                        PdfExportHelper.printPdfFile(
                                            context = context,
                                            file = pdfFile,
                                            jobName = p10Label(hi, "अभिभावक लिंक पर्चियाँ", "Parent Link Slips"),
                                            isLandscape = false
                                        )
                                    },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Print,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("parent_invite_slips_print_btn")
                                )
                            }
                        }
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount,
                        modifier = Modifier.testTag("parent_invite_slips_error_text")
                    )
                }
            }
        }
    }
}

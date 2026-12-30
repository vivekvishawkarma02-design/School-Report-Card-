package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IdCardTemplate
import com.example.domain.ResolvedDocumentSignatures
import com.example.domain.WhatsAppMessageType
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.theme.AppTheme
import com.example.util.IdCardBatchPdfRequest
import com.example.util.IdCardPdfGenerationResult
import com.example.util.IdCardPdfGenerator
import com.example.util.PdfExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

/**
 * Pre-generation preview & batch PDF generator for CR80 Student/Staff ID cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdCardBatchPreviewAndGenerateDialog(
    school: SchoolEntity,
    schoolKey: String,
    session: String,
    subjects: List<IdCardSubjectData>,
    signatures: ResolvedDocumentSignatures?,
    offlinePrefs: OfflinePrefsStore,
    isOwner: Boolean,
    isHindi: Boolean,
    whatsAppController: WhatsAppShareController,
    onDismiss: () -> Unit,
    batchScopeTitle: String = ""
) {
    val context = LocalContext.current
    val feedback = LocalFeedbackController.current
    val coroutineScope = rememberCoroutineScope()
    val radii = AppTheme.radii

    var settings by remember(schoolKey) {
        mutableStateOf(offlinePrefs.getIdCardPrintSettings(schoolKey))
    }

    fun updateSettings(newSettings: IdCardPrintSettings) {
        val clean = newSettings.enforceQ1cInvariants()
        settings = clean
        offlinePrefs.setIdCardPrintSettings(schoolKey, clean)
    }

    var previewBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var selectedPreviewTab by remember { mutableIntStateOf(0) }
    var isRenderingPreview by remember { mutableStateOf(false) }

    var isGeneratingPdf by remember { mutableStateOf(false) }
    var showQuickCustomize by remember { mutableStateOf(false) }
    var progressCompleted by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(subjects.size) }
    var generationJob by remember { mutableStateOf<Job?>(null) }
    var generationResult by remember { mutableStateOf<IdCardPdfGenerationResult?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val file = generationResult?.pdfFile
        if (uri != null && file != null && file.exists()) {
            val ok = PdfExportHelper.copyFileToUri(context, file, uri)
            if (ok) {
                feedback.showSuccess(
                    suiteUiStr(isHindi, "आईडी कार्ड पीडीएफ डिवाइस में सहेजा गया।", "ID Cards PDF saved to device.")
                )
            } else {
                feedback.showError(
                    suiteUiStr(isHindi, "पीडीएफ सहेजने में त्रुटि हुई।", "Failed to save ID Cards PDF.")
                )
            }
        }
    }

    LaunchedEffect(subjects, settings, school.name, session) {
        isRenderingPreview = true
        val request = IdCardBatchPdfRequest(
            school = school,
            session = session,
            subjects = subjects,
            settings = settings,
            signatures = signatures,
            isHindiLabels = isHindi
        )
        val rendered = withContext(Dispatchers.Default) {
            IdCardPdfGenerator.renderFirstPageFrontAndBackPreview(request = request, scale = 2)
        }
        val old = previewBitmaps
        previewBitmaps = rendered
        if (selectedPreviewTab >= rendered.size) {
            selectedPreviewTab = 0
        }
        old.forEach { bmp ->
            if (!bmp.isRecycled && !rendered.contains(bmp)) {
                bmp.recycle()
            }
        }
        isRenderingPreview = false
    }

    DisposableEffect(Unit) {
        onDispose {
            generationJob?.cancel()
            previewBitmaps.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    val missingPhotoSubjects = remember(subjects) {
        subjects.filter { !it.hasPhoto }
    }
    val totalPagesEstimate = remember(subjects.size, settings) {
        IdCardLayoutEngine.computeTotalPdfPages(
            subjectCount = subjects.size,
            orientation = settings.orientation,
            paperMode = settings.paperMode,
            sideMode = settings.sideMode
        )
    }
    val isStaffBatch = subjects.firstOrNull()?.kind == IdCardSubjectKind.STAFF

    fun startBatchPdfGeneration() {
        if (!isOwner) {
            feedback.showInfo(
                suiteUiStr(isHindi, "केवल स्कूल ओनर आईडी कार्ड पीडीएफ बना या साझा कर सकते हैं।", "Only the School Owner can generate or share ID cards.")
            )
            return
        }
        if (subjects.isEmpty()) {
            feedback.showInfo(
                suiteUiStr(isHindi, "कृपया कम से कम एक छात्र या स्टाफ़ चुनें।", "Please select at least one student or staff member.")
            )
            return
        }
        generationJob?.cancel()
        isGeneratingPdf = true
        progressCompleted = 0
        progressTotal = subjects.size

        generationJob = coroutineScope.launch {
            try {
                val request = IdCardBatchPdfRequest(
                    school = school,
                    session = session,
                    subjects = subjects,
                    settings = settings,
                    signatures = signatures,
                    isHindiLabels = isHindi,
                    chunkSize = IdCardPdfGenerator.DEFAULT_CHUNK_SIZE
                )
                val result = withContext(Dispatchers.IO) {
                    IdCardPdfGenerator.generateIdCardsBatchPdf(
                        context = context,
                        request = request,
                        isCancelled = { coroutineContext[Job]?.isActive == false },
                        onProgress = { done, total ->
                            progressCompleted = done
                            progressTotal = total
                        }
                    )
                }
                ensureActive()
                generationResult = result
                isGeneratingPdf = false
                feedback.showSuccess(
                    suiteUiFmt(isHindi, "{0} आईडी कार्ड ({1} पेज) तैयार हैं।", "Generated {0} ID cards ({1} pages).", result.totalCardsRendered, result.totalPages)
                )
            } catch (_: CancellationException) {
                isGeneratingPdf = false
                feedback.showInfo(
                    suiteUiStr(isHindi, "आईडी कार्ड पीडीएफ बनाना रद्द किया गया।", "ID card PDF generation cancelled.")
                )
            } catch (e: Exception) {
                isGeneratingPdf = false
                feedback.showError(
                    suiteUiFmt(isHindi, "आईडी कार्ड बनाने में त्रुटि: {0}", "Failed to generate ID cards: {0}", e.message)
                )
            }
        }
    }

    val dialogConfirmLabel = if (isGeneratingPdf) {
        suiteUiStr(isHindi, "रद्द करें", "Cancel Generation")
    } else if (missingPhotoSubjects.isNotEmpty() && generationResult == null) {
        suiteUiFmt(isHindi, "फिर भी प्रिंट करें ({0})", "Print Anyway ({0})", subjects.size)
    } else if (generationResult != null) {
        suiteUiStr(isHindi, "फिर से बनाएं", "Regenerate PDF")
    } else {
        suiteUiFmt(isHindi, "पीडीएफ बनाएं ({0})", "Generate PDF ({0})", subjects.size)
    }

    GlassDialog(
        onDismissRequest = {
            generationJob?.cancel()
            onDismiss()
        },
        title = if (isStaffBatch) {
            suiteUiStr(isHindi, "स्टाफ़ आईडी कार्ड प्रीव्यू और प्रिंट (CR80)", "Staff ID Cards Preview & Print (CR80)")
        } else {
            suiteUiStr(isHindi, "छात्र आईडी कार्ड प्रीव्यू और प्रिंट (CR80)", "Student ID Cards Preview & Print (CR80)")
        },
        icon = Icons.Default.Badge,
        confirmLabel = dialogConfirmLabel,
        onConfirm = {
            if (isGeneratingPdf) {
                generationJob?.cancel()
            } else {
                startBatchPdfGeneration()
            }
        },
        confirmEnabled = subjects.isNotEmpty() && isOwner,
        confirmTestTag = "id_card_generate_pdf_button",
        dismissLabel = suiteUiStr(isHindi, "बंद करें", "Close"),
        onDismiss = {
            generationJob?.cancel()
            onDismiss()
        },
        dismissTestTag = "id_card_dialog_close_button",
        modifier = Modifier.testTag("id_card_batch_preview_dialog")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
        ) {
            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Regular,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("id_card_batch_summary_banner")
            ) {
                Column(
                    modifier = Modifier.padding(AppTheme.spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val countLabel = if (isStaffBatch) {
                        suiteUiFmt(isHindi, "{0} स्टाफ़ सदस्य चुने गए", "{0} Staff selected", subjects.size)
                    } else {
                        suiteUiFmt(isHindi, "{0} छात्र चुने गए", "{0} Students selected", subjects.size)
                    }
                    Text(
                        text = listOfNotNull(
                            batchScopeTitle.takeIf { it.isNotBlank() },
                            countLabel,
                            suiteUiFmt(isHindi, "{0} पीडीएफ पेज", "{0} PDF page(s)", totalPagesEstimate)
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isHindi) {
                            "टेम्पलेट: ${settings.template.labelHi} • ${settings.orientation.wireValue} • " +
                                if (settings.sideMode.includesBackSide) "आगे + पीछे (${settings.duplexFlipEdge.wireValue})"
                                else "केवल आगे"
                        } else {
                            "Template: ${settings.template.labelEn} • ${settings.orientation.wireValue} • " +
                                if (settings.sideMode.includesBackSide) "Front + Back (Duplex: ${settings.duplexFlipEdge.labelEn})"
                                else "Front Only"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (missingPhotoSubjects.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(radii.md),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_missing_photo_warning_card")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = suiteUiStr(isHindi, "फ़ोटो नहीं होने की चेतावनी", "Missing photos warning"),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = suiteUiFmt(isHindi, "{0} कार्ड में फ़ोटो नहीं है (सिल्हूट आइकन छपेगा)", "{0} card(s) have no photo (clean silhouette placeholder will print)", missingPhotoSubjects.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        val sampleNames = missingPhotoSubjects.take(6).joinToString(", ") { it.fullName }
                        val moreSuffix = if (missingPhotoSubjects.size > 6) {
                            suiteUiFmt(isHindi, " और +{0} अन्य", " and +{0} more", missingPhotoSubjects.size - 6)
                        } else ""
                        Text(
                            text = sampleNames + moreSuffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IdCardTemplate.entries.forEach { t ->
                    GlassChip(
                        label = suiteUiStr(isHindi, t.labelHi, t.labelEn),
                        selected = settings.template == t,
                        onClick = {
                            generationResult = null
                            updateSettings(settings.copy(template = t))
                        },
                        modifier = Modifier.testTag("preview_template_chip_${t.wireValue}")
                    )
                }
                IdCardOrientation.entries.forEach { o ->
                    GlassChip(
                        label = if (o == IdCardOrientation.PORTRAIT) {
                            suiteUiStr(isHindi, "पोर्ट्रेट (8/A4)", "Portrait (8/A4)")
                        } else {
                            suiteUiStr(isHindi, "लैंडस्केप (10/A4)", "Landscape (10/A4)")
                        },
                        selected = settings.orientation == o,
                        onClick = {
                            generationResult = null
                            updateSettings(settings.copy(orientation = o))
                        },
                        modifier = Modifier.testTag("preview_orientation_chip_${o.wireValue}")
                    )
                }
                GlassChip(
                    label = if (settings.sideMode.includesBackSide) {
                        suiteUiStr(isHindi, "आगे + पीछे (दोनों तरफ)", "Front + Back (Duplex)")
                    } else {
                        suiteUiStr(isHindi, "केवल आगे", "Front Only")
                    },
                    selected = settings.sideMode.includesBackSide,
                    onClick = {
                        generationResult = null
                        val nextSide = if (settings.sideMode == IdCardSideMode.FRONT_AND_BACK_DUPLEX) {
                            IdCardSideMode.FRONT_ONLY
                        } else {
                            IdCardSideMode.FRONT_AND_BACK_DUPLEX
                        }
                        updateSettings(settings.copy(sideMode = nextSide))
                    },
                    modifier = Modifier.testTag("preview_toggle_duplex_chip")
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "रंग व फ़ील्ड बदलें", "Style & Fields"),
                    selected = showQuickCustomize,
                    leadingIcon = Icons.Default.Tune,
                    onClick = { showQuickCustomize = !showQuickCustomize },
                    modifier = Modifier.testTag("preview_toggle_customize_chip")
                )
            }

            AnimatedVisibility(visible = showQuickCustomize) {
                Surface(
                    shape = RoundedCornerShape(radii.md),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_quick_customize_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val fallbackAccent = MaterialTheme.colorScheme.primary
                        Text(
                            text = suiteUiStr(isHindi, "ब्रांड रंग व फ़ोटो आकार:", "Brand Colour & Photo Shape:"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IdCardAccentPreset.entries.forEach { preset ->
                                val isSel = settings.accentColorHex.equals(preset.hex, ignoreCase = true)
                                val swatchColor = remember(preset.hex, fallbackAccent) {
                                    runCatching { Color(android.graphics.Color.parseColor(preset.hex)) }
                                        .getOrDefault(fallbackAccent)
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = isOwner) {
                                            generationResult = null
                                            updateSettings(settings.copy(accentColorHex = preset.hex))
                                        }
                                        .testTag("preview_accent_${preset.name}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        )
                                        Text(
                                            text = suiteUiStr(isHindi, preset.labelHi, preset.labelEn),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                label = suiteUiStr(isHindi, "गोल फ़ोटो", "Rounded Photo"),
                                selected = settings.photoShape == IdCardPhotoShape.ROUNDED,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(photoShape = IdCardPhotoShape.ROUNDED))
                                    }
                                },
                                modifier = Modifier.testTag("preview_photo_rounded_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "चौकोर फ़ोटो", "Square Photo"),
                                selected = settings.photoShape == IdCardPhotoShape.SQUARE,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(photoShape = IdCardPhotoShape.SQUARE))
                                    }
                                },
                                modifier = Modifier.testTag("preview_photo_square_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "पिता/अभिभावक", "Guardian"),
                                selected = settings.showFatherGuardianName,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(showFatherGuardianName = !settings.showFatherGuardianName))
                                    }
                                },
                                modifier = Modifier.testTag("preview_field_guardian_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "जन्म तिथि", "DOB"),
                                selected = settings.showDob,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(showDob = !settings.showDob))
                                    }
                                },
                                modifier = Modifier.testTag("preview_field_dob_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "ब्लड ग्रुप", "Blood Grp"),
                                selected = settings.showBloodGroupIfPresent,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(showBloodGroupIfPresent = !settings.showBloodGroupIfPresent))
                                    }
                                },
                                modifier = Modifier.testTag("preview_field_blood_chip")
                            )
                            GlassChip(
                                label = suiteUiStr(isHindi, "हस्ताक्षर", "Signature"),
                                selected = settings.showPrincipalSignature,
                                onClick = {
                                    if (isOwner) {
                                        generationResult = null
                                        updateSettings(settings.copy(showPrincipalSignature = !settings.showPrincipalSignature))
                                    }
                                },
                                modifier = Modifier.testTag("preview_field_sig_chip")
                            )
                        }
                    }
                }
            }

            Text(
                text = suiteUiStr(isHindi, "पहले पेज का लाइव प्रीव्यू (आगे और पीछे):", "First Page Live Preview (Front & Back):"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            if (previewBitmaps.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    GlassChip(
                        label = suiteUiStr(isHindi, "सामने का पेज (पेज 1)", "Front Page 1"),
                        selected = selectedPreviewTab == 0,
                        onClick = { selectedPreviewTab = 0 },
                        modifier = Modifier.testTag("id_card_preview_tab_front")
                    )
                    GlassChip(
                        label = suiteUiStr(isHindi, "पीछे का पेज (पेज 2)", "Back Page 2 (Duplex Mirrored)"),
                        selected = selectedPreviewTab == 1,
                        onClick = { selectedPreviewTab = 1 },
                        modifier = Modifier.testTag("id_card_preview_tab_back")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 210.dp, max = 340.dp)
                    .clip(RoundedCornerShape(radii.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(radii.md))
                    .padding(8.dp)
                    .testTag("id_card_first_page_preview_box"),
                contentAlignment = Alignment.Center
            ) {
                val activeBmp = previewBitmaps.getOrNull(selectedPreviewTab)
                if (isRenderingPreview || activeBmp == null || activeBmp.isRecycled) {
                    Text(
                        text = suiteUiStr(isHindi, "प्रीव्यू तैयार हो रहा है…", "Rendering first-page preview…"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Image(
                        bitmap = activeBmp.asImageBitmap(),
                        contentDescription = if (selectedPreviewTab == 0) {
                            suiteUiStr(isHindi, "आगे का आईडी कार्ड प्रीव्यू", "Front ID card page preview")
                        } else {
                            suiteUiStr(isHindi, "पीछे का आईडी कार्ड प्रीव्यू", "Back ID card page preview")
                        },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (isGeneratingPdf) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Regular,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_generation_progress_card")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val safeTotal = progressTotal.coerceAtLeast(1)
                        val fraction = (progressCompleted.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                        Text(
                            text = suiteUiFmt(isHindi, "आईडी कार्ड बन रहे हैं: {0} / {1} (40 प्रति बैच)…", "Generating ID cards: {0} / {1} (40 per chunk)…", progressCompleted, progressTotal),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(radii.xs))
                        )
                        GlassButton(
                            text = suiteUiStr(isHindi, "बनाना रद्द करें", "Cancel Generation"),
                            leadingIcon = Icons.Default.Close,
                            variant = GlassButtonVariant.Secondary,
                            onClick = { generationJob?.cancel() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("id_card_cancel_generation_button")
                        )
                    }
                }
            }

            val currentResult = generationResult
            if (currentResult != null && currentResult.skippedPhotoWarnings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id_card_skipped_photo_warnings")
                ) {
                    Column(
                        modifier = Modifier.padding(AppTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = suiteUiFmt(isHindi, "{0} खराब फ़ोटो को छोड़कर सिल्हूट प्रिंट किया गया:", "Skipped {0} unreadable photo(s) with placeholder:", currentResult.skippedPhotoWarnings.size),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        currentResult.skippedPhotoWarnings.take(4).forEach { warn ->
                            Text(
                                text = "• $warn",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            if (currentResult != null && currentResult.pdfFile.exists()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    text = if (isHindi) {
                        "तैयार: ${currentResult.totalCardsRendered} कार्ड • ${currentResult.totalPages} पेज (${currentResult.pdfFile.name})"
                    } else {
                        "Ready: ${currentResult.totalCardsRendered} card(s) • ${currentResult.totalPages} page(s)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                val singleSubject = subjects.singleOrNull()
                val shareMessage = if (singleSubject != null) {
                    suiteUiFmt(isHindi, "{0} ({1}): {2} ({3}) का आईडी कार्ड पीडीएफ संलग्न है।", "{0} ({1}): Attached is the ID Card PDF for {2} ({3}).", school.name, session, singleSubject.fullName, singleSubject.primaryRoleOrClassLine)
                } else {
                    suiteUiFmt(isHindi, "{0} ({1}): {2} आईडी कार्ड ({3} पेज) पीडीएफ संलग्न है।", "{0} ({1}): Attached is the ID Cards PDF ({2} cards, {3} pages).", school.name, session, currentResult.totalCardsRendered, currentResult.totalPages)
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
                ) {
                    GlassButton(
                        text = suiteUiStr(isHindi, "WhatsApp पर भेजें", "WhatsApp Share"),
                        leadingIcon = Icons.AutoMirrored.Filled.Send,
                        onClick = {
                            whatsAppController.share(
                                WhatsAppShareRequest(
                                    schoolDocId = schoolKey,
                                    studentDocId = singleSubject?.uniqueId.orEmpty(),
                                    studentName = singleSubject?.fullName ?: "${subjects.size} ID Cards",
                                    className = singleSubject?.primaryRoleOrClassLine.orEmpty(),
                                    guardianName = singleSubject?.secondaryLineValue.orEmpty(),
                                    rawMobile = singleSubject?.emergencyPhone.orEmpty(),
                                    messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                    initialMessage = shareMessage,
                                    attachmentFile = currentResult.pdfFile,
                                    attachmentMimeType = "application/pdf",
                                    attachmentLabel = currentResult.pdfFile.name,
                                    allowDirectShareWithoutPhone = true,
                                    promptSentConfirmation = singleSubject != null
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_whatsapp_share_button")
                    )

                    GlassButton(
                        text = suiteUiStr(isHindi, "प्रिंट करें", "Print PDF"),
                        leadingIcon = Icons.Default.Print,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            val isLandscapePage = settings.paperMode == IdCardPaperMode.SINGLE_CARD_CR80 &&
                                settings.orientation == IdCardOrientation.LANDSCAPE
                            PdfExportHelper.printPdfFile(
                                context = context,
                                file = currentResult.pdfFile,
                                jobName = currentResult.pdfFile.nameWithoutExtension,
                                isLandscape = isLandscapePage
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_print_pdf_button")
                    )

                    GlassButton(
                        text = suiteUiStr(isHindi, "पीडीएफ सहेजें", "Save PDF"),
                        leadingIcon = Icons.Default.Download,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            savePdfLauncher.launch(currentResult.pdfFile.name)
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_save_pdf_button")
                    )

                    GlassButton(
                        text = suiteUiStr(isHindi, "अन्य ऐप से साझा करें", "Share Other"),
                        leadingIcon = Icons.Default.Share,
                        variant = GlassButtonVariant.Secondary,
                        onClick = {
                            PdfExportHelper.shareFile(
                                context = context,
                                file = currentResult.pdfFile,
                                mimeType = "application/pdf",
                                chooserTitle = suiteUiStr(isHindi, "आईडी कार्ड पीडीएफ साझा करें", "Share ID Cards PDF")
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("id_card_system_share_button")
                    )
                }
            }
        }
    }
}

/**
 * Staff ID Card Selection Dialog for Teachers Directory & Staff Salary Setup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffIdCardSelectionDialog(
    allStaffSubjects: List<IdCardSubjectData>,
    initialSelectedIds: Set<String> = allStaffSubjects.map { it.uniqueId }.toSet(),
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmSelection: (List<IdCardSubjectData>) -> Unit
) {
    val radii = AppTheme.radii
    var searchQuery by remember { mutableStateOf("") }
    var selectedIds by remember(allStaffSubjects) {
        mutableStateOf(
            if (initialSelectedIds.isNotEmpty()) initialSelectedIds
            else allStaffSubjects.map { it.uniqueId }.toSet()
        )
    }

    val filteredStaff = remember(allStaffSubjects, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            allStaffSubjects
        } else {
            allStaffSubjects.filter { s ->
                s.fullName.lowercase().contains(q) ||
                    s.primaryRoleOrClassLine.lowercase().contains(q) ||
                    s.badgeCodeLabel.lowercase().contains(q) ||
                    s.secondaryLineValue.lowercase().contains(q)
            }
        }
    }

    val chosenList = remember(allStaffSubjects, selectedIds) {
        allStaffSubjects.filter { selectedIds.contains(it.uniqueId) }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "स्टाफ़ आईडी कार्ड चुनें ({0}/{1})", "Select Staff for ID Cards ({0}/{1})", selectedIds.size, allStaffSubjects.size),
        icon = Icons.Default.Badge,
        confirmLabel = suiteUiFmt(isHindi, "प्रीव्यू और प्रिंट ({0})", "Preview & Print ({0})", chosenList.size),
        onConfirm = { onConfirmSelection(chosenList) },
        confirmEnabled = chosenList.isNotEmpty(),
        confirmTestTag = "staff_id_card_open_preview_button",
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss,
        dismissTestTag = "staff_id_card_cancel_button",
        modifier = Modifier.testTag("staff_id_card_selection_dialog")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm)
        ) {
            GlassTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = suiteUiStr(isHindi, "नाम, पद या स्टाफ़ कोड से खोजें", "Search by name, role or staff code"),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("staff_id_card_search_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)
            ) {
                GlassChip(
                    label = suiteUiFmt(isHindi, "सभी चुनें ({0})", "Select All ({0})", allStaffSubjects.size),
                    selected = selectedIds.size == allStaffSubjects.size && allStaffSubjects.isNotEmpty(),
                    leadingIcon = Icons.Default.SelectAll,
                    onClick = {
                        selectedIds = allStaffSubjects.map { it.uniqueId }.toSet()
                    },
                    modifier = Modifier.testTag("staff_id_card_select_all_chip")
                )
                GlassChip(
                    label = suiteUiStr(isHindi, "चयन हटाएं", "Clear Selection"),
                    selected = false,
                    onClick = { selectedIds = emptySet() },
                    modifier = Modifier.testTag("staff_id_card_clear_all_chip")
                )
            }

            if (filteredStaff.isEmpty()) {
                Text(
                    text = suiteUiStr(isHindi, "कोई स्टाफ़ सदस्य नहीं मिला।", "No staff members found."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = AppTheme.spacing.sm)
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filteredStaff.forEach { staff ->
                        val isChecked = selectedIds.contains(staff.uniqueId)
                        Surface(
                            shape = RoundedCornerShape(radii.sm),
                            color = if (isChecked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(radii.sm))
                                .clickable {
                                    selectedIds = if (isChecked) {
                                        selectedIds - staff.uniqueId
                                    } else {
                                        selectedIds + staff.uniqueId
                                    }
                                }
                                .testTag("staff_id_card_row_${staff.uniqueId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + staff.uniqueId
                                        } else {
                                            selectedIds - staff.uniqueId
                                        }
                                    }
                                )
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = staff.fullName,
                                    tint = if (staff.hasPhoto) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = staff.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subLine = listOfNotNull(
                                        staff.primaryRoleOrClassLine.takeIf { it.isNotBlank() },
                                        staff.badgeCodeLabel.takeIf { it.isNotBlank() },
                                        if (!staff.hasPhoto) {
                                            suiteUiStr(isHindi, "फ़ोटो नहीं (सिल्हूट)", "No photo (silhouette)")
                                        } else null
                                    ).joinToString(" • ")
                                    Text(
                                        text = subLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

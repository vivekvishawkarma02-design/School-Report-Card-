package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayOfWeekCode
import com.example.domain.FreeTeacherEntry
import com.example.domain.TimetableEngine
import com.example.util.TimetablePrintOrientation
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.PdfExportHelper

@Composable
internal fun FreePeriodsTab(
    uiState: SchoolUiState,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = uiState.phase10HindiLabels
    val bottomPadding = rememberScrollBottomPadding()
    val structure = remember(selectedSchoolDocId, uiState.effectivePeriodStructuresBySchool) {
        uiState.periodStructureForSchool(selectedSchoolDocId)
    }
    val workingDays = remember(structure) {
        structure.workingDays.sortedBy { it.sortOrder }.ifEmpty { DayOfWeekCode.defaultWorkingDays }
    }
    var selectedDay by remember(workingDays) { mutableStateOf(workingDays.first()) }
    LaunchedEffect(workingDays) {
        if (selectedDay !in workingDays) selectedDay = workingDays.first()
    }

    val teachingSlots = remember(structure, selectedDay) {
        structure.slotsFor(selectedDay).filter { it.type.countsAsTeachingPeriod }
    }
    var selectedSlotId by remember(teachingSlots) { mutableStateOf(teachingSlots.firstOrNull()?.id.orEmpty()) }
    LaunchedEffect(teachingSlots) {
        if (teachingSlots.none { it.id == selectedSlotId }) {
            selectedSlotId = teachingSlots.firstOrNull()?.id.orEmpty()
        }
    }
    val selectedSlot = teachingSlots.firstOrNull { it.id == selectedSlotId } ?: teachingSlots.firstOrNull()

    val freeTeachers: List<FreeTeacherEntry> = remember(
        selectedSchoolDocId,
        uiState.filter.session,
        selectedDay,
        selectedSlot,
        uiState.teachers,
        uiState.activeSessionTimetableCells,
        uiState.effectivePeriodStructuresBySchool
    ) {
        if (selectedSlot == null) emptyList()
        else TimetableEngine.findFreeTeachers(
            schoolId = selectedSchoolDocId,
            session = uiState.filter.session,
            day = selectedDay,
            slot = selectedSlot,
            teachers = uiState.availableTimetableTeachers(),
            cellsInSession = uiState.activeSessionTimetableCells,
            periodStructuresBySchool = uiState.effectivePeriodStructuresBySchool
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassCard(
            intensity = GlassIntensity.Regular,
            contentPadding = PaddingValues(DesignTokens.Spacing.md),
            modifier = Modifier.padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm)
        ) {
            if (uiState.activeSchools.size > 1) {
                CompactDropdownSelector(
                    label = p10Label(isHindi, "स्कूल समय संदर्भ", "School Timing Reference"),
                    selectedValue = uiState.schoolNameByDocId(selectedSchoolDocId),
                    options = uiState.activeSchools.map { it.name },
                    onSelect = { picked ->
                        uiState.activeSchools.firstOrNull { it.name == picked }?.let { s ->
                            uiState.schoolDocIdByLongId[s.id]?.let(onSelectSchoolDocId)
                        }
                    },
                    testTag = "tt_free_school_picker"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
            ) {
                workingDays.forEach { day ->
                    GlassChip(
                        label = day.shortLabel,
                        selected = selectedDay == day,
                        onClick = { selectedDay = day },
                        modifier = Modifier.testTag("tt_free_day_${day.wireValue}")
                    )
                }
            }

            if (teachingSlots.isNotEmpty()) {
                val slotOptions = teachingSlots.map { "${it.label} (${it.startTimeFormatted}–${it.endTimeFormatted})" }
                val curLabel = selectedSlot?.let { "${it.label} (${it.startTimeFormatted}–${it.endTimeFormatted})" } ?: slotOptions.first()
                CompactDropdownSelector(
                    label = p10Label(isHindi, "पीरियड स्लॉट", "Period Slot"),
                    selectedValue = curLabel,
                    options = slotOptions,
                    onSelect = { picked ->
                        val idx = slotOptions.indexOf(picked)
                        if (idx in teachingSlots.indices) selectedSlotId = teachingSlots[idx].id
                    },
                    testTag = "tt_free_slot_picker"
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("tt_free_teachers_list"),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.md + 2.dp,
                top = DesignTokens.Spacing.md + 2.dp,
                end = DesignTokens.Spacing.md + 2.dp,
                bottom = bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm + 2.dp)
        ) {
            item(key = "free_header") {
                val timeDesc = selectedSlot?.let { "${it.startTimeFormatted}–${it.endTimeFormatted}" }.orEmpty()
                Text(
                    text = p10Fmt(isHindi, "{1} को {0} खाली शिक्षक • {2} (सभी स्कूलों में जाँचा गया)", "{0} free teacher(s) on {1} • {2} (checked across all schools)", freeTeachers.size, selectedDay.fullLabel, timeDesc),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primaryAccent
                )
            }
            if (freeTeachers.isEmpty()) {
                item(key = "free_empty") {
                    EmptyState(
                        icon = AppIcons.Teacher,
                        title = p10Label(isHindi, "कोई खाली शिक्षक नहीं", "No free teachers"),
                        message = p10Label(isHindi, "इस स्लॉट में कोई सक्रिय शिक्षक खाली नहीं है।", "No active teachers are free during this slot.")
                    )
                }
            } else {
                items(freeTeachers, key = { it.teacher.id }) { entry ->
                    GlassCard(intensity = GlassIntensity.Regular, contentPadding = PaddingValues(DesignTokens.Spacing.md)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm + 2.dp)
                        ) {
                            StudentPhotoThumbnail(
                                photoBase64 = entry.teacher.photoBase64,
                                studentName = entry.teacher.name,
                                size = 42.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                AdaptiveTitleText(
                                    text = entry.teacher.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 2
                                )
                                val subLine = entry.teacher.subjects.joinToString(", ").ifBlank { p10Label(isHindi, "कोई विषय दर्ज नहीं", "No subjects listed") }
                                Text(
                                    text = subLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (entry.worksInSelectedSchool) p10Label(isHindi, "इस स्कूल में कार्यरत", "Works in this school") else p10Label(isHindi, "संस्थान का अन्य स्कूल", "Other school in organisation"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.worksInSelectedSchool) colors.positiveAmount else colors.secondaryAccent
                                )
                            }
                            val nearLimit = entry.periodsToday >= entry.maxPeriodsPerDay
                            StatusChip(
                                label = p10Fmt(isHindi, "आज {0}/{1}", "{0}/{1} today", entry.periodsToday, entry.maxPeriodsPerDay),
                                tone = if (nearLimit) StatusTone.WARNING else StatusTone.SUCCESS
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetablePrintHubDialog(
    schoolName: String,
    className: String,
    section: String,
    selectedTeacherName: String,
    hasSelectedTeacher: Boolean,
    onPrintClass: (TimetablePrintOrientation) -> Unit,
    onBatchAllClasses: (TimetablePrintOrientation, Boolean) -> Unit,
    onPrintTeacher: () -> Unit,
    onBatchAllTeachers: (Boolean) -> Unit,
    onPrintMaster: () -> Unit,
    onDismiss: () -> Unit,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    var orientation by remember { mutableStateOf(TimetablePrintOrientation.LANDSCAPE) }
    var includeZip by remember { mutableStateOf(true) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "समय-सारणी प्रिंट व निर्यात", "Print & Export Timetables"),
        subtitle = p10Label(isHindi, "ऑफ़लाइन A4 PDF और बैच ZIP निर्यात", "Offline A4 PDF & batch ZIP exports"),
        icon = Icons.Default.Print,
        confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = onDismiss,
        dismissLabel = null,
        onDismiss = null
    ) {
        Text(
            text = p10Label(isHindi, "कक्षा समय-सारणी ओरिएंटेशन", "Class Timetable Orientation"),
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs + 2.dp)
        ) {
            TimetablePrintOrientation.entries.forEach { orient ->
                GlassChip(
                    label = orient.label,
                    selected = orientation == orient,
                    onClick = { orientation = orient }
                )
            }
        }

        GlassButton(
            text = p10Fmt(isHindi, "कक्षा {0}-{1} PDF", "Class {0}-{1} PDF", className, section),
            onClick = { onPrintClass(orientation) },
            variant = GlassButtonVariant.Secondary,
            enabled = className.isNotBlank(),
            leadingIcon = Icons.Default.Print,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_single_class")
        )

        GlassButton(
            text = if (selectedTeacherName.isNotBlank()) p10Fmt(isHindi, "शिक्षक: {0}", "Teacher: {0}", selectedTeacherName) else p10Label(isHindi, "शिक्षक समय-सारणी", "Teacher Timetable"),
            onClick = onPrintTeacher,
            variant = GlassButtonVariant.Secondary,
            enabled = hasSelectedTeacher,
            leadingIcon = Icons.Default.Person,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_single_teacher")
        )

        GlassButton(
            text = p10Fmt(isHindi, "मास्टर — {0}", "Master — {0}", schoolName),
            onClick = onPrintMaster,
            variant = GlassButtonVariant.Secondary,
            leadingIcon = Icons.Default.TableChart,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_master")
        )

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))

        Text(
            text = p10Label(isHindi, "बैच निर्यात", "Batch Exports"),
            style = MaterialTheme.typography.labelLarge,
            color = colors.primaryAccent
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                .clickable { includeZip = !includeZip }
        ) {
            Checkbox(checked = includeZip, onCheckedChange = { includeZip = it })
            Text(
                p10Label(isHindi, "अलग-अलग PDF को ZIP संग्रह में भी जोड़ें", "Also bundle individual PDFs as a ZIP archive"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary
            )
        }

        GlassButton(
            text = p10Fmt(isHindi, "सभी कक्षाएँ (PDF{0})", "All Classes (PDF{0})", if (includeZip) "+ZIP" else ""),
            onClick = { onBatchAllClasses(orientation, includeZip) },
            leadingIcon = Icons.Default.Archive,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_batch_classes")
        )

        GlassButton(
            text = p10Fmt(isHindi, "सभी शिक्षक (PDF{0})", "All Teachers (PDF{0})", if (includeZip) "+ZIP" else ""),
            onClick = { onBatchAllTeachers(includeZip) },
            leadingIcon = Icons.Default.FolderZip,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("tt_export_batch_teachers")
        )
    }
}

@Composable
internal fun TimetablePdfPreviewDialog(
    pdfState: TimetablePdfPreviewState,
    onSavePdfToUri: (Uri) -> Unit,
    onSaveZipToUri: (Uri) -> Unit,
    onDismiss: () -> Unit,
    isHindiOverride: Boolean? = null
) {
    val context = LocalContext.current
    val activeLang = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value
    val isHindi = isHindiOverride ?: remember(activeLang, context) {
        activeLang != com.example.domain.RegionalLanguageRegistry.DEFAULT_CODE ||
            com.example.data.cloud.OfflinePrefsStore(context).getHindiLabelsEnabled()
    }
    val localizedStatusLabel = remember(pdfState.statusLabel, isHindi) {
        val raw = pdfState.statusLabel
        if (!isHindi || raw.isBlank()) {
            raw
        } else {
            val readyMatch = Regex("""^Ready \((\d+) page\(s\)(?:,\s*(.+))?\)$""").matchEntire(raw.trim())
            if (readyMatch != null) {
                val pages = readyMatch.groupValues[1]
                val extra = readyMatch.groupValues[2].ifBlank { "" }
                if (extra.isNotBlank()) {
                    p10Fmt(true, "तैयार ({0} पृष्ठ, {1})", raw, pages, extra)
                } else {
                    p10Fmt(true, "तैयार ({0} पृष्ठ)", raw, pages)
                }
            } else {
                raw
            }
        }
    }
    val waController = rememberWhatsAppShareController()
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val onFinishedPdfClosed = LocalOnFinishedPdfPreviewClosed.current
    val handleClosePreview = {
        val finishedSuccessfully = pdfState.generatedFile != null && !pdfState.isGenerating && pdfState.error == null
        onDismiss()
        if (finishedSuccessfully) {
            onFinishedPdfClosed(true)
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) onSavePdfToUri(uri)
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onSaveZipToUri(uri)
    }

    GlassDialog(
        onDismissRequest = { if (!pdfState.isGenerating) handleClosePreview() },
        title = pdfState.title.ifBlank { p10Label(isHindi, "PDF पूर्वावलोकन", "Timetable PDF Preview") },
        subtitle = localizedStatusLabel.takeIf { it.isNotBlank() },
        confirmLabel = p10Label(isHindi, "पूर्ण", "Done"),
        onConfirm = handleClosePreview,
        confirmEnabled = !pdfState.isGenerating,
        dismissLabel = null,
        onDismiss = null,
        lazyContent = {
            when {
                pdfState.isGenerating -> {
                    item(key = "tt_pdf_generating") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = DesignTokens.Spacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm + 2.dp)
                        ) {
                            com.example.ui.designsystem.LogoLoadingMark(
                                size = 56.dp,
                                progress = if (pdfState.progressTotal > 0) {
                                    (pdfState.progressCurrent.toFloat() / pdfState.progressTotal).coerceIn(0f, 1f)
                                } else {
                                    null
                                }
                            )
                            if (pdfState.progressTotal > 0) {
                                LinearProgressIndicator(
                                    progress = { (pdfState.progressCurrent.toFloat() / pdfState.progressTotal).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "${pdfState.progressCurrent} / ${pdfState.progressTotal}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                pdfState.error != null -> {
                    item(key = "tt_pdf_error") {
                        Text(
                            text = pdfState.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.negativeAmount
                        )
                    }
                }

                pdfState.generatedFile != null -> {
                    val pdfFile = pdfState.generatedFile
                    val zipFile = pdfState.generatedZipFile

                    if (pdfState.supportsSignatureToggle) {
                        item(key = "tt_pdf_signatures") {
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pdf_print_signatures_card"),
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                borderOverride = BorderStroke(1.dp, colors.solidBorder.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = DesignTokens.Spacing.minTouchTarget),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = p10Label(isHindi, "हस्ताक्षर और मुहर प्रिंट करें", "Print signatures and seal"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = pdfState.printSignaturesEnabled,
                                            onCheckedChange = { enabled ->
                                                pdfState.onTogglePrintSignatures?.invoke(enabled)
                                            },
                                            modifier = Modifier.testTag("pdf_print_signatures_switch")
                                        )
                                    }
                                    if (pdfState.signatureSummaryLine.isNotBlank()) {
                                        Text(
                                            text = pdfState.signatureSummaryLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                            modifier = Modifier.testTag("pdf_print_signatures_summary")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "tt_pdf_actions") {
                        AdaptiveActionRow(
                            actions = listOf(
                                AdaptiveActionItem(
                                    id = "print_pdf",
                                    label = p10Label(isHindi, "प्रिंट", "Print"),
                                    icon = Icons.Default.Print,
                                    variant = GlassButtonVariant.Primary,
                                    testTag = "tt_preview_print_button",
                                    onClick = {
                                        PdfExportHelper.printPdfFile(
                                            context = context,
                                            file = pdfFile,
                                            jobName = pdfFile.nameWithoutExtension,
                                            isLandscape = pdfState.isLandscape
                                        )
                                    }
                                ),
                                AdaptiveActionItem(
                                    id = "save_pdf",
                                    label = p10Label(isHindi, "सेव करें", "Save"),
                                    icon = Icons.Default.Download,
                                    variant = GlassButtonVariant.Secondary,
                                    testTag = "tt_preview_save_pdf_button",
                                    onClick = { savePdfLauncher.launch(pdfFile.name) }
                                ),
                                AdaptiveActionItem(
                                    id = "whatsapp_pdf",
                                    label = "WhatsApp",
                                    icon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Secondary,
                                    testTag = "tt_preview_whatsapp_pdf_button",
                                    onClick = {
                                        waController.share(
                                            WhatsAppShareRequest(
                                                studentName = pdfState.title.ifBlank { pdfFile.nameWithoutExtension },
                                                messageType = com.example.domain.WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                                contextDetail = "pdf_preview",
                                                initialMessage = pdfState.title.ifBlank { pdfFile.nameWithoutExtension },
                                                attachmentFile = pdfFile,
                                                attachmentMimeType = "application/pdf",
                                                allowDirectShareWithoutPhone = true,
                                                promptSentConfirmation = false
                                            )
                                        )
                                    }
                                ),
                                AdaptiveActionItem(
                                    id = "share_pdf",
                                    label = p10Label(isHindi, "शेयर", "Share"),
                                    icon = Icons.Default.Share,
                                    variant = GlassButtonVariant.Secondary,
                                    testTag = "tt_preview_share_pdf_button",
                                    onClick = {
                                        PdfExportHelper.shareFile(
                                            context = context,
                                            file = pdfFile,
                                            mimeType = "application/pdf",
                                            chooserTitle = p10Label(isHindi, "PDF शेयर करें", "Share PDF")
                                        )
                                    }
                                )
                            )
                        )
                    }

                    if (zipFile != null) {
                        item(key = "tt_zip_actions") {
                            AdaptiveActionRow(
                                actions = listOf(
                                    AdaptiveActionItem(
                                        id = "save_zip",
                                        label = p10Label(isHindi, "ZIP सेव करें", "Save ZIP"),
                                        icon = Icons.Default.FolderZip,
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "tt_preview_save_zip_button",
                                        onClick = { saveZipLauncher.launch(zipFile.name) }
                                    ),
                                    AdaptiveActionItem(
                                        id = "share_zip",
                                        label = p10Label(isHindi, "ZIP शेयर करें", "Share ZIP"),
                                        icon = Icons.Default.Share,
                                        variant = GlassButtonVariant.Secondary,
                                        testTag = "tt_preview_share_zip_button",
                                        onClick = {
                                            PdfExportHelper.shareFile(
                                                context = context,
                                                file = zipFile,
                                                mimeType = "application/zip",
                                                chooserTitle = p10Label(isHindi, "ZIP शेयर करें", "Share ZIP")
                                            )
                                        }
                                    )
                                )
                            )
                        }
                    }

                    if (pdfState.previewPages.isNotEmpty()) {
                        itemsIndexed(pdfState.previewPages) { index, bmp ->
                            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                                Text(
                                    text = p10Fmt(isHindi, "पृष्ठ {0} / {1}", "Page {0} of {1}", index + 1, pdfState.totalPages),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                val ratio = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f))
                                GlassSurface(
                                    shape = RoundedCornerShape(radii.sm),
                                    intensity = GlassIntensity.Subtle,
                                    borderOverride = BorderStroke(1.dp, colors.solidBorder)
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = p10Fmt(isHindi, "PDF पृष्ठ {0}", "PDF page {0}", index + 1),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(ratio)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

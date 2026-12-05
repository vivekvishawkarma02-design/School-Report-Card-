package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ParentMeetingRecord
import com.example.domain.RemarksPtmAndGateEngine
import com.example.domain.PtmCallStatus
import com.example.domain.PtmStudentCallEntry
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.theme.AppTheme
import java.util.Locale

// =============================================================================
// TAB 3: PARENT MEETINGS (PTM)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParentMeetingsPtmTab(
    viewModel: SchoolViewModel,
    uiState: SchoolUiState,
    hi: Boolean,
    activeSchoolDocId: String,
    activeSchoolLongId: Long,
    schoolName: String,
    session: String,
    todayIso: String,
    visibleClasses: List<String>,
    @Suppress("DEPRECATION")
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    val schoolMeetings = remember(uiState.parentMeetings, activeSchoolDocId, session) {
        uiState.parentMeetings
            .filter { it.schoolId == activeSchoolDocId && it.session == session }
            .sortedByDescending { it.dateIso }
    }

    var selectedMeetingId by remember(schoolMeetings) {
        mutableStateOf(schoolMeetings.firstOrNull()?.id.orEmpty())
    }
    val activeMeeting = remember(schoolMeetings, selectedMeetingId) {
        schoolMeetings.firstOrNull { it.id == selectedMeetingId } ?: schoolMeetings.firstOrNull()
    }

    var showCreatePtmCard by remember { mutableStateOf(schoolMeetings.isEmpty()) }
    var ptmDateIso by remember { mutableStateOf(todayIso) }
    var ptmTimeLabel by remember { mutableStateOf("10:00 AM - 01:00 PM") }
    var ptmTitle by remember { mutableStateOf("Parent-Teacher Meeting (PTM)") }
    var ptmClass by remember(visibleClasses) {
        mutableStateOf(visibleClasses.firstOrNull() ?: "ALL")
    }
    val entityLookup = rememberEntityLookup(uiState, schoolDocId = activeSchoolDocId, session = session)
    var ptmSection by remember { mutableStateOf("A") }
    var ptmAgendaNote by remember { mutableStateOf("") }

    val ptmSuggestions = remember(
        activeSchoolDocId,
        session,
        ptmClass,
        ptmSection,
        uiState.allStudents,
        uiState.allMarks,
        uiState.studentAttendanceSheets,
        uiState.studentRemarks
    ) {
        viewModel.computePtmStudentSuggestionsForScope(
            schoolDocId = activeSchoolDocId,
            session = session,
            className = ptmClass,
            section = if (ptmClass == "ALL") "ALL" else ptmSection
        )
    }

    val classStudentsForPtm = remember(
        uiState.allStudents,
        activeSchoolLongId,
        session,
        ptmClass,
        ptmSection
    ) {
        uiState.allStudents.filter { st ->
            st.schoolId == activeSchoolLongId &&
                st.session == session &&
                st.isActiveStatus &&
                (ptmClass == "ALL" || st.className.trim().equals(ptmClass, ignoreCase = true)) &&
                (ptmClass == "ALL" || ptmSection == "ALL" || st.section.trim().ifBlank { "A" }.equals(ptmSection, ignoreCase = true))
        }.sortedWith(compareBy({ it.className }, { if (it.rollNo > 0) it.rollNo else Int.MAX_VALUE }, { it.name }))
    }

    var selectedStudentIdsForNewPtm by remember(ptmClass, ptmSection, ptmSuggestions) {
        mutableStateOf(ptmSuggestions.map { it.studentId }.toSet())
    }

    var entryBeingEdited by remember { mutableStateOf<Pair<ParentMeetingRecord, PtmStudentCallEntry>?>(null) }

    LazyColumn(
        modifier = modifier.windowInsetsPadding(WindowInsets.navigationBars),
        contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = p10Label(
                                hi,
                                "अभिभावक बैठकें (PTM) (${schoolMeetings.size})",
                                "Parent-Teacher Meetings (${schoolMeetings.size})"
                            ),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = p10Label(
                                hi,
                                "कमजोर छात्रों व कम उपस्थिति वाले छात्रों के सुझावों के साथ बैठक बनाएँ",
                                "Create meetings with smart suggestions from Result Analysis & low attendance"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    Spacer(Modifier.width(spacing.sm))
                    GlassButton(
                        text = if (showCreatePtmCard) {
                            p10Label(hi, "फॉर्म छुपाएँ", "Hide Form")
                        } else {
                            p10Label(hi, "नई PTM बनाएँ", "New PTM")
                        },
                        onClick = { showCreatePtmCard = !showCreatePtmCard },
                        leadingIcon = Icons.Default.Add,
                        modifier = Modifier.testTag("ptm_toggle_create_btn")
                    )
                }

                if (schoolMeetings.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        schoolMeetings.forEach { mtg ->
                            val scopeStr = if (mtg.className == "ALL") "School" else "${mtg.className}-${mtg.section}"
                            GlassChip(
                                label = "${mtg.dateIso} • $scopeStr (${mtg.entries.size})",
                                selected = activeMeeting?.id == mtg.id,
                                onClick = { selectedMeetingId = mtg.id }
                            )
                        }
                    }
                }
            }
        }

        if (showCreatePtmCard) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    AdaptiveTitleText(
                        text = p10Label(hi, "नई अभिभावक बैठक (PTM) बनाएँ", "Schedule Parent Meeting (PTM)"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = ptmDateIso,
                                    onValueChange = { ptmDateIso = it },
                                    label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Meeting Date"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ptm_date_input")
                                )
                                GlassTextField(
                                    value = ptmTimeLabel,
                                    onValueChange = { ptmTimeLabel = it },
                                    label = p10Label(hi, "समय", "Time"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ptm_time_input")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                            ) {
                                GlassTextField(
                                    value = ptmDateIso,
                                    onValueChange = { ptmDateIso = it },
                                    label = p10Label(hi, "तारीख (YYYY-MM-DD)", "Meeting Date"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ptm_date_input")
                                )
                                GlassTextField(
                                    value = ptmTimeLabel,
                                    onValueChange = { ptmTimeLabel = it },
                                    label = p10Label(hi, "समय", "Time"),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ptm_time_input")
                                )
                            }
                        }
                    }

                    GlassTextField(
                        value = ptmTitle,
                        onValueChange = { ptmTitle = it },
                        label = p10Label(hi, "बैठक का शीर्षक", "Meeting Title"),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ptm_title_input")
                    )

                    Text(
                        text = p10Label(hi, "कक्षा या पूरा स्कूल चुनें:", "Select Class or Whole School:"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        if (uiState.isAdmin) {
                            GlassChip(
                                label = p10Label(hi, "पूरा स्कूल", "Whole School"),
                                selected = ptmClass == "ALL",
                                onClick = {
                                    ptmClass = "ALL"
                                    ptmSection = "ALL"
                                }
                            )
                        }
                        visibleClasses.forEach { cls ->
                            GlassChip(
                                label = cls,
                                selected = ptmClass.equals(cls, ignoreCase = true),
                                onClick = {
                                    ptmClass = cls
                                    if (ptmSection == "ALL") ptmSection = "A"
                                }
                            )
                        }
                    }

                    GlassSurface(
                        shape = RoundedCornerShape(10.dp),
                        tintOverride = colors.warningMoneyDueContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Text(
                                text = p10Label(
                                    hi,
                                    "स्मार्ट सुझाव (${ptmSuggestions.size}): परीक्षा परिणाम विश्लेषण (Weak Students), कम उपस्थिति (<75%) और टिप्पणियों से",
                                    "Smart Suggestions (${ptmSuggestions.size}): Weak students from Result Analysis, low attendance (<75%), & remarks"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.warningMoneyDue
                            )
                            if (ptmSuggestions.isNotEmpty()) {
                                ptmSuggestions.forEach { sug ->
                                    val isChecked = sug.studentId in selectedStudentIdsForNewPtm
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                selectedStudentIdsForNewPtm = if (isChecked) {
                                                    selectedStudentIdsForNewPtm - sug.studentId
                                                } else {
                                                    selectedStudentIdsForNewPtm + sug.studentId
                                                }
                                            }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedStudentIdsForNewPtm = if (checked) {
                                                    selectedStudentIdsForNewPtm + sug.studentId
                                                } else {
                                                    selectedStudentIdsForNewPtm - sug.studentId
                                                }
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${sug.studentName} (${sug.className}-${sug.section})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = sug.reasons.joinToString(" • "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.negativeAmount
                                            )
                                        }
                                    }
                                }
                            }
                            AdaptiveActionRow(
                                actions = listOf(
                                    AdaptiveActionItem(
                                        id = "ptm_sel_suggested",
                                        label = p10Label(hi, "सभी सुझाए गए चुनें", "Select Suggested (${ptmSuggestions.size})"),
                                        onClick = {
                                            selectedStudentIdsForNewPtm = ptmSuggestions.map { it.studentId }.toSet()
                                        }
                                    ),
                                    AdaptiveActionItem(
                                        id = "ptm_sel_all",
                                        label = p10Label(hi, "पूरी कक्षा चुनें", "Select All (${classStudentsForPtm.size})"),
                                        onClick = {
                                            selectedStudentIdsForNewPtm = classStudentsForPtm.map { uiState.resolveStudentDocKey(it) }.toSet()
                                        }
                                    )
                                ),
                                collapseToOverflowWhenTight = false
                            )
                        }
                    }

                    Text(
                        text = p10Label(
                            hi,
                            "बुलाए जाने वाले छात्र (${selectedStudentIdsForNewPtm.size} चयनित):",
                            "Students to be Called (${selectedStudentIdsForNewPtm.size} selected):"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        classStudentsForPtm.forEach { st ->
                            val stDocKey = uiState.resolveStudentDocKey(st)
                            val isSel = stDocKey in selectedStudentIdsForNewPtm
                            GlassChip(
                                label = "${st.name} (${st.className}-${st.section})",
                                selected = isSel,
                                onClick = {
                                    selectedStudentIdsForNewPtm = if (isSel) {
                                        selectedStudentIdsForNewPtm - stDocKey
                                    } else {
                                        selectedStudentIdsForNewPtm + stDocKey
                                    }
                                }
                            )
                        }
                    }

                    GlassButton(
                        text = p10Label(
                            hi,
                            "PTM सहेजें (${selectedStudentIdsForNewPtm.size} छात्र)",
                            "Save PTM (${selectedStudentIdsForNewPtm.size} Students Called)"
                        ),
                        onClick = {
                            val chosenStudents = classStudentsForPtm.filter { uiState.resolveStudentDocKey(it) in selectedStudentIdsForNewPtm }
                            if (chosenStudents.isEmpty()) {
                                Toast.makeText(
                                    context,
                                    p10Label(hi, "कृपया कम से कम एक छात्र चुनें", "Please pick at least one student to call"),
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@GlassButton
                            }
                            val sugByStudent = ptmSuggestions.associateBy { it.studentId }
                            val entries = chosenStudents.map { st ->
                                val docId = uiState.resolveStudentDocKey(st)
                                val sug = sugByStudent[docId]
                                PtmStudentCallEntry(
                                    studentId = docId,
                                    studentAdmNo = st.admNo.trim(),
                                    studentName = st.name.trim(),
                                    className = st.className.trim(),
                                    section = st.section.trim().uppercase(Locale.US).ifBlank { "A" },
                                    rollNo = st.rollNo.coerceAtLeast(0),
                                    guardianName = st.fatherName.ifBlank { st.motherName }.trim(),
                                    mobile = st.mobile.ifBlank { st.secondMobile }.trim(),
                                    suggestionReason = sug?.reasons?.joinToString("; ").orEmpty(),
                                    status = PtmCallStatus.CALLED
                                )
                            }
                            val secCode = if (ptmClass == "ALL") "ALL" else ptmSection
                            val mtgId = "ptm_${activeSchoolDocId}_${session}_${ptmDateIso}_${ptmClass}_${secCode}"
                                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                            val newMeeting = ParentMeetingRecord(
                                id = mtgId,
                                schoolId = activeSchoolDocId,
                                session = session,
                                title = ptmTitle.ifBlank { "Parent-Teacher Meeting (PTM)" },
                                dateIso = ptmDateIso,
                                timeLabel = ptmTimeLabel,
                                className = ptmClass,
                                section = secCode,
                                agenda = ptmAgendaNote,
                                entries = entries,
                                createdByUid = viewModel.currentUserId.ifBlank { uiState.currentMember?.uid.orEmpty() }.ifBlank { "local_user" },
                                createdByName = uiState.currentMember?.name?.ifBlank { "Teacher" } ?: "Teacher"
                            )
                            viewModel.saveParentMeeting(newMeeting) { ok, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) {
                                    selectedMeetingId = newMeeting.id
                                    showCreatePtmCard = false
                                }
                            }
                        },
                        enabled = selectedStudentIdsForNewPtm.isNotEmpty(),
                        leadingIcon = Icons.Default.Save,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ptm_save_meeting_btn")
                    )
                }
            }
        }

        if (activeMeeting != null) {
            item {
                val scopeText = if (activeMeeting.className == "ALL") {
                    p10Label(hi, "पूरा स्कूल", "Whole School")
                } else {
                    "${activeMeeting.className}-${activeMeeting.section}"
                }
                KeyNumberSummaryCard(
                    title = "${activeMeeting.title} • ${activeMeeting.dateIso}",
                    keyValue = "${activeMeeting.entries.size}",
                    keyLabel = p10Label(hi, "कुल बुलाए गए", "Called"),
                    subtitle = "$scopeText • ${activeMeeting.timeLabel}",
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(hi, "उपस्थित", "Attended"),
                            value = "${activeMeeting.attendedCount}",
                            accentColor = colors.positiveAmount
                        ),
                        SummaryDetailMetric(
                            label = p10Label(hi, "अनुपस्थित", "Not Attended"),
                            value = "${activeMeeting.notAttendedCount}",
                            accentColor = colors.negativeAmount
                        )
                    ),
                    trailingAction = {
                        GlassButton(
                            text = p10Label(hi, "A4 PTM सारांश", "A4 PDF"),
                            onClick = { viewModel.previewPtmSummaryPdf(activeMeeting) },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier.testTag("ptm_summary_pdf_btn")
                        )
                    }
                )
            }

            items(activeMeeting.entries, key = { "${activeMeeting.id}_${it.studentId}" }) { entry ->
                val resolvedStu = entityLookup.resolveStudent(
                    studentIdOrKey = entry.studentId,
                    storedName = entry.studentName,
                    storedClassName = entry.className,
                    storedSection = entry.section,
                    storedRollNo = entry.rollNo,
                    storedAdmNo = entry.studentAdmNo,
                    storedGuardianName = entry.guardianName,
                    storedMobile = entry.mobile
                )
                val liveEntry = remember(entry, resolvedStu) {
                    entry.copy(
                        studentName = resolvedStu.name,
                        className = resolvedStu.className,
                        section = resolvedStu.section,
                        rollNo = resolvedStu.rollNo,
                        guardianName = resolvedStu.guardianName,
                        mobile = resolvedStu.mobile
                    )
                }
                val inviteText = remember(activeMeeting, liveEntry, schoolName, hi) {
                    RemarksPtmAndGateEngine.buildPtmInvitationMessage(
                        schoolName = schoolName,
                        meeting = activeMeeting,
                        entry = liveEntry,
                        useHindi = hi
                    )
                }

                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ptm_entry_card_${entry.studentId}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${resolvedStu.displayNameWithStatus} (${resolvedStu.className}-${resolvedStu.section})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (entry.suggestionReason.isNotBlank()) {
                            Text(
                                text = "${p10Label(hi, "कारण", "Reason")}: ${entry.suggestionReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.negativeAmount
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        PtmCallStatus.entries.forEach { st ->
                            GlassChip(
                                label = if (hi) st.labelHi else st.labelEn,
                                selected = entry.status == st,
                                onClick = {
                                    viewModel.updatePtmStudentOutcome(
                                        meeting = activeMeeting,
                                        studentId = entry.studentId,
                                        status = st,
                                        discussionNote = entry.discussionNote,
                                        decision = entry.decision
                                    )
                                },
                                modifier = Modifier.testTag("ptm_status_chip_${entry.studentId}_${st.name.lowercase()}")
                            )
                        }
                    }

                    if (entry.discussionNote.isNotBlank() || entry.decision.isNotBlank()) {
                        GlassSurface(
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (entry.discussionNote.isNotBlank()) {
                                    Text(
                                        text = "${p10Label(hi, "चर्चा", "Discussed")}: ${entry.discussionNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary
                                    )
                                }
                                if (entry.decision.isNotBlank()) {
                                    Text(
                                        text = "${p10Label(hi, "निर्णय", "Decision")}: ${entry.decision}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    AdaptiveActionRow(
                        actions = listOf(
                            AdaptiveActionItem(
                                id = "ptm_edit_${entry.studentId}",
                                label = p10Label(hi, "चर्चा व निर्णय", "Note & Decision"),
                                icon = Icons.Default.Edit,
                                testTag = "ptm_edit_outcome_btn_${entry.studentId}",
                                onClick = { entryBeingEdited = activeMeeting to entry }
                            ),
                            AdaptiveActionItem(
                                id = "ptm_wa_${entry.studentId}",
                                label = p10Label(hi, "WhatsApp आमंत्रण", "WhatsApp Invite"),
                                icon = Icons.AutoMirrored.Filled.Send,
                                testTag = "ptm_whatsapp_invite_btn_${entry.studentId}",
                                onClick = {
                                    val waUri = RemarksPtmAndGateEngine.buildPtmWhatsAppUrl(
                                        rawMobile = resolvedStu.mobile,
                                        messageText = inviteText
                                    )
                                    val intent = if (waUri != null) {
                                        Intent(Intent.ACTION_VIEW, Uri.parse(waUri))
                                    } else {
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, inviteText)
                                        }
                                    }
                                    runCatching {
                                        context.startActivity(
                                            if (waUri != null) intent else Intent.createChooser(intent, "Share PTM Invite")
                                        )
                                    }.onFailure {
                                        clipboard.setText(AnnotatedString(inviteText))
                                        Toast.makeText(
                                            context,
                                            p10Label(hi, "आमंत्रण संदेश कॉपी किया गया", "Invitation copied to clipboard"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ),
                            AdaptiveActionItem(
                                id = "ptm_copy_${entry.studentId}",
                                label = p10Label(hi, "कॉपी करें", "Copy"),
                                icon = Icons.Default.ContentCopy,
                                onClick = {
                                    clipboard.setText(AnnotatedString(inviteText))
                                    Toast.makeText(
                                        context,
                                        p10Label(hi, "आमंत्रण कॉपी किया गया", "Invitation text copied"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            )
                        ),
                        collapseToOverflowWhenTight = false
                    )
                }
            }
        }
    }

    entryBeingEdited?.let { (meeting, entry) ->
        PtmOutcomeEditDialog(
            meeting = meeting,
            entry = entry,
            entityLookup = entityLookup,
            hi = hi,
            viewModel = viewModel,
            onDismiss = { entryBeingEdited = null }
        )
    }
}

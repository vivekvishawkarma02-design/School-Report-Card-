package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.AuthorDisplayHelper
import com.example.domain.DayCalendarStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentLifecycle
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.FloatingActionBar
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.LocalAppFeedbackHost
import com.example.ui.design.LocalHapticsEnabled
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.SkeletonList
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.semanticColorsFor
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.GlassChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyAttendanceTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    selectedSchoolDocId: String,
    onSelectSchoolDocId: (String) -> Unit,
    selectedClassName: String,
    onSelectClassName: (String) -> Unit,
    selectedSection: String,
    onSelectSection: (String) -> Unit,
    selectedDateIso: String,
    onSelectDateIso: (String) -> Unit,
    onOpenStudentProfile: (StudentEntity) -> Unit = {}
) {
    val isHindi = uiState.phase10HindiLabels
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val todayIso = remember { LeaveSubDateUtils.todayIso() }
    val selectedSchoolRecord = uiState.schoolRecordsByDocId[selectedSchoolDocId]
    val selectedSchoolLongId = selectedSchoolRecord?.stableId ?: uiState.activeSchool.id
    val selectedSchoolName = selectedSchoolRecord?.name ?: uiState.activeSchool.name

    // Filter schools/classes/sections visible to this user
    val visibleSchools = remember(uiState.schools, uiState.schoolDocIdByLongId, uiState.accessProfile, uiState.effectiveOwnTeacherScope) {
        uiState.schools.filter { sch ->
            val docId = uiState.schoolDocIdByLongId[sch.id].orEmpty()
            docId.isNotBlank() && (
                uiState.canEditSectionAttendance(docId, "", "") ||
                    uiState.canViewSectionAttendance(docId, "", "") ||
                    uiState.effectiveOwnTeacherScope?.classTeacherSections?.any { it.startsWith("$docId|") } == true
                )
        }
    }

    val schoolStudents = remember(uiState.allStudents, selectedSchoolLongId, uiState.filter.session) {
        uiState.allStudents.filter {
            it.schoolId == selectedSchoolLongId &&
                it.session == uiState.filter.session &&
                !StudentLifecycle.isArchived(it)
        }
    }

    val availableSectionsList = remember(
        schoolStudents,
        uiState.schoolClasses,
        selectedSchoolLongId,
        selectedSchoolDocId,
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope
    ) {
        val fromStudents = schoolStudents.map { it.className to it.section.uppercase().ifBlank { "A" } }
        val fromClasses = uiState.schoolClasses
            .filter { it.schoolId == selectedSchoolLongId }
            .map { it.name to "A" }
        val fromCtScope = uiState.effectiveOwnTeacherScope?.classTeacherSections
            ?.mapNotNull { key ->
                val p = key.split("|")
                if (p.size == 3 && p[0] == selectedSchoolDocId) p[1] to p[2] else null
            }
            .orEmpty()
        (fromStudents + fromCtScope + fromClasses).distinct()
            .filter { (cls, sec) -> uiState.canViewSectionAttendance(selectedSchoolDocId, cls, sec) }
            .sortedWith(compareBy({ it.first.lowercase() }, { it.second }))
    }

    val visibleClassNames = remember(availableSectionsList) {
        availableSectionsList.map { it.first }.distinct()
    }
    val effectiveClass = if (selectedClassName in visibleClassNames) selectedClassName
    else visibleClassNames.firstOrNull().orEmpty()
    val sectionsForClass = remember(availableSectionsList, effectiveClass) {
        availableSectionsList.filter { it.first.equals(effectiveClass, ignoreCase = true) }.map { it.second }.distinct()
    }
    val effectiveSection = if (selectedSection in sectionsForClass) selectedSection
    else sectionsForClass.firstOrNull() ?: "A"

    LaunchedEffect(effectiveClass, effectiveSection) {
        if (effectiveClass.isNotBlank() && effectiveClass != selectedClassName) onSelectClassName(effectiveClass)
        if (effectiveSection.isNotBlank() && effectiveSection != selectedSection) onSelectSection(effectiveSection)
    }

    LaunchedEffect(selectedDateIso.take(7)) {
        viewModel?.ensureStudentAttendanceMonthLoaded(selectedDateIso.take(7))
    }

    val tcIndex = remember(uiState.schoolCertificates) {
        StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }

    val allSectionStudents: List<Pair<String, StudentEntity>> = remember(
        schoolStudents,
        effectiveClass,
        effectiveSection,
        uiState.studentDocIdByLongId
    ) {
        schoolStudents
            .filter {
                it.className.equals(effectiveClass, ignoreCase = true) &&
                    it.section.equals(effectiveSection, ignoreCase = true)
            }
            .sortedWith(compareBy<StudentEntity> { it.rollNo }.thenBy { it.name.lowercase() })
            .mapNotNull { st ->
                val docId = uiState.studentDocIdFor(st.id)
                if (docId.isBlank()) null else docId to st
            }
    }

    val activeSectionStudents: List<Pair<String, StudentEntity>> = remember(allSectionStudents, tcIndex, selectedSchoolDocId) {
        allSectionStudents.filter { (docId, st) ->
            StudentLifecycle.isActive(
                student = st,
                studentDocId = docId,
                tcIndex = tcIndex,
                schoolDocId = selectedSchoolDocId
            )
        }
    }
    val leftSectionStudents: List<Pair<String, StudentEntity>> = remember(allSectionStudents, tcIndex, selectedSchoolDocId) {
        allSectionStudents.filterNot { (docId, st) ->
            StudentLifecycle.isActive(
                student = st,
                studentDocId = docId,
                tcIndex = tcIndex,
                schoolDocId = selectedSchoolDocId
            )
        }
    }
    var showLeftStudents by remember(effectiveClass, effectiveSection) { mutableStateOf(false) }
    val sectionStudents: List<Pair<String, StudentEntity>> = if (showLeftStudents) allSectionStudents else activeSectionStudents

    val calendar = uiState.calendarForSchool(selectedSchoolDocId, uiState.filter.session)
    val dayStatus = remember(calendar, selectedDateIso) {
        SchoolCalendarEngine.dayStatus(calendar, selectedDateIso)
    }
    val isNonWorkingDay = dayStatus is DayCalendarStatus.NonWorking

    val sheetDocId = remember(selectedSchoolDocId, uiState.filter.session, effectiveClass, effectiveSection, selectedDateIso) {
        StudentAttendanceSheet.makeDocId(
            selectedSchoolDocId,
            uiState.filter.session,
            effectiveClass,
            effectiveSection,
            selectedDateIso
        )
    }
    val savedSheet = remember(uiState.studentAttendanceSheets, sheetDocId) {
        uiState.studentAttendanceSheets.firstOrNull { it.id == sheetDocId }
    }

    val daysBackLimit = selectedSchoolRecord?.classTeacherAttendanceEditDaysBack
        ?: StudentAttendanceAccessEvaluator.DEFAULT_CLASS_TEACHER_DAYS_BACK
    val editDateError = remember(
        uiState.accessProfile,
        uiState.effectiveOwnTeacherScope,
        selectedSchoolDocId,
        effectiveClass,
        effectiveSection,
        selectedDateIso,
        todayIso,
        daysBackLimit
    ) {
        StudentAttendanceAccessEvaluator.validateEditDateLimit(
            member = uiState.accessProfile,
            teacherScope = uiState.effectiveOwnTeacherScope,
            schoolId = selectedSchoolDocId,
            className = effectiveClass,
            section = effectiveSection,
            targetDateIso = selectedDateIso,
            todayIso = todayIso,
            classTeacherDaysBackLimit = daysBackLimit
        )
    }
    val canEditThisSheet = editDateError == null && !isNonWorkingDay && activeSectionStudents.isNotEmpty()

    val draftEntries = remember { mutableStateMapOf<String, StudentAttendanceEntry>() }
    var hasLocalChanges by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showEditHistoryDialog by remember { mutableStateOf(false) }
    var showAdminTodayStatusDialog by remember { mutableStateOf(false) }
    var showExceptionDialog by remember { mutableStateOf(false) }
    var activeStudentChooser by remember { mutableStateOf<Pair<String, StudentEntity>?>(null) }

    LaunchedEffect(sheetDocId, savedSheet?.clientEditedAtMs, allSectionStudents.map { it.first }) {
        draftEntries.clear()
        for ((docId, _) in allSectionStudents) {
            val existing = savedSheet?.entries?.get(docId)
            draftEntries[docId] = existing ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
        }
        hasLocalChanges = false
    }

    var presentCount = 0
    var lateCount = 0
    var halfDayCount = 0
    var leaveCount = 0
    var absentCount = 0
    for ((docId, _) in activeSectionStudents) {
        when ((draftEntries[docId] ?: StudentAttendanceEntry()).status) {
            StudentAttendanceStatus.PRESENT -> presentCount++
            StudentAttendanceStatus.LATE -> lateCount++
            StudentAttendanceStatus.HALF_DAY -> halfDayCount++
            StudentAttendanceStatus.LEAVE -> leaveCount++
            StudentAttendanceStatus.ABSENT -> absentCount++
        }
    }

    val filteredStudents = remember(sectionStudents, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) sectionStudents
        else sectionStudents.filter { (_, st) ->
            st.name.lowercase().contains(q) || st.rollNo.toString().contains(q) || st.admNo.lowercase().contains(q)
        }
    }

    val absentStudents = remember(activeSectionStudents, draftEntries.toMap()) {
        activeSectionStudents.mapNotNull { (docId, st) ->
            val entry = draftEntries[docId]
            if (entry?.status == StudentAttendanceStatus.ABSENT) st else null
        }
    }

    val sectionEditLogs = remember(uiState.studentAttendanceEditLogs, sheetDocId) {
        uiState.studentAttendanceEditLogs.filter { it.attendanceDocId == sheetDocId }
    }
    var absentQueueState by remember { mutableStateOf<WhatsAppBulkQueueState?>(null) }

    fun buildGuardianAbsentText(student: StudentEntity): String {
        val templates = uiState.feeStructureForSchool(selectedSchoolDocId, uiState.filter.session).messageTemplates
        return WhatsAppTemplateRenderer.renderForType(
            templates = templates,
            type = WhatsAppMessageType.ATTENDANCE_ABSENT,
            values = WhatsAppTemplateValues(
                student = student.name,
                guardian = student.fatherName.ifBlank { student.motherName },
                classSection = "${student.className}-${student.section}",
                section = student.section,
                date = selectedDateIso,
                school = selectedSchoolName
            ),
            isHindi = isHindi
        )
    }

    val warningPalette = semanticColorsFor(StatusTone.WARNING)
    val errorPalette = semanticColorsFor(StatusTone.ERROR)
    val infoPalette = semanticColorsFor(StatusTone.INFO)

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("phase8_daily_attendance_list"),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.md,
                bottom = DesignTokens.Spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            // Conflict notice banner
            if (uiState.attendanceConflictNotices.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = warningPalette.container,
                        border = BorderStroke(1.dp, warningPalette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = p10Label(isHindi, "नवीनतम संपादन सिंक सूचना", "Latest-Edit-Wins Sync Notice"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = warningPalette.content
                                )
                                val n = uiState.attendanceConflictNotices.last()
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "${n.sectionLabel} (${formatIstDateDdMmmYyyy(n.date)}) ${n.winningEditorName} द्वारा अपडेट किया गया।",
                                        "${n.sectionLabel} (${formatIstDateDdMmmYyyy(n.date)}) was updated by ${n.winningEditorName}. Showing latest saved attendance."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = warningPalette.content
                                )
                            }
                            TextActionButton(
                                text = p10Label(isHindi, "हटाएँ", "Dismiss"),
                                onClick = { viewModel?.dismissAttendanceConflictNotices() },
                                isHindi = isHindi
                            )
                        }
                    }
                }
            }

            // School + Class + Section + Date Picker Card
            item {
                InfoCard {
                    if (visibleSchools.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            visibleSchools.forEach { sch ->
                                val docId = uiState.schoolDocIdByLongId[sch.id].orEmpty()
                                GlassChip(
                                    label = sch.name,
                                    selected = docId == selectedSchoolDocId,
                                    onClick = {
                                        onSelectSchoolDocId(docId)
                                        viewModel?.selectSchool(sch.id)
                                    }
                                )
                            }
                        }
                    }

                    if (visibleClassNames.isNotEmpty()) {
                        Text(
                            text = p10Label(isHindi, "कक्षा व अनुभाग", "Class & Section"),
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelMedium, isHindi),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                        ) {
                            visibleClassNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = cls.equals(effectiveClass, ignoreCase = true),
                                    onClick = { onSelectClassName(cls) }
                                )
                            }
                        }
                        if (sectionsForClass.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                            ) {
                                sectionsForClass.forEach { sec ->
                                    GlassChip(
                                        label = "${p10Label(isHindi, "अनुभाग", "Sec")} $sec",
                                        selected = sec.equals(effectiveSection, ignoreCase = true),
                                        onClick = { onSelectSection(sec) }
                                    )
                                }
                            }
                        }
                    }

                    // Date stepper row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { onSelectDateIso(LeaveSubDateUtils.addDays(selectedDateIso, -1)) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attendance_prev_day_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = p10Label(isHindi, "पिछला दिन", "Previous day"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            val dow = LeaveSubDateUtils.dayOfWeekForDate(selectedDateIso)?.fullLabel.orEmpty()
                            val formattedDate = formatIstDateDdMmmYyyy(selectedDateIso)
                            AdaptiveTitleText(
                                text = "$formattedDate • $dow",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = selectedDateIso,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (selectedDateIso != todayIso) {
                                    Text(
                                        text = p10Label(isHindi, "आज पर जाएँ", "Jump to Today"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.clickable { onSelectDateIso(todayIso) }
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = {
                                val next = LeaveSubDateUtils.addDays(selectedDateIso, 1)
                                if (next <= todayIso) onSelectDateIso(next)
                            },
                            enabled = selectedDateIso < todayIso,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("attendance_next_day_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = p10Label(isHindi, "अगला दिन", "Next day"),
                                tint = if (selectedDateIso < todayIso) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                }
                            )
                        }
                    }

                    // Status badge + Quick utility actions
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                    ) {
                        val savedText = if (savedSheet != null) {
                            val savedBy = AuthorDisplayHelper.resolveAuthorName(
                                authorUid = savedSheet.updatedByUid,
                                storedName = savedSheet.updatedByName,
                                deletedUserUids = uiState.deletedUserUids
                            )
                            if (hasLocalChanges) {
                                p10Label(isHindi, "बिना सहेजे बदलाव", "Unsaved changes")
                            } else {
                                p10Label(isHindi, "$savedBy द्वारा सहेजा गया", "Saved by $savedBy")
                            }
                        } else {
                            p10Label(isHindi, "अभी तक सहेजा नहीं", "Not saved yet")
                        }
                        StatusChip(
                            label = savedText,
                            tone = when {
                                savedSheet != null && !hasLocalChanges -> StatusTone.SUCCESS
                                hasLocalChanges -> StatusTone.WARNING
                                else -> StatusTone.NEUTRAL
                            },
                            leadingIcon = if (savedSheet != null && !hasLocalChanges) Icons.Filled.CheckCircle else Icons.Filled.EditNote,
                            isHindi = isHindi
                        )

                        if (uiState.isAdmin || uiState.canView(AppModule.ATTENDANCE)) {
                            SecondaryButton(
                                text = p10Label(isHindi, "सभी अनुभाग स्थिति", "All Sections Status"),
                                onClick = { showAdminTodayStatusDialog = true },
                                isHindi = isHindi
                            )
                        }

                        if (sectionEditLogs.isNotEmpty()) {
                            SecondaryButton(
                                text = p10Label(isHindi, "लॉग (${sectionEditLogs.size})", "Log (${sectionEditLogs.size})"),
                                onClick = { showEditHistoryDialog = true },
                                leadingIcon = Icons.Filled.History,
                                isHindi = isHindi
                            )
                        }

                        SecondaryButton(
                            text = p10Label(isHindi, "दैनिक PDF", "Daily PDF"),
                            onClick = {
                                if (effectiveClass.isNotBlank()) {
                                    viewModel?.generateDailyAttendancePdf(
                                        schoolDocId = selectedSchoolDocId,
                                        className = effectiveClass,
                                        section = effectiveSection,
                                        dateIso = selectedDateIso
                                    )
                                }
                            },
                            leadingIcon = Icons.Filled.PictureAsPdf,
                            isHindi = isHindi
                        )
                    }
                }
            }

            // Half Working Day Info Banner
            if (dayStatus is DayCalendarStatus.Working && (dayStatus.isHalfWorkingDay || dayStatus.isExceptionOverride)) {
                item {
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = infoPalette.container,
                        border = BorderStroke(1.dp, infoPalette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                if (dayStatus.isHalfWorkingDay) {
                                    append(p10Label(isHindi, "आधा कार्य दिवस", "Half Working Day"))
                                    if (dayStatus.halfDayName.isNotBlank()) append(": ${dayStatus.halfDayName}")
                                }
                                if (dayStatus.isExceptionOverride) {
                                    if (isNotEmpty()) append(" • ")
                                    append(p10Label(isHindi, "स्वामी कार्य-दिवस अपवाद", "Owner Working-Day Exception"))
                                    if (dayStatus.exceptionNote.isNotBlank()) append(": ${dayStatus.exceptionNote}")
                                }
                            },
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), isHindi),
                            color = infoPalette.content,
                            modifier = Modifier.padding(DesignTokens.Spacing.md)
                        )
                    }
                }
            }

            // Holiday / Non-Working Day Blocker + Admin Exception Button
            if (isNonWorkingDay) {
                val reason = (dayStatus as DayCalendarStatus.NonWorking).reasonTitle
                item {
                    Surface(
                        shape = RoundedCornerShape(DesignTokens.Radius.card),
                        color = errorPalette.container,
                        border = BorderStroke(1.dp, errorPalette.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("holiday_blocker_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(DesignTokens.Spacing.lg),
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EventBusy,
                                    contentDescription = null,
                                    tint = errorPalette.content
                                )
                                Text(
                                    text = "${p10Label(isHindi, "उपस्थिति बंद", "Attendance Blocked")} — $reason",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = errorPalette.content
                                )
                            }
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "यह तिथि स्कूल कैलेंडर में अवकाश के रूप में चिह्नित है। अवकाश के दिन दैनिक छात्र उपस्थिति दर्ज नहीं की जा सकती।",
                                    "This date is marked as a non-working day on the school calendar. Daily student attendance cannot be entered on holidays or off days."
                                ),
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                                color = errorPalette.content
                            )
                            if (uiState.canEditSchoolCalendar(selectedSchoolDocId)) {
                                PrimaryButton(
                                    text = p10Label(isHindi, "यह कार्य दिवस है — अपवाद जोड़ें", "It is a working day — add exception"),
                                    onClick = { showExceptionDialog = true },
                                    isHindi = isHindi,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_working_day_exception_btn")
                                )
                            }
                        }
                    }
                }
            }

            // Days-Back Limit or Read-Only Notice
            if (!isNonWorkingDay && editDateError != null) {
                item {
                    InfoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = editDateError,
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Live Counts Strip with Animated Count-up + Color + Icons
            item {
                AttendanceCountSummaryStrip(
                    presentCount = presentCount,
                    lateCount = lateCount,
                    halfDayCount = halfDayCount,
                    leaveCount = leaveCount,
                    absentCount = absentCount,
                    isHindi = isHindi
                )
            }

            // Batch Share All Absent Students + Guided Queue
            if (absentStudents.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                        PrimaryButton(
                            text = p10Label(
                                isHindi,
                                "गाइडेड व्हाट्सएप कतार (${absentStudents.size} अनुपस्थित)",
                                "Guided WhatsApp Queue (${absentStudents.size} Absent)"
                            ),
                            onClick = {
                                val items = absentStudents.map { st ->
                                    val stuDocId = uiState.studentDocIdFor(st.id).ifBlank { "att_${st.id}" }
                                    WhatsAppBulkQueueItem(
                                        id = "${stuDocId}_$selectedDateIso",
                                        studentDocId = stuDocId,
                                        studentName = st.name,
                                        classSection = "${st.className}-${st.section}",
                                        guardianName = st.fatherName.ifBlank { st.motherName }.ifBlank { "Guardian" },
                                        rawMobile = st.mobile.ifBlank { st.secondMobile },
                                        messageType = WhatsAppMessageType.ATTENDANCE_ABSENT,
                                        contextKey = WhatsAppMessageType.ATTENDANCE_ABSENT.buildContextKey(selectedDateIso),
                                        messageText = buildGuardianAbsentText(st)
                                    )
                                }
                                absentQueueState = WhatsAppBulkQueueEngine.startQueue(
                                    titleEn = "Absentee Guardian Queue",
                                    titleHi = "अनुपस्थित छात्र व्हाट्सएप कतार",
                                    items = items,
                                    skipAlreadySent = false
                                )
                            },
                            leadingIcon = Icons.Filled.Share,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("attendance_guided_absent_queue_btn")
                        )
                        SecondaryButton(
                            text = p10Label(
                                isHindi,
                                "सभी अनुपस्थित (${absentStudents.size}) साझा करें",
                                "Share All Absent (${absentStudents.size}) via WhatsApp / SMS"
                            ),
                            onClick = {
                                val msg = StudentAttendanceEngine.buildBatchAbsentMessage(
                                    schoolName = selectedSchoolName,
                                    className = effectiveClass,
                                    section = effectiveSection,
                                    dateIso = selectedDateIso,
                                    absentStudents = absentStudents
                                )
                                waController.share(
                                    WhatsAppShareRequest(
                                        schoolDocId = selectedSchoolDocId,
                                        studentName = "Class $effectiveClass-$effectiveSection Absentee List",
                                        className = effectiveClass,
                                        section = effectiveSection,
                                        messageType = WhatsAppMessageType.ATTENDANCE_ABSENT,
                                        contextDetail = "batch_$selectedDateIso",
                                        initialMessage = msg,
                                        allowDirectShareWithoutPhone = true,
                                        promptSentConfirmation = false
                                    )
                                )
                            },
                            leadingIcon = Icons.Filled.Share,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("share_all_absent_btn")
                        )
                    }
                }
            }

            // Search box + optional Left / TC issued toggle
            item {
                Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                    FormField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = p10Label(isHindi, "नाम या रोल नंबर से छात्र खोजें", "Search student by name or roll number"),
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        fieldTestTag = "attendance_student_search",
                        isHindi = isHindi
                    )
                    if (leftSectionStudents.isNotEmpty()) {
                        GlassChip(
                            label = if (isHindi) {
                                "छोड़े / TC जारी (${leftSectionStudents.size})"
                            } else {
                                "Left / TC issued (${leftSectionStudents.size})"
                            },
                            selected = showLeftStudents,
                            onClick = { showLeftStudents = !showLeftStudents },
                            modifier = Modifier.testTag("attendance_toggle_left_students_chip")
                        )
                    }
                }
            }

            // Skeleton, Empty state, or Student list with stagger-in
            if (!uiState.isInitialized && schoolStudents.isEmpty()) {
                item {
                    SkeletonList(count = 4)
                }
            } else if (filteredStudents.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Attendance,
                        title = if (sectionStudents.isEmpty()) {
                            p10Label(isHindi, "अनुभाग में कोई सक्रिय छात्र नहीं", "No Active Students in Section")
                        } else {
                            p10Label(isHindi, "कोई परिणाम नहीं मिला", "No Matches Found")
                        },
                        message = if (sectionStudents.isEmpty()) {
                            p10Label(
                                isHindi,
                                "सत्र ${uiState.filter.session} के लिए कक्षा $effectiveClass-$effectiveSection में कोई सक्रिय छात्र नहीं मिला।",
                                "No active students found in Class $effectiveClass-$effectiveSection for session ${uiState.filter.session}."
                            )
                        } else {
                            p10Label(
                                isHindi,
                                "\"$searchQuery\" से कोई छात्र मेल नहीं खाता।",
                                "No students match \"$searchQuery\"."
                            )
                        },
                        isHindi = isHindi
                    )
                }
            } else {
                itemsIndexed(filteredStudents, key = { _, item -> item.first }) { idx, (docId, student) ->
                    val entry = draftEntries[docId] ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
                    val isStudentActive = StudentLifecycle.isActive(
                        student = student,
                        studentDocId = docId,
                        tcIndex = tcIndex,
                        schoolDocId = selectedSchoolDocId
                    )
                    val photoConsentWithdrawn = uiState.isStudentPhotoConsentWithdrawn(docId, selectedSchoolDocId)
                    val blockedLeftMsg = if (isHindi) {
                        "${student.name} विद्यालय छोड़ चुके हैं / TC जारी हो चुकी है — उपस्थिति केवल देखने योग्य है।"
                    } else {
                        "${student.name} has left / TC issued — attendance is read-only."
                    }
                    StudentAttendanceRowCard(
                        student = student,
                        studentDocId = docId,
                        certificates = uiState.schoolCertificates,
                        tcIndex = tcIndex,
                        schoolDocId = selectedSchoolDocId,
                        isHindi = isHindi,
                        isLeftOrInactive = !isStudentActive,
                        photoConsentWithdrawn = photoConsentWithdrawn,
                        entry = entry,
                        canEdit = canEditThisSheet && isStudentActive,
                        onSetStatus = { next ->
                            if (!isStudentActive) {
                                viewModel?.feedbackController?.showInfo(blockedLeftMsg)
                                return@StudentAttendanceRowCard
                            }
                            draftEntries[docId] = entry.copy(
                                status = next,
                                reason = if (next == StudentAttendanceStatus.LEAVE || next == StudentAttendanceStatus.ABSENT) entry.reason else ""
                            )
                            hasLocalChanges = true
                        },
                        onCycleStatus = {
                            if (!isStudentActive) {
                                viewModel?.feedbackController?.showInfo(blockedLeftMsg)
                                return@StudentAttendanceRowCard
                            }
                            val next = entry.status.nextCycle()
                            draftEntries[docId] = entry.copy(
                                status = next,
                                reason = if (next == StudentAttendanceStatus.LEAVE || next == StudentAttendanceStatus.ABSENT) entry.reason else ""
                            )
                            hasLocalChanges = true
                        },
                        onOpenChooser = {
                            if (!isStudentActive) {
                                viewModel?.feedbackController?.showInfo(blockedLeftMsg)
                            } else {
                                activeStudentChooser = docId to student
                            }
                        },
                        onShareAbsentMsg = {
                            val msg = buildGuardianAbsentText(student)
                            waController.share(
                                WhatsAppShareRequest(
                                    schoolDocId = selectedSchoolDocId,
                                    studentDocId = docId,
                                    studentName = student.name,
                                    className = student.className,
                                    section = student.section,
                                    guardianName = student.fatherName.ifBlank { student.motherName },
                                    rawMobile = student.mobile.ifBlank { student.secondMobile },
                                    messageType = WhatsAppMessageType.ATTENDANCE_ABSENT,
                                    contextDetail = selectedDateIso,
                                    initialMessage = msg,
                                    allowDirectShareWithoutPhone = true
                                )
                            )
                        },
                        onOpenProfile = { onOpenStudentProfile(student) },
                        modifier = Modifier.staggerEnterOnce(index = idx, key = docId)
                    )
                }
            }
        }

        // Raised FloatingActionBar for "Mark All Present" + "Save"
        if (canEditThisSheet) {
            val appFeedback = LocalAppFeedbackHost.current
            val saveAttendanceAction: () -> Unit = {
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                val mapToSave = buildMap {
                    savedSheet?.entries?.forEach { (k, v) -> put(k, v) }
                    activeSectionStudents.forEach { (docId, _) ->
                        put(docId, draftEntries[docId] ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT))
                    }
                }
                viewModel?.saveDailyStudentAttendance(
                    schoolDocId = selectedSchoolDocId,
                    className = effectiveClass,
                    section = effectiveSection,
                    dateIso = selectedDateIso,
                    entries = mapToSave
                ) {
                    hasLocalChanges = false
                    appFeedback?.showSuccess(
                        if (isHindi) {
                            "कक्षा $effectiveClass-$effectiveSection की उपस्थिति सहेजी गई।"
                        } else {
                            "Attendance saved for Class $effectiveClass-$effectiveSection."
                        }
                    )
                }
            }
            FloatingActionBar(
                primaryLabel = p10Label(isHindi, "सहेजें", "Save"),
                onPrimaryClick = saveAttendanceAction,
                primaryIcon = Icons.Filled.Save,
                primaryTestTag = "save_daily_attendance_btn",
                secondaryLabel = p10Label(isHindi, "सभी उपस्थित", "Mark All Present"),
                onSecondaryClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    for ((docId, _) in activeSectionStudents) {
                        draftEntries[docId] = StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
                    }
                    hasLocalChanges = true
                },
                secondaryIcon = Icons.Filled.DoneAll,
                secondaryTestTag = "mark_all_present_btn",
                isHindi = isHindi
            )
        }
    }

    activeStudentChooser?.let { (docId, student) ->
        val current = draftEntries[docId] ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
        AttendanceStudentChooserSheet(
            student = student,
            currentEntry = current,
            isHindi = isHindi,
            onApply = { pickedStatus, reasonText ->
                draftEntries[docId] = StudentAttendanceEntry(pickedStatus, reasonText)
                hasLocalChanges = true
                activeStudentChooser = null
            },
            onDismiss = { activeStudentChooser = null }
        )
    }

    if (showExceptionDialog) {
        AttendanceExceptionDialog(
            selectedDateIso = selectedDateIso,
            schoolName = selectedSchoolName,
            initialNote = "Extra working day / Make-up class",
            isHindi = isHindi,
            onAddException = { note ->
                viewModel?.addWorkingDayException(selectedSchoolDocId, selectedDateIso, note)
                showExceptionDialog = false
            },
            onDismiss = { showExceptionDialog = false }
        )
    }

    if (showEditHistoryDialog) {
        AttendanceEditHistoryDialog(
            className = effectiveClass,
            section = effectiveSection,
            selectedDateIso = selectedDateIso,
            logs = sectionEditLogs,
            deletedUserUids = uiState.deletedUserUids,
            hasMore = uiState.hasMoreStudentAttendanceEditLogs,
            isLoadingMore = uiState.isLoadingMoreStudentAttendanceEditLogs,
            isHindi = isHindi,
            onLoadMore = { viewModel?.loadMoreStudentAttendanceEditLogs() },
            onDismiss = { showEditHistoryDialog = false }
        )
    }

    if (showAdminTodayStatusDialog) {
        val summaries = uiState.computeTodayAttendanceSummaries(selectedDateIso)
        val currentSummary = summaries.firstOrNull { it.schoolDocId == selectedSchoolDocId }
        AttendanceAdminSectionsDialog(
            selectedDateIso = selectedDateIso,
            schoolName = selectedSchoolName,
            sectionStatuses = currentSummary?.sectionStatuses.orEmpty(),
            isHindi = isHindi,
            onSelectSection = { cls, sec ->
                onSelectClassName(cls)
                onSelectSection(sec)
                showAdminTodayStatusDialog = false
            },
            onDismiss = { showAdminTodayStatusDialog = false }
        )
    }

    absentQueueState?.takeIf { it.isActive }?.let { activeQueue ->
        WhatsAppBulkQueueDialog(
            queueState = activeQueue,
            sentLogs = uiState.feeMessageSentLogs,
            isHindi = isHindi,
            onUpdateState = { absentQueueState = it },
            onMarkItemSent = { item, finalText ->
                val classParts = item.classSection.split("-")
                viewModel?.logWhatsAppMessageSent(
                    schoolDocId = selectedSchoolDocId,
                    studentDocId = item.studentDocId,
                    studentName = item.studentName,
                    className = classParts.getOrNull(0).orEmpty(),
                    section = classParts.getOrNull(1).orEmpty(),
                    guardianName = item.guardianName,
                    rawMobile = item.rawMobile,
                    messageType = item.messageType,
                    contextDetail = selectedDateIso,
                    messageText = finalText
                )
            },
            onDismiss = { absentQueueState = null }
        )
    }
}

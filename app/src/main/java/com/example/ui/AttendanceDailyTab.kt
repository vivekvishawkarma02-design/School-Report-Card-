package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.AuthorDisplayHelper
import com.example.domain.DayCalendarStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.domain.WhatsAppTemplateRenderer
import com.example.domain.WhatsAppTemplateValues
import com.example.ui.designsystem.AdaptiveLayoutRules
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
import com.example.ui.designsystem.GlassTextField
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLifecycle
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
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
                !com.example.domain.StudentLifecycle.isArchived(it)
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
    var exceptionNoteInput by remember { mutableStateOf("Extra working day / Make-up class") }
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
            isHindi = uiState.phase10HindiLabels
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("phase8_daily_attendance_list"),
            contentPadding = PaddingValues(
                start = spacing.lg,
                end = spacing.lg,
                top = spacing.md,
                bottom = spacing.lg
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // Conflict notice banner
            if (uiState.attendanceConflictNotices.isNotEmpty()) {
                item {
                    GlassCard(
                        intensity = GlassIntensity.Prominent,
                        tintOverride = colors.warningMoneyDueContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Latest-Edit-Wins Sync Notice",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onWarningContainer
                                )
                                val n = uiState.attendanceConflictNotices.last()
                                Text(
                                    text = "${n.sectionLabel} (${n.date}) was updated by ${n.winningEditorName}. Showing latest saved attendance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onWarningContainer
                                )
                            }
                            GlassButton(
                                text = "Dismiss",
                                onClick = { viewModel?.dismissAttendanceConflictNotices() },
                                variant = GlassButtonVariant.Text
                            )
                        }
                    }
                }
            }

            // School + Class + Section + Date Picker Card
            item {
                GlassCard(intensity = GlassIntensity.Regular) {
                    if (visibleSchools.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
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
                            text = "Class & Section",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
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
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                sectionsForClass.forEach { sec ->
                                    GlassChip(
                                        label = "Sec $sec",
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
                                contentDescription = "Previous day",
                                tint = colors.primaryAccent
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            val dow = LeaveSubDateUtils.dayOfWeekForDate(selectedDateIso)?.fullLabel.orEmpty()
                            AdaptiveTitleText(
                                text = "${SchoolCalendarEngine.formatShortHumanDate(selectedDateIso)} • $dow",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                maxLines = 1
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = selectedDateIso,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (selectedDateIso != todayIso) {
                                    Text(
                                        text = "Jump to Today",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primaryAccent,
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
                                contentDescription = "Next day",
                                tint = if (selectedDateIso < todayIso) colors.primaryAccent else colors.textSecondary.copy(alpha = 0.4f)
                            )
                        }
                    }

                    // Status indicator + Quick utility actions
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassSurface(
                            shape = RoundedCornerShape(999.dp),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = if (savedSheet != null) colors.positiveAmountContainer else null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = spacing.sm, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (savedSheet != null) Icons.Filled.CheckCircle else Icons.Filled.EditNote,
                                    contentDescription = null,
                                    tint = if (savedSheet != null) colors.positiveAmount else colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (savedSheet != null) {
                                        val savedBy = AuthorDisplayHelper.resolveAuthorName(
                                            authorUid = savedSheet.updatedByUid,
                                            storedName = savedSheet.updatedByName,
                                            deletedUserUids = uiState.deletedUserUids
                                        )
                                        if (hasLocalChanges) "Unsaved changes" else "Saved by $savedBy"
                                    } else {
                                        "Not saved yet"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (savedSheet != null) colors.positiveAmount else colors.textSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (uiState.isAdmin || uiState.canView(com.example.domain.AppModule.ATTENDANCE)) {
                            GlassButton(
                                text = "All Sections Status",
                                onClick = { showAdminTodayStatusDialog = true },
                                variant = GlassButtonVariant.Secondary
                            )
                        }

                        if (sectionEditLogs.isNotEmpty()) {
                            GlassButton(
                                text = "Log (${sectionEditLogs.size})",
                                onClick = { showEditHistoryDialog = true },
                                leadingIcon = Icons.Filled.History,
                                variant = GlassButtonVariant.Secondary
                            )
                        }

                        GlassButton(
                            text = "Daily PDF",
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
                            variant = GlassButtonVariant.Secondary
                        )
                    }
                }
            }

            // Half Working Day Info Banner
            if (dayStatus is DayCalendarStatus.Working && (dayStatus.isHalfWorkingDay || dayStatus.isExceptionOverride)) {
                item {
                    GlassCard(
                        intensity = GlassIntensity.Subtle,
                        tintOverride = colors.secondaryContainer
                    ) {
                        Text(
                            text = buildString {
                                if (dayStatus.isHalfWorkingDay) {
                                    append("Half Working Day")
                                    if (dayStatus.halfDayName.isNotBlank()) append(": ${dayStatus.halfDayName}")
                                }
                                if (dayStatus.isExceptionOverride) {
                                    if (isNotEmpty()) append(" • ")
                                    append("Owner Working-Day Exception")
                                    if (dayStatus.exceptionNote.isNotBlank()) append(": ${dayStatus.exceptionNote}")
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSecondaryContainer
                        )
                    }
                }
            }

            // Holiday / Non-Working Day Blocker + Admin Exception Button
            if (isNonWorkingDay) {
                val reason = (dayStatus as DayCalendarStatus.NonWorking).reasonTitle
                item {
                    GlassCard(
                        intensity = GlassIntensity.Prominent,
                        tintOverride = colors.negativeAmountContainer,
                        borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("holiday_blocker_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventBusy,
                                contentDescription = null,
                                tint = colors.negativeAmount
                            )
                            Text(
                                text = "Attendance Blocked — $reason",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount
                            )
                        }
                        Text(
                            text = "This date is marked as a non-working day on the school calendar. Daily student attendance cannot be entered on holidays or off days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        if (uiState.canEditSchoolCalendar(selectedSchoolDocId)) {
                            GlassButton(
                                text = "It is a working day — add exception",
                                onClick = { showExceptionDialog = true },
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_working_day_exception_btn")
                            )
                        }
                    }
                }
            }

            // Days-Back Limit or Read-Only Notice
            if (!isNonWorkingDay && editDateError != null) {
                item {
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = colors.textSecondary)
                            Text(
                                text = editDateError,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }

            // Live Counts Strip (responsive 2x2 on tight widths, 4-up on wide)
            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                CountMiniPill("Present", presentCount + lateCount, colors.positiveAmount, Modifier.weight(1f))
                                CountMiniPill("Absent", absentCount, colors.negativeAmount, Modifier.weight(1f))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                CountMiniPill("Leave", leaveCount, colors.primaryAccent, Modifier.weight(1f))
                                CountMiniPill("Half", halfDayCount, colors.secondaryAccent, Modifier.weight(1f))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            CountMiniPill("Present", presentCount + lateCount, colors.positiveAmount, Modifier.weight(1f))
                            CountMiniPill("Absent", absentCount, colors.negativeAmount, Modifier.weight(1f))
                            CountMiniPill("Leave", leaveCount, colors.primaryAccent, Modifier.weight(1f))
                            CountMiniPill("Half", halfDayCount, colors.secondaryAccent, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Batch Share All Absent Students + Guided Queue
            if (absentStudents.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        GlassButton(
                            text = "Guided WhatsApp Queue (${absentStudents.size} Absent)",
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
                            variant = GlassButtonVariant.Primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("attendance_guided_absent_queue_btn")
                        )
                        GlassButton(
                            text = "Share All Absent (${absentStudents.size}) via WhatsApp / SMS",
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
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("share_all_absent_btn")
                        )
                    }
                }
            }

            // Search box + optional Left / TC issued toggle
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    GlassTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "Search student by name or roll number",
                        leadingIcon = Icons.Filled.Search,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attendance_student_search")
                    )
                    if (leftSectionStudents.isNotEmpty()) {
                        GlassChip(
                            label = if (uiState.phase10HindiLabels) {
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

            // Empty state or student list
            if (filteredStudents.isEmpty()) {
                item {
                    EmptyState(
                        icon = AppIcons.Attendance,
                        title = if (sectionStudents.isEmpty()) "No Active Students in Section" else "No Matches Found",
                        message = if (sectionStudents.isEmpty()) {
                            "No active students found in Class $effectiveClass-$effectiveSection for session ${uiState.filter.session}."
                        } else {
                            "No students match \"$searchQuery\"."
                        }
                    )
                }
            } else {
                items(filteredStudents, key = { it.first }) { (docId, student) ->
                    val entry = draftEntries[docId] ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
                    val isStudentActive = StudentLifecycle.isActive(
                        student = student,
                        studentDocId = docId,
                        tcIndex = tcIndex,
                        schoolDocId = selectedSchoolDocId
                    )
                    val blockedLeftMsg = if (uiState.phase10HindiLabels) {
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
                        isHindi = uiState.phase10HindiLabels,
                        isLeftOrInactive = !isStudentActive,
                        entry = entry,
                        canEdit = canEditThisSheet && isStudentActive,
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
                        onOpenProfile = { onOpenStudentProfile(student) }
                    )
                }
            }
        }

        // Sticky Glass Action Bar for "Mark All Present" + "Save"
        if (canEditThisSheet) {
            StickyGlassActionBar(applyNavigationBarInsets = false) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                    if (tight) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassButton(
                                text = "Save",
                                onClick = {
                                    val mapToSave = buildMap {
                                        // Preserve historical entries for already-left students untouched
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
                                    }
                                },
                                leadingIcon = Icons.Filled.Save,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("save_daily_attendance_btn")
                            )
                            GlassButton(
                                text = "Mark All Present",
                                onClick = {
                                    for ((docId, _) in activeSectionStudents) {
                                        draftEntries[docId] = StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
                                    }
                                    hasLocalChanges = true
                                },
                                leadingIcon = Icons.Filled.DoneAll,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mark_all_present_btn")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            GlassButton(
                                text = "Mark All Present",
                                onClick = {
                                    for ((docId, _) in activeSectionStudents) {
                                        draftEntries[docId] = StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
                                    }
                                    hasLocalChanges = true
                                },
                                leadingIcon = Icons.Filled.DoneAll,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mark_all_present_btn")
                            )
                            GlassButton(
                                text = "Save",
                                onClick = {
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
                                    }
                                },
                                leadingIcon = Icons.Filled.Save,
                                variant = GlassButtonVariant.Primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_daily_attendance_btn")
                            )
                        }
                    }
                }
            }
        }
    }

    // Quick Chooser & Reason Dialog
    activeStudentChooser?.let { (docId, student) ->
        val current = draftEntries[docId] ?: StudentAttendanceEntry(StudentAttendanceStatus.PRESENT)
        var pickedStatus by remember(docId) { mutableStateOf(current.status) }
        var reasonText by remember(docId) { mutableStateOf(current.reason) }

        GlassDialog(
            onDismissRequest = { activeStudentChooser = null },
            title = "Roll ${student.rollNo} • ${student.name}",
            icon = AppIcons.Attendance,
            confirmLabel = "Apply",
            onConfirm = {
                draftEntries[docId] = StudentAttendanceEntry(pickedStatus, reasonText.trim())
                hasLocalChanges = true
                activeStudentChooser = null
            },
            dismissLabel = "Cancel"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text("Select status:", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                StudentAttendanceStatus.entries.forEach { st ->
                    val selected = pickedStatus == st
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = if (selected) GlassIntensity.Prominent else GlassIntensity.Subtle,
                        tintOverride = if (selected) colors.secondaryContainer else null,
                        borderOverride = if (selected) BorderStroke(1.5.dp, colors.primaryAccent) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { pickedStatus = st }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${st.code} — ${st.label}",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Weight ${st.weight}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                GlassTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = "Optional reason / note (e.g. fever, family trip)",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Admin Working Day Exception Dialog
    if (showExceptionDialog) {
        GlassDialog(
            onDismissRequest = { showExceptionDialog = false },
            title = "Add Working Day Exception",
            icon = Icons.Filled.EventBusy,
            confirmLabel = "Add Exception",
            onConfirm = {
                viewModel?.addWorkingDayException(selectedSchoolDocId, selectedDateIso, exceptionNoteInput)
                showExceptionDialog = false
            },
            dismissLabel = "Cancel"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    "Mark $selectedDateIso as a working day for $selectedSchoolName so teachers can take attendance.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                GlassTextField(
                    value = exceptionNoteInput,
                    onValueChange = { exceptionNoteInput = it },
                    label = "Reason / Note",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Post-Day / Edit History Dialog
    if (showEditHistoryDialog) {
        val df = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
        GlassDialog(
            onDismissRequest = { showEditHistoryDialog = false },
            title = "Edit Log • $effectiveClass-$effectiveSection ($selectedDateIso)",
            icon = Icons.Filled.History,
            confirmLabel = "Close",
            onConfirm = { showEditHistoryDialog = false }
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                items(sectionEditLogs, key = { it.id }) { log ->
                    GlassCard(intensity = GlassIntensity.Subtle) {
                        val editorLabel = AuthorDisplayHelper.resolveAuthorName(
                            authorUid = log.editorUid,
                            storedName = log.editorName,
                            deletedUserUids = uiState.deletedUserUids
                        )
                        Text(
                            text = "$editorLabel • ${df.format(Date(log.clientEditedAtMs))}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = log.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                if (uiState.hasMoreStudentAttendanceEditLogs) {
                    item(key = "attendance_edit_logs_load_more") {
                        GlassButton(
                            text = if (uiState.isLoadingMoreStudentAttendanceEditLogs) "Loading..." else "Load more",
                            onClick = { viewModel?.loadMoreStudentAttendanceEditLogs() },
                            enabled = !uiState.isLoadingMoreStudentAttendanceEditLogs,
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Admin All-Sections Status Dialog for selectedDateIso
    if (showAdminTodayStatusDialog) {
        val summaries = uiState.computeTodayAttendanceSummaries(selectedDateIso)
        val currentSummary = summaries.firstOrNull { it.schoolDocId == selectedSchoolDocId }
        GlassDialog(
            onDismissRequest = { showAdminTodayStatusDialog = false },
            title = "Section Status • ${SchoolCalendarEngine.formatShortHumanDate(selectedDateIso)}",
            icon = AppIcons.Attendance,
            confirmLabel = "Close",
            onConfirm = { showAdminTodayStatusDialog = false }
        ) {
            if (currentSummary == null || currentSummary.sectionStatuses.isEmpty()) {
                Text("No sections found in $selectedSchoolName.", color = colors.textSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    items(currentSummary.sectionStatuses) { sec ->
                        GlassSurface(
                            shape = RoundedCornerShape(radii.md),
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectClassName(sec.className)
                                    onSelectSection(sec.section)
                                    showAdminTodayStatusDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Class ${sec.className}-${sec.section}", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    Text(
                                        text = if (sec.taken) "Present ${sec.presentEquivalent}/${sec.totalStudents} (${sec.presentPercent}%)" else "Not taken yet",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (sec.taken) colors.positiveAmount else colors.negativeAmount
                                    )
                                }
                                Text(
                                    text = if (sec.taken) "TAKEN" else "PENDING",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sec.taken) colors.positiveAmount else colors.negativeAmount
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    absentQueueState?.takeIf { it.isActive }?.let { activeQueue ->
        WhatsAppBulkQueueDialog(
            queueState = activeQueue,
            sentLogs = uiState.feeMessageSentLogs,
            isHindi = uiState.phase10HindiLabels,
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

@Composable
private fun CountMiniPill(label: String, count: Int, accent: Color, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    GlassSurface(
        shape = RoundedCornerShape(radii.md),
        intensity = GlassIntensity.Subtle,
        tintOverride = accent.copy(alpha = 0.12f),
        borderOverride = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudentAttendanceRowCard(
    student: StudentEntity,
    studentDocId: String,
    certificates: List<SchoolCertificateRecord>,
    tcIndex: StudentLifecycle.TcIssuedIndex?,
    schoolDocId: String,
    isHindi: Boolean,
    isLeftOrInactive: Boolean,
    entry: StudentAttendanceEntry,
    canEdit: Boolean,
    onCycleStatus: () -> Unit,
    onOpenChooser: () -> Unit,
    onShareAbsentMsg: () -> Unit,
    onOpenProfile: () -> Unit = {}
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val (bgColor, fgColor) = when {
        isLeftOrInactive -> colors.solidSubtleSurface to colors.textSecondary
        entry.status == StudentAttendanceStatus.PRESENT -> colors.positiveAmountContainer to colors.positiveAmount
        entry.status == StudentAttendanceStatus.ABSENT -> colors.negativeAmountContainer to colors.negativeAmount
        entry.status == StudentAttendanceStatus.LEAVE -> colors.secondaryContainer to colors.primaryAccent
        entry.status == StudentAttendanceStatus.LATE -> colors.warningMoneyDueContainer to colors.warningMoneyDue
        else -> colors.secondaryContainer to colors.secondaryAccent
    }

    GlassCard(
        onClick = onOpenChooser,
        enabled = canEdit || isLeftOrInactive,
        intensity = GlassIntensity.Regular,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
            if (tight) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.sm),
                            intensity = GlassIntensity.Subtle,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = student.rollNo.toString(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            StudentNameWithStatus(
                                student = student,
                                studentDocId = studentDocId,
                                certificates = certificates,
                                tcIndex = tcIndex,
                                schoolDocId = schoolDocId,
                                isHindi = isHindi,
                                nameStyle = MaterialTheme.typography.bodyLarge,
                                nameMaxLines = 2
                            )
                            val subText = buildString {
                                append("Adm ${student.admNo}")
                                if (entry.reason.isNotBlank()) append(" • ${entry.reason}")
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onOpenProfile,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("attendance_open_profile_${student.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = "Open profile for ${student.name}",
                                tint = colors.primaryAccent
                            )
                        }
                        if (!isLeftOrInactive && entry.status == StudentAttendanceStatus.ABSENT) {
                            IconButton(
                                onClick = onShareAbsentMsg,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("share_guardian_absent_${student.rollNo}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share absent message for ${student.name}",
                                    tint = colors.negativeAmount
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(radii.md),
                            color = bgColor,
                            border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(enabled = canEdit || isLeftOrInactive) { onCycleStatus() }
                                .testTag("status_pill_roll_${student.rollNo}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isLeftOrInactive) "Read-only" else "${entry.status.code} • ${entry.status.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = fgColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.sm),
                        intensity = GlassIntensity.Subtle,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = student.rollNo.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        StudentNameWithStatus(
                            student = student,
                            studentDocId = studentDocId,
                            certificates = certificates,
                            tcIndex = tcIndex,
                            schoolDocId = schoolDocId,
                            isHindi = isHindi,
                            nameStyle = MaterialTheme.typography.bodyLarge,
                            nameMaxLines = 1
                        )
                        val subText = buildString {
                            append("Adm ${student.admNo}")
                            if (entry.reason.isNotBlank()) append(" • ${entry.reason}")
                        }
                        Text(
                            text = subText,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("attendance_open_profile_${student.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "Open profile for ${student.name}",
                            tint = colors.primaryAccent
                        )
                    }

                    if (!isLeftOrInactive && entry.status == StudentAttendanceStatus.ABSENT) {
                        IconButton(
                            onClick = onShareAbsentMsg,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("share_guardian_absent_${student.rollNo}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = "Share absent message for ${student.name}",
                                tint = colors.negativeAmount
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(radii.md),
                        color = bgColor,
                        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(enabled = canEdit || isLeftOrInactive) { onCycleStatus() }
                            .testTag("status_pill_roll_${student.rollNo}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isLeftOrInactive) "Read-only" else "${entry.status.code} • ${entry.status.label}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = fgColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

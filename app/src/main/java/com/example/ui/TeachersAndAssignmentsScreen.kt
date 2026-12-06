package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.cloud.CloudMember
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.AdScreenSurface
import com.example.domain.AppModule
import com.example.domain.DayOfWeekCode
import com.example.domain.IdCardSubjectData
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.SignatureDocumentType
import com.example.domain.TeacherProfile
import com.example.domain.TeacherSetupValidator
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils

@Composable
fun TeachersAndAssignmentsScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialTabIndex: Int? = null,
    onInitialJumpConsumed: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val canEdit = uiState.canEdit(AppModule.TEACHERS)
    val adsUiState by viewModel.adsUiState.collectAsStateWithLifecycle()
    val allWarnings = remember(
        uiState.teachers,
        uiState.periodStructuresBySchool,
        uiState.classAssignments,
        uiState.schools,
        uiState.schoolDocIdByLongId
    ) {
        uiState.teacherSetupWarnings()
    }
    val workloads = remember(
        uiState.teachers,
        uiState.periodStructuresBySchool,
        uiState.classAssignments,
        uiState.schools,
        uiState.schoolDocIdByLongId,
        allWarnings
    ) {
        uiState.teacherWorkloads(allWarnings)
    }

    val tabs = remember(uiState.teachers.size, allWarnings.size) {
        listOf(
            "Teachers (${uiState.teachers.size})",
            "Period Structure",
            if (allWarnings.isNotEmpty()) "Assignments (${allWarnings.size})" else "Assignments",
            "Workload",
            "Subject Rules"
        )
    }
    var selectedTab by remember { mutableIntStateOf((initialTabIndex ?: 0).coerceIn(0, 4)) }
    LaunchedEffect(initialTabIndex) {
        if (initialTabIndex != null) {
            selectedTab = initialTabIndex.coerceIn(0, 4)
            onInitialJumpConsumed()
        }
    }

    GlassBackdropCanvas(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Teachers & Assignments",
                subtitle = "${uiState.teachers.count { it.active }} active teacher(s) • ${uiState.activeSchool.name}",
                onNavigationClick = onBack,
                backTestTag = "teachers_back_button",
                applyStatusBarInsets = false,
                actions = {
                    if (!canEdit) {
                        Surface(
                            shape = RoundedCornerShape(radii.pill),
                            color = colors.secondaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "View only",
                                    tint = colors.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "View only",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSecondaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            )

            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = tabs.mapIndexed { idx, label -> label to "phase4_tab_$idx" },
                onSelectTab = { selectedTab = it }
            )

            when (selectedTab) {
                0 -> TeachersDirectoryTab(
                    uiState = uiState,
                    viewModel = viewModel,
                    canEdit = canEdit,
                    workloadsByTeacherId = workloads.associateBy { it.teacher.id },
                    modifier = Modifier.weight(1f)
                )
                1 -> PeriodStructureTab(
                    uiState = uiState,
                    viewModel = viewModel,
                    canEdit = canEdit,
                    modifier = Modifier.weight(1f)
                )
                2 -> ClassAssignmentsTab(
                    uiState = uiState,
                    viewModel = viewModel,
                    canEdit = canEdit,
                    allWarnings = allWarnings,
                    workloadsByTeacherId = workloads.associateBy { it.teacher.id },
                    modifier = Modifier.weight(1f)
                )
                3 -> TeacherWorkloadTab(
                    uiState = uiState,
                    workloads = workloads,
                    modifier = Modifier.weight(1f)
                )
                4 -> SubjectRulesTab(
                    uiState = uiState,
                    viewModel = viewModel,
                    canEdit = canEdit,
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 0) {
                AdaptiveAdBannerSlot(
                    eligibility = adsUiState.bannerEligibility(AdScreenSurface.TEACHER_LIST),
                    canRequestAds = adsUiState.canRequestAdsFromConsent,
                    bannerUnitId = adsUiState.unitIds.bannerId,
                    testTagPrefix = "teacher_list"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeachersDirectoryTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    canEdit: Boolean,
    workloadsByTeacherId: Map<String, com.example.domain.TeacherWorkloadSummary>,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    var searchQuery by remember { mutableStateOf("") }
    var selectedSchoolFilter by remember { mutableStateOf("ALL") }
    var selectedSubjectFilter by remember { mutableStateOf("ALL") }
    var showInactive by remember { mutableStateOf(true) }

    val context = LocalContext.current
    val offlinePrefs = remember(context) { OfflinePrefsStore(context) }
    val whatsAppController = rememberWhatsAppShareController(uiState, viewModel)
    val isHindi = uiState.phase10HindiLabels
    var editingTeacher by remember { mutableStateOf<TeacherProfile?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var showStaffIdCardSelection by remember { mutableStateOf(false) }
    var staffIdCardPreviewSubjects by remember { mutableStateOf<List<IdCardSubjectData>?>(null) }

    fun mapTeacherToIdCardSubject(teacher: TeacherProfile): IdCardSubjectData {
        val linkedSalary = uiState.staffSalaryProfiles.firstOrNull { sp ->
            sp.staffId == teacher.id ||
                (teacher.linkedMemberUid.isNotBlank() && sp.linkedMemberUid == teacher.linkedMemberUid)
        }
        return IdCardSubjectData.fromTeacherAndSalaryProfile(
            teacher = teacher,
            salaryProfile = linkedSalary,
            defaultSession = uiState.filter.session
        )
    }

    val schoolItems = remember(uiState.schools, uiState.schoolDocIdByLongId) {
        uiState.schools.mapNotNull { sch ->
            val docId = uiState.schoolDocIdByLongId[sch.id] ?: return@mapNotNull null
            docId to sch.name
        }
    }

    val allSubjectsForFilter = remember(uiState.allConfiguredSubjectsAcrossOrg, uiState.teachers) {
        (uiState.allConfiguredSubjectsAcrossOrg + uiState.teachers.flatMap { it.subjects })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.lowercase() }
    }

    val linkedMemberUids = remember(uiState.teachers) {
        uiState.teachers.mapNotNull { it.linkedMemberUid.takeIf { uid -> uid.isNotBlank() } }.toSet()
    }
    val unsyncedTeacherMembers = remember(uiState.orgMembers, linkedMemberUids) {
        uiState.orgMembers.filter {
            it.memberStatus == MemberStatus.ACTIVE &&
                it.orgRole == OrgRole.TEACHER &&
                it.teacherProfileCompleted &&
                it.uid !in linkedMemberUids
        }
    }

    val filteredTeachers = remember(
        uiState.teachers,
        searchQuery,
        selectedSchoolFilter,
        selectedSubjectFilter,
        showInactive
    ) {
        val q = searchQuery.trim()
        uiState.teachers.filter { t ->
            val activeOk = showInactive || t.active
            val schoolOk = selectedSchoolFilter == "ALL" || selectedSchoolFilter in t.schoolIds
            val subjectOk = selectedSubjectFilter == "ALL" ||
                t.subjects.any { it.equals(selectedSubjectFilter, ignoreCase = true) }
            val queryOk = q.isEmpty() ||
                t.name.contains(q, ignoreCase = true) ||
                t.mobile.contains(q, ignoreCase = true) ||
                t.email.contains(q, ignoreCase = true) ||
                t.subjects.any { it.contains(q, ignoreCase = true) }
            activeOk && schoolOk && subjectOk && queryOk
        }.sortedWith(compareByDescending<TeacherProfile> { it.active }.thenBy { it.name.lowercase() })
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (canEdit && unsyncedTeacherMembers.isNotEmpty()) {
            item {
                GlassCard(
                    intensity = GlassIntensity.Prominent,
                    borderOverride = BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.35f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = null, tint = colors.primaryAccent)
                        AdaptiveTitleText(
                            text = "Approved Teacher Profiles Ready (${unsyncedTeacherMembers.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                    }
                    Text(
                        text = "These approved members completed their teacher profile. Add them to the teachers directory in one tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    unsyncedTeacherMembers.forEach { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = member.name.ifBlank { member.email },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                val subText = member.requestedSubjects.joinToString(", ").ifBlank { "No subjects listed" }
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            GlassButton(
                                text = "Import",
                                onClick = { viewModel.syncTeacherMemberToDirectory(member) },
                                leadingIcon = Icons.Default.Add,
                                modifier = Modifier.testTag("sync_teacher_member_${member.uid}")
                            )
                        }
                    }
                }
            }
        }

        item {
            GlassCard(intensity = GlassIntensity.Prominent) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    val openAddDialog = {
                        isCreatingNew = true
                        editingTeacher = TeacherProfile(
                            id = "",
                            name = "",
                            schoolIds = listOfNotNull(uiState.activeSchoolDocId.takeIf { it.isNotBlank() }),
                            maxPeriodsPerDay = TeacherSetupValidator.DEFAULT_MAX_PERIODS_PER_DAY,
                            maxConsecutivePeriods = TeacherSetupValidator.DEFAULT_MAX_CONSECUTIVE_PERIODS,
                            active = true
                        )
                    }

                    if (isTight) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            AdaptiveTitleText(
                                text = "Teacher Directory",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent,
                                maxLines = 1
                            )
                            if (uiState.isOwner && uiState.teachers.isNotEmpty()) {
                                GlassButton(
                                    text = if (isHindi) "स्टाफ़ आईडी कार्ड" else "Staff ID Cards",
                                    onClick = { showStaffIdCardSelection = true },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Badge,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("teachers_print_staff_id_cards_button")
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = "Add Teacher",
                                    onClick = openAddDialog,
                                    leadingIcon = Icons.Default.PersonAdd,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_teacher_no_login_button")
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdaptiveTitleText(
                                text = "Teacher Directory",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.isOwner && uiState.teachers.isNotEmpty()) {
                                GlassButton(
                                    text = if (isHindi) "स्टाफ़ आईडी कार्ड" else "Staff ID Cards",
                                    onClick = { showStaffIdCardSelection = true },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Badge,
                                    modifier = Modifier.testTag("teachers_print_staff_id_cards_button")
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = "Add Teacher",
                                    onClick = openAddDialog,
                                    leadingIcon = Icons.Default.PersonAdd,
                                    modifier = Modifier.testTag("add_teacher_no_login_button")
                                )
                            }
                        }
                    }
                }

                GlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Search name, subject, mobile, email",
                    leadingIcon = Icons.Default.Search,
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.testTag("teachers_search_input")
                )

                val schoolOptions = listOf("All Schools") + schoolItems.map { it.second }
                val selectedSchoolLabel = if (selectedSchoolFilter == "ALL") {
                    "All Schools"
                } else {
                    schoolItems.firstOrNull { it.first == selectedSchoolFilter }?.second ?: "All Schools"
                }
                val subjectOptions = listOf("All Subjects") + allSubjectsForFilter

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackPickers = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    if (stackPickers) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactDropdownSelector(
                                label = "Filter by School",
                                selectedValue = selectedSchoolLabel,
                                options = schoolOptions,
                                onSelect = { chosen ->
                                    selectedSchoolFilter = if (chosen == "All Schools") {
                                        "ALL"
                                    } else {
                                        schoolItems.firstOrNull { it.second == chosen }?.first ?: "ALL"
                                    }
                                },
                                testTag = "teachers_filter_school"
                            )
                            CompactDropdownSelector(
                                label = "Filter by Subject",
                                selectedValue = if (selectedSubjectFilter == "ALL") "All Subjects" else selectedSubjectFilter,
                                options = subjectOptions,
                                onSelect = { chosen ->
                                    selectedSubjectFilter = if (chosen == "All Subjects") "ALL" else chosen
                                },
                                testTag = "teachers_filter_subject"
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                CompactDropdownSelector(
                                    label = "Filter by School",
                                    selectedValue = selectedSchoolLabel,
                                    options = schoolOptions,
                                    onSelect = { chosen ->
                                        selectedSchoolFilter = if (chosen == "All Schools") {
                                            "ALL"
                                        } else {
                                            schoolItems.firstOrNull { it.second == chosen }?.first ?: "ALL"
                                        }
                                    },
                                    testTag = "teachers_filter_school"
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                CompactDropdownSelector(
                                    label = "Filter by Subject",
                                    selectedValue = if (selectedSubjectFilter == "ALL") "All Subjects" else selectedSubjectFilter,
                                    options = subjectOptions,
                                    onSelect = { chosen ->
                                        selectedSubjectFilter = if (chosen == "All Subjects") "ALL" else chosen
                                    },
                                    testTag = "teachers_filter_subject"
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Showing ${filteredTeachers.size} of ${uiState.teachers.size} teacher(s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        label = "Active only",
                        selected = !showInactive,
                        onClick = { showInactive = !showInactive },
                        modifier = Modifier.testTag("teachers_filter_active_only")
                    )
                }
            }
        }

        if (filteredTeachers.isEmpty()) {
            item {
                EmptyState(
                    icon = AppIcons.Schools,
                    title = if (uiState.teachers.isEmpty()) "No teachers added yet" else "No teachers match filters",
                    message = if (uiState.teachers.isEmpty()) {
                        "Approved teachers appear here when they complete their profile, or you can add a timetable-only teacher record."
                    } else {
                        "Try clearing the search query or changing the school/subject filter."
                    }
                )
            }
        } else {
            items(filteredTeachers, key = { it.id }) { teacher ->
                val workload = workloadsByTeacherId[teacher.id]
                TeacherDirectoryCard(
                    teacher = teacher,
                    schoolNames = teacher.schoolIds.map { uiState.schoolNameByDocId(it) },
                    assignedPeriods = workload?.totalPeriodsPerWeek ?: 0,
                    weeklyLimit = workload?.weeklyPeriodLimit ?: (teacher.maxPeriodsPerDay * 6),
                    warningCount = workload?.warnings?.size ?: 0,
                    onClick = {
                        isCreatingNew = false
                        editingTeacher = teacher
                    }
                )
            }
        }
    }

    var deletingTeacher by remember { mutableStateOf<TeacherProfile?>(null) }

    editingTeacher?.let { target ->
        TeacherDetailEditDialog(
            initialTeacher = target,
            isNew = isCreatingNew,
            canEdit = canEdit,
            isAdmin = uiState.isAdmin,
            isOwner = uiState.isOwner,
            isHindi = isHindi,
            schoolItems = schoolItems,
            allKnownSubjects = allSubjectsForFilter,
            orgMembers = uiState.orgMembers,
            alreadyLinkedUids = linkedMemberUids - target.linkedMemberUid,
            onSave = { updated ->
                viewModel.saveTeacher(updated, isUpdate = !isCreatingNew) { ok, _ ->
                    if (ok) editingTeacher = null
                }
            },
            onToggleActive = { active ->
                viewModel.setTeacherActive(target, active)
                editingTeacher = target.copy(active = active)
            },
            onPrintStaffIdCard = {
                editingTeacher = null
                staffIdCardPreviewSubjects = listOf(mapTeacherToIdCardSubject(target))
            },
            onDelete = {
                deletingTeacher = target
            },
            onDismiss = { editingTeacher = null }
        )
    }

    if (showStaffIdCardSelection && uiState.isOwner) {
        val selectableStaff = remember(filteredTeachers, uiState.staffSalaryProfiles, uiState.filter.session) {
            filteredTeachers.map { mapTeacherToIdCardSubject(it) }
        }
        StaffIdCardSelectionDialog(
            allStaffSubjects = selectableStaff,
            isHindi = isHindi,
            onDismiss = { showStaffIdCardSelection = false },
            onConfirmSelection = { chosen ->
                showStaffIdCardSelection = false
                staffIdCardPreviewSubjects = chosen
            }
        )
    }

    val previewStaffList = staffIdCardPreviewSubjects
    if (previewStaffList != null && uiState.isOwner) {
        val activeSchoolDocId = uiState.activeSchoolDocId
        val resolvedSigs = remember(uiState.schoolSignatures, activeSchoolDocId, uiState.schoolSignaturePrintConfigs) {
            uiState.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.ID_CARD,
                documentDateIso = LeaveSubDateUtils.todayIso(),
                schoolDocId = activeSchoolDocId,
                decodeBitmaps = true
            )
        }
        IdCardBatchPreviewAndGenerateDialog(
            school = uiState.activeSchool,
            schoolKey = activeSchoolDocId.ifBlank { uiState.activeSchool.id.toString() },
            session = uiState.filter.session,
            subjects = previewStaffList,
            signatures = resolvedSigs,
            offlinePrefs = offlinePrefs,
            isOwner = uiState.isOwner,
            isHindi = isHindi,
            whatsAppController = whatsAppController,
            batchScopeTitle = if (previewStaffList.size == 1) previewStaffList.first().fullName else "Teachers & Staff",
            onDismiss = { staffIdCardPreviewSubjects = null }
        )
    }

    deletingTeacher?.let { target ->
        val summary = remember(
            target,
            uiState.classAssignments,
            uiState.timetableCells,
            uiState.substitutions,
            uiState.effectivePhase12TeacherLeaves,
            uiState.examDuties,
            uiState.effectivePhase12TeacherAttendance,
            uiState.staffSalaryProfiles,
            uiState.salaryMonthlyRecords,
            uiState.staffSalaryAdvances
        ) {
            viewModel.previewTeacherDeletion(target)
        }
        EntitySafeDeleteDialog(
            summary = summary,
            isAdmin = uiState.isAdmin,
            alternativeActionLabel = if (target.active && !summary.canHardDelete) "Deactivate Teacher" else null,
            onAlternativeAction = if (target.active && !summary.canHardDelete) {
                {
                    viewModel.setTeacherActive(target, false)
                    deletingTeacher = null
                    editingTeacher = target.copy(active = false)
                }
            } else null,
            onConfirmHardDelete = {
                viewModel.confirmHardDeleteTeacher(target) { ok, _ ->
                    if (ok) {
                        deletingTeacher = null
                        editingTeacher = null
                    }
                }
            },
            onDismiss = { deletingTeacher = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherDirectoryCard(
    teacher: TeacherProfile,
    schoolNames: List<String>,
    assignedPeriods: Int,
    weeklyLimit: Int,
    warningCount: Int,
    onClick: () -> Unit
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val isOver = assignedPeriods > weeklyLimit

    GlassCard(
        onClick = onClick,
        intensity = if (teacher.active) GlassIntensity.Regular else GlassIntensity.Subtle,
        borderOverride = if (warningCount > 0) BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f)) else null,
        modifier = Modifier.testTag("teacher_card_${teacher.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudentPhotoThumbnail(
                photoBase64 = teacher.photoBase64,
                studentName = teacher.name.ifBlank { "T" },
                size = 48.dp
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdaptiveTitleText(
                        text = teacher.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(radii.xs),
                        color = if (teacher.active) colors.positiveAmountContainer else colors.solidSubtleSurface
                    ) {
                        Text(
                            text = if (teacher.active) "Active" else "Inactive",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (teacher.active) colors.positiveAmount else colors.textSecondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                val contactLine = listOf(teacher.mobile, teacher.email).filter { it.isNotBlank() }.joinToString(" • ")
                if (contactLine.isNotBlank()) {
                    Text(
                        text = contactLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        imageVector = if (teacher.hasLogin) Icons.Default.Link else Icons.Default.LinkOff,
                        contentDescription = null,
                        tint = if (teacher.hasLogin) colors.primaryAccent else colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (teacher.hasLogin) "Linked member account" else "No login yet (timetable only)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (teacher.hasLogin) colors.primaryAccent else colors.textSecondary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(radii.sm),
                    color = if (isOver) colors.negativeAmountContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$assignedPeriods / $weeklyLimit",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOver) colors.negativeAmount else colors.primaryAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "pds/wk",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        Text(
            text = "Schools: ${schoolNames.joinToString(", ").ifBlank { "None assigned" }}  •  Max ${teacher.maxPeriodsPerDay}/day, ${teacher.maxConsecutivePeriods} consecutive" +
                if (teacher.weeklyOffDays.isNotEmpty()) "  •  Off: ${teacher.weeklyOffDays.joinToString(",") { it.shortLabel }}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (teacher.subjects.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                teacher.subjects.take(8).forEach { sub ->
                    Surface(
                        shape = RoundedCornerShape(radii.xs),
                        color = colors.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (teacher.subjects.size > 8) {
                    Text(
                        text = "+${teacher.subjects.size - 8} more",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (warningCount > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = "Warnings",
                    tint = colors.warningMoneyDue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$warningCount active assignment warning(s) — see Workload tab",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warningMoneyDue,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeacherDetailEditDialog(
    initialTeacher: TeacherProfile,
    isNew: Boolean,
    canEdit: Boolean,
    isAdmin: Boolean = false,
    isOwner: Boolean = isAdmin,
    isHindi: Boolean = false,
    schoolItems: List<Pair<String, String>>,
    allKnownSubjects: List<String>,
    orgMembers: List<CloudMember>,
    alreadyLinkedUids: Set<String>,
    onSave: (TeacherProfile) -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onPrintStaffIdCard: () -> Unit = {},
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale
    var name by remember(initialTeacher) { mutableStateOf(initialTeacher.name) }
    var mobile by remember(initialTeacher) { mutableStateOf(initialTeacher.mobile) }
    var email by remember(initialTeacher) { mutableStateOf(initialTeacher.email) }
    var photoBase64 by remember(initialTeacher) { mutableStateOf(initialTeacher.photoBase64) }
    val selectedSchools = remember(initialTeacher) {
        mutableStateListOf<String>().apply { addAll(initialTeacher.schoolIds) }
    }
    val selectedSubjects = remember(initialTeacher) {
        mutableStateListOf<String>().apply { addAll(initialTeacher.subjects) }
    }
    var customSubjectInput by remember { mutableStateOf("") }
    var maxPerDay by remember(initialTeacher) { mutableIntStateOf(initialTeacher.maxPeriodsPerDay) }
    var maxConsecutive by remember(initialTeacher) { mutableIntStateOf(initialTeacher.maxConsecutivePeriods) }
    val selectedOffDays = remember(initialTeacher) {
        mutableStateListOf<DayOfWeekCode>().apply { addAll(initialTeacher.weeklyOffDays) }
    }
    var active by remember(initialTeacher) { mutableStateOf(initialTeacher.active) }
    var linkedMemberUid by remember(initialTeacher) { mutableStateOf(initialTeacher.linkedMemberUid) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = ImageUtils.encodeUriToBase64Under150Kb(context, uri)
            if (encoded != null) {
                photoBase64 = encoded
            } else {
                errorMsg = "Could not load selected image."
            }
        }
    }

    val linkableMembers = remember(orgMembers, alreadyLinkedUids) {
        orgMembers.filter {
            it.memberStatus == MemberStatus.ACTIVE && it.uid !in alreadyLinkedUids
        }.sortedBy { it.name.lowercase() }
    }

    val allSubjectChips = remember(allKnownSubjects, selectedSubjects.toList()) {
        (allKnownSubjects + selectedSubjects).map { it.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = when {
            !canEdit -> "Teacher Details"
            isNew -> "Add Teacher (No Login)"
            else -> "Edit Teacher"
        },
        confirmLabel = if (!canEdit) "Close" else if (isNew) "Add Teacher" else "Save Changes",
        onConfirm = {
            if (!canEdit) {
                onDismiss()
                return@GlassDialog
            }
            if (name.trim().isEmpty()) {
                errorMsg = "Please enter the teacher's name."
                return@GlassDialog
            }
            errorMsg = null
            onSave(
                initialTeacher.copy(
                    name = name.trim(),
                    mobile = mobile.trim(),
                    email = email.trim(),
                    photoBase64 = photoBase64,
                    subjects = selectedSubjects.toList(),
                    schoolIds = selectedSchools.toList(),
                    maxPeriodsPerDay = maxPerDay,
                    maxConsecutivePeriods = maxConsecutive,
                    weeklyOffDays = selectedOffDays.sortedBy { it.sortOrder },
                    active = active,
                    linkedMemberUid = linkedMemberUid
                )
            )
        },
        dismissLabel = if (canEdit) "Cancel" else null,
        onDismiss = if (canEdit) onDismiss else null,
        confirmTestTag = "teacher_save_button"
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StudentPhotoThumbnail(
                photoBase64 = photoBase64,
                studentName = name.ifBlank { "T" },
                size = 56.dp
            )
            if (canEdit) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassButton(
                        text = if (photoBase64.isBlank()) "Add Photo" else "Change Photo",
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        variant = GlassButtonVariant.Secondary,
                        leadingIcon = Icons.Default.AddAPhoto,
                        modifier = Modifier.testTag("teacher_pick_photo_button")
                    )
                    if (photoBase64.isNotBlank()) {
                        GlassButton(
                            text = "Remove photo",
                            onClick = { photoBase64 = "" },
                            variant = GlassButtonVariant.Text,
                            isDestructive = true
                        )
                    }
                }
            }
        }

        GlassTextField(
            value = name,
            onValueChange = { if (canEdit) name = it },
            readOnly = !canEdit,
            label = "Full Name *",
            singleLine = true,
            modifier = Modifier.testTag("teacher_name_input")
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            if (AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassTextField(
                        value = mobile,
                        onValueChange = { if (canEdit) mobile = it },
                        readOnly = !canEdit,
                        label = "Mobile",
                        singleLine = true,
                        modifier = Modifier.testTag("teacher_mobile_input")
                    )
                    GlassTextField(
                        value = email,
                        onValueChange = { if (canEdit) email = it },
                        readOnly = !canEdit,
                        label = "E-mail",
                        singleLine = true,
                        modifier = Modifier.testTag("teacher_email_input")
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = mobile,
                            onValueChange = { if (canEdit) mobile = it },
                            readOnly = !canEdit,
                            label = "Mobile",
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_mobile_input")
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        GlassTextField(
                            value = email,
                            onValueChange = { if (canEdit) email = it },
                            readOnly = !canEdit,
                            label = "E-mail",
                            singleLine = true,
                            modifier = Modifier.testTag("teacher_email_input")
                        )
                    }
                }
            }
        }

        Text(
            text = "Schools They Work In (one or many)",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            schoolItems.forEach { (schDocId, schName) ->
                val checked = schDocId in selectedSchools
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = canEdit) {
                            if (checked) selectedSchools.remove(schDocId) else selectedSchools.add(schDocId)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = if (canEdit) {
                            { isChecked ->
                                if (isChecked) {
                                    if (schDocId !in selectedSchools) selectedSchools.add(schDocId)
                                } else {
                                    selectedSchools.remove(schDocId)
                                }
                            }
                        } else null
                    )
                    Text(text = schName, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
                }
            }
        }

        Text(
            text = "Subjects They Can Teach",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            allSubjectChips.forEach { sub ->
                val chosen = selectedSubjects.any { it.equals(sub, ignoreCase = true) }
                GlassChip(
                    label = sub,
                    selected = chosen,
                    leadingIcon = if (chosen) Icons.Default.Check else null,
                    onClick = {
                        if (canEdit) {
                            if (chosen) {
                                selectedSubjects.removeAll { it.equals(sub, ignoreCase = true) }
                            } else {
                                selectedSubjects.add(sub)
                            }
                        }
                    }
                )
            }
        }
        if (canEdit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    GlassTextField(
                        value = customSubjectInput,
                        onValueChange = { customSubjectInput = it },
                        label = "Add custom subject",
                        singleLine = true
                    )
                }
                GlassButton(
                    text = "Add",
                    variant = GlassButtonVariant.Secondary,
                    onClick = {
                        val clean = customSubjectInput.trim()
                        if (clean.isNotEmpty() && selectedSubjects.none { it.equals(clean, ignoreCase = true) }) {
                            selectedSubjects.add(clean)
                        }
                        customSubjectInput = ""
                    }
                )
            }
        }

        Text(
            text = "Period Limits",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        StepperRow(
            label = "Max periods per day",
            value = maxPerDay,
            min = 1,
            max = 16,
            enabled = canEdit,
            onValueChange = { maxPerDay = it },
            testTagPrefix = "teacher_max_day"
        )
        StepperRow(
            label = "Max consecutive periods",
            value = maxConsecutive,
            min = 1,
            max = 10,
            enabled = canEdit,
            onValueChange = { maxConsecutive = it },
            testTagPrefix = "teacher_max_consec"
        )

        Text(
            text = "Weekly Off Day(s)",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primaryAccent
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DayOfWeekCode.entries.forEach { day ->
                val isOff = day in selectedOffDays
                GlassChip(
                    label = day.shortLabel,
                    selected = isOff,
                    onClick = {
                        if (canEdit) {
                            if (isOff) selectedOffDays.remove(day) else selectedOffDays.add(day)
                        }
                    }
                )
            }
        }

        if (canEdit && linkableMembers.isNotEmpty()) {
            val memberOptions = listOf("No linked login (timetable only)") +
                linkableMembers.map { "${it.name.ifBlank { it.email }} (${it.orgRole.shortLabel})" }
            val currentMemberLabel = if (linkedMemberUid.isBlank()) {
                memberOptions.first()
            } else {
                val m = linkableMembers.firstOrNull { it.uid == linkedMemberUid }
                if (m != null) "${m.name.ifBlank { m.email }} (${m.orgRole.shortLabel})" else "Linked UID: $linkedMemberUid"
            }
            CompactDropdownSelector(
                label = "Linked Member Login",
                selectedValue = currentMemberLabel,
                options = memberOptions,
                onSelect = { chosen ->
                    val idx = memberOptions.indexOf(chosen)
                    linkedMemberUid = if (idx <= 0) {
                        ""
                    } else {
                        val m = linkableMembers[idx - 1]
                        if (email.isBlank() && m.email.isNotBlank()) email = m.email
                        if (mobile.isBlank() && m.mobile.isNotBlank()) mobile = m.mobile
                        m.uid
                    }
                },
                testTag = "teacher_link_member_picker"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Active Teacher", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Text(
                    text = if (active) "Available for class-subject assignments" else "Inactive (kept for historical records)",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = active,
                enabled = canEdit,
                onCheckedChange = { newVal ->
                    active = newVal
                    if (!isNew) onToggleActive(newVal)
                },
                modifier = Modifier.testTag("teacher_active_switch")
            )
        }

        if (!isNew && isOwner) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
            GlassButton(
                text = if (isHindi) "स्टाफ़ आईडी कार्ड प्रिंट करें" else "Print Staff ID Card",
                onClick = onPrintStaffIdCard,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Badge,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_print_single_id_card_button")
            )
        }

        if (canEdit && !isNew) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f))
            GlassButton(
                text = if (isAdmin) "Delete / Deactivate" else "Owner Only",
                onClick = onDelete,
                enabled = isAdmin,
                isDestructive = true,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.DeleteOutline,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_delete_button")
            )
        }

        errorMsg?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = colors.negativeAmount
            )
        }
    }
}

@Composable
internal fun StepperRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    testTagPrefix: String
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { if (value > min) onValueChange(value - 1) },
                enabled = enabled && value > min,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_minus")
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            IconButton(
                onClick = { if (value < max) onValueChange(value + 1) },
                enabled = enabled && value < max,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_plus")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
        }
    }
}

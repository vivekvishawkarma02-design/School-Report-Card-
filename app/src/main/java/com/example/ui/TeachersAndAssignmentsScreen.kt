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
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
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
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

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

    val hi = uiState.phase10HindiLabels
    val tabs = remember(uiState.teachers.size, allWarnings.size, hi) {
        listOf(
            p10Fmt(hi, "शिक्षक ({0})", "Teachers ({0})", uiState.teachers.size),
            p10Label(hi, "पीरियड संरचना", "Period Structure"),
            if (allWarnings.isNotEmpty()) p10Fmt(hi, "असाइनमेंट ({0})", "Assignments ({0})", allWarnings.size) else p10Label(hi, "असाइनमेंट", "Assignments"),
            p10Label(hi, "कार्यभार", "Workload"),
            p10Label(hi, "विषय नियम", "Subject Rules")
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
                title = p10Label(uiState.phase10HindiLabels, "शिक्षक व असाइनमेंट", "Teachers & Assignments"),
                subtitle = suiteUiFmt(uiState.phase10HindiLabels, "{0} सक्रिय शिक्षक", "{0} active teacher(s)", uiState.teachers.count { it.active }),
                onNavigationClick = onBack,
                backTestTag = "teachers_back_button",
                applyStatusBarInsets = false,
                actions = {
                    if (!canEdit) {
                        StatusChip(
                            label = suiteUiStr(uiState.phase10HindiLabels, "केवल देखें", "View only"),
                            tone = StatusTone.NEUTRAL,
                            leadingIcon = Icons.Default.Visibility,
                            modifier = Modifier.padding(end = DesignTokens.Spacing.xs)
                        )
                    }
                }
            )

            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = uiState.phase10HindiLabels,
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs)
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

    val scrollBottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.lg,
            top = DesignTokens.Spacing.lg,
            end = DesignTokens.Spacing.lg,
            bottom = scrollBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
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
                            text = p10Fmt(uiState.phase10HindiLabels, "स्वीकृत शिक्षक प्रोफ़ाइल तैयार ({0})", "Approved Teacher Profiles Ready ({0})", unsyncedTeacherMembers.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.primaryAccent,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2
                        )
                    }
                    Text(
                        text = p10Label(uiState.phase10HindiLabels, "इन स्वीकृत सदस्यों ने अपनी शिक्षक प्रोफ़ाइल पूरी कर ली है। एक टैप में इन्हें शिक्षक निर्देशिका में जोड़ें।", "These approved members completed their teacher profile. Add them to the teachers directory in one tap."),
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
                                val subText = member.requestedSubjects.joinToString(", ").ifBlank { p10Label(uiState.phase10HindiLabels, "कोई विषय सूचीबद्ध नहीं", "No subjects listed") }
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            GlassButton(
                                text = p10Label(uiState.phase10HindiLabels, "आयात करें", "Import"),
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
                                text = p10Label(isHindi, "शिक्षक निर्देशिका", "Teacher Directory"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent,
                                maxLines = 1
                            )
                            if (uiState.isOwner && uiState.teachers.isNotEmpty()) {
                                GlassButton(
                                    text = suiteUiStr(isHindi, "स्टाफ़ आईडी कार्ड", "Staff ID Cards"),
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
                                    text = p10Label(isHindi, "शिक्षक जोड़ें", "Add Teacher"),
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
                                text = p10Label(isHindi, "शिक्षक निर्देशिका", "Teacher Directory"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.primaryAccent,
                                maxLines = 1,
                                modifier = Modifier.weight(1f)
                            )
                            if (uiState.isOwner && uiState.teachers.isNotEmpty()) {
                                GlassButton(
                                    text = suiteUiStr(isHindi, "स्टाफ़ आईडी कार्ड", "Staff ID Cards"),
                                    onClick = { showStaffIdCardSelection = true },
                                    variant = GlassButtonVariant.Secondary,
                                    leadingIcon = Icons.Default.Badge,
                                    modifier = Modifier.testTag("teachers_print_staff_id_cards_button")
                                )
                            }
                            if (canEdit) {
                                GlassButton(
                                    text = p10Label(isHindi, "शिक्षक जोड़ें", "Add Teacher"),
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
                    label = p10Label(isHindi, "नाम, विषय, मोबाइल या ईमेल खोजें", "Search name, subject, mobile, email"),
                    leadingIcon = Icons.Default.Search,
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Close, contentDescription = suiteUiStr(isHindi, "खोज साफ़ करें", "Clear search"))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.testTag("teachers_search_input")
                )

                val allSchoolsLbl = p10Label(isHindi, "सभी स्कूल", "All Schools")
                val allSubjectsLbl = p10Label(isHindi, "सभी विषय", "All Subjects")
                val schoolOptions = listOf(allSchoolsLbl) + schoolItems.map { it.second }
                val selectedSchoolLabel = if (selectedSchoolFilter == "ALL") {
                    allSchoolsLbl
                } else {
                    schoolItems.firstOrNull { it.first == selectedSchoolFilter }?.second ?: allSchoolsLbl
                }
                val subjectOptions = listOf(allSubjectsLbl) + allSubjectsForFilter

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val stackPickers = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                    if (stackPickers) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "स्कूल अनुसार फ़िल्टर", "Filter by School"),
                                selectedValue = selectedSchoolLabel,
                                options = schoolOptions,
                                onSelect = { chosen ->
                                    selectedSchoolFilter = if (chosen == allSchoolsLbl) {
                                        "ALL"
                                    } else {
                                        schoolItems.firstOrNull { it.second == chosen }?.first ?: "ALL"
                                    }
                                },
                                testTag = "teachers_filter_school"
                            )
                            CompactDropdownSelector(
                                label = p10Label(isHindi, "विषय अनुसार फ़िल्टर", "Filter by Subject"),
                                selectedValue = if (selectedSubjectFilter == "ALL") allSubjectsLbl else selectedSubjectFilter,
                                options = subjectOptions,
                                onSelect = { chosen ->
                                    selectedSubjectFilter = if (chosen == allSubjectsLbl) "ALL" else chosen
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
                                    label = p10Label(isHindi, "स्कूल अनुसार फ़िल्टर", "Filter by School"),
                                    selectedValue = selectedSchoolLabel,
                                    options = schoolOptions,
                                    onSelect = { chosen ->
                                        selectedSchoolFilter = if (chosen == allSchoolsLbl) {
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
                                    label = p10Label(isHindi, "विषय अनुसार फ़िल्टर", "Filter by Subject"),
                                    selectedValue = if (selectedSubjectFilter == "ALL") allSubjectsLbl else selectedSubjectFilter,
                                    options = subjectOptions,
                                    onSelect = { chosen ->
                                        selectedSubjectFilter = if (chosen == allSubjectsLbl) "ALL" else chosen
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
                        text = p10Fmt(isHindi, "{1} में से {0} शिक्षक दिख रहे हैं", "Showing {0} of {1} teacher(s)", filteredTeachers.size, uiState.teachers.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        label = p10Label(isHindi, "केवल सक्रिय", "Active only"),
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
                    title = if (uiState.teachers.isEmpty()) p10Label(isHindi, "अभी कोई शिक्षक नहीं जोड़ा गया", "No teachers added yet") else p10Label(isHindi, "फ़िल्टर से कोई शिक्षक नहीं मिला", "No teachers match filters"),
                    message = if (uiState.teachers.isEmpty()) {
                        p10Label(isHindi, "स्वीकृत शिक्षक प्रोफ़ाइल पूर्ण करने पर यहाँ दिखेंगे, या आप केवल समय-सारणी हेतु शिक्षक जोड़ सकते हैं।", "Approved teachers appear here when they complete their profile, or you can add a timetable-only teacher record.")
                    } else {
                        p10Label(isHindi, "खोज शब्द साफ़ करें या स्कूल/विषय फ़िल्टर बदलें।", "Try clearing the search query or changing the school/subject filter.")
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
            alternativeActionLabel = if (target.active && !summary.canHardDelete) p10Label(isHindi, "शिक्षक निष्क्रिय करें", "Deactivate Teacher") else null,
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
                val tHi = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
                Text(
                    text = p10Label(tHi, "पीरियड/सप्ताह", "pds/wk"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        val tHi2 = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
        Text(
            text = p10Fmt(
                tHi2,
                "स्कूल: {0}  •  अधिकतम {1}/दिन, {2} लगातार",
                "Schools: {0}  •  Max {1}/day, {2} consecutive",
                schoolNames.joinToString(", ").ifBlank { p10Label(tHi2, "कोई नहीं", "None assigned") },
                teacher.maxPeriodsPerDay,
                teacher.maxConsecutivePeriods
            ) + if (teacher.weeklyOffDays.isNotEmpty()) {
                p10Fmt(tHi2, "  •  अवकाश: {0}", "  •  Off: {0}", teacher.weeklyOffDays.joinToString(",") { it.shortLabel })
            } else "",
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
                        text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "+{0} और", "+{0} more", teacher.subjects.size - 8),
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
                    contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "चेतावनियाँ", "Warnings"),
                    tint = colors.warningMoneyDue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = p10Fmt(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "{0} सक्रिय असाइनमेंट चेतावनी — कार्यभार टैब देखें", "{0} active assignment warning(s) — see Workload tab", warningCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.warningMoneyDue,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}



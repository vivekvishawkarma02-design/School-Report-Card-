package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.CashBookEngine
import com.example.domain.CashBookSettingsConfig
import com.example.domain.ClassSectionAssignment
import com.example.domain.DayOfWeekCode
import com.example.domain.EntityLookup
import com.example.domain.ExamCategoryType
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveReason
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.OrgRole
import com.example.domain.PeriodSlot
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SlotType
import com.example.domain.SubjectTeacherAssignment
import com.example.domain.SubstitutionNeedItem
import com.example.domain.TeacherAttendanceStatus
import com.example.domain.TeacherDailyAttendanceRow
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveActionLayoutKey
import com.example.ui.designsystem.AdaptiveActionLayoutMode
import com.example.ui.designsystem.AdaptiveActionRow
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLabelMode
import com.example.ui.designsystem.AdaptiveLabelModeKey
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.GlassBlurActiveKey
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassLiquidEnabledKey
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.LocalMotionConfig
import com.example.ui.theme.MotionConfig
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TASK N6B Responsive, Liquid Glass, Reduce-Motion & Layout Verification Tests
 * covering all 7 screen groups across widths 320dp, 360dp, 411dp and font scales 1.0, 1.3, 1.5
 * in both Light and Dark themes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h846dp-xhdpi")
class VisualPolishN6BLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildSampleUiState(): SchoolUiState {
        val schoolId = 1L
        val schoolDocId = "sch_nv"
        val session = "2026-2027"
        val student = StudentEntity(
            id = 10L,
            schoolId = schoolId,
            session = session,
            admNo = "NV-010",
            name = "Ananya Verma",
            fatherName = "Suresh Verma",
            motherName = "Geeta Verma",
            dob = "2014-06-15",
            mobile = "9876543210",
            address = "Lane 2",
            className = "5",
            section = "A",
            rollNo = 1,
            usesTransport = true,
            transportRouteId = "rt_1",
            transportRouteName = "North Route",
            transportMonthlyAmount = 650,
            transportStartMonth = "APR"
        )
        val teacher = TeacherProfile(
            id = "t_1",
            name = "Meera Nair",
            subjects = listOf("Mathematics"),
            schoolIds = listOf(schoolDocId),
            active = true
        )
        val slots = listOf(
            PeriodSlot(id = "p1", type = SlotType.PERIOD, label = "P1", startMinutes = 480, endMinutes = 520),
            PeriodSlot(id = "p2", type = SlotType.PERIOD, label = "P2", startMinutes = 520, endMinutes = 560)
        )
        val periodStruct = SchoolPeriodStructure(
            schoolId = schoolDocId,
            workingDays = DayOfWeekCode.defaultWorkingDays,
            slotsByDay = DayOfWeekCode.defaultWorkingDays.associateWith { slots }
        )
        return SchoolUiState(
            isInitialized = true,
            schools = listOf(SchoolEntity(id = schoolId, name = "North Valley School")),
            schoolClasses = listOf(SchoolClassEntity(id = 1L, schoolId = schoolId, classGroupId = 1L, name = "5", sortOrder = 0)),
            schoolDocIdByLongId = mapOf(schoolId to schoolDocId),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "North Valley School",
                    address = "",
                    mobile = "",
                    email = "",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            activeOrg = CloudOrganisation(id = "org_1", name = "North Valley Trust", code = "NVT26"),
            currentMember = CloudMember(
                id = "mem_1",
                uid = "u_1",
                name = "Principal Admin",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            allStudents = listOf(student),
            studentDocIdByLongId = mapOf(student.id to "stu_10"),
            teachers = listOf(teacher),
            periodStructuresBySchool = mapOf(schoolDocId to periodStruct),
            classAssignments = listOf(
                ClassSectionAssignment(
                    id = "asgn_1",
                    schoolId = schoolDocId,
                    className = "5",
                    section = "A",
                    classTeacherId = "t_1",
                    subjectAssignments = listOf(SubjectTeacherAssignment("Mathematics", "t_1", 6))
                )
            ),
            timetableCells = listOf(
                TimetableCell(
                    id = "cell_1",
                    schoolId = schoolDocId,
                    session = session,
                    className = "5",
                    section = "A",
                    day = DayOfWeekCode.MON,
                    slotId = "p1",
                    subjectName = "Mathematics",
                    teacherId = "t_1",
                    teacherName = "Meera Nair"
                )
            ),
            feeStructures = listOf(
                FeeStructureConfig(
                    id = FeeStructureConfig.makeDocId(schoolDocId, session),
                    schoolId = schoolDocId,
                    session = session,
                    optionalCatalogue = listOf(
                        OptionalFeeCatalogueItem(id = "cat_tie", name = "School Tie", price = 90, openingStock = 25, lowStockLevel = 5)
                    )
                )
            ),
            transportRoutes = listOf(
                TransportRouteRecord(id = "rt_1", schoolId = schoolDocId, routeName = "North Route", monthlyFeeRs = 650)
            )
        )
    }

    private fun assertNodesFitWidthAndReadable(widthDp: Dp, label: String, requiredTag: String? = null) {
        if (requiredTag != null) {
            val bounds = composeRule.onNodeWithTag(requiredTag).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(
                "$label [$requiredTag] exceeded width $widthDp (right=${bounds.right})",
                bounds.right <= widthDp + 1.dp
            )
            assertTrue(
                "$label [$requiredTag] left out of bounds (${bounds.left})",
                bounds.left >= (-1).dp
            )
        }
        // Check visible non-editable text nodes do not squeeze into 1-letter-per-line or single-char truncation
        val texts: List<SemanticsNode> = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Text),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertTrue("$label should render text nodes", texts.isNotEmpty())
        texts.forEach { node ->
            if (node.config.contains(SemanticsProperties.EditableText)) return@forEach
            val b = node.boundsInRoot
            val txt = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") ?: ""
            if (txt.length >= 6 && b.width > 0f && b.height > 0f) {
                val widthDensityPx = b.right - b.left
                val heightDensityPx = b.bottom - b.top
                val layoutResults = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)
                    ?.action?.invoke(layoutResults)
                val lineCount = layoutResults.firstOrNull()?.lineCount ?: -1
                val layoutWidthPx = layoutResults.firstOrNull()?.size?.width ?: -1
                val squeezed = if (lineCount > 0) {
                    (lineCount >= 4 && widthDensityPx < 36f) ||
                        (widthDensityPx < 24f && heightDensityPx > widthDensityPx * 3f && lineCount > 1)
                } else {
                    widthDensityPx < 24f && heightDensityPx > widthDensityPx * 3f
                }
                assertFalse(
                    "$label possible 1-letter-per-line squeeze on '$txt' (wPx=$widthDensityPx, hPx=$heightDensityPx, lines=$lineCount, layoutW=$layoutWidthPx)",
                    squeezed
                )
            }
        }
    }

    private fun <T> androidx.compose.ui.semantics.SemanticsConfiguration.getOrNull(
        key: androidx.compose.ui.semantics.SemanticsPropertyKey<T>
    ): T? = if (contains(key)) this[key] else null

    @Test
    fun widthAndFontScaleMatrix_groups1To4_moneyAndTransportAndStockSalary_noTextIssues() {
        val state = buildSampleUiState()
        val configs = listOf(
            Triple(320.dp, 1.5f, false),
            Triple(360.dp, 1.3f, true),
            Triple(411.dp, 1.0f, false)
        )
        val daySummary = CashBookEngine.computeDaySummary(
            schoolId = "sch_nv",
            dateIso = "2026-11-18",
            feeReceipts = emptyList(),
            entries = emptyList(),
            dayClosings = emptyList(),
            settings = CashBookSettingsConfig.buildDefault("sch_nv")
        )
        val duesSummary = TransportEngine.computeTransportDuesForMonth(
            monthCode = currentSessionMonthCode(),
            studentsWithDocIds = listOf("stu_10" to state.allStudents.first()),
            routes = state.transportRoutes,
            structure = state.feeStructures.first(),
            overridesByStudentDocId = emptyMap(),
            receipts = emptyList()
        )
        val salaryRules = SalaryRuleConfig(id = "cfg_1", schoolId = "sch_nv")

        var groupIndex by mutableStateOf(1)
        var activeWidth by mutableStateOf(320.dp)
        var activeScale by mutableStateOf(1.5f)
        var dark by mutableStateOf(false)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = activeScale)) {
                SchoolAppTheme(darkTheme = dark, liquidGlass = true) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        when (groupIndex) {
                            1 -> FeeCollectAndAccountContent(
                                uiState = state,
                                currentUserId = "u_1",
                                preselectedStudent = state.allStudents.first()
                            )
                            2 -> CashBookTodayTab(
                                selectedDateIso = "2026-11-18",
                                onShiftDate = {},
                                onResetToday = {},
                                daySummary = daySummary,
                                deletedUserUids = emptySet(),
                                isHindi = false,
                                canEdit = true,
                                onAddExpense = {},
                                onAddOtherIncome = {},
                                onEditEntry = {},
                                onCancelEntry = {},
                                onViewPhoto = {}
                            )
                            3 -> TransportDuesTab(
                                isHindi = false,
                                canViewFees = true,
                                allRoutesForSchool = state.transportRoutes,
                                studentsWithDocIds = listOf("stu_10" to state.allStudents.first()),
                                schoolSummary = TransportEngine.computeSchoolTransportSummary(state.transportRoutes, state.allStudents),
                                classNames = listOf("5"),
                                structure = state.feeStructures.first(),
                                overridesByStudentDocId = emptyMap(),
                                receipts = emptyList(),
                                onJumpToNeedsAttentionStudents = {},
                                onOpenSendQueueForTransportDues = { _, _ -> }
                            )
                            4 -> StockScreen(
                                uiState = state,
                                viewModel = null,
                                onBack = {}
                            )
                            else -> MonthlySalarySheetTab(
                                isHindi = false,
                                canEdit = true,
                                isOwner = true,
                                selectedYearMonth = "2026-11",
                                onChangeYearMonth = {},
                                isMonthLocked = false,
                                ruleConfig = salaryRules,
                                records = emptyList(),
                                profilesCount = 0,
                                entityLookup = EntityLookup.EMPTY,
                                onPullAndCompute = {},
                                onToggleLockClick = {},
                                onEditRulesClick = {},
                                onGoToSetupClick = {},
                                onAdjustRecord = {},
                                onMarkPaidRecord = {},
                                onPrintSlip = { _, _ -> },
                                onPrintMonthSummary = {},
                                onExportCsv = {}
                            )
                        }
                    }
                }
            }
        }

        for ((w, scale, isDark) in configs) {
            activeWidth = w
            activeScale = scale
            dark = isDark

            groupIndex = 1
            composeRule.waitForIdle()
            assertNodesFitWidthAndReadable(w, "Fees@${w}x${scale}", "phase9_fee_collect_tab")

            groupIndex = 2
            composeRule.waitForIdle()
            assertNodesFitWidthAndReadable(w, "CashBook@${w}x${scale}", "cashbook_closing_balance_value")

            groupIndex = 3
            composeRule.waitForIdle()
            assertNodesFitWidthAndReadable(w, "TransportDues@${w}x${scale}", "transport_dues_total_value")

            groupIndex = 4
            composeRule.waitForIdle()
            assertNodesFitWidthAndReadable(w, "Stock@${w}x${scale}", "stock_screen")

            groupIndex = 5
            composeRule.waitForIdle()
            assertNodesFitWidthAndReadable(w, "Salary@${w}x${scale}", "salary_total_net_value")
        }
    }

    @Test
    fun widthAndFontScaleMatrix_groups5To7_attendanceTimetableAndMarks_noTextIssues() {
        val state = buildSampleUiState()
        val configs = listOf(
            Triple(320.dp, 1.5f, true),
            Triple(360.dp, 1.3f, false),
            Triple(411.dp, 1.0f, true)
        )
        val teacher = state.teachers.first()
        val teacherAttRow = TeacherDailyAttendanceRow(
            teacher = teacher,
            date = "2026-11-18",
            schoolId = "sch_nv",
            effectiveStatus = TeacherAttendanceStatus.PRESENT,
            isAutoFromApprovedLeave = false,
            approvedLeave = null,
            explicitRecord = null
        )
        val subNeed = SubstitutionNeedItem(
            date = "2026-11-18",
            day = DayOfWeekCode.MON,
            schoolId = "sch_nv",
            schoolName = "North Valley School",
            session = "2026-2027",
            className = "5",
            section = "A",
            slotId = "p1",
            slotNumber = 1,
            slotLabel = "P1",
            startMinutes = 480,
            endMinutes = 520,
            subjectName = "Mathematics",
            absentTeacherId = "t_1",
            absentTeacherName = "Meera Nair",
            leaveId = "lv_1",
            leaveReason = LeaveReason.CASUAL_LEAVE,
            existingSubstitution = null,
            assignedSubstituteAlsoAbsent = false,
            assignedSubstituteInactive = false,
            needsSubstitute = true,
            statusNotice = "Needs sub",
            recommendedCandidates = emptyList(),
            manualOverrideCandidates = emptyList()
        )
        val exam = ExamScheduleRecord(
            id = "ex_1",
            schoolId = "sch_nv",
            session = "2026-2027",
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half-Yearly Exam 2026",
            entries = listOf(
                ExamScheduleEntry("e1", "5", "Mathematics", "2026-11-20", "09:00", "12:00", 100)
            )
        )
        val room = ExamRoomRecord(id = "rm_1", schoolId = "sch_nv", roomName = "Hall A", capacity = 30)

        var screenIdx by mutableStateOf(1)
        var activeWidth by mutableStateOf(320.dp)
        var activeScale by mutableStateOf(1.5f)
        var dark by mutableStateOf(true)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = activeScale)) {
                SchoolAppTheme(darkTheme = dark, liquidGlass = true) {
                    Box(modifier = Modifier.width(activeWidth).fillMaxSize()) {
                        when (screenIdx) {
                            1 -> DailyAttendanceTab(
                                uiState = state,
                                viewModel = null,
                                selectedSchoolDocId = "sch_nv",
                                onSelectSchoolDocId = {},
                                selectedClassName = "5",
                                onSelectClassName = {},
                                selectedSection = "A",
                                onSelectSection = {},
                                selectedDateIso = "2026-11-18",
                                onSelectDateIso = {}
                            )
                            2 -> DailyTeacherAttendanceCard(
                                row = teacherAttRow,
                                canEdit = true,
                                onSelectStatus = {},
                                onCreateLeaveAndOpenSubs = {},
                                onOpenExistingSubs = {}
                            )
                            3 -> DailySubstitutionsView(
                                uiState = state,
                                canEdit = true,
                                selectedDate = "2026-11-18",
                                onDateChange = {},
                                onOpenDateDialog = {},
                                filterAllSchools = false,
                                onToggleAllSchools = {},
                                selectedSchoolDocId = "sch_nv",
                                onSelectSchoolDocId = {},
                                dailyNeeds = listOf(subNeed),
                                onQuickAssign = { _, _ -> },
                                onOpenManualPicker = {},
                                onClearSub = {},
                                onPrintSlip = {},
                                onShareText = {}
                            )
                            4 -> TeacherTimetableTab(
                                uiState = state,
                                selectedTeacherId = "t_1",
                                onSelectTeacherId = {},
                                clashCellIds = emptySet(),
                                onJumpToCell = {},
                                onPrintTeacher = {}
                            )
                            5 -> MasterTimetableTab(
                                uiState = state,
                                selectedSchoolDocId = "sch_nv",
                                onSelectSchoolDocId = {},
                                clashCellIds = emptySet(),
                                onJumpToClassSection = { _, _ -> },
                                onJumpToCell = {},
                                onPrintMaster = {}
                            )
                            6 -> MarksEntryScreen(
                                uiState = state,
                                viewModel = null,
                                onNavigateToStudents = {}
                            )
                            7 -> PendingMarksScreen(
                                uiState = state,
                                onBack = {},
                                onOpenMarksForItem = {}
                            )
                            8 -> ExamScheduleTab(
                                exam = exam,
                                classNames = listOf("5"),
                                canEdit = true,
                                isHindi = false,
                                onAddPaper = {},
                                onRemovePaper = {},
                                onPrintClassTimetable = {},
                                onDeleteExam = {}
                            )
                            else -> ExamRoomsAndSeatingTab(
                                exam = exam,
                                rooms = listOf(room),
                                seating = null,
                                entityLookup = EntityLookup.EMPTY,
                                canEdit = true,
                                isHindi = false,
                                onAddRoom = {},
                                onEditRoom = {},
                                onDeleteRoom = {},
                                onOpenAllocateDialog = {},
                                onMoveStudent = {},
                                onPrintRoomSeating = {}
                            )
                        }
                    }
                }
            }
        }

        for ((w, scale, isDark) in configs) {
            activeWidth = w
            activeScale = scale
            dark = isDark

            listOf(1, 2, 3, 4, 5, 6, 7, 8, 9).forEach { idx ->
                screenIdx = idx
                composeRule.waitForIdle()
                assertNodesFitWidthAndReadable(w, "N6B_Screen$idx@${w}x${scale}")
            }
        }
    }

    @Test
    fun adaptiveLabelAndActionRow_andLiquidGlassOff_andReduceMotionInstant() {
        val state = buildSampleUiState()
        val salaryRules = SalaryRuleConfig(id = "cfg_1", schoolId = "sch_nv")

        var rowWidth by mutableStateOf(411.dp)
        var labelWidth by mutableStateOf(300.dp)
        var fontScale by mutableStateOf(1.0f)
        var liquidGlass by mutableStateOf(false)
        var reduceMotion by mutableStateOf(true)
        var expanded by mutableStateOf(false)

        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fontScale = fontScale),
                LocalMotionConfig provides MotionConfig(reduceMotion = reduceMotion)
            ) {
                SchoolAppTheme(darkTheme = false, liquidGlass = liquidGlass) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // 1. AdaptiveActionRow in N6B screen action bar
                        Box(modifier = Modifier.width(rowWidth)) {
                            AdaptiveActionRow(
                                actions = listOf(
                                    AdaptiveActionItem(id = "pull", label = "Pull Attendance", onClick = {}, icon = AppIcons.Attendance, variant = GlassButtonVariant.Primary),
                                    AdaptiveActionItem(id = "pdf", label = "Export PDF", onClick = {}, icon = AppIcons.Analysis, variant = GlassButtonVariant.Secondary),
                                    AdaptiveActionItem(id = "lock", label = "Lock Month", onClick = {}, icon = AppIcons.Settings, variant = GlassButtonVariant.Secondary)
                                ),
                                collapseToOverflowWhenTight = true,
                                maxInlineWhenTight = 1,
                                testTagPrefix = "n6b_bar"
                            )
                        }
                        // 2. AdaptiveLabel mode transition
                        Box(modifier = Modifier.width(labelWidth)) {
                            AdaptiveLabel(
                                fullText = "Monthly Salary Sheet",
                                shortText = "Salary",
                                icon = AppIcons.Salary,
                                onClick = {}
                            )
                        }
                        // 3. Liquid Glass Off check on N6B StickyGlassActionBar inside MonthlySalarySheetTab
                        Box(modifier = Modifier.width(360.dp)) {
                            CollapsibleGlassSection(
                                title = "Advanced Rule Options",
                                expandedState = expanded,
                                onToggleExpanded = { expanded = it },
                                headerTestTag = "n6b_collapsible_header"
                            ) {
                                AnimatedSummaryNumber(
                                    targetValue = 750,
                                    formatter = { "₹$it" }
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).width(360.dp)) {
                            MonthlySalarySheetTab(
                                isHindi = false,
                                canEdit = true,
                                isOwner = true,
                                selectedYearMonth = "2026-11",
                                onChangeYearMonth = {},
                                isMonthLocked = false,
                                ruleConfig = salaryRules,
                                records = emptyList(),
                                profilesCount = 0,
                                entityLookup = EntityLookup.EMPTY,
                                onPullAndCompute = {},
                                onToggleLockClick = {},
                                onEditRulesClick = {},
                                onGoToSetupClick = {},
                                onAdjustRecord = {},
                                onMarkPaidRecord = {},
                                onPrintSlip = { _, _ -> },
                                onPrintMonthSummary = {},
                                onExportCsv = {}
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Inline at 411dp & 1.0x
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveActionLayoutKey, AdaptiveActionLayoutMode.Inline.name)
        ).assertIsDisplayed()
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveLabelModeKey, AdaptiveLabelMode.FullText.name)
        ).assertIsDisplayed()

        // Liquid glass Off -> solid surface & NO blur active
        composeRule.onNodeWithTag("sticky_glass_action_bar")
            .assert(SemanticsMatcher.expectValue(GlassLiquidEnabledKey, false))
            .assert(SemanticsMatcher.expectValue(GlassBlurActiveKey, false))

        // Reduce-motion instant collapsible + immediate summary number target
        composeRule.onNodeWithTag("n6b_collapsible_header").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("₹750").assertIsDisplayed()

        // Tight width 320dp + 1.5x -> Overflow menu + short/icon AdaptiveLabel
        rowWidth = 320.dp
        labelWidth = 50.dp
        fontScale = 1.5f
        composeRule.waitForIdle()

        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveActionLayoutKey, AdaptiveActionLayoutMode.Overflow.name)
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("n6b_bar_overflow_button").assertIsDisplayed()
        composeRule.onNode(
            SemanticsMatcher.expectValue(AdaptiveLabelModeKey, AdaptiveLabelMode.IconOnly.name)
        ).assertIsDisplayed()
    }
}

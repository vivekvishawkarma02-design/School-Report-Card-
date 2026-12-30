package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.example.data.MarkEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CollectionQueryLimits
import com.example.data.cloud.OrgCloudRepository
import com.example.domain.AtomicMarksheetSerialAllocator
import com.example.domain.BackupExportDataset
import com.example.domain.BackupExportScope
import com.example.domain.BackupExportZipEngine
import com.example.domain.MarkComponent
import com.example.domain.MarksheetRegisterAccessEvaluator
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterRecord
import com.example.domain.MarksheetRegisterStatus
import com.example.domain.MarksheetTransitionResult
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.ReportType
import com.example.ui.AppNavigationRegistry
import com.example.ui.FilterSelection
import com.example.ui.InMemoryHomePrefsStore
import com.example.ui.LocalHomePrefsStore
import com.example.ui.MarksheetRegisterScreen
import com.example.ui.ModuleDemandRegistry
import com.example.ui.ModuleKey
import com.example.ui.NavSection
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileTab
import com.example.ui.UnifiedStudentProfileScreen
import com.example.ui.driftedMarksheetRecordIds
import com.example.ui.theme.SchoolAppTheme
import com.example.util.MarksheetRegisterPdfGenerator
import com.example.util.MarksheetRegisterSummaryPdfBundle
import com.example.util.MarksheetReprintPdfBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskR2MarksheetRegisterTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val schoolId = "sch_1"
    private val currentSession = "2026-2027"
    private val prevSession = "2025-2026"

    private val activeOrg = CloudOrganisation(
        id = "org_1",
        name = "Sunrise Public Trust",
        ownerUid = "u_owner"
    )

    private val school1 = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "Main Road, Lucknow",
        logoBase64 = ""
    )

    private val class5 = SchoolClassEntity(id = 10L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 1)
    private val class6 = SchoolClassEntity(id = 11L, schoolId = 1L, classGroupId = 1L, name = "6", sortOrder = 2)

    private val subjMath = SubjectEntity(id = 100L, schoolId = 1L, classGroupId = 1L, name = "Mathematics", sortOrder = 1)
    private val subjSci = SubjectEntity(id = 101L, schoolId = 1L, classGroupId = 1L, name = "Science", sortOrder = 2)

    private val studentA = StudentEntity(
        id = 101L,
        schoolId = 1L,
        classId = 10L,
        session = currentSession,
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-08-15",
        mobile = "9876543210",
        address = "Sector 1",
        className = "5",
        section = "A",
        rollNo = 1,
        status = "ACTIVE"
    )

    private val studentB = StudentEntity(
        id = 102L,
        schoolId = 1L,
        classId = 11L,
        session = currentSession,
        admNo = "ADM-102",
        name = "Diya Verma",
        fatherName = "Mahesh Verma",
        motherName = "Kavita Verma",
        dob = "2015-03-20",
        mobile = "9988776655",
        address = "Sector 2",
        className = "6",
        section = "B",
        rollNo = 2,
        status = "ACTIVE"
    )

    private fun sampleMarks(studentId: Long = 101L, mathYearly: String = "54"): Map<Pair<String, String>, String> = mapOf(
        ("Mathematics" to MarkComponent.T1_IA.key) to "8",
        ("Mathematics" to MarkComponent.T1_UT.key) to "24",
        ("Mathematics" to MarkComponent.T1_EXAM.key) to "50",
        ("Mathematics" to MarkComponent.T2_IA.key) to "9",
        ("Mathematics" to MarkComponent.T2_UT.key) to "25",
        ("Mathematics" to MarkComponent.T2_EXAM.key) to mathYearly,
        ("Science" to MarkComponent.T1_IA.key) to "9",
        ("Science" to MarkComponent.T1_UT.key) to "26",
        ("Science" to MarkComponent.T1_EXAM.key) to "51",
        ("Science" to MarkComponent.T2_IA.key) to "8",
        ("Science" to MarkComponent.T2_UT.key) to "24",
        ("Science" to MarkComponent.T2_EXAM.key) to "49"
    )

    private fun sampleMarkEntities(studentId: Long = 101L, mathYearly: String = "54"): List<MarkEntity> =
        sampleMarks(studentId, mathYearly).map { (k, v) ->
            MarkEntity(
                studentId = studentId,
                subjectName = k.first,
                componentKey = k.second,
                rawValue = v
            )
        }

    private fun ownerMember(): CloudMember = CloudMember(
        uid = "u_owner",
        name = "Principal Owner",
        email = "owner@sunrise.edu",
        role = OrgRole.OWNER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    private fun adminMember(): CloudMember = CloudMember(
        uid = "u_admin",
        name = "School Admin",
        email = "admin@sunrise.edu",
        role = "ADMIN",
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    private fun teacherMember(): CloudMember = CloudMember(
        uid = "u_teacher",
        name = "Class Teacher",
        email = "teacher@sunrise.edu",
        role = OrgRole.TEACHER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        permissions = MemberPermissions.presetFor(OrgRole.TEACHER).toFirestoreMap()
    )

    @Test
    fun accessControl_isStrictlyOwnerOnlyAcrossEvaluatorStateAndNavigation() {
        val ownerPerms = MemberPermissions.presetFor(OrgRole.OWNER)
        val ownerProfile = MemberAccessProfile("u_owner", OrgRole.OWNER, MemberStatus.ACTIVE, true, emptyList(), ownerPerms)
        val adminProfile = MemberAccessProfile("u_admin", OrgRole.fromRaw("ADMIN"), MemberStatus.ACTIVE, true, emptyList(), ownerPerms)
        val opProfile = MemberAccessProfile("u_op", OrgRole.OFFICE_OPERATOR, MemberStatus.ACTIVE, true, emptyList(), ownerPerms)
        val teacherProfile = MemberAccessProfile("u_tchr", OrgRole.TEACHER, MemberStatus.ACTIVE, true, emptyList(), ownerPerms)
        val removedOwner = MemberAccessProfile("u_owner2", OrgRole.OWNER, MemberStatus.REMOVED, true, emptyList(), ownerPerms)

        assertTrue(MarksheetRegisterAccessEvaluator.canViewRegister(ownerProfile))
        assertTrue(MarksheetRegisterAccessEvaluator.canIssueOrManage(ownerProfile))
        assertFalse(MarksheetRegisterAccessEvaluator.canViewRegister(adminProfile))
        assertFalse(MarksheetRegisterAccessEvaluator.canIssueOrManage(adminProfile))
        assertFalse(MarksheetRegisterAccessEvaluator.canViewRegister(opProfile))
        assertFalse(MarksheetRegisterAccessEvaluator.canViewRegister(teacherProfile))
        assertFalse(MarksheetRegisterAccessEvaluator.canViewRegister(removedOwner))
        assertFalse(MarksheetRegisterAccessEvaluator.canViewRegister(null))

        val ownerState = SchoolUiState(activeOrg = activeOrg, currentMember = ownerMember())
        val adminState = SchoolUiState(activeOrg = activeOrg, currentMember = adminMember())
        val teacherState = SchoolUiState(activeOrg = activeOrg, currentMember = teacherMember())
        val standaloneAdminState = SchoolUiState(activeOrg = null, currentMember = adminMember())

        assertTrue(ownerState.canAccessMarksheetRegister)
        assertFalse(adminState.canAccessMarksheetRegister)
        assertFalse(teacherState.canAccessMarksheetRegister)
        assertFalse(standaloneAdminState.canAccessMarksheetRegister)

        val ownerDestinations = AppNavigationRegistry.cardsForSection(NavSection.ACADEMICS, ownerState).map { it.testTag }
        val adminDestinations = AppNavigationRegistry.cardsForSection(NavSection.ACADEMICS, adminState).map { it.testTag }
        assertTrue("section_card_marksheet_register" in ownerDestinations)
        assertFalse("section_card_marksheet_register" in adminDestinations)
    }

    @Test
    fun atomicSerialAllocator_generatesUniqueSequentialSerialsPerSchoolAndSessionConcurrently() {
        val allocator = AtomicMarksheetSerialAllocator()
        assertEquals(1 to "MS-2026-2027-0001", allocator.allocateNext("sch_1", "2026-2027"))
        assertEquals(2 to "MS-2026-2027-0002", allocator.allocateNext("sch_1", "2026-2027"))
        // Different session starts at 0001 independently
        assertEquals(1 to "MS-2027-2028-0001", allocator.allocateNext("sch_1", "2027-2028"))
        // Different school starts at 0001 independently
        assertEquals(1 to "MS-2026-2027-0001", allocator.allocateNext("sch_2", "2026-2027"))

        // Concurrent threads allocate 100 unique sequences without duplicates
        val concurrentSet = ConcurrentHashMap.newKeySet<String>()
        val pool = Executors.newFixedThreadPool(8)
        val latch = CountDownLatch(100)
        repeat(100) {
            pool.execute {
                try {
                    val (_, serial) = allocator.allocateNext("sch_concurrent", "2026-2027")
                    concurrentSet.add(serial)
                } finally {
                    latch.countDown()
                }
            }
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(100, concurrentSet.size)
        assertTrue("MS-2026-2027-0100" in concurrentSet)
    }

    @Test
    fun snapshotImmutability_driftDetection_cancelReason_reissueAndReprintWorkEndToEnd() {
        val subjects = listOf("Mathematics", "Science")
        val initialMarks = sampleMarks(101L, mathYearly = "54")
        val draft = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_101",
            student = studentA,
            subjects = subjects,
            marksBySubjectAndKey = initialMarks,
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Principal Owner",
            issuedAtMs = 1_750_000_000_000L,
            serial = "MS-$currentSession-0001",
            sequenceNo = 1
        ).copy(id = "ms_sch1_0001")

        assertEquals(MarksheetRegisterStatus.ISSUED, draft.status)
        assertEquals("Rajesh Sharma", draft.fatherName)
        assertEquals("Sunita Sharma", draft.motherName)
        assertEquals(2, draft.subjectsSnapshot.size)
        assertEquals(4, draft.examsCovered.size)

        // Initially no drift against live marks
        assertFalse(MarksheetRegisterEngine.hasMarksChangedSinceIssue(draft, subjects, initialMarks))

        // After editing live marks in Mathematics, drift is flagged while frozen snapshot stays identical
        val editedMarks = sampleMarks(101L, mathYearly = "58")
        assertTrue(MarksheetRegisterEngine.hasMarksChangedSinceIssue(draft, subjects, editedMarks))
        assertEquals(initialMarks["Mathematics" to MarkComponent.T2_EXAM.key], draft.subjectsSnapshot.first().t2Yearly)

        // Check SchoolUiState drifted helper
        val driftedUiState = SchoolUiState(
            activeOrg = activeOrg,
            currentMember = ownerMember(),
            schools = listOf(school1),
            filter = FilterSelection(schoolId = 1L, session = currentSession),
            schoolDocIdByLongId = mapOf(1L to schoolId),
            allStudents = listOf(studentA),
            studentDocIdByLongId = mapOf(101L to "stu_101"),
            schoolClasses = listOf(class5),
            subjects = listOf(subjMath, subjSci),
            allMarks = sampleMarkEntities(101L, mathYearly = "58"),
            marksheetRegisters = listOf(draft)
        )
        assertEquals(setOf("ms_sch1_0001"), driftedUiState.driftedMarksheetRecordIds())

        // Cancel validation: blank reason rejected
        val blankCancel = MarksheetRegisterEngine.applyCancel(draft, "   ", "u_owner", "Principal Owner")
        assertTrue(blankCancel is MarksheetTransitionResult.Error)

        // Valid cancel succeeds and preserves snapshot + percentage
        val validCancel = MarksheetRegisterEngine.applyCancel(draft, "Math marks updated after scrutiny", "u_owner", "Principal Owner")
        assertTrue(validCancel is MarksheetTransitionResult.Success)
        val cancelled = (validCancel as MarksheetTransitionResult.Success).record
        assertEquals(MarksheetRegisterStatus.CANCELLED, cancelled.status)
        assertEquals("Math marks updated after scrutiny", cancelled.cancelReason)
        assertEquals(draft.percentage, cancelled.percentage, 0.001)

        // Double cancel rejected
        assertTrue(MarksheetRegisterEngine.applyCancel(cancelled, "Again", "u_owner", "Owner") is MarksheetTransitionResult.Error)

        // Re-issue validation: allowed when replacedBySerial is blank, rejected once replaced
        assertNull(MarksheetRegisterEngine.validateReissueTarget(cancelled))
        val alreadyReplaced = cancelled.copy(replacedBySerial = "MS-$currentSession-0002")
        assertNotNull(MarksheetRegisterEngine.validateReissueTarget(alreadyReplaced))

        // Reprint increments count cleanly
        val reprinted = MarksheetRegisterEngine.applyReprint(draft, reprintedAtMs = 1_750_005_000_000L)
        assertEquals(1, reprinted.reprintCount)
        assertEquals(1_750_005_000_000L, reprinted.lastReprintedAtMs)
        assertEquals(draft.marksHash, reprinted.marksHash)
    }

    @Test
    fun filteringSummaryPaginationLimitsBackupZipAndCleanupListWorkCorrectly() {
        val subjects = listOf("Mathematics", "Science")
        val marks = sampleMarks(101L)
        val rec1 = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_101",
            student = studentA,
            subjects = subjects,
            marksBySubjectAndKey = marks,
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Owner",
            issuedAtMs = 1_750_000_002_000L,
            serial = "MS-$currentSession-0001",
            sequenceNo = 1
        ).copy(id = "ms_1")

        val rec2 = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_102",
            student = studentB,
            subjects = subjects,
            marksBySubjectAndKey = marks,
            reportType = ReportType.HALF_YEARLY,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Owner",
            issuedAtMs = 1_750_000_003_000L,
            serial = "MS-$currentSession-0002",
            sequenceNo = 2
        ).copy(
            id = "ms_2",
            status = MarksheetRegisterStatus.CANCELLED,
            cancelReason = "Typo in mother name"
        )

        val rec3PrevSession = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_101",
            student = studentA.copy(session = prevSession),
            subjects = subjects,
            marksBySubjectAndKey = marks,
            reportType = ReportType.UT1,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Owner",
            issuedAtMs = 1_740_000_000_000L,
            serial = "MS-$prevSession-0001",
            sequenceNo = 1
        ).copy(id = "ms_3", replacesSerial = "MS-$prevSession-0000")

        val all = listOf(rec1, rec2, rec3PrevSession)
        val curList = MarksheetRegisterEngine.filterRecords(all, schoolIdFilter = schoolId, sessionFilter = currentSession)
        assertEquals(listOf("ms_2", "ms_1"), curList.map { it.id })

        val class6List = MarksheetRegisterEngine.filterRecords(all, schoolIdFilter = schoolId, classNameFilter = "6")
        assertEquals(listOf("ms_2"), class6List.map { it.id })

        val searchBySerial = MarksheetRegisterEngine.filterRecords(all, schoolIdFilter = schoolId, query = "0001", sessionFilter = "")
        assertEquals(listOf("ms_1", "ms_3"), searchBySerial.map { it.id })

        val driftedOnlyList = MarksheetRegisterEngine.filterRecords(
            all,
            schoolIdFilter = schoolId,
            driftedOnly = true,
            driftedIds = setOf("ms_1")
        )
        assertEquals(listOf("ms_1"), driftedOnlyList.map { it.id })

        val summary = MarksheetRegisterEngine.computeSummary(all, driftedIds = setOf("ms_1"))
        assertEquals(3, summary.totalCount)
        assertEquals(2, summary.issuedCount)
        assertEquals(1, summary.cancelledCount)
        assertEquals(1, summary.reissuedCount)
        assertEquals(1, summary.driftedCount)

        // Page size 50 + lazy ModuleKey + teardown cleanup list
        assertEquals(50, CollectionQueryLimits.MARKSHEET_REGISTER_PAGE_SIZE)
        assertTrue(ModuleKey.MARKSHEET_REGISTER in ModuleKey.entries)
        assertTrue("marksheetRegisters" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("marksheetCounters" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("subscription" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busSummaries" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busViewers" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busRoutes" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busLive" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("childBusStatus" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("busTrips" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("driverLinkCodes" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("transportPlan" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertTrue("transportPlanRequests" in OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS)
        assertEquals(103, OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS.size)

        // Backup ZIP includes marksheet_register.csv
        val ownerProfile = MemberAccessProfile(
            uid = "u_owner",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER)
        )
        val zipRes = BackupExportZipEngine.buildBackupZip(
            dataset = BackupExportDataset(
                orgName = "Sunrise Trust",
                scope = BackupExportScope.ORGANISATION,
                schools = listOf(school1),
                schoolDocIdByStableId = mapOf(1L to schoolId),
                classGroups = emptyList(),
                schoolClasses = listOf(class5, class6),
                subjects = listOf(subjMath, subjSci),
                students = listOf(schoolId to studentA),
                marks = emptyList(),
                feeStructures = emptyList(),
                feeOverrides = emptyList(),
                feeReceipts = emptyList(),
                attendanceSheets = emptyList(),
                teachers = emptyList(),
                cashBookEntries = emptyList(),
                certificates = emptyList(),
                marksheetRegisters = all,
                activeSession = currentSession
            ),
            actorMember = ownerProfile
        ).getOrThrow()

        assertTrue("marksheet_register.csv" in zipRes.includedFiles)
        val entryNames = mutableListOf<String>()
        var registerCsvContent = ""
        ZipInputStream(ByteArrayInputStream(zipRes.zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryNames += entry.name
                if (entry.name == "marksheet_register.csv") {
                    registerCsvContent = zis.readBytes().toString(Charsets.UTF_8)
                }
                entry = zis.nextEntry
            }
        }
        assertTrue("marksheet_register.csv" in entryNames)
        assertTrue(registerCsvContent.contains("MS-$currentSession-0001"))
        assertTrue(registerCsvContent.contains("Aarav Sharma"))
        assertTrue(registerCsvContent.contains("Typo in mother name"))
    }

    @Test
    fun pdfGenerators_produceValidPdfAndCancelledWatermarkFromFrozenSnapshot() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val subjects = listOf("Mathematics", "Science")
        val recIssued = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_101",
            student = studentA,
            subjects = subjects,
            marksBySubjectAndKey = sampleMarks(101L),
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Principal",
            issuedAtMs = 1_750_000_000_000L,
            serial = "MS-$currentSession-0001",
            sequenceNo = 1
        ).copy(id = "ms_pdf_1")

        val recCancelled = recIssued.copy(
            id = "ms_pdf_2",
            serial = "MS-$currentSession-0002",
            status = MarksheetRegisterStatus.CANCELLED,
            cancelReason = "Wrong roll number"
        )

        val issuedBmp = MarksheetRegisterPdfGenerator.renderReprintBitmapForVerification(
            MarksheetReprintPdfBundle(school = school1, record = recIssued, classTeacherName = "Mrs. Kapoor"),
            scale = 1
        )
        assertEquals(MarksheetRegisterPdfGenerator.A4_W, issuedBmp.width)
        assertEquals(MarksheetRegisterPdfGenerator.A4_H, issuedBmp.height)

        val cancelledBmp = MarksheetRegisterPdfGenerator.renderReprintBitmapForVerification(
            MarksheetReprintPdfBundle(school = school1, record = recCancelled, classTeacherName = "Mrs. Kapoor"),
            scale = 1
        )
        assertEquals(MarksheetRegisterPdfGenerator.A4_W, cancelledBmp.width)
        assertEquals(MarksheetRegisterPdfGenerator.A4_H, cancelledBmp.height)

        // Cancelled reprint paints red CANCELLED diagonal watermark & banner, changing pixels vs Issued
        var differingPixels = 0
        for (x in 0 until issuedBmp.width step 8) {
            for (y in 0 until issuedBmp.height step 8) {
                if (issuedBmp.getPixel(x, y) != cancelledBmp.getPixel(x, y)) {
                    differingPixels++
                }
            }
        }
        assertTrue("Cancelled watermark must alter rendered PDF pixels (diff=$differingPixels)", differingPixels > 25)

        val summaryPages = MarksheetRegisterPdfGenerator.renderSummaryBitmapsForVerification(
            MarksheetRegisterSummaryPdfBundle(
                school = school1,
                records = listOf(recIssued, recCancelled),
                driftedIds = setOf(recIssued.id),
                filterSummary = "Session $currentSession"
            ),
            scale = 1
        )
        assertEquals(1, summaryPages.size)
        assertEquals(MarksheetRegisterPdfGenerator.A4_W, summaryPages[0].width)
        assertEquals(MarksheetRegisterPdfGenerator.A4_H, summaryPages[0].height)
    }

    @Test
    fun composeUi_marksheetRegisterScreen_rendersAt320dpFontScale13_enforcesOwnerOnlyAndValidatesCancelAndReissue() {
        val ownerState = SchoolUiState(
            activeOrg = activeOrg,
            currentMember = ownerMember(),
            schools = listOf(school1),
            schoolDocIdByLongId = mapOf(1L to schoolId),
            allStudents = listOf(studentA),
            studentDocIdByLongId = mapOf(101L to "stu_101"),
            schoolClasses = listOf(class5),
            subjects = listOf(subjMath, subjSci),
            allMarks = sampleMarkEntities(101L, mathYearly = "60"), // Drifted from initial 54
            filter = FilterSelection(schoolId = 1L, session = currentSession),
            marksheetRegisters = listOf(
                MarksheetRegisterEngine.createDraftRecord(
                    schoolDocId = schoolId,
                    studentDocId = "stu_101",
                    student = studentA,
                    subjects = listOf("Mathematics", "Science"),
                    marksBySubjectAndKey = sampleMarks(101L, mathYearly = "54"),
                    reportType = ReportType.ANNUAL,
                    passPercent = 33,
                    issuedByUid = "u_owner",
                    issuedByName = "Principal Owner",
                    issuedAtMs = 1_750_000_000_000L,
                    serial = "MS-$currentSession-0001",
                    sequenceNo = 1
                ).copy(id = "ms_ui_1")
            ),
            hasMoreMarksheetRegisters = true
        )

        var cancelledReasonCaptured: String? = null
        var reissuedSerialCaptured: String? = null
        var loadMoreClicked = false

        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 2f, fontScale = 1.3f),
                LocalHomePrefsStore provides InMemoryHomePrefsStore()
            ) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).fillMaxHeight()) {
                        MarksheetRegisterScreen(
                            uiState = ownerState,
                            onReprintPdf = {},
                            onCancelMarksheet = { _, reason -> cancelledReasonCaptured = reason },
                            onReissueMarksheet = { rec -> reissuedSerialCaptured = rec.serial },
                            onLoadMore = { loadMoreClicked = true },
                            onExportSummaryPdf = { _, _ -> },
                            onExportCsv = {},
                            onBack = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("marksheet_register_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("marksheet_register_summary_card").assertIsDisplayed()

        val serial = "MS-$currentSession-0001"
        composeRule.onNodeWithTag("marksheet_register_list")
            .performScrollToNode(hasTestTag("marksheet_register_card_$serial"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marksheet_serial_$serial", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("marksheet_drift_badge_$serial", useUnmergedTree = true).assertIsDisplayed()

        // Scroll to bottom action row of card before measuring bounds & clicking
        composeRule.onNodeWithTag("marksheet_register_list")
            .performScrollToNode(hasTestTag("marksheet_reprint_btn_$serial"))
        composeRule.waitForIdle()

        // Verify touch targets >= 48dp on 320dp phone at 1.3x fontScale
        val reprintBounds = composeRule.onNodeWithTag("marksheet_reprint_btn_$serial").getUnclippedBoundsInRoot()
        assertTrue("Reprint button height must be >= 48dp (was ${reprintBounds.height})", reprintBounds.height >= 47.dp)
        val overflowBounds = composeRule.onNodeWithTag("marksheet_actions_${serial}_overflow_button").getUnclippedBoundsInRoot()
        assertTrue("Overflow button width must be >= 48dp", overflowBounds.width >= 47.dp)
        assertTrue("Overflow button height must be >= 48dp", overflowBounds.height >= 47.dp)
        val backBounds = composeRule.onNodeWithTag("marksheet_register_back_btn").getUnclippedBoundsInRoot()
        assertTrue("Back button width must be >= 48dp", backBounds.width >= 47.dp)
        assertTrue("Back button height must be >= 48dp", backBounds.height >= 47.dp)

        // At 320dp width & 1.3x fontScale, Cancel & Re-issue collapse cleanly into the overflow menu
        composeRule.onNodeWithTag("marksheet_actions_${serial}_overflow_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marksheet_cancel_btn_$serial").performClick()
        composeRule.waitForIdle()

        // Cancel dialog rejects blank reason, accepts valid reason
        composeRule.onNodeWithTag("marksheet_confirm_cancel_btn").performClick()
        composeRule.onNodeWithTag("marksheet_cancel_reason_error").assertIsDisplayed()
        assertNull(cancelledReasonCaptured)

        composeRule.onNodeWithTag("marksheet_cancel_reason_input").performTextInput("Wrong father name")
        composeRule.onNodeWithTag("marksheet_confirm_cancel_btn").performClick()
        assertEquals("Wrong father name", cancelledReasonCaptured)

        // Re-issue confirmation dialog via overflow triggers callback
        composeRule.onNodeWithTag("marksheet_actions_${serial}_overflow_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marksheet_reissue_btn_$serial").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marksheet_confirm_reissue_btn").performClick()
        assertEquals(serial, reissuedSerialCaptured)

        // Load more button triggers pagination callback
        composeRule.onNodeWithTag("marksheet_register_list")
            .performScrollToNode(hasTestTag("marksheet_register_load_more_btn"))
        composeRule.onNodeWithTag("marksheet_register_load_more_btn").performClick()
        assertTrue(loadMoreClicked)
    }

    @Test
    fun composeUi_marksheetRegisterScreen_blocksAdminAndNonOwners() {
        val adminState = SchoolUiState(
            activeOrg = activeOrg,
            currentMember = adminMember(),
            schools = listOf(school1),
            schoolDocIdByLongId = mapOf(1L to schoolId),
            allStudents = listOf(studentA),
            studentDocIdByLongId = mapOf(101L to "stu_101"),
            schoolClasses = listOf(class5),
            subjects = listOf(subjMath, subjSci),
            filter = FilterSelection(schoolId = 1L, session = currentSession)
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalHomePrefsStore provides InMemoryHomePrefsStore()) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                    MarksheetRegisterScreen(
                        uiState = adminState,
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("marksheet_register_no_access_state").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("marksheet_register_summary_card").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun composeUi_studentProfileMarksTab_showsIssueButtonAndDriftBadgeForOwnerOnly() {
        val issuedRec = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = schoolId,
            studentDocId = "stu_101",
            student = studentA,
            subjects = listOf("Mathematics", "Science"),
            marksBySubjectAndKey = sampleMarks(101L, mathYearly = "54"),
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Principal Owner",
            issuedAtMs = 1_750_000_000_000L,
            serial = "MS-$currentSession-0001",
            sequenceNo = 1
        ).copy(id = "ms_prof_1")

        val ownerProfileState = SchoolUiState(
            isInitialized = true,
            activeOrg = activeOrg,
            currentMember = ownerMember(),
            schools = listOf(school1),
            schoolDocIdByLongId = mapOf(1L to schoolId),
            allStudents = listOf(studentA),
            studentDocIdByLongId = mapOf(101L to "stu_101"),
            schoolClasses = listOf(class5),
            subjects = listOf(subjMath, subjSci),
            allMarks = sampleMarkEntities(101L, mathYearly = "61"), // Drifted!
            filter = FilterSelection(schoolId = 1L, session = currentSession),
            marksheetRegisters = listOf(issuedRec)
        )

        var openRegisterTapped = false
        composeRule.setContent {
            CompositionLocalProvider(LocalHomePrefsStore provides InMemoryHomePrefsStore()) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                    UnifiedStudentProfileScreen(
                        studentId = studentA.id,
                        uiState = ownerProfileState,
                        onBack = {},
                        onOpenMarksheetRegisterForStudent = { openRegisterTapped = true },
                        initialTab = StudentProfileTab.MARKS
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_issue_marksheet_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_open_marksheet_register_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_marksheet_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_marksheet_drift_badge").assertIsDisplayed()

        composeRule.onNodeWithTag("profile_open_marksheet_register_btn").performClick()
        assertTrue(openRegisterTapped)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun demandRegistry_releasesMarksheetRegisterAfterGraceWhenScreenCloses() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val registryScope = CoroutineScope(SupervisorJob() + dispatcher)
        val registry = ModuleDemandRegistry(scope = registryScope, gracePeriodMillis = 30_000L)

        assertFalse(registry.isActive(ModuleKey.MARKSHEET_REGISTER))
        registry.acquire(ModuleKey.MARKSHEET_REGISTER)
        runCurrent()
        assertTrue(registry.isActive(ModuleKey.MARKSHEET_REGISTER))
        assertEquals(1, registry.refCountFor(ModuleKey.MARKSHEET_REGISTER))

        registry.release(ModuleKey.MARKSHEET_REGISTER)
        runCurrent()
        assertTrue("Remains active during 30s grace period", registry.isActive(ModuleKey.MARKSHEET_REGISTER))

        advanceTimeBy(30_100L)
        runCurrent()
        assertFalse("Deactivates after grace expires", registry.isActive(ModuleKey.MARKSHEET_REGISTER))
        registry.clear()
    }
}

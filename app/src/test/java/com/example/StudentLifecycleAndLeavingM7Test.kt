package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.data.cloud.PlannedBatchCommitter
import com.example.data.cloud.StudentLeavingRepository
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ChildSummaryDeactivator
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeCollectionEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.GatePassRecord
import com.example.domain.LeavingHookContext
import com.example.domain.LeavingSideEffects
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.ParentLinkAccessUpdater
import com.example.domain.PaymentMode
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolPlanEngine
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentLifecycle
import com.example.domain.TransportQrTokenRevoker
import com.example.ui.LeaveSchoolConfirmDialog
import com.example.ui.LeavingDuesWarningDialog
import com.example.ui.ReadmitStudentDialog
import com.example.ui.TcCancelChecklistDialog
import com.example.ui.designsystem.StudentNameWithStatus
import com.example.ui.theme.SchoolAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudentLifecycleAndLeavingM7Test {

    @get:Rule
    val composeRule = createComposeRule()

    // =========================================================================
    // In-memory transactional batch committer for atomicity & rollback tests
    // =========================================================================

    private class InMemoryTransactionalCommitter(
        private val failOnChunkIndex: Int? = null
    ) : PlannedBatchCommitter {
        val store = linkedMapOf<String, MutableMap<String, Any>>()
        val committedChunks = mutableListOf<List<StudentLeavingEngine.PlannedWriteOp>>()
        private var chunkAttempt = 0

        override suspend fun commitChunk(ops: List<StudentLeavingEngine.PlannedWriteOp>) {
            val idx = chunkAttempt++
            if (failOnChunkIndex != null && idx == failOnChunkIndex) {
                throw IllegalStateException("Simulated atomic Firestore batch failure on chunk $idx")
            }
            // Stage all ops first so partial writes never leak on exception
            val staged = linkedMapOf<String, MutableMap<String, Any>>()
            for (op in ops) {
                val key = "${op.collectionPath}/${op.docId}"
                val existing = staged[key] ?: store[key]?.toMutableMap() ?: linkedMapOf()
                if (op.isSetCreate) {
                    staged[key] = op.fields.toMutableMap()
                } else {
                    existing.putAll(op.fields)
                    staged[key] = existing
                }
            }
            store.putAll(staged)
            committedChunks += ops
        }

        fun doc(collectionPath: String, docId: String): Map<String, Any>? =
            store["$collectionPath/$docId"]
    }

    private fun sampleStudent(
        id: Long = 101L,
        status: String = StudentLifecycle.STATUS_ACTIVE,
        usesTransport: Boolean = true,
        transportAmount: Int = 500,
        leftDate: String = "",
        leftReason: String = "",
        leftTcNumber: String = "",
        leavingInProgress: Boolean = false
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2015-05-10",
        mobile = "9876543210",
        address = "Green Valley Lane, Model Town",
        className = "5th",
        section = "A",
        rollNo = 1,
        status = status,
        leftDate = leftDate,
        leftReason = leftReason,
        leftTcNumber = leftTcNumber,
        leavingInProgress = leavingInProgress,
        usesTransport = usesTransport,
        transportRouteId = if (usesTransport) "route_north" else "",
        transportRouteName = if (usesTransport) "North Route" else "",
        transportStopId = if (usesTransport) "stop_gate2" else "",
        transportStopName = if (usesTransport) "Park Gate" else "",
        transportMonthlyAmount = if (usesTransport) transportAmount else 0,
        transportStartMonth = if (usesTransport) "APR" else "",
        transportEndMonth = ""
    )

    private fun sampleFeeStructure(): FeeStructureConfig = FeeStructureConfig(
        schoolId = "sch_1",
        session = "2026-2027",
        monthOrder = StudentLeavingEngine.DEFAULT_MONTH_ORDER,
        tuitionByClassAndMonth = mapOf("5th" to mapOf("DEFAULT" to 600)),
        examFees = emptyList()
    )

    private fun sampleCert(
        id: String,
        type: CertificateType = CertificateType.TC,
        certNo: String = "TC/2026-27/001",
        studentId: String = "stu_101",
        studentName: String = "Aarav Sharma",
        issueDateIso: String = "2026-08-15",
        status: CertificateStatus = CertificateStatus.ISSUED,
        schoolId: String = "sch_1",
        session: String = "2026-2027"
    ) = SchoolCertificateRecord(
        id = id,
        schoolId = schoolId,
        session = session,
        certificateType = type,
        certificateNumber = certNo,
        deviceNodeCode = "A1",
        sequenceNo = 1,
        issueDateIso = issueDateIso,
        studentId = studentId,
        studentName = studentName,
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2015-05-10",
        className = "5th",
        section = "A",
        rollNo = 1,
        status = status,
        issuedByUid = "owner_uid",
        issuedByName = "Principal Owner",
        issuedAtMs = 1_755_216_000_000L
    )

    private fun samplePickup(
        id: String,
        personName: String,
        relation: String = "Father",
        active: Boolean = true,
        studentId: String = "stu_101"
    ) = AuthorizedPickupPerson(
        id = id,
        schoolId = "sch_1",
        studentId = studentId,
        studentAdmNo = "ADM-101",
        studentName = "Aarav Sharma",
        className = "5th",
        section = "A",
        personName = personName,
        relation = relation,
        mobile = "9876543210",
        active = active
    )

    private fun sampleGatePass(
        id: String,
        dateIso: String,
        status: String = GatePassRecord.STATUS_ACTIVE,
        studentId: String = "stu_101"
    ) = GatePassRecord(
        id = id,
        passNumber = "GP-001",
        schoolId = "sch_1",
        session = "2026-2027",
        dateIso = dateIso,
        leaveTime = "12:30 PM",
        studentId = studentId,
        studentAdmNo = "ADM-101",
        studentName = "Aarav Sharma",
        className = "5th",
        section = "A",
        rollNo = 1,
        reason = "Family visit",
        pickupPersonName = "Rajesh Sharma",
        pickupRelation = "Father",
        pickupMobile = "9876543210",
        approvedByUid = "owner_uid",
        approvedByName = "Principal Owner",
        status = status,
        createdByUid = "owner_uid",
        createdByName = "Principal Owner"
    )

    // =========================================================================
    // PART 1: ONE CENTRAL "IS ACTIVE" CHECK + ARCHITECTURE GUARD
    // =========================================================================

    @Test
    fun activeCheck_singleSourceOfTruthMatrix_matchesPlanEngine() {
        val activeStudent = sampleStudent(id = 1L, status = StudentLifecycle.STATUS_ACTIVE)
        val leftStudent = sampleStudent(id = 2L, status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-08-15")
        val archivedStudent = sampleStudent(id = 3L, status = StudentLifecycle.STATUS_ARCHIVED)
        val activeWithTcField = sampleStudent(id = 4L, status = StudentLifecycle.STATUS_ACTIVE, leftTcNumber = "TC/2026-27/001")

        val issuedTc = sampleCert(
            id = "cert_tc_1",
            type = CertificateType.TC,
            certNo = "TC/2026-27/001",
            studentId = "stu_1",
            studentName = activeStudent.name,
            issueDateIso = "2026-08-15",
            status = CertificateStatus.ISSUED
        )
        val cancelledTc = issuedTc.copy(id = "cert_tc_2", status = CertificateStatus.CANCELLED)
        val issuedBonafide = sampleCert(
            id = "cert_bon_1",
            type = CertificateType.BONAFIDE,
            certNo = "BON/2026-27/001",
            studentId = "stu_1",
            studentName = activeStudent.name,
            issueDateIso = "2026-07-01",
            status = CertificateStatus.ISSUED
        )

        // Plain active student -> ACTIVE
        assertTrue(StudentLifecycle.isActive(activeStudent, studentDocId = "stu_1", certificates = emptyList(), schoolDocId = "sch_1"))
        // Bonafide NEVER removes student
        assertTrue(StudentLifecycle.isActive(activeStudent, studentDocId = "stu_1", certificates = listOf(issuedBonafide), schoolDocId = "sch_1"))
        // Cancelled TC does NOT deactivate student
        assertTrue(StudentLifecycle.isActive(activeStudent, studentDocId = "stu_1", certificates = listOf(cancelledTc), schoolDocId = "sch_1"))
        // Non-cancelled TC deactivates student even if status field hasn't synced yet
        assertFalse(StudentLifecycle.isActive(activeStudent, studentDocId = "stu_1", certificates = listOf(issuedTc), schoolDocId = "sch_1"))
        assertTrue(StudentLifecycle.hasTcIssued(activeStudent, studentDocId = "stu_1", certificates = listOf(issuedTc), schoolDocId = "sch_1"))
        // leftTcNumber on student doc deactivates student
        assertFalse(StudentLifecycle.isActive(activeWithTcField))
        // LEFT and ARCHIVED are not active
        assertFalse(StudentLifecycle.isActive(leftStudent))
        assertFalse(StudentLifecycle.isActive(archivedStudent))
        // Session mismatch -> false
        assertFalse(StudentLifecycle.isActiveInSession(activeStudent, "2025-2026"))
        assertTrue(StudentLifecycle.isActiveInSession(activeStudent, "2026-2027"))

        // Plan engine delegates cleanly to StudentLifecycle
        assertEquals(
            StudentLifecycle.isActiveInSession(activeStudent, "2026-2027", studentDocId = "stu_1", certificates = listOf(issuedTc), schoolDocId = "sch_1"),
            SchoolPlanEngine.isStudentActiveInSession(activeStudent, "2026-2027", studentDocId = "stu_1", tcIssuedStudentIds = setOf("stu_1"))
        )
        assertEquals(
            1,
            StudentLifecycle.countActiveInSession(
                students = listOf(activeStudent, leftStudent, archivedStudent, activeWithTcField),
                currentSession = "2026-2027",
                studentDocIdByLongId = mapOf(1L to "stu_1"),
                certificates = listOf(cancelledTc, issuedBonafide),
                schoolDocIdByLongId = mapOf(1L to "sch_1")
            )
        )
    }

    @Test
    fun architectureGuard_zeroLegacyHandWrittenActiveChecksRemainInMainSources() {
        var dir: File? = File(".").canonicalFile
        while (dir != null && !(File(dir, "settings.gradle.kts").exists() && File(dir, "app/build.gradle.kts").exists())) {
            dir = dir.parentFile
        }
        val root = requireNotNull(dir) { "Unable to resolve repository root" }
        val mainJavaDir = File(root, "app/src/main/java")
        assertTrue(mainJavaDir.exists())

        val forbiddenPatterns = listOf(
            Regex("""(?<!StudentLifecycle)\.isActiveStatus\b"""),
            Regex("""(?<!StudentLifecycle)\.isLeft\b"""),
            Regex("""(?<!StudentLifecycle)\.isArchived\b"""),
            Regex("""\.studentStatus\s*(==|!=)"""),
            Regex("""\bStudentStatus\.(ACTIVE|LEFT|ARCHIVED)\b""")
        )
        val allowlistedRelativePaths = setOf(
            "app/src/main/java/com/example/domain/StudentLifecycle.kt",
            "app/src/main/java/com/example/data/Entities.kt",
            "app/src/main/java/com/example/domain/FeeModels.kt"
        )

        val violations = mutableListOf<String>()
        mainJavaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val rel = file.relativeTo(root).invariantSeparatorsPath
                if (rel in allowlistedRelativePaths) return@forEach
                file.readLines().forEachIndexed { idx, line ->
                    val trimmed = line.trim()
                    if (trimmed.startsWith("//") || trimmed.startsWith("*")) return@forEachIndexed
                    forbiddenPatterns.forEach { rx ->
                        if (rx.containsMatchIn(line)) {
                            violations += "$rel:${idx + 1}: $trimmed"
                        }
                    }
                }
            }

        assertTrue(
            "Found legacy hand-written student active/left/archived checks outside StudentLifecycle:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    // =========================================================================
    // PART 2: ATOMIC LEAVE SCHOOL (WITH TC & WITHOUT TC, FAILURE, IDEMPOTENCY, CHUNKING)
    // =========================================================================

    @Test
    fun atomicLeave_withTc_commitsStudentTcTransportPickupsGatePassesAuditInOneBatch() = runBlocking {
        val student = sampleStudent(usesTransport = true, transportAmount = 500)
        val pickups = listOf(
            samplePickup(id = "pk_1", personName = "Rajesh Sharma", relation = "Father", active = true),
            samplePickup(id = "pk_2", personName = "Sunita Sharma", relation = "Mother", active = true),
            samplePickup(id = "pk_closed", personName = "Old Driver", relation = "Driver", active = false)
        )
        val gatePasses = listOf(
            sampleGatePass(id = "gp_past", dateIso = "2026-08-01", status = GatePassRecord.STATUS_ACTIVE),
            sampleGatePass(id = "gp_today", dateIso = "2026-08-15", status = GatePassRecord.STATUS_ACTIVE),
            sampleGatePass(id = "gp_future", dateIso = "2026-08-22", status = GatePassRecord.STATUS_ACTIVE),
            sampleGatePass(id = "gp_already_cancelled", dateIso = "2026-08-25", status = GatePassRecord.STATUS_CANCELLED)
        )

        val clearedDues = StudentLeavingEngine.StudentLeavingDuesSummary(
            totalRemainingDueRs = 0,
            itemisedLines = emptyList(),
            isCleared = true,
            computedTcDuesWording = StudentLeavingEngine.DUES_CLEARED_WORDING
        )

        val planResult = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Family relocated to another city",
                issueTc = true,
                duesSummary = clearedDues,
                studentPickups = pickups,
                studentGatePasses = gatePasses,
                actorUid = "owner_uid",
                actorName = "Principal Owner",
                isOwner = true,
                nowMs = 1_755_216_000_000L
            )
        )
        assertTrue(planResult is StudentLeavingEngine.LeaveSchoolPlanResult.Ready)
        val plan = (planResult as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan
        assertTrue("Expected a single atomic WriteBatch", plan.isSingleAtomicBatch)
        assertNotNull(plan.tcRecord)
        assertEquals(StudentLeavingEngine.DUES_CLEARED_WORDING, plan.tcRecord!!.feeDuesStatus)
        assertEquals(listOf("pk_1", "pk_2"), plan.closedPickupIds)
        assertEquals(listOf("gp_today", "gp_future"), plan.cancelledGatePassIds)

        val committer = InMemoryTransactionalCommitter()
        val repo = StudentLeavingRepository(committer = committer, sideEffects = LeavingSideEffects.DEFAULT)
        val exec = repo.executeLeaveSchoolPlan(plan)
        assertTrue(exec.isSuccess)
        assertEquals(1, committer.committedChunks.size)

        // Verify student doc written cleanly
        val stuDoc = committer.doc("organisations/org_1/schools/sch_1/students", "stu_101")!!
        assertEquals(StudentLifecycle.STATUS_LEFT, stuDoc["status"])
        assertEquals("2026-08-15", stuDoc["leftDate"])
        assertEquals(plan.tcRecord.certificateNumber, stuDoc["leftTcNumber"])
        assertEquals(false, stuDoc["leavingInProgress"])
        assertEquals(false, stuDoc["usesTransport"])
        assertEquals("", stuDoc["transportRouteId"])
        assertEquals("AUG", stuDoc["transportEndMonth"])
        assertTrue((stuDoc["transportHistorySnapshot"] as String).contains("North Route"))

        // Verify pickups soft-closed (never deleted)
        val pk1 = committer.doc("organisations/org_1/studentAuthorizedPickups", "pk_1")!!
        assertEquals(false, pk1["active"])
        assertEquals("2026-08-15", pk1["closedDateIso"])
        assertEquals("Student left", pk1["closedReason"])
        assertNull(committer.doc("organisations/org_1/studentAuthorizedPickups", "pk_closed"))

        // Verify gate passes: today & future cancelled, past untouched
        assertNull(committer.doc("organisations/org_1/gatePasses", "gp_past"))
        assertEquals(GatePassRecord.STATUS_CANCELLED, committer.doc("organisations/org_1/gatePasses", "gp_today")!!["status"])
        assertEquals(GatePassRecord.STATUS_CANCELLED, committer.doc("organisations/org_1/gatePasses", "gp_future")!!["status"])

        // Verify auditLog created
        val auditDoc = committer.doc("organisations/org_1/auditLog", plan.auditDocId)!!
        assertEquals(StudentLeavingEngine.AUDIT_ACTION_STUDENT_LEFT, auditDoc["action"])

        // Verify FeeCollectionEngine preserves past unpaid transport dues (APR..AUG = 5 months * ₹500 = ₹2,500)
        // and charges ₹0 transport for SEP..MAR!
        val feeAccount = FeeCollectionEngine.computeStudentFeeAccount(
            structure = sampleFeeStructure(),
            student = plan.updatedStudent,
            studentDocId = "stu_101",
            override = null,
            receiptsForStudent = emptyList()
        )
        val transportMonths = feeAccount.monthRows
            .mapNotNull { it.transportCell }
            .filter { it.scheduledAmount > 0 }
            .map { it.monthCode }
        assertEquals(listOf("APR", "MAY", "JUN", "JUL", "AUG"), transportMonths)
        assertEquals(2500, feeAccount.monthRows.mapNotNull { it.transportCell }.sumOf { it.remainingDue })
    }

    @Test
    fun atomicLeave_withoutTc_requiresReasonAndCreatesNoCertificate() = runBlocking {
        val student = sampleStudent(usesTransport = true)

        val rejected = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-09-10",
                leftReason = "no",
                issueTc = false,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        )
        assertTrue(rejected is StudentLeavingEngine.LeaveSchoolPlanResult.Rejected)

        val ready = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-09-10",
                leftReason = "Shifted out of district without TC",
                issueTc = false,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        )
        assertTrue(ready is StudentLeavingEngine.LeaveSchoolPlanResult.Ready)
        val plan = (ready as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan
        assertNull(plan.tcRecord)
        assertEquals(StudentLifecycle.STATUS_LEFT, plan.updatedStudent.status)
        assertFalse(plan.updatedStudent.usesTransport)
        assertEquals("SEP", plan.updatedStudent.transportEndMonth)
    }

    @Test
    fun atomicLeave_committerFailure_writesNothingAndDoesNotFireHooks() = runBlocking {
        val student = sampleStudent()
        val plan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Parent transfer",
                issueTc = true,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        var hookCalled = false
        val hooks = LeavingSideEffects(
            hooks = listOf(
                object : TransportQrTokenRevoker {
                    override suspend fun revokeTransportQrTokens(context: LeavingHookContext): Result<Unit> {
                        hookCalled = true
                        return Result.success(Unit)
                    }
                }
            )
        )
        val failingCommitter = InMemoryTransactionalCommitter(failOnChunkIndex = 0)
        val repo = StudentLeavingRepository(committer = failingCommitter, sideEffects = hooks)

        val result = repo.executeLeaveSchoolPlan(plan)
        assertTrue(result.isFailure)
        assertTrue("Atomic failure must write nothing", failingCommitter.store.isEmpty())
        assertFalse("Hooks must never run if commit fails", hookCalled)
    }

    @Test
    fun atomicLeave_idempotentDoubleRun_neverIssuesDuplicateTc() {
        val leftStudent = sampleStudent(
            status = StudentLifecycle.STATUS_LEFT,
            usesTransport = false,
            leftDate = "2026-08-15",
            leftReason = "Moved",
            leftTcNumber = "TC/2026-27/001"
        )
        val existingTc = sampleCert(
            id = "cert_1",
            type = CertificateType.TC,
            certNo = "TC/2026-27/001",
            studentId = "stu_101",
            studentName = leftStudent.name,
            issueDateIso = "2026-08-15",
            status = CertificateStatus.ISSUED
        )

        val secondAttempt = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = leftStudent,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Moved",
                issueTc = true,
                existingCertificates = listOf(existingTc),
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        )
        assertTrue(secondAttempt is StudentLeavingEngine.LeaveSchoolPlanResult.AlreadyCompleted)
        assertEquals(
            "TC/2026-27/001",
            (secondAttempt as StudentLeavingEngine.LeaveSchoolPlanResult.AlreadyCompleted).existingTcNumber
        )
    }

    @Test
    fun atomicLeave_chunkingAboveLimit_usesResumeMarkerAndCompletesDeterministically() = runBlocking {
        val student = sampleStudent()
        val manyPickups = (1..8).map { i ->
            samplePickup(id = "pk_$i", personName = "Guardian $i", relation = "Relative", active = true)
        }
        val manyPasses = (1..4).map { i ->
            sampleGatePass(id = "gp_$i", dateIso = "2026-08-20", status = GatePassRecord.STATUS_ACTIVE)
        }

        val plan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                studentPickups = manyPickups,
                studentGatePasses = manyPasses,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true,
                maxWritesPerBatch = 5
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        assertTrue("Must split into multiple chunks when > maxWritesPerBatch", plan.chunks.size >= 3)
        assertTrue("Every chunk must respect maxWritesPerBatch", plan.chunks.all { it.size <= 5 })
        // First chunk marks leavingInProgress = true; final chunk clears leavingInProgress = false
        val firstStuOp = plan.chunks.first().first { it.kind == StudentLeavingEngine.BatchOpKind.UPDATE_STUDENT }
        assertEquals(true, firstStuOp.fields["leavingInProgress"])
        val lastStuOp = plan.chunks.last().first { it.kind == StudentLeavingEngine.BatchOpKind.UPDATE_STUDENT }
        assertEquals(false, lastStuOp.fields["leavingInProgress"])

        val committer = InMemoryTransactionalCommitter()
        val repo = StudentLeavingRepository(committer = committer)
        val exec = repo.executeLeaveSchoolPlan(plan)
        assertTrue(exec.isSuccess)
        assertEquals(false, committer.doc("organisations/org_1/schools/sch_1/students", "stu_101")!!["leavingInProgress"])

        // Resuming an interrupted leave (leavingInProgress = true with TC already created) must NOT issue a 2nd TC
        val interruptedStudent = plan.updatedStudent.copy(leavingInProgress = true)
        val resumeResult = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = interruptedStudent,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                existingCertificates = listOfNotNull(plan.tcRecord),
                studentPickups = manyPickups.takeLast(2),
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        )
        assertTrue(resumeResult is StudentLeavingEngine.LeaveSchoolPlanResult.Ready)
        val resumePlan = (resumeResult as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan
        assertTrue(resumePlan.isResumedRun)
        assertNull("Resume must not create a duplicate TC", resumePlan.tcRecord)
    }

    @Test
    fun ownerOnlyGuards_andSensitiveIdScrubbing() {
        val student = sampleStudent()
        val nonOwnerLeave = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                actorUid = "teacher_uid",
                actorName = "Staff Member",
                isOwner = false
            )
        )
        assertTrue(nonOwnerLeave is StudentLeavingEngine.LeaveSchoolPlanResult.Rejected)

        val tcCert = sampleCert(
            id = "tc_1",
            type = CertificateType.TC,
            certNo = "TC/2026-27/001",
            studentId = "stu_101",
            studentName = student.name,
            status = CertificateStatus.ISSUED
        )
        val nonOwnerCancel = StudentLeavingEngine.planCancelTc(
            orgId = "org_1",
            cert = tcCert,
            student = student,
            studentDocId = "stu_101",
            closedPickupsForStudent = emptyList(),
            cancelReason = "Mistake",
            actorUid = "teacher_uid",
            actorName = "Staff Member",
            isOwner = false
        )
        assertTrue(nonOwnerCancel is StudentLeavingEngine.TcCancelPlanResult.Rejected)

        val nonOwnerReadmit = StudentLeavingEngine.planReadmitLeftStudent(
            orgId = "org_1",
            schoolDocId = "sch_1",
            studentDocId = "stu_101",
            student = student.copy(status = StudentLifecycle.STATUS_LEFT),
            targetSession = "2026-2027",
            targetClassName = "5th",
            targetSection = "A",
            targetClassDocId = "cls_5",
            reason = "Returned",
            actorUid = "teacher_uid",
            actorName = "Staff",
            isOwner = false,
            effectivePlanStatus = null,
            currentActiveChildrenInSession = 10
        )
        assertTrue(nonOwnerReadmit is StudentLeavingEngine.ReadmitPlanResult.Rejected)

        // Sensitive ID scrubbing: Aadhaar & PAN never appear on TC or audit log
        val scrubbedPlan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation ID 1234 5678 9012 PAN ABCDE1234F",
                issueTc = true,
                remarks = "Note 998877665544",
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        assertFalse(scrubbedPlan.updatedStudent.leftReason.contains("1234 5678 9012"))
        assertFalse(scrubbedPlan.updatedStudent.leftReason.contains("ABCDE1234F"))
        assertFalse(scrubbedPlan.tcRecord!!.reasonForLeaving.contains("1234 5678 9012"))
        assertFalse(scrubbedPlan.tcRecord.remarks.contains("998877665544"))
    }

    // =========================================================================
    // PART 3: DUES WARNING & COMPUTED TC WORDING
    // =========================================================================

    @Test
    fun duesWarning_computedFromSingleFeeEngine_neverSilentlyCleared() {
        val student = sampleStudent(usesTransport = false)
        val structure = sampleFeeStructure() // 12 months * ₹600 = ₹7,200

        val unpaidSummary = StudentLeavingEngine.computeDuesSummaryForLeaving(
            structure = structure,
            student = student,
            studentDocId = "stu_101",
            override = null,
            receiptsForStudent = emptyList()
        )
        assertFalse(unpaidSummary.isCleared)
        assertEquals(7200, unpaidSummary.totalRemainingDueRs)
        assertEquals("Dues pending: ₹7200", unpaidSummary.computedTcDuesWording)
        assertTrue(unpaidSummary.itemisedLines.isNotEmpty())

        // Attempting to force "All school dues cleared" while due > 0 is blocked!
        val resolved = StudentLeavingEngine.resolveTcDuesWording(
            duesSummary = unpaidSummary,
            ownerSelectedWording = StudentLeavingEngine.DUES_CLEARED_WORDING
        )
        assertEquals("Dues pending: ₹7200", resolved)

        // Issuing TC with unpaid dues without a reason is rejected
        val rejected = StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                duesSummary = unpaidSummary,
                proceedWithDuesReason = "",
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        )
        assertTrue(rejected is StudentLeavingEngine.LeaveSchoolPlanResult.Rejected)

        // Proceeding with Owner reason succeeds, writes computed wording + tcProceedWithDues audit entry
        val overridePlan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = student,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                duesSummary = unpaidSummary,
                proceedWithDuesReason = "Parent signed undertaking to clear dues next month",
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        assertEquals("Dues pending: ₹7200", overridePlan.tcRecord!!.feeDuesStatus)
        val allOps = overridePlan.chunks.flatten()
        assertTrue(
            "Expected tcProceedWithDues audit log entry",
            allOps.any {
                it.kind == StudentLeavingEngine.BatchOpKind.CREATE_AUDIT_LOG &&
                    it.fields["action"] == StudentLeavingEngine.AUDIT_ACTION_TC_PROCEED_WITH_DUES
            }
        )

        // When fully paid, wording is "All school dues cleared"
        val fullPaymentLines = StudentLeavingEngine.DEFAULT_MONTH_ORDER.map { m ->
            FeeReceiptLineItem(
                lineId = "${FeeHeadType.TUITION.key}_$m",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = m,
                headKey = FeeHeadType.TUITION.key,
                title = "Tuition $m",
                unitPrice = 600,
                lineGrossAmount = 600,
                paidAllocated = 600
            )
        }
        val receipt = FeeReceiptRecord(
            id = "rcp_1",
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "REC-001",
            deviceNodeCode = "A1",
            sequenceNo = 1,
            receiptDateIso = "2026-08-14",
            studentId = "stu_101",
            studentName = student.name,
            studentAdmNo = student.admNo,
            fatherName = student.fatherName,
            className = student.className,
            section = student.section,
            rollNo = student.rollNo,
            lineItems = fullPaymentLines,
            totalBeforeConcession = 7200,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 7200,
            amountPaid = 7200,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            receivedByUid = "owner_uid",
            receivedByName = "Principal Owner",
            issuedAtMs = 1_755_129_600_000L
        )
        val clearedSummary = StudentLeavingEngine.computeDuesSummaryForLeaving(
            structure = structure,
            student = student,
            studentDocId = "stu_101",
            override = null,
            receiptsForStudent = listOf(receipt)
        )
        assertTrue(clearedSummary.isCleared)
        assertEquals(0, clearedSummary.totalRemainingDueRs)
        assertEquals(StudentLeavingEngine.DUES_CLEARED_WORDING, clearedSummary.computedTcDuesWording)
    }

    // =========================================================================
    // PART 4: BONAFIDE WARNINGS (BONAFIDE NEVER REMOVES STUDENT)
    // =========================================================================

    @Test
    fun bonafideWarnings_detectDuplicateInSessionAndAfterTcOrLeft() {
        val activeStudent = sampleStudent()
        val existingBonafide = sampleCert(
            id = "bon_1",
            type = CertificateType.BONAFIDE,
            certNo = "BON/2026-27/003",
            studentId = "stu_101",
            studentName = activeStudent.name,
            issueDateIso = "2026-07-10",
            status = CertificateStatus.ISSUED
        )

        val dupWarning = StudentLeavingEngine.evaluateBonafideWarnings(
            student = activeStudent,
            session = "2026-2027",
            studentDocId = "stu_101",
            schoolDocId = "sch_1",
            certificates = listOf(existingBonafide)
        )
        assertTrue(dupWarning.hasDuplicateInSession)
        assertFalse(dupWarning.isAfterTcOrLeft)
        assertEquals("BON/2026-27/003", dupWarning.existingBonafideNumber)
        // Student remains ACTIVE
        assertTrue(StudentLifecycle.isActive(activeStudent, studentDocId = "stu_101", certificates = listOf(existingBonafide), schoolDocId = "sch_1"))

        val leftStudent = activeStudent.copy(status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-08-15", leftTcNumber = "TC/2026-27/001")
        val afterTcWarning = StudentLeavingEngine.evaluateBonafideWarnings(
            student = leftStudent,
            session = "2026-2027",
            studentDocId = "stu_101",
            schoolDocId = "sch_1",
            certificates = emptyList()
        )
        assertTrue(afterTcWarning.isAfterTcOrLeft)
        assertTrue(afterTcWarning.hasAnyWarning)
    }

    // =========================================================================
    // PART 5: TC CANCEL & RE-ADMISSION (WITH N7 PLAN LIMIT CHECK)
    // =========================================================================

    @Test
    fun tcCancel_marksCancelledRestoresStudentWithoutRestoringTransportOrPickups() = runBlocking {
        val initialStudent = sampleStudent(usesTransport = true)
        val pickups = listOf(
            samplePickup(id = "pk_1", personName = "Father", relation = "Father", active = true),
            samplePickup(id = "pk_2", personName = "Mother", relation = "Mother", active = true)
        )
        val leavePlan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = initialStudent,
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                studentPickups = pickups,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        val closedPickups = pickups.map { it.copy(active = false, closedDateIso = "2026-08-15", closedReason = "Student left") }
        val cancelPlan = (StudentLeavingEngine.planCancelTc(
            orgId = "org_1",
            cert = leavePlan.tcRecord!!,
            student = leavePlan.updatedStudent,
            studentDocId = "stu_101",
            closedPickupsForStudent = closedPickups,
            cancelReason = "Transfer postponed by family",
            actorUid = "owner_uid",
            actorName = "Owner",
            isOwner = true,
            todayIso = "2026-08-18"
        ) as StudentLeavingEngine.TcCancelPlanResult.Ready).plan

        val committer = InMemoryTransactionalCommitter()
        val repo = StudentLeavingRepository(committer = committer)
        val res = repo.executeCancelTcPlan(cancelPlan)
        assertTrue(res.isSuccess)

        // TC is marked CANCELLED, serial preserved, NEVER deleted
        assertEquals(CertificateStatus.CANCELLED, cancelPlan.cancelledCert.status)
        assertEquals(leavePlan.tcRecord.certificateNumber, cancelPlan.cancelledCert.certificateNumber)
        // Student restored to ACTIVE, transport stays OFF, history keeps BOTH events
        val restored = cancelPlan.restoredStudent!!
        assertEquals(StudentLifecycle.STATUS_ACTIVE, restored.status)
        assertEquals("", restored.leftDate)
        assertEquals("", restored.leftTcNumber)
        assertFalse("Transport must NOT be silently restored", restored.usesTransport)
        val history = StudentLifecycle.parseLeavingHistory(restored.leavingHistoryJson)
        assertEquals(2, history.size)
        assertEquals(StudentLifecycle.EVENT_TC_CANCELLED, history.last().eventType)
        // Checklist flags both transport and closed pickups
        assertTrue(cancelPlan.checklist.hadTransport)
        assertTrue(cancelPlan.checklist.previousRouteLabel.contains("North Route"))
        assertEquals(2, cancelPlan.checklist.closedPickupCount)
    }

    @Test
    fun readmission_enforcesN7PlanChildLimitBeforeReactivating() = runBlocking {
        val leftStudent = sampleStudent(
            status = StudentLifecycle.STATUS_LEFT,
            usesTransport = false,
            leftDate = "2026-08-15",
            leftReason = "Relocation"
        )
        val starterPlanAtCap = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.FREE,
            activeChildCount = 200,
            currentLimit = 200
        )

        // At limit (200/200) -> BLOCKED
        val blocked = StudentLeavingEngine.planReadmitLeftStudent(
            orgId = "org_1",
            schoolDocId = "sch_1",
            studentDocId = "stu_101",
            student = leftStudent,
            targetSession = "2026-2027",
            targetClassName = "6th",
            targetSection = "B",
            targetClassDocId = "cls_6",
            reason = "Returned to school",
            actorUid = "owner_uid",
            actorName = "Owner",
            isOwner = true,
            effectivePlanStatus = starterPlanAtCap,
            currentActiveChildrenInSession = 200
        )
        assertTrue(blocked is StudentLeavingEngine.ReadmitPlanResult.PlanLimitBlocked)

        // Under limit (50/200) -> READY & commits cleanly
        val ready = StudentLeavingEngine.planReadmitLeftStudent(
            orgId = "org_1",
            schoolDocId = "sch_1",
            studentDocId = "stu_101",
            student = leftStudent,
            targetSession = "2026-2027",
            targetClassName = "6th",
            targetSection = "B",
            targetClassDocId = "cls_6",
            reason = "Returned to school",
            actorUid = "owner_uid",
            actorName = "Owner",
            isOwner = true,
            effectivePlanStatus = starterPlanAtCap.copy(activeChildCount = 50),
            currentActiveChildrenInSession = 50
        )
        assertTrue(ready is StudentLeavingEngine.ReadmitPlanResult.Ready)
        val plan = (ready as StudentLeavingEngine.ReadmitPlanResult.Ready).plan
        assertEquals(StudentLifecycle.STATUS_ACTIVE, plan.restoredStudent.status)
        assertEquals("6th", plan.restoredStudent.className)
        assertEquals("B", plan.restoredStudent.section)

        val committer = InMemoryTransactionalCommitter()
        val repo = StudentLeavingRepository(committer = committer)
        assertTrue(repo.executeReadmitPlan(plan).isSuccess)
        val stuDoc = committer.doc("organisations/org_1/schools/sch_1/students", "stu_101")!!
        assertEquals(StudentLifecycle.STATUS_ACTIVE, stuDoc["status"])
        assertEquals("6th", stuDoc["className"])
    }

    // =========================================================================
    // PART 6: HOOKS FOR LATER CHAPTERS (ORDER + ISOLATED FAILURE)
    // =========================================================================

    @Test
    fun hooks_runInExactOrderOnceAndFailureNeverRollsBackCommittedLeave() = runBlocking {
        val callOrder = mutableListOf<String>()
        val sideEffects = LeavingSideEffects(
            hooks = listOf(
                object : TransportQrTokenRevoker {
                    override suspend fun revokeTransportQrTokens(context: LeavingHookContext): Result<Unit> {
                        callOrder += "1:qr:${context.studentDocId}"
                        return Result.success(Unit)
                    }
                },
                object : ParentLinkAccessUpdater {
                    override suspend fun updateParentLinkAccess(
                        context: LeavingHookContext,
                        targetAccessState: String,
                        readOnlyUntilMs: Long
                    ): Result<Unit> {
                        callOrder += "2:parent:${context.studentDocId}"
                        throw RuntimeException("Simulated parent link backend timeout")
                    }
                },
                object : ChildSummaryDeactivator {
                    override suspend fun deactivateChildSummary(
                        context: LeavingHookContext,
                        readOnlyUntilMs: Long
                    ): Result<Unit> {
                        callOrder += "3:summary:${context.studentDocId}"
                        return Result.success(Unit)
                    }
                }
            )
        )

        val plan = (StudentLeavingEngine.planLeaveSchool(
            StudentLeavingEngine.LeaveSchoolRequest(
                orgId = "org_1",
                schoolDocId = "sch_1",
                studentDocId = "stu_101",
                student = sampleStudent(),
                session = "2026-2027",
                leftDateIso = "2026-08-15",
                leftReason = "Relocation",
                issueTc = true,
                actorUid = "owner_uid",
                actorName = "Owner",
                isOwner = true
            )
        ) as StudentLeavingEngine.LeaveSchoolPlanResult.Ready).plan

        val committer = InMemoryTransactionalCommitter()
        val repo = StudentLeavingRepository(committer = committer, sideEffects = sideEffects)
        val result = repo.executeLeaveSchoolPlan(plan)

        assertTrue("Leave must remain succeeded even when a hook fails", result.isSuccess)
        val exec = result.getOrThrow()
        assertEquals(
            listOf("1:qr:stu_101", "2:parent:stu_101", "3:summary:stu_101"),
            callOrder
        )
        assertEquals(3, exec.hookResults.size)
        assertEquals(1, exec.failedHooks.size)
        assertEquals("ParentLinkAccessUpdater", exec.failedHooks.first().hookName)
        // Committed student doc was NOT rolled back
        assertEquals(
            StudentLifecycle.STATUS_LEFT,
            committer.doc("organisations/org_1/schools/sch_1/students", "stu_101")!!["status"]
        )
    }

    // =========================================================================
    // UI TESTS AT 320dp / fontScale 1.3f (NO CLIPPING, BILINGUAL, ACCESSIBLE)
    // =========================================================================

    @Test
    fun composeUi_320dpFont13_statusChipsRenderTcLeftArchivedAndBonafide() {
        val leftWithTc = sampleStudent(
            id = 1L,
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-12-06",
            leftTcNumber = "TC/2026-27/001"
        )
        val leftNoTc = sampleStudent(
            id = 2L,
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = "2026-11-20"
        )
        val archived = sampleStudent(id = 3L, status = StudentLifecycle.STATUS_ARCHIVED)
        val bonafideStudent = sampleStudent(id = 4L, status = StudentLifecycle.STATUS_ACTIVE)
        val bonafideCert = sampleCert(
            id = "bon_1",
            type = CertificateType.BONAFIDE,
            certNo = "BON/2026-27/001",
            studentId = "stu_4",
            studentName = bonafideStudent.name,
            issueDateIso = "2026-10-05",
            status = CertificateStatus.ISSUED
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        Column {
                            StudentNameWithStatus(student = leftWithTc, isHindi = false)
                            StudentNameWithStatus(student = leftNoTc, isHindi = false)
                            StudentNameWithStatus(student = archived, isHindi = false)
                            StudentNameWithStatus(
                                student = bonafideStudent,
                                studentDocId = "stu_4",
                                certificates = listOf(bonafideCert),
                                schoolDocId = "sch_1",
                                showBonafideChip = true,
                                isHindi = false
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("TC issued · 06 Dec 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Left · 20 Nov 2026").assertIsDisplayed()
        composeRule.onNodeWithText("Archived").assertIsDisplayed()
        composeRule.onNodeWithText("Bonafide issued · 05 Oct 2026").assertIsDisplayed()
    }

    @Test
    fun composeUi_320dpFont13_leavingDuesWarningDialogOffersCollectAndOwnerProceed() {
        var collectClicked = false
        val dues = StudentLeavingEngine.StudentLeavingDuesSummary(
            totalRemainingDueRs = 2400,
            itemisedLines = listOf(
                StudentLeavingEngine.LeavingDueLineItem("Tuition (APR, MAY)", "ट्यूशन (APR, MAY)", 1800),
                StudentLeavingEngine.LeavingDueLineItem("Transport (APR, MAY)", "परिवहन (APR, MAY)", 600)
            ),
            isCleared = false,
            computedTcDuesWording = "Dues pending: ₹2400"
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        LeavingDuesWarningDialog(
                            student = sampleStudent(),
                            duesSummary = dues,
                            isOwner = true,
                            isHindi = false,
                            onCollectNow = { collectClicked = true },
                            onProceedAnyway = { _, _ -> },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("leaving_dues_total_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Total Pending Due: ₹2,400").assertIsDisplayed()
        composeRule.onNodeWithTag("leaving_dues_proceed_anyway_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("leaving_dues_collect_now_button").performClick()
        assertTrue(collectClicked)
    }

    @Test
    fun composeUi_320dpFont13_leaveConfirmAndTcCancelChecklistRenderCleanly() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        TcCancelChecklistDialog(
                            cert = sampleCert(
                                id = "tc_1",
                                type = CertificateType.TC,
                                certNo = "TC/2026-27/001",
                                studentId = "stu_101",
                                studentName = "Aarav Sharma"
                            ),
                            checklist = StudentLeavingEngine.TcCancelChecklist(
                                hadTransport = true,
                                previousRouteLabel = "North Route - Park Gate",
                                closedPickupCount = 2
                            ),
                            isHindi = false,
                            onOpenTransport = {},
                            onOpenPickups = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("tc_cancel_checklist_card").assertIsDisplayed()
        composeRule.onNodeWithTag("tc_cancel_checklist_transport_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("tc_cancel_checklist_pickups_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun composeUi_320dpFont13_readmitDialogBlocksAtPlanLimitWithUpgradeCta() {
        var upgradeClicked = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        ReadmitStudentDialog(
                            student = sampleStudent(status = StudentLifecycle.STATUS_LEFT, leftDate = "2026-08-15"),
                            availableSessions = listOf("2026-2027"),
                            availableClasses = listOf("5th", "6th"),
                            defaultSession = "2026-2027",
                            isHindi = false,
                            planLimitBlockedMessage = "Active child limit (200/200) reached. Upgrade plan to re-admit.",
                            onUpgradePlan = { upgradeClicked = true },
                            onConfirm = { _, _, _, _ -> },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("readmit_plan_limit_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("readmit_confirm_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("readmit_upgrade_plan_button").assertIsEnabled().performClick()
        assertTrue(upgradeClicked)
    }

    @Test
    fun composeUi_320dpFont13_leaveSchoolConfirmDialogShowsAtomicSummary() {
        var confirmed = false
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 1.3f)) {
                SchoolAppTheme {
                    Box(modifier = Modifier.width(320.dp)) {
                        LeaveSchoolConfirmDialog(
                            student = sampleStudent(usesTransport = true),
                            issueTc = true,
                            initialDateIso = "2026-08-15",
                            initialReason = "Family relocation",
                            tcDuesWording = StudentLeavingEngine.DUES_CLEARED_WORDING,
                            activePickupsCount = 2,
                            openGatePassesCount = 1,
                            isHindi = false,
                            onConfirm = { _, _ -> confirmed = true },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("leave_school_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("leave_school_confirm_button").assertIsEnabled().performClick()
        assertTrue(confirmed)
    }
}

package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.domain.AccessLevel
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.CertificateEngine
import com.example.domain.CertificateRegisterStatusFilter
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.EntityLookup
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.FeeRegisterDatePreset
import com.example.domain.FeeRegisterStatusFilter
import com.example.domain.FeeRegisterTypeFilter
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.FeeStructureConfig
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.PaymentMode
import com.example.domain.SchoolCertificateRecord
import com.example.ui.AppNavigationRegistry
import com.example.ui.AppRoutes
import com.example.ui.DashboardScreen
import com.example.ui.FeeRegisterScreen
import com.example.ui.FilterSelection
import com.example.ui.InMemoryHomePrefsStore
import com.example.ui.LocalHomePrefsStore
import com.example.ui.NavSection
import com.example.ui.CertificatesScreen
import com.example.ui.SchoolUiState
import com.example.ui.StudentProfileTab
import com.example.ui.UnifiedStudentProfileScreen
import com.example.ui.theme.SchoolAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TaskR1RegistersTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val schoolId = "sch_1"
    private val currentSession = "2026-27"
    private val prevSession = "2025-26"
    private val todayIso = "2026-07-15" // Wednesday (Mon=2026-07-13..Sun=2026-07-19)

    private val activeOrg = CloudOrganisation(
        id = "org_1",
        name = "Sunrise Public Trust",
        ownerUid = "u_owner"
    )

    private val school1 = SchoolEntity(
        id = 1L,
        name = "Sunrise Public School",
        address = "Main Road",
        logoBase64 = ""
    )

    private val schoolRecord1 = CloudSchoolRecord(
        docId = schoolId,
        stableId = 1L,
        name = "Sunrise Public School",
        address = "Main Road",
        mobile = "9876500001",
        email = "office@sunrise.example",
        logoBase64 = "",
        active = true,
        classGroups = emptyList(),
        classes = emptyList()
    )

    private val class5 = SchoolClassEntity(id = 10L, schoolId = 1L, classGroupId = 1L, name = "5", sortOrder = 1)
    private val class6 = SchoolClassEntity(id = 11L, schoolId = 1L, classGroupId = 1L, name = "6", sortOrder = 2)

    private val activeStudentA = StudentEntity(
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
        secondMobile = "9811002233",
        address = "Sector 1",
        className = "5",
        section = "A",
        rollNo = 1,
        admissionDate = "2024-04-01",
        status = "ACTIVE"
    )

    private val activeStudentB = StudentEntity(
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
        admissionDate = "2024-04-05",
        status = "ACTIVE"
    )

    private val archivedStudentC = StudentEntity(
        id = 103L,
        schoolId = 1L,
        classId = 10L,
        session = currentSession,
        admNo = "ADM-103",
        name = "Kabir Singh",
        fatherName = "Vikram Singh",
        motherName = "Meena Singh",
        dob = "2016-01-10",
        mobile = "9123456789",
        address = "Sector 3",
        className = "5",
        section = "A",
        rollNo = 3,
        admissionDate = "2024-04-10",
        status = "ARCHIVED"
    )

    // Note: Student D ("stu_removed") is not in live allStudents (deleted/removed)
    private val studentDocMap = mapOf(
        101L to "stu_101",
        102L to "stu_102",
        103L to "stu_103"
    )

    private val lookup: EntityLookup by lazy {
        EntityLookup(
            students = listOf(activeStudentA, activeStudentB, archivedStudentC),
            studentDocIdByLongId = studentDocMap,
            schoolDocIdByLongId = mapOf(1L to schoolId),
            schoolClasses = listOf(class5, class6)
        )
    }

    private val cert1CurrentIssued = SchoolCertificateRecord(
        id = "cert_1",
        schoolId = schoolId,
        session = currentSession,
        certificateType = CertificateType.BONAFIDE,
        certificateNumber = "BON-2627-A1-0001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        issueDateIso = "2026-07-15",
        studentId = "stu_101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2016-08-15",
        className = "5",
        section = "A",
        rollNo = 1,
        status = CertificateStatus.ISSUED,
        issuedByUid = "u_owner",
        issuedByName = "Principal",
        issuedAtMs = 1_750_000_000_000L
    )

    private val cert2CurrentCancelled = SchoolCertificateRecord(
        id = "cert_2",
        schoolId = schoolId,
        session = currentSession,
        certificateType = CertificateType.TC,
        certificateNumber = "TC-2627-A1-0001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        issueDateIso = "2026-07-10",
        studentId = "stu_102",
        studentName = "Diya Verma",
        studentAdmNo = "ADM-102",
        fatherName = "Mahesh Verma",
        motherName = "Kavita Verma",
        dob = "2015-03-20",
        className = "6",
        section = "B",
        rollNo = 2,
        reasonForLeaving = "Relocation",
        status = CertificateStatus.CANCELLED,
        cancelReason = "Wrong spelling",
        issuedByUid = "u_owner",
        issuedByName = "Principal",
        issuedAtMs = 1_749_500_000_000L
    )

    private val cert3PrevSessionArchived = SchoolCertificateRecord(
        id = "cert_3",
        schoolId = schoolId,
        session = prevSession,
        certificateType = CertificateType.CHARACTER,
        certificateNumber = "CHR-2526-A1-0001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        issueDateIso = "2026-03-20",
        studentId = "stu_103",
        studentName = "Kabir Singh",
        studentAdmNo = "ADM-103",
        fatherName = "Vikram Singh",
        motherName = "Meena Singh",
        dob = "2016-01-10",
        className = "4",
        section = "A",
        rollNo = 3,
        status = CertificateStatus.ISSUED,
        issuedByUid = "u_clerk",
        issuedByName = "Clerk",
        issuedAtMs = 1_740_000_000_000L
    )

    private val cert4RemovedStudent = SchoolCertificateRecord(
        id = "cert_4",
        schoolId = schoolId,
        session = currentSession,
        certificateType = CertificateType.TC,
        certificateNumber = "TC-2627-A1-0002",
        deviceNodeCode = "A1",
        sequenceNo = 2,
        issueDateIso = "2026-07-12",
        studentId = "stu_removed_999",
        studentName = "Rohan Gupta",
        studentAdmNo = "ADM-999",
        fatherName = "Suresh Gupta",
        motherName = "Anita Gupta",
        dob = "2015-11-05",
        className = "5",
        section = "A",
        rollNo = 9,
        status = CertificateStatus.ISSUED,
        issuedByUid = "u_owner",
        issuedByName = "Principal",
        issuedAtMs = 1_749_700_000_000L
    )

    private val allCerts = listOf(
        cert1CurrentIssued,
        cert2CurrentCancelled,
        cert3PrevSessionArchived,
        cert4RemovedStudent
    )

    private val rcp1TodayTuitionCash = FeeReceiptRecord(
        id = "rcp_1",
        schoolId = schoolId,
        session = currentSession,
        receiptNumber = "SP-2627-0001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        receiptDateIso = todayIso, // 2026-07-15
        studentId = "stu_101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        className = "5",
        section = "A",
        rollNo = 1,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_1",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "JUL",
                headKey = FeeHeadType.TUITION.key,
                title = "July Tuition Fee",
                unitPrice = 1500,
                lineGrossAmount = 1500,
                concessionAllocated = 100,
                netPayableOnLine = 1400,
                paidAllocated = 1400,
                balanceDueAfterLine = 0
            )
        ),
        totalBeforeConcession = 1500,
        concessionMode = ConcessionMode.RUPEES,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        concessionInputValue = 100.0,
        concessionAmount = 100,
        netPayableAmount = 1400,
        amountPaid = 1400,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_750_000_000_000L
    )

    private val rcp2TodayTransportUpi = FeeReceiptRecord(
        id = "rcp_2",
        schoolId = schoolId,
        session = currentSession,
        receiptNumber = "SP-2627-0002",
        deviceNodeCode = "A1",
        sequenceNo = 2,
        receiptDateIso = todayIso, // 2026-07-15
        studentId = "stu_102",
        studentName = "Diya Verma",
        studentAdmNo = "ADM-102",
        fatherName = "Mahesh Verma",
        className = "6",
        section = "B",
        rollNo = 2,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_2",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "JUL",
                headKey = FeeHeadType.TRANSPORT.key,
                title = "July Transport Fee",
                unitPrice = 800,
                lineGrossAmount = 800,
                concessionAllocated = 0,
                netPayableOnLine = 800,
                paidAllocated = 800,
                balanceDueAfterLine = 0
            )
        ),
        totalBeforeConcession = 800,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 800,
        amountPaid = 800,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.UPI,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_750_000_100_000L
    )

    private val rcp3TodayCancelled = FeeReceiptRecord(
        id = "rcp_3",
        schoolId = schoolId,
        session = currentSession,
        receiptNumber = "SP-2627-0003",
        deviceNodeCode = "A1",
        sequenceNo = 3,
        receiptDateIso = todayIso, // 2026-07-15
        studentId = "stu_101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        className = "5",
        section = "A",
        rollNo = 1,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_3",
                lineType = FeeLineItemType.OPTIONAL_ITEM,
                monthCode = "OTHER",
                headKey = "OPTIONAL_annual",
                title = "Annual Exam Fee",
                unitPrice = 500,
                lineGrossAmount = 500,
                paidAllocated = 500
            )
        ),
        totalBeforeConcession = 500,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 500,
        amountPaid = 500,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.CANCELLED,
        cancelReason = "Duplicate entry",
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_750_000_200_000L
    )

    private val rcp4WeekOtherBank = FeeReceiptRecord(
        id = "rcp_4",
        schoolId = schoolId,
        session = currentSession,
        receiptNumber = "SP-2627-0004",
        deviceNodeCode = "A1",
        sequenceNo = 4,
        receiptDateIso = "2026-07-13", // Monday of same week
        studentId = "stu_removed_999",
        studentName = "Rohan Gupta",
        studentAdmNo = "ADM-999",
        fatherName = "Suresh Gupta",
        className = "5",
        section = "A",
        rollNo = 9,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_4",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "JUL",
                headKey = FeeHeadType.EXAM_UT1.key,
                title = "Term 1 Exam Fee",
                unitPrice = 650,
                lineGrossAmount = 650,
                paidAllocated = 650
            )
        ),
        totalBeforeConcession = 650,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 650,
        amountPaid = 650,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CHEQUE,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_749_800_000_000L
    )

    private val rcp5MonthArchived = FeeReceiptRecord(
        id = "rcp_5",
        schoolId = schoolId,
        session = currentSession,
        receiptNumber = "SP-2627-0005",
        deviceNodeCode = "A1",
        sequenceNo = 5,
        receiptDateIso = "2026-07-02", // earlier in month
        studentId = "stu_103",
        studentName = "Kabir Singh",
        studentAdmNo = "ADM-103",
        fatherName = "Vikram Singh",
        className = "5",
        section = "A",
        rollNo = 3,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_5",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "JUL",
                headKey = FeeHeadType.TUITION.key,
                title = "July Tuition",
                unitPrice = 1200,
                lineGrossAmount = 1200,
                paidAllocated = 1200
            )
        ),
        totalBeforeConcession = 1200,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 1200,
        amountPaid = 1200,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_749_000_000_000L
    )

    private val rcp6PrevSession = FeeReceiptRecord(
        id = "rcp_6",
        schoolId = schoolId,
        session = prevSession,
        receiptNumber = "SP-2526-0099",
        deviceNodeCode = "A1",
        sequenceNo = 99,
        receiptDateIso = "2026-03-18",
        studentId = "stu_101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        className = "4",
        section = "A",
        rollNo = 1,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l_6",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "MAR",
                headKey = FeeHeadType.TUITION.key,
                title = "March Tuition",
                unitPrice = 1350,
                lineGrossAmount = 1350,
                paidAllocated = 1350
            )
        ),
        totalBeforeConcession = 1350,
        concessionMode = ConcessionMode.NONE,
        concessionScope = ConcessionScope.WHOLE_RECEIPT,
        netPayableAmount = 1350,
        amountPaid = 1350,
        balanceDueOnReceipt = 0,
        paymentMode = PaymentMode.CASH,
        status = FeeReceiptStatus.ISSUED,
        receivedByUid = "u_owner",
        receivedByName = "Principal",
        issuedAtMs = 1_739_000_000_000L
    )

    private val allReceipts = listOf(
        rcp1TodayTuitionCash,
        rcp2TodayTransportUpi,
        rcp3TodayCancelled,
        rcp4WeekOtherBank,
        rcp5MonthArchived,
        rcp6PrevSession
    )

    private fun buildUiState(
        role: OrgRole = OrgRole.OWNER,
        feesAccess: AccessLevel = AccessLevel.EDIT,
        certsAccess: AccessLevel = AccessLevel.EDIT,
        receipts: List<FeeReceiptRecord> = allReceipts,
        certs: List<SchoolCertificateRecord> = allCerts,
        isHindi: Boolean = false
    ): SchoolUiState {
        val perms = MemberPermissions.presetFor(role).copy(
            fees = feesAccess,
            certificates = certsAccess
        )
        val member = CloudMember(
            uid = "u_${role.name.lowercase()}",
            name = "Test User",
            email = "test@example.com",
            role = role.name,
            status = "active",
            allSchools = true,
            permissions = perms.toFirestoreMap()
        )
        return SchoolUiState(
            isInitialized = true,
            activeOrg = activeOrg,
            currentMember = member,
            schools = listOf(school1),
            schoolRecordsByDocId = mapOf(schoolId to schoolRecord1),
            schoolDocIdByLongId = mapOf(1L to schoolId),
            schoolClasses = listOf(class5, class6),
            allStudents = listOf(activeStudentA, activeStudentB, archivedStudentC),
            studentDocIdByLongId = studentDocMap,
            filter = FilterSelection(schoolId = 1L, session = currentSession, className = "5", section = "A"),
            feeStructures = listOf(FeeStructureConfig(id = "fs_1", schoolId = schoolId, session = currentSession)),
            feeReceipts = receipts,
            schoolCertificates = certs,
            cashBookEntries = listOf(
                CashBookEntryRecord(
                    id = "cb_1",
                    schoolId = schoolId,
                    dateIso = todayIso,
                    entryType = CashBookEntryType.EXPENSE,
                    category = "Stationery",
                    amount = 200,
                    paymentMode = PaymentMode.CASH
                )
            ),
            cashBookSettingsList = listOf(CashBookSettingsConfig.buildDefault(schoolId).copy(defaultOpeningBalanceRs = 1000)),
            phase10HindiLabels = isHindi
        )
    }

    // =========================================================================
    // GROUP 1: CERTIFICATE REGISTER ENGINE FILTERS (FATHER, PHONE JOIN, SESSIONS, DATES, STATUS)
    // =========================================================================

    @Test
    fun certificateRegister_filtersByFatherPhoneAllSessionsDateRangeAndStatus() {
        // Default: current session only -> excludes cert3PrevSessionArchived
        val defaultList = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = false,
            entityLookup = lookup
        )
        assertEquals(3, defaultList.size)
        assertFalse(defaultList.any { it.id == "cert_3" })

        // All sessions -> includes cert3PrevSessionArchived
        val allSessionsList = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            entityLookup = lookup
        )
        assertEquals(4, allSessionsList.size)

        // Search by father name
        val byFather = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            entityLookup = lookup,
            searchQuery = "Vikram Singh"
        )
        assertEquals(listOf("cert_3"), byFather.map { it.id })

        // Search by live student phone (primary and secondary via studentId join)
        val byPrimaryPhone = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            entityLookup = lookup,
            searchQuery = "9876543210"
        )
        assertEquals(listOf("cert_1"), byPrimaryPhone.map { it.id })

        val bySecondaryPhone = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            entityLookup = lookup,
            searchQuery = "9811002233"
        )
        assertEquals(listOf("cert_1"), bySecondaryPhone.map { it.id })

        // Archived student's phone MUST NOT match, while name/father/admNo still match
        val archivedPhoneMiss = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            entityLookup = lookup,
            searchQuery = "9123456789"
        )
        assertTrue(archivedPhoneMiss.isEmpty())

        val archivedAdmMatch = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            entityLookup = lookup,
            searchQuery = "ADM-103"
        )
        assertEquals(listOf("cert_3"), archivedAdmMatch.map { it.id })

        // Status filter: ISSUED_ONLY vs CANCELLED_ONLY
        val issuedOnly = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            statusFilter = CertificateRegisterStatusFilter.ISSUED_ONLY,
            entityLookup = lookup
        )
        assertEquals(2, issuedOnly.size)
        assertFalse(issuedOnly.any { it.isCancelled })

        val cancelledOnly = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            statusFilter = CertificateRegisterStatusFilter.CANCELLED_ONLY,
            entityLookup = lookup
        )
        assertEquals(listOf("cert_2"), cancelledOnly.map { it.id })

        // Date range filter (from/to)
        val dateRangeList = CertificateEngine.filterRegister(
            certificates = allCerts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            fromDateIso = "2026-07-11",
            toDateIso = "2026-07-15",
            entityLookup = lookup
        )
        assertEquals(setOf("cert_1", "cert_4"), dateRangeList.map { it.id }.toSet())
    }

    // =========================================================================
    // GROUP 2: FEE REGISTER SEARCH, FILTERS & LIVE PHONE JOIN
    // =========================================================================

    @Test
    fun feeRegister_searchesByNumberNameAdmFatherPhoneAndAmount() {
        // Receipt number
        val byNo = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "SP-2627-0002",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_2"), byNo.rows.map { it.receipt.id })

        // Student name
        val byName = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "Diya Verma",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_2"), byName.rows.map { it.receipt.id })

        // Admission no (for removed student as well)
        val byAdm = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "ADM-999",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_4"), byAdm.rows.map { it.receipt.id })

        // Father name
        val byFather = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "Suresh Gupta",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_4"), byFather.rows.map { it.receipt.id })

        // Live phone join via studentId (active student Aarav: 9876543210 -> rcp_1 and rcp_3)
        val byPhone = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "9876543210",
            entityLookup = lookup
        )
        assertEquals(setOf("rcp_1", "rcp_3"), byPhone.rows.map { it.receipt.id }.toSet())

        // Archived student phone MUST NOT match; name still matches
        val archivedPhoneMiss = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "9123456789",
            entityLookup = lookup
        )
        assertTrue(archivedPhoneMiss.rows.isEmpty())

        val archivedNameHit = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "Kabir Singh",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_5"), archivedNameHit.rows.map { it.receipt.id })

        // Amount search (supports plain digits and Rs/₹ prefix)
        val byAmount = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            searchQuery = "₹650",
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_4"), byAmount.rows.map { it.receipt.id })
    }

    @Test
    fun feeRegister_appliesSessionDatePresetsClassModeStatusAndFeeTypeFilters() {
        // All sessions vs current session
        val currentOnly = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = false,
            entityLookup = lookup
        )
        assertEquals(5, currentOnly.rows.size)

        val allSess = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            allSessions = true,
            entityLookup = lookup
        )
        assertEquals(6, allSess.rows.size)

        // Date presets: Today (2026-07-15) -> rcp_1, rcp_2, rcp_3
        val today = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            datePreset = FeeRegisterDatePreset.TODAY,
            todayIso = todayIso,
            entityLookup = lookup
        )
        assertEquals(setOf("rcp_1", "rcp_2", "rcp_3"), today.rows.map { it.receipt.id }.toSet())

        // This week (2026-07-13..2026-07-19) -> includes rcp_4 too
        val thisWeek = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            datePreset = FeeRegisterDatePreset.THIS_WEEK,
            todayIso = todayIso,
            entityLookup = lookup
        )
        assertEquals(setOf("rcp_1", "rcp_2", "rcp_3", "rcp_4"), thisWeek.rows.map { it.receipt.id }.toSet())

        // This month (July 2026) -> includes rcp_5 too
        val thisMonth = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            datePreset = FeeRegisterDatePreset.THIS_MONTH,
            todayIso = todayIso,
            entityLookup = lookup
        )
        assertEquals(5, thisMonth.rows.size)

        // Fee type filters: Tuition / Transport / Other
        val tuitionOnly = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            feeTypeFilter = FeeRegisterTypeFilter.TUITION,
            entityLookup = lookup
        )
        assertEquals(setOf("rcp_1", "rcp_5"), tuitionOnly.rows.map { it.receipt.id }.toSet())

        val transportOnly = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            feeTypeFilter = FeeRegisterTypeFilter.TRANSPORT,
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_2"), transportOnly.rows.map { it.receipt.id })

        val otherOnly = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            feeTypeFilter = FeeRegisterTypeFilter.OTHER,
            entityLookup = lookup
        )
        assertEquals(setOf("rcp_3", "rcp_4"), otherOnly.rows.map { it.receipt.id }.toSet())

        // Class + Payment Mode + Status filters
        val class6Upi = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            classNameFilter = "6",
            paymentModeFilter = PaymentMode.UPI,
            statusFilter = FeeRegisterStatusFilter.ACTIVE_ONLY,
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_2"), class6Upi.rows.map { it.receipt.id })

        val cancelledOnly = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            statusFilter = FeeRegisterStatusFilter.CANCELLED_ONLY,
            entityLookup = lookup
        )
        assertEquals(listOf("rcp_3"), cancelledOnly.rows.map { it.receipt.id })
        assertEquals(0, cancelledOnly.activeCount)
        assertEquals(0, cancelledOnly.totalNetCollected)
        assertEquals(1, cancelledOnly.cancelledCount)
        assertEquals(500, cancelledOnly.totalCancelledAmount)
    }

    // =========================================================================
    // GROUP 3: GOLDEN ENGINE PARITY TESTS (DAY COLLECTION REGISTER & CASH BOOK)
    // =========================================================================

    @Test
    fun feeRegister_goldenParity_equalsDayCollectionRegisterAndCashBookForSameDates() {
        // 1. Single day parity (todayIso = 2026-07-15)
        // Active: rcp_1 (1400 CASH, 100 conc, 1500 gross) + rcp_2 (800 UPI) = 2200 net
        // Cancelled: rcp_3 (500 CASH) -> MUST be excluded from collected totals
        val registerToday = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            datePreset = FeeRegisterDatePreset.TODAY,
            todayIso = todayIso,
            entityLookup = lookup
        )
        val dayCollectionToday = FeeReportsAndQueueEngine.buildDayCollectionRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            startDateIso = todayIso,
            endDateIso = todayIso
        )
        val cashBookToday = CashBookEngine.computeDaySummary(
            schoolId = schoolId,
            dateIso = todayIso,
            feeReceipts = allReceipts,
            entries = emptyList(),
            dayClosings = emptyList(),
            settings = CashBookSettingsConfig.buildDefault(schoolId)
        )

        assertEquals(2, registerToday.activeCount)
        assertEquals(1, registerToday.cancelledCount)
        assertEquals(500, registerToday.totalCancelledAmount)
        assertEquals(2200, registerToday.totalNetCollected)

        // Exact parity with Day Collection Register
        assertEquals(dayCollectionToday.activeReceipts.size, registerToday.activeCount)
        assertEquals(dayCollectionToday.cancelledReceipts.size, registerToday.cancelledCount)
        assertEquals(dayCollectionToday.totalNetCollected, registerToday.totalNetCollected)
        assertEquals(dayCollectionToday.totalGrossBeforeConcession, registerToday.totalGrossBeforeConcession)
        assertEquals(dayCollectionToday.totalConcessionGiven, registerToday.totalConcessionGiven)
        assertEquals(dayCollectionToday.totalByMode, registerToday.totalByMode)

        // Exact parity with Cash Book (feeIncomeTotal & cashFeeIncome)
        assertEquals(cashBookToday.feeIncomeTotal, registerToday.totalNetCollected)
        assertEquals(cashBookToday.cashFeeIncome, registerToday.totalByMode[PaymentMode.CASH] ?: 0)

        // 2. Multi-day custom range parity (2026-07-01 .. 2026-07-15)
        val rangeStart = "2026-07-01"
        val rangeEnd = "2026-07-15"
        val registerRange = FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            datePreset = FeeRegisterDatePreset.CUSTOM_RANGE,
            fromDateIso = rangeStart,
            toDateIso = rangeEnd,
            entityLookup = lookup
        )
        val dayCollectionRange = FeeReportsAndQueueEngine.buildDayCollectionRegister(
            receipts = allReceipts,
            schoolId = schoolId,
            session = currentSession,
            startDateIso = rangeStart,
            endDateIso = rangeEnd
        )
        assertEquals(dayCollectionRange.activeReceipts.size, registerRange.activeCount)
        assertEquals(dayCollectionRange.cancelledReceipts.size, registerRange.cancelledCount)
        assertEquals(dayCollectionRange.totalNetCollected, registerRange.totalNetCollected)
        assertEquals(dayCollectionRange.totalGrossBeforeConcession, registerRange.totalGrossBeforeConcession)
        assertEquals(dayCollectionRange.totalConcessionGiven, registerRange.totalConcessionGiven)
        assertEquals(dayCollectionRange.totalByMode, registerRange.totalByMode)
    }

    // =========================================================================
    // GROUP 4: ROLE VISIBILITY & NAVIGATION REGISTRY
    // =========================================================================

    @Test
    fun feeRegister_roleVisibilityAndNavigationRegistry() {
        val ownerState = buildUiState(role = OrgRole.OWNER, feesAccess = AccessLevel.EDIT)
        val viewOnlyState = buildUiState(role = OrgRole.TEACHER, feesAccess = AccessLevel.VIEW, certsAccess = AccessLevel.VIEW)
        val noAccessState = buildUiState(role = OrgRole.TEACHER, feesAccess = AccessLevel.NONE, certsAccess = AccessLevel.NONE)

        // AppNavigationRegistry contains Fee Register under FINANCE_OPS with view permission gating
        val entry = AppNavigationRegistry.infoFor(AppRoutes.ROUTE_FEE_REGISTER)
        assertNotNull(entry)
        assertEquals(NavSection.FINANCE_OPS, entry!!.parentSection)
        assertTrue(entry.canAccess(ownerState))
        assertTrue(entry.canAccess(viewOnlyState))
        assertFalse(entry.canAccess(noAccessState))

        // Search routes finds Fee Register only when permitted
        assertTrue(AppNavigationRegistry.searchRoutes("Fee Register", ownerState).any { it.route == AppRoutes.ROUTE_FEE_REGISTER })
        assertTrue(AppNavigationRegistry.searchRoutes("receipt", viewOnlyState).any { it.route == AppRoutes.ROUTE_FEE_REGISTER })
        assertFalse(AppNavigationRegistry.searchRoutes("Fee Register", noAccessState).any { it.route == AppRoutes.ROUTE_FEE_REGISTER })

        // No-access user opening FeeRegisterScreen sees access restricted state & cannot view receipts
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                FeeRegisterScreen(
                    uiState = noAccessState,
                    onBack = {},
                    todayIsoOverride = todayIso
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_register_no_access_state").assertIsDisplayed()
    }

    // =========================================================================
    // GROUP 5: VIEW-ONLY REPRINT, EMPTY STATE & CONNECTED NAVIGATION LINKS
    // =========================================================================

    @Test
    fun feeRegister_viewOnlyCanSearchAndReprint_andEmptyStateWorks() {
        val viewOnlyState = buildUiState(role = OrgRole.TEACHER, feesAccess = AccessLevel.VIEW)
        val openedReceipts = mutableListOf<String>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                FeeRegisterScreen(
                    uiState = viewOnlyState,
                    onOpenReceiptPdf = { openedReceipts += it.receiptNumber },
                    onBack = {},
                    todayIsoOverride = todayIso
                )
            }
        }
        composeRule.waitForIdle()

        // View-only banner + footer totals displayed
        composeRule.onNodeWithTag("fee_register_view_only_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_register_footer_totals").assertIsDisplayed()
        composeRule.onNodeWithTag("fee_register_result_count_text").assertTextContains("5 receipt(s) found", substring = true)

        // Tap PDF reprint on SP-2627-0001
        composeRule.onNodeWithTag("fee_register_list")
            .performScrollToNode(hasTestTag("fee_register_row_SP-2627-0001"))
        composeRule.onNodeWithTag("fee_register_row_SP-2627-0001").performClick()
        assertEquals(listOf("SP-2627-0001"), openedReceipts)

        // Search unmatched query -> empty state shown
        composeRule.onNodeWithTag("fee_register_list")
            .performScrollToNode(hasTestTag("fee_register_search_input"))
        composeRule.onNodeWithTag("fee_register_search_input").performTextInput("ZZZ_NO_MATCH_999")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fee_register_list")
            .performScrollToNode(hasTestTag("fee_register_empty_state"))
        composeRule.onNodeWithTag("fee_register_empty_state").assertIsDisplayed()
    }

    @Test
    fun certificateRegister_uiSearchByPhoneAndRowTapReprint_worksForViewOnly() {
        val viewOnlyCerts = buildUiState(role = OrgRole.TEACHER, certsAccess = AccessLevel.VIEW)
        val reprintedCerts = mutableListOf<String>()

        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                CertificatesScreen(
                    uiState = viewOnlyCerts,
                    viewModel = null,
                    onOpenCertificatePdf = { reprintedCerts += it.certificateNumber },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Current session shows 3 certs (cert_1, cert_2, cert_4)
        composeRule.onNodeWithTag("cert_register_result_count_text")
            .assertTextContains("3 certificate(s) found", substring = true)

        // Toggle "All sessions" -> 4 certs
        composeRule.onNodeWithTag("cert_filter_all_sessions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cert_register_result_count_text")
            .assertTextContains("4 certificate(s) found", substring = true)

        // Search by student phone (Aarav Sharma = 9876543210)
        composeRule.onNodeWithTag("cert_register_search_input").performTextInput("9876543210")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cert_register_result_count_text")
            .assertTextContains("1 certificate(s) found", substring = true)

        // Tapping row opens stored record PDF reprint
        composeRule.onNodeWithTag("cert_register_card_BON-2627-A1-0001").performClick()
        assertEquals(listOf("BON-2627-A1-0001"), reprintedCerts)
    }

    @Test
    fun homeAndStudentProfileLinks_routeToFeeRegisterAndReprintPdf() {
        val ownerState = buildUiState()
        var openedTodayRegister = false
        var openedFeeRegisterFromRecent = false
        var openedFeeRegisterForStudent: StudentEntity? = null
        var openedProfileReceipt: String? = null
        var openedProfileCert: String? = null
        val showProfile = androidx.compose.runtime.mutableStateOf(false)

        composeRule.setContent {
            CompositionLocalProvider(LocalHomePrefsStore provides InMemoryHomePrefsStore()) {
                SchoolAppTheme(darkTheme = false, liquidGlass = false, reduceMotion = true) {
                    if (!showProfile.value) {
                        DashboardScreen(
                            uiState = ownerState,
                            onSessionSelected = {},
                            onClassSelected = {},
                            onSectionSelected = {},
                            onStudentSelected = {},
                            onDeleteLegacyMarks = {},
                            onNavigateToSchools = {},
                            onNavigateToStudents = {},
                            onNavigateToMarks = {},
                            onNavigateToCoScholastic = {},
                            onNavigateToReports = {},
                            onNavigateToSettings = {},
                            onNavigateToBackup = {},
                            onOpenStudentMarks = {},
                            onOpenStudentCoScholastic = {},
                            onOpenStudentReport = {},
                            todayIsoOverride = todayIso,
                            onOpenFeeRegisterToday = { openedTodayRegister = true },
                            onOpenFeeRegister = { openedFeeRegisterFromRecent = true }
                        )
                    } else {
                        UnifiedStudentProfileScreen(
                            studentId = activeStudentA.id,
                            uiState = ownerState,
                            viewModel = null,
                            onBack = {},
                            onOpenFeeRegisterForStudent = { openedFeeRegisterForStudent = it },
                            onOpenReceiptPdf = { openedProfileReceipt = it.receiptNumber },
                            onOpenCertificatePdf = { openedProfileCert = it.certificateNumber },
                            initialTab = StudentProfileTab.FEES
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // Home "Fees collected today" KPI opens Fee Register pre-filtered to Today
        composeRule.onNodeWithTag("home_daily_work_list")
            .performScrollToNode(hasTestTag("home_kpi_fees_today"))
        composeRule.onNodeWithTag("home_kpi_fees_today").performClick()
        assertTrue(openedTodayRegister)

        // Home "Recent receipts" card chip opens Fee Register
        composeRule.onNodeWithTag("home_daily_work_list")
            .performScrollToNode(hasTestTag("home_recent_activity_section"))
        composeRule.onNodeWithTag("home_recent_receipts_open_fee_register").performScrollTo().performClick()
        assertTrue(openedFeeRegisterFromRecent)

        // Switch to Student Profile Fees tab -> Open Fee Register & tap receipt reprint
        showProfile.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_open_fee_register_btn").performScrollTo().performClick()
        assertEquals(activeStudentA.id, openedFeeRegisterForStudent?.id)

        composeRule.onNodeWithTag("profile_fee_receipt_row_SP-2627-0001").performScrollTo().performClick()
        assertEquals("SP-2627-0001", openedProfileReceipt)

        // Student Profile Records tab -> Certificate row tap reprints PDF
        composeRule.onNodeWithTag("profile_tab_${StudentProfileTab.RECORDS.id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_records_certificates_card").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_records_cert_row_BON-2627-A1-0001").performScrollTo().performClick()
        assertEquals("BON-2627-A1-0001", openedProfileCert)
    }

    // =========================================================================
    // GROUP 6: RESPONSIVE GEOMETRY AUDIT (320/360/411DP, FONT 1.0/1.3/1.5, LIGHT/DARK, GLASS ON/OFF)
    // =========================================================================

    @Test
    fun responsiveLayouts_320_360_411dp_font10_13_15_lightDark_glassOnOff_haveNoClipOrSmallTargets() {
        data class MatrixCase(
            val widthDp: Int,
            val fontScale: Float,
            val darkTheme: Boolean,
            val liquidGlass: Boolean,
            val showCertificates: Boolean
        )

        val cases = listOf(
            MatrixCase(320, 1.5f, darkTheme = false, liquidGlass = false, showCertificates = false),
            MatrixCase(320, 1.5f, darkTheme = false, liquidGlass = false, showCertificates = true),
            MatrixCase(320, 1.3f, darkTheme = true, liquidGlass = true, showCertificates = false),
            MatrixCase(360, 1.0f, darkTheme = false, liquidGlass = true, showCertificates = false),
            MatrixCase(411, 1.5f, darkTheme = true, liquidGlass = false, showCertificates = false),
            MatrixCase(411, 1.5f, darkTheme = true, liquidGlass = false, showCertificates = true)
        )

        val ownerState = buildUiState()
        val activeCaseState = androidx.compose.runtime.mutableStateOf(cases.first())

        composeRule.setContent {
            val activeCase = activeCaseState.value
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeCase.fontScale)
            ) {
                SchoolAppTheme(
                    darkTheme = activeCase.darkTheme,
                    liquidGlass = activeCase.liquidGlass,
                    reduceMotion = true
                ) {
                    Box(
                        modifier = Modifier
                            .width(activeCase.widthDp.dp)
                            .fillMaxHeight()
                    ) {
                        if (activeCase.showCertificates) {
                            CertificatesScreen(
                                uiState = ownerState,
                                viewModel = null,
                                initialTabIndex = 1,
                                onBack = {}
                            )
                        } else {
                            FeeRegisterScreen(
                                uiState = ownerState,
                                onBack = {},
                                todayIsoOverride = todayIso
                            )
                        }
                    }
                }
            }
        }

        cases.forEach { case ->
            activeCaseState.value = case
            composeRule.waitForIdle()

            if (!case.showCertificates) {
                val footerBounds = composeRule.onNodeWithTag("fee_register_footer_totals").getUnclippedBoundsInRoot()
                assertTrue("Footer width positive for $case", footerBounds.width > 0.dp)
                assertTrue("Footer height positive for $case", footerBounds.height > 0.dp)

                val backBtnBounds = composeRule.onNodeWithTag("fee_register_back_button").getUnclippedBoundsInRoot()
                assertTrue("Back button >= 48dp height for $case", backBtnBounds.height >= 48.dp)

                val searchBounds = composeRule.onNodeWithTag("fee_register_search_input").getUnclippedBoundsInRoot()
                assertTrue("Search field fits inside ${case.widthDp}dp width", searchBounds.right <= case.widthDp.dp + 1.dp)
            } else {
                val certCountBounds = composeRule.onNodeWithTag("cert_register_result_count_text").getUnclippedBoundsInRoot()
                assertTrue("Cert count visible at ${case.widthDp}dp font ${case.fontScale}", certCountBounds.width > 0.dp && certCountBounds.height > 0.dp)

                val certSearchBounds = composeRule.onNodeWithTag("cert_register_search_input").getUnclippedBoundsInRoot()
                assertTrue("Cert search fits inside ${case.widthDp}dp width", certSearchBounds.right <= case.widthDp.dp + 1.dp)
            }
        }
    }
}

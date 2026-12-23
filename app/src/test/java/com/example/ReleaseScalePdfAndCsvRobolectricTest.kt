package com.example

import android.app.Application
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.AccessLevel
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeHandoverReportEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.IndianAmountInWords
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.MoneyCsvFormatter
import com.example.domain.OrgRole
import com.example.domain.ParentInviteSlipBatchSummary
import com.example.domain.ParentInviteSlipItem
import com.example.domain.ParentInviteSlipPlanResult
import com.example.domain.ParentInviteSlipPlanner
import com.example.domain.PaymentMode
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryPayoutCsvEngine
import com.example.domain.StudentDuesListRow
import com.example.util.CashBookVoucherPdfGenerator
import com.example.util.FeeDemandSlipPdfGenerator
import com.example.util.FeeHandoverPdfGenerator
import com.example.util.ParentInviteSlipPdfGenerator
import com.example.util.PdfTypographyAndMoneyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * M-REL-1 Part 3 — Large-data stress, edge-case, Devanagari, Indian `₹` grouping, CSV formula-injection,
 * and Parent Invite Slip 200-batch-cap checks.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, shadows = [ShadowWorkingPdfDocument::class])
class ReleaseScalePdfAndCsvRobolectricTest {

    private val school = SchoolEntity(
        id = 1L,
        name = "आदर्श पब्लिक विद्यालय",
        address = "स्टेशन रोड, वाराणसी",
        mobile = "9000000001"
    )

    private fun tempOutDir(): File =
        File(System.getProperty("java.io.tmpdir") ?: "/tmp", "mrel1_pdf_${System.nanoTime()}").apply { mkdirs() }

    private fun makeStudent(idx: Int, name: String = "छात्र नाम $idx") = StudentEntity(
        id = idx.toLong(),
        schoolId = 1L,
        session = "2026-27",
        admNo = "ADM-$idx",
        name = name,
        fatherName = "पिता नाम $idx",
        motherName = "माता नाम $idx",
        dob = "2016-04-10",
        mobile = "9000000002",
        address = "मोहल्ला संख्या $idx",
        className = "5",
        section = "A",
        rollNo = (idx % 9000) + 1
    )

    @Test
    fun parentInviteSlips_capAt200_defers201stStudentExplicitly() {
        val ownerProfile = MemberAccessProfile(
            uid = "owner_test",
            role = OrgRole.OWNER,
            status = MemberStatus.ACTIVE,
            allSchools = true,
            allowedSchoolIds = emptyList(),
            permissions = MemberPermissions.presetFor(OrgRole.OWNER).copy(settings = AccessLevel.EDIT)
        )
        val students = (1..201).map { i -> makeStudent(i, "अभ्यर्थी ${i.toString().padStart(3, '0')}") }
        val docIds = students.associate { it.id to "stu_doc_${it.id}" }

        val plan = ParentInviteSlipPlanner.buildPlan(
            featureEnabled = true,
            accessProfile = ownerProfile,
            schoolDocId = "sch_1",
            activeSession = "2026-27",
            selectedClassName = "5",
            selectedSection = "A",
            allSchoolStudents = students,
            studentDocIdByLongId = docIds,
            certificates = emptyList(),
            childLinkStatesByKey = emptyMap(),
            orgCode = "samplelegacyschool001orgcode",
            schoolDisplayName = school.name,
            schoolAddress = school.address,
            nowMs = 1_798_000_000_000L
        )
        assertTrue(plan is ParentInviteSlipPlanResult.Ready)
        val ready = plan as ParentInviteSlipPlanResult.Ready
        assertEquals(201, ready.totalUnlinkedCount)
        assertEquals(200, ready.candidatesToProcess.size)
        assertEquals("201st student MUST be explicitly deferred, never silently dropped", 1, ready.deferredOverCapCount)
        assertTrue(ready.legacyLongSchoolCodeWarning)

        // Generate 200 slips + summary page (50 slip pages + 1 summary page = 51 pages)
        val context = RuntimeEnvironment.getApplication()
        val slips = ready.candidatesToProcess.mapIndexed { idx, c ->
            ParentInviteSlipItem(
                childName = if (idx == 0) "श्रीमती अत्यधिक-लंबा-देवनागरी-छात्र-नाम-परीक्षण-1234567890" else c.student.name,
                classSection = c.classSection,
                schoolName = school.name,
                schoolAddress = school.address,
                schoolCodeDisplay = ready.schoolCodeDisplay,
                childCodeDisplay = "WXYZ 2345",
                expiresAtMs = 1_798_600_000_000L,
                expiryDateIst = "30 Dec 2026",
                usesLeft = 4,
                maxUses = 4,
                reusedExistingCode = false
            )
        }
        val out = ByteArrayOutputStream()
        val t0 = System.nanoTime()
        val res = ParentInviteSlipPdfGenerator.generateToStream(
            context = context,
            outputStream = out,
            slips = slips,
            isHindi = true,
            classSectionLabel = "5-A",
            summary = ParentInviteSlipBatchSummary(
                newlyIssuedCount = 200,
                reusedCount = 0,
                deferredOverCapCount = ready.deferredOverCapCount
            ),
            generatedAtMs = 1_798_000_000_000L
        )
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertEquals(200, res.slipCount)
        assertEquals(50, res.slipPageCount)
        assertEquals(1, res.summaryPageCount)
        assertEquals(51, res.totalPageCount)
        assertTrue("200-slip PDF should finish quickly (took ${elapsedMs}ms)", elapsedMs < 30_000L)
        val pdfText = out.toString(Charsets.UTF_8.name())
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.contains("% pages=51"))

        // Empty list edge case (no crash, valid PDF header with summary page)
        val emptyOut = ByteArrayOutputStream()
        val emptyRes = ParentInviteSlipPdfGenerator.generateToStream(
            context = context,
            outputStream = emptyOut,
            slips = emptyList(),
            isHindi = false,
            summary = ParentInviteSlipBatchSummary(newlyIssuedCount = 0, reusedCount = 0),
            generatedAtMs = 1_798_000_000_000L
        )
        assertEquals(0, emptyRes.slipPageCount)
        assertEquals(1, emptyRes.summaryPageCount)
        assertTrue(emptyOut.toString(Charsets.UTF_8.name()).startsWith("%PDF-1.4"))
    }

    @Test
    fun feeDemandSlipPdf_1500StudentsAndEdgeCases_streamsCleanly() {
        val context = RuntimeEnvironment.getApplication()
        val outDir = tempOutDir()
        try {
            val rows = (1..1500).map { idx ->
                val stu = if (idx == 1) {
                    makeStudent(idx, "अत्यधिक लंबा देवनागरी नाम — राघवेंद्र नारायण सिंह चौहान 123456")
                } else {
                    makeStudent(idx, "विद्यार्थी संख्या $idx")
                }
                StudentDuesListRow(
                    schoolDocId = "sch_1",
                    schoolName = school.name,
                    studentDocId = "stu_$idx",
                    student = stu,
                    dueBreakdowns = emptyList(),
                    dueByHead = mapOf(
                        FeeHeadType.TUITION to 125_000,
                        FeeHeadType.TRANSPORT to 15_500
                    ),
                    dueMonths = listOf("Apr", "May", "Jun", "Jul"),
                    totalDueAmount = 140_500,
                    lateFineAmount = 500
                )
            }
            val t0 = System.nanoTime()
            val file = FeeDemandSlipPdfGenerator.generate(
                context = context,
                request = FeeDemandSlipPdfGenerator.Request(
                    school = school,
                    session = "2026-27",
                    asOfDateIso = "2026-12-20",
                    dueDateIso = "2026-12-31",
                    rows = rows,
                    isHindi = true
                ),
                canExport = true,
                outputDir = outDir
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            assertNotNull(file)
            assertTrue(file!!.exists() && file.length() > 0L)
            val text = file.readText(Charsets.UTF_8)
            assertTrue(text.startsWith("%PDF-1.4"))
            assertTrue("Expected 375 pages for 1,500 slips at 4/page", text.contains("% pages=375"))
            assertTrue("1,500-student Demand Slip PDF took ${elapsedMs}ms", elapsedMs < 60_000L)

            // Empty list edge case
            val emptyFile = FeeDemandSlipPdfGenerator.generate(
                context = context,
                request = FeeDemandSlipPdfGenerator.Request(
                    school = school,
                    session = "2026-27",
                    asOfDateIso = "2026-12-20",
                    rows = emptyList(),
                    isHindi = true
                ),
                canExport = true,
                outputDir = outDir
            )
            assertNotNull(emptyFile)
            assertTrue(emptyFile!!.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))

            // Indian ₹ 2-2-3 grouping check
            assertEquals("₹1,25,000", PdfTypographyAndMoneyHelper.money(125_000L))
            assertEquals("₹1,25,45,000", PdfTypographyAndMoneyHelper.money(12_545_000L))
        } finally {
            outDir.deleteRecursively()
        }
    }

    @Test
    fun feeHandoverPdf_5000Receipts_reconcilesAndGeneratesPdf() {
        val context = RuntimeEnvironment.getApplication()
        val outDir = tempOutDir()
        try {
            val modes = PaymentMode.entries
            val receipts = (1..5000).map { idx ->
                val isCancelled = idx % 100 == 0
                val amount = 1000 + (idx % 5) * 250
                FeeReceiptRecord(
                    id = "rcp_$idx",
                    schoolId = "sch_1",
                    session = "2026-27",
                    receiptNumber = "R-${idx.toString().padStart(5, '0')}",
                    deviceNodeCode = "D1",
                    sequenceNo = idx,
                    receiptDateIso = "2026-12-20",
                    studentId = "stu_${(idx % 1500) + 1}",
                    studentName = "छात्र $idx",
                    studentAdmNo = "ADM-$idx",
                    fatherName = "पिता $idx",
                    className = "5",
                    section = "A",
                    rollNo = (idx % 50) + 1,
                    lineItems = listOf(
                        FeeReceiptLineItem(
                            lineId = "l1",
                            lineType = FeeLineItemType.GRID_CELL,
                            monthCode = "DEC",
                            headKey = "TUITION",
                            title = "Tuition Fee",
                            unitPrice = amount,
                            lineGrossAmount = amount,
                            paidAllocated = amount
                        )
                    ),
                    totalBeforeConcession = amount,
                    concessionMode = ConcessionMode.NONE,
                    concessionScope = ConcessionScope.WHOLE_RECEIPT,
                    netPayableAmount = amount,
                    amountPaid = amount,
                    balanceDueOnReceipt = 0,
                    paymentMode = modes[idx % modes.size],
                    status = if (isCancelled) FeeReceiptStatus.CANCELLED else FeeReceiptStatus.ISSUED,
                    receivedByUid = "cashier_${idx % 8}",
                    receivedByName = "कैशियर ${(idx % 8) + 1}",
                    issuedAtMs = 1_797_700_000_000L + idx * 1000L,
                    cancelledAtMs = if (isCancelled) 1_797_800_000_000L else 0L,
                    cancelReason = if (isCancelled) "गलत प्रविष्टि" else ""
                )
            }

            val t0 = System.nanoTime()
            val report = FeeHandoverReportEngine.buildReport(
                receipts = receipts,
                schoolId = "sch_1",
                session = "2026-27",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-31"
            )
            assertTrue("5,000-receipt report must reconcile", report.isReconciled)
            assertEquals(4950, report.activeReceipts.size)
            assertEquals(50, report.cancelledReceipts.size)

            val file = FeeHandoverPdfGenerator.generate(
                context = context,
                school = school,
                report = report,
                isHindi = true,
                canExport = true,
                outputDir = outDir
            )
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            assertNotNull(file)
            assertTrue(file!!.exists() && file.length() > 0L)
            assertTrue(file.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
            assertTrue("5,000-receipt Handover report+PDF took ${elapsedMs}ms", elapsedMs < 30_000L)

            // Empty report edge case
            val emptyReport = FeeHandoverReportEngine.buildReport(
                receipts = emptyList(),
                schoolId = "sch_1",
                session = "2026-27",
                startDateIso = "2026-12-01",
                endDateIso = "2026-12-31"
            )
            val emptyFile = FeeHandoverPdfGenerator.generate(
                context = context,
                school = school,
                report = emptyReport,
                isHindi = false,
                canExport = true,
                outputDir = outDir
            )
            assertNotNull(emptyFile)
            assertTrue(emptyFile!!.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
        } finally {
            outDir.deleteRecursively()
        }
    }

    @Test
    fun cashBookVoucherPdf_longDevanagariAndHighAmount_succeedsInHindiAndEnglish() {
        val context = RuntimeEnvironment.getApplication()
        val outDir = tempOutDir()
        try {
            val entry = CashBookEntryRecord(
                id = "cb_voucher_0001",
                schoolId = "sch_1",
                dateIso = "2026-12-20",
                entryType = CashBookEntryType.EXPENSE,
                category = "भवन मरम्मत एवं रखरखाव",
                amount = 12_545_000,
                paymentMode = PaymentMode.CHEQUE,
                note = "यह एक बहुत लंबा देवनागरी विवरण है जिसमें संख्याएँ 1234567890 और विशेष चिह्न शामिल हैं — विद्यालय भवन की छत एवं विद्युत कार्य हेतु भुगतान।"
            )
            val hiFile = CashBookVoucherPdfGenerator.generate(
                context = context,
                school = school,
                entry = entry,
                isHindi = true,
                canExport = true,
                outputDir = outDir
            )
            val enFile = CashBookVoucherPdfGenerator.generate(
                context = context,
                school = school,
                entry = entry,
                isHindi = false,
                canExport = true,
                outputDir = outDir
            )
            assertNotNull(hiFile)
            assertNotNull(enFile)
            assertTrue(hiFile!!.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
            assertTrue(enFile!!.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
            assertTrue(IndianAmountInWords.convertNumber(12_545_000L, isHindi = true).contains("करोड़"))
            assertTrue(IndianAmountInWords.convertNumber(12_545_000L, isHindi = false).contains("Crore"))
        } finally {
            outDir.deleteRecursively()
        }
    }

    @Test
    fun csvFormatters_5000Rows_formulaInjectionGuardAndUtf8Bom() {
        // Formula injection neutralization checks
        assertEquals("'=SUM(A1:A2)", MoneyCsvFormatter.cell("=SUM(A1:A2)"))
        assertEquals("'+1+2", MoneyCsvFormatter.cell("+1+2"))
        assertEquals("'-cmd|'/C calc'!A0", MoneyCsvFormatter.cell("-cmd|'/C calc'!A0"))
        assertEquals("'@SUM(1)", MoneyCsvFormatter.cell("@SUM(1)"))
        assertTrue(MoneyCsvFormatter.cell("\t=1").startsWith("'"))
        assertTrue(MoneyCsvFormatter.cell("\r=1").startsWith("'"))
        assertEquals("-125.00", MoneyCsvFormatter.cell("-125.00"))

        val header = listOf("Name", "Note", "Amount")
        val rows = (1..5000).map { idx ->
            listOf(
                (if (idx == 1) "=EVIL($idx)" else "छात्र $idx") to false,
                (if (idx == 2) "+HACK" else "विवरण, \"कोट\" $idx") to false,
                MoneyCsvFormatter.formatPaiseDecimal((idx * 100L) + 50L) to true
            )
        }
        val doc = MoneyCsvFormatter.buildTypedDocument(header, rows)
        assertTrue(doc.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertTrue(doc.contains("'=EVIL(1)"))
        assertTrue(doc.contains("'+HACK"))
        assertTrue(doc.contains("\"विवरण, \"\"कोट\"\" 3\""))
        assertEquals(5001, doc.trimEnd('\r', '\n').lines().size)

        // Empty CSV still carries BOM + header
        val emptyDoc = MoneyCsvFormatter.buildDocument(header, emptyList())
        assertTrue(emptyDoc.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertEquals(1, emptyDoc.trimEnd('\r', '\n').lines().size)

        // SalaryPayoutCsvEngine with 500 records + formula-injection staff name
        val salaryRecords = (1..500).map { idx ->
            SalaryMonthlyRecord(
                id = "sal_$idx",
                schoolId = "sch_1",
                yearMonth = "2026-12",
                staffId = "st_$idx",
                staffName = if (idx == 1) "=SUM(1,2)" else if (idx == 2) "@teacher" else "शिक्षक $idx",
                designation = "Teacher",
                netPayableRs = if (idx == 500) 0 else 25_000,
                status = if (idx == 499) SalaryPaymentStatus.PAID else SalaryPaymentStatus.PENDING
            )
        }
        val payout = SalaryPayoutCsvEngine.buildPayoutCsv(
            records = salaryRecords,
            schoolId = "sch_1",
            yearMonth = "2026-12",
            schoolName = "=BadSchool",
            canExportSalary = true
        )
        assertEquals(498, payout.rows.size)
        assertEquals(1, payout.excludedPaidCount)
        assertEquals(1, payout.excludedZeroCount)
        assertTrue(payout.missingBankFieldsNotice)
        assertTrue(payout.csvContent.startsWith(MoneyCsvFormatter.UTF8_BOM))
        assertTrue(payout.csvContent.contains("'=SUM(1,2)"))
        assertTrue(payout.csvContent.contains("'@teacher"))
        assertFalse("School name must not stay unguarded if formula", payout.csvContent.contains(",=BadSchool"))
    }
}

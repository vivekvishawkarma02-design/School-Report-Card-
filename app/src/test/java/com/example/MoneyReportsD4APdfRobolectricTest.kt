package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryStatus
import com.example.domain.CashBookEntryType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.FeeHandoverReportEngine
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.PaymentMode
import com.example.domain.StudentDuesListRow
import com.example.util.CashBookVoucherPdfGenerator
import com.example.util.FeeDemandSlipPdfGenerator
import com.example.util.FeeHandoverPdfGenerator
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Robolectric PDF tests for D4-A:
 * - Handover PDF with Devanagari names + ₹1,25,000 grouping
 * - Payment Voucher PDF (Hindi & English) with ₹1,25,000 in digits & words
 * - 4-up A4 Demand Slip PDF with Devanagari names + permission denial test
 * - 1,600-student (400 pages) streaming Demand Slip speed/memory sanity test
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi", shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoneyReportsD4APdfRobolectricTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val school = SchoolEntity(
        id = 1L,
        name = "श्री सरस्वती विद्या मंदिर",
        address = "स्टेशन रोड, लखनऊ",
        mobile = "9876543210",
        email = "office@vidya.example",
        active = true
    )

    @Test
    fun handoverPdfGeneratesAndRespectsPermission() {
        val r = FeeReceiptRecord(
            id = "r1",
            schoolId = "sch_1",
            session = "2026-27",
            receiptNumber = "R-1001",
            deviceNodeCode = "D1",
            sequenceNo = 1,
            receiptDateIso = "2026-04-12",
            studentId = "s1",
            studentName = "आयुष श्रीवास्तव",
            studentAdmNo = "A101",
            fatherName = "राजेश श्रीवास्तव",
            className = "10",
            section = "A",
            rollNo = 12,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "l1",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = "TUITION",
                    title = "वार्षिक शिक्षण शुल्क",
                    quantity = 1,
                    unitPrice = 125_000,
                    lineGrossAmount = 125_000,
                    concessionAllocated = 0,
                    netPayableOnLine = 125_000,
                    paidAllocated = 125_000,
                    balanceDueAfterLine = 0
                )
            ),
            totalBeforeConcession = 125_000,
            concessionMode = ConcessionMode.NONE,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            netPayableAmount = 125_000,
            amountPaid = 125_000,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.CASH,
            receivedByUid = "u1",
            receivedByName = "रामेश्वर प्रसाद",
            issuedAtMs = 1_712_900_000_000L,
            status = FeeReceiptStatus.ISSUED
        )
        val report = FeeHandoverReportEngine.buildReport(
            receipts = listOf(r),
            schoolId = "sch_1",
            session = "2026-27",
            startDateIso = "2026-04-01",
            endDateIso = "2026-04-30"
        )
        val denied = FeeHandoverPdfGenerator.generate(context, school, report, isHindi = true, canExport = false)
        assertNull(denied)

        val file = FeeHandoverPdfGenerator.generate(context, school, report, isHindi = true, canExport = true)
        assertNotNull(file)
        assertTrue(file!!.exists() && file.length() > 0L)
        file.delete()
    }

    @Test
    fun paymentVoucherPdfGeneratesWithHindiAndEnglish() {
        val entry = CashBookEntryRecord(
            id = "cb_exp_000125",
            schoolId = "sch_1",
            dateIso = "2026-04-12",
            entryType = CashBookEntryType.EXPENSE,
            category = "पुस्तकालय एवं फर्नीचर",
            amount = 125_000,
            paymentMode = PaymentMode.CHEQUE,
            note = "नए कक्षा कक्ष हेतु मेज़-कुर्सी खरीद",
            status = CashBookEntryStatus.ACTIVE,
            approvedByAdminName = "प्रधानाचार्य",
            createdAtMs = 1_712_900_000_000L
        )
        assertNull(CashBookVoucherPdfGenerator.generate(context, school, entry, isHindi = true, canExport = false))

        val hiFile = CashBookVoucherPdfGenerator.generate(context, school, entry, isHindi = true, canExport = true)
        assertNotNull(hiFile)
        assertTrue(hiFile!!.exists() && hiFile.length() > 0L)
        hiFile.delete()

        val enFile = CashBookVoucherPdfGenerator.generate(context, school, entry, isHindi = false, canExport = true)
        assertNotNull(enFile)
        assertTrue(enFile!!.exists() && enFile.length() > 0L)
        enFile.delete()
    }

    @Test
    fun demandSlips4UpHandles1600StudentsFastAndRespectsPermission() {
        val sampleRows = List(1600) { idx ->
            val roll = (idx % 50) + 1
            val cls = "Class ${(idx / 50) + 1}"
            val st = StudentEntity(
                id = (idx + 1).toLong(),
                schoolId = 1L,
                session = "2026-27",
                name = if (idx % 2 == 0) "आन्या सिंह #$idx" else "Student $idx",
                fatherName = "अभिभावक #$idx",
                motherName = "माता #$idx",
                dob = "2015-05-10",
                mobile = "9876543210",
                address = "लखनऊ",
                className = cls,
                section = "A",
                rollNo = roll,
                admNo = "ADM-${1000 + idx}"
            )
            StudentDuesListRow(
                schoolDocId = "sch_1",
                schoolName = school.name,
                studentDocId = "stu_$idx",
                student = st,
                dueBreakdowns = emptyList(),
                dueByHead = mapOf(
                    FeeHeadType.TUITION to 120_000,
                    FeeHeadType.TRANSPORT to 5_000
                ),
                dueMonths = listOf("Apr", "May"),
                totalDueAmount = 125_000,
                lateFineAmount = 0,
                totalWithLateFineAmount = 125_000
            )
        }
        val req = FeeDemandSlipPdfGenerator.Request(
            school = school,
            session = "2026-27",
            asOfDateIso = "2026-04-12",
            dueDateIso = "2026-04-20",
            rows = sampleRows,
            isHindi = true
        )
        assertNull(FeeDemandSlipPdfGenerator.generate(context, req, canExport = false))

        val startMs = System.currentTimeMillis()
        val file = FeeDemandSlipPdfGenerator.generate(context, req, canExport = true)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertNotNull(file)
        assertTrue(file!!.exists() && file.length() > 0L)
        // Sanity check: streaming 400 pages (1,600 slips) should complete cleanly well under 30s
        assertTrue("4-up Demand Slip 1600 students took too long: ${elapsedMs}ms", elapsedMs < 30_000L)
        file.delete()
    }
}

package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.BulkImportExecutionReport
import com.example.domain.BulkImportPreviewRow
import com.example.domain.CashBookDayClosingRecord
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.CertificateStatus
import com.example.domain.CertificateType
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeHeadType
import com.example.domain.FeeLineItemType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.ImportRowAction
import com.example.domain.ImportRowEditableValues
import com.example.domain.ImportRowProblem
import com.example.domain.ImportRowProblemKind
import com.example.domain.OptionalFeeCatalogueItem
import com.example.domain.PaymentMode
import com.example.domain.PromotionDecision
import com.example.domain.PromotionRecord
import com.example.domain.ResultStatus
import com.example.domain.SalaryComponentItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryPaymentStatus
import com.example.domain.SalaryRuleConfig
import com.example.domain.SalarySlipPageSize
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StockItemSummary
import com.example.domain.TransportMonthlyProfitLossReport
import com.example.domain.TransportVehicleCostSummary
import com.example.util.AdmissionFormPdfBundle
import com.example.util.CashBookDayBookPdfBundle
import com.example.util.CertificatePdfBundle
import com.example.util.CertificatesAndCashBookPdfGenerator
import com.example.util.ExamTimetablePdfBundle
import com.example.util.ExamsStockTransportPdfGenerator
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.FeeReceiptPdfBundle
import com.example.util.PromotionRegisterPdfBundle
import com.example.util.SalaryMonthSummaryPdfBundle
import com.example.util.SalaryPdfGenerator
import com.example.util.SalarySlipPdfBundle
import com.example.util.SessionPromotionAndImportPdfGenerator
import com.example.util.StockReportPdfBundle
import com.example.util.TransportMonthlySummaryPdfBundle
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.io.OutputStream

/**
 * Custom Robolectric shadow for [PdfDocument] so `generate*Pdf(context, ...)` writes real
 * Canvas-rendered pages without hitting unimplemented native Skia PDF JNI in Robolectric JVM.
 */
@Implements(PdfDocument::class)
class ShadowWorkingPdfDocument {
    private val finishedPages = mutableListOf<PdfDocument.PageInfo>()
    private val bitmaps = mutableListOf<Bitmap>()
    private var open = true

    @Implementation
    fun __constructor__() {
        open = true
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        check(open) { "document is closed!" }
        val bmp = Bitmap.createBitmap(
            pageInfo.pageWidth.coerceAtLeast(1),
            pageInfo.pageHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        bmp.eraseColor(Color.WHITE)
        bitmaps += bmp
        val canvas = Canvas(bmp)
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        ctor.isAccessible = true
        return ctor.newInstance(canvas, pageInfo)
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        finishedPages += page.info
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        val body = buildString {
            append("%PDF-1.4\n")
            finishedPages.forEachIndexed { idx, info ->
                append("${idx + 1} 0 obj << /Type /Page /MediaBox [0 0 ${info.pageWidth} ${info.pageHeight}] >> endobj\n")
            }
            append("% pages=${finishedPages.size}\n")
            append("%%EOF\n")
        }
        out.write(body.toByteArray(Charsets.UTF_8))
    }

    @Implementation
    fun close() {
        open = false
        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        bitmaps.clear()
    }
}

/**
 * Robolectric file-output verification covering `generate*Pdf(context, ...)` across all 6 migrated
 * D2-A generators with Hindi text and Indian-grouped lakh/crore amounts.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfSixGeneratorsFileRobolectricTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val hindiSchool = SchoolEntity(
        id = 1L,
        name = "श्री सरस्वती विद्या मंदिर",
        address = "स्टेशन रोड, लखनऊ",
        mobile = "9876543210",
        email = "office@vidyamandir.example",
        active = true
    )

    private val hindiStudent = StudentEntity(
        id = 101L,
        schoolId = 1L,
        session = "2026-2027",
        admNo = "ADM-125",
        name = "आर्यन शर्मा",
        fatherName = "श्री राजेश विश्वकर्मा",
        motherName = "श्रीमती सुनीता देवी",
        dob = "15-04-2016",
        mobile = "9876543210",
        secondMobile = "9123456789",
        address = "123 गांधी नगर, जयपुर",
        className = "5th",
        section = "A",
        rollNo = 7,
        admissionDate = "01-04-2026",
        usesTransport = true,
        transportRouteName = "उत्तर बस मार्ग",
        transportMonthlyAmount = 125000
    )

    private fun assertPdfFileWritten(file: File, label: String) {
        assertTrue("$label should exist: ${file.absolutePath}", file.exists())
        assertTrue("$label should be non-empty (${file.length()} B)", file.length() > 80L)
        assertTrue("$label should start with %PDF", file.readText().startsWith("%PDF"))
    }

    @Test
    fun allSixMigratedGeneratorsWritePdfFilesCleanly() {
        val receipt = FeeReceiptRecord(
            id = "rcp_legacy_1",
            schoolId = "sch_1",
            session = "2026-2027",
            receiptNumber = "RCP-2627-D2A-0001",
            deviceNodeCode = "D2A",
            sequenceNo = 1,
            receiptDateIso = "2026-12-17",
            studentId = "stu_101",
            studentName = hindiStudent.name,
            studentAdmNo = hindiStudent.admNo,
            fatherName = hindiStudent.fatherName,
            className = hindiStudent.className,
            section = hindiStudent.section,
            rollNo = hindiStudent.rollNo,
            lineItems = listOf(
                FeeReceiptLineItem(
                    lineId = "LI_1",
                    lineType = FeeLineItemType.GRID_CELL,
                    monthCode = "APR",
                    headKey = FeeHeadType.TUITION.key,
                    title = "वार्षिक शिक्षण शुल्क",
                    quantity = 1,
                    unitPrice = 1234567,
                    lineGrossAmount = 1234567,
                    concessionAllocated = 125000,
                    paidAllocated = 1109567
                )
            ),
            totalBeforeConcession = 1234567,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 125000,
            netPayableAmount = 1109567,
            amountPaid = 1109567,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "u1",
            receivedByName = "श्रीमती सुनीता देवी",
            issuedAtMs = 1797465600000L
        )

        // 1. FeeAndStudentPdfGenerator
        assertPdfFileWritten(
            FeeAndStudentPdfGenerator.generateFeeReceiptPdf(
                context,
                FeeReceiptPdfBundle(hindiSchool, receipt, totalStudentRemainingDueAfterReceipt = 125000)
            ),
            "FeeReceiptPdf"
        )

        // 2. StudentAdmissionFormPdfGenerator
        assertPdfFileWritten(
            FeeAndStudentPdfGenerator.generateAdmissionFormPdf(
                context,
                AdmissionFormPdfBundle(hindiSchool, "2026-2027", hindiStudent)
            ),
            "AdmissionFormPdf"
        )

        // 3. CertificatesAndCashBookPdfGenerator
        assertPdfFileWritten(
            CertificatesAndCashBookPdfGenerator.generateCertificatePdf(
                context,
                CertificatePdfBundle(
                    school = hindiSchool,
                    certificate = SchoolCertificateRecord(
                        id = "c1",
                        schoolId = "sch_1",
                        session = "2026-2027",
                        certificateType = CertificateType.TC,
                        certificateNumber = "TC-2627-D2A-0001",
                        deviceNodeCode = "D2A",
                        sequenceNo = 1,
                        issueDateIso = "2026-12-17",
                        studentId = "stu_101",
                        studentName = hindiStudent.name,
                        studentAdmNo = hindiStudent.admNo,
                        fatherName = hindiStudent.fatherName,
                        motherName = hindiStudent.motherName,
                        dob = "15-04-2016",
                        className = hindiStudent.className,
                        section = hindiStudent.section,
                        rollNo = hindiStudent.rollNo,
                        admissionDate = "01-04-2022",
                        reasonForLeaving = "स्थानांतरण",
                        lastAttendanceDateIso = "2026-12-15",
                        conduct = "उत्तम",
                        status = CertificateStatus.ISSUED,
                        issuedByUid = "u1",
                        issuedByName = "प्रधानाचार्य",
                        issuedAtMs = 1797465600000L
                    )
                )
            ),
            "CertificatePdf"
        )
        val daySummary = CashBookEngine.computeDaySummary(
            schoolId = "sch_1",
            dateIso = "2026-12-17",
            feeReceipts = listOf(receipt),
            entries = listOf(
                CashBookEntryRecord(
                    id = "cb1",
                    schoolId = "sch_1",
                    dateIso = "2026-12-17",
                    entryType = CashBookEntryType.EXPENSE,
                    category = "भवन निर्माण",
                    amount = 125000,
                    paymentMode = PaymentMode.UPI,
                    note = "राशि भुगतान",
                    createdByUid = "u1",
                    createdByName = "प्रधानाचार्य",
                    createdAtMs = 1797465600000L
                )
            ),
            dayClosings = emptyList<CashBookDayClosingRecord>(),
            settings = CashBookSettingsConfig.buildDefault("sch_1")
        )
        assertPdfFileWritten(
            CertificatesAndCashBookPdfGenerator.generateCashBookDayBookPdf(
                context,
                CashBookDayBookPdfBundle(hindiSchool, daySummary)
            ),
            "CashBookDayBookPdf"
        )

        // 4. SalaryPdfGenerator
        val salRec = SalaryMonthlyRecord(
            id = "s1",
            schoolId = "sch_1",
            yearMonth = "2026-12",
            staffId = "t1",
            staffName = "श्रीमती सुनीता देवी",
            designation = "वरिष्ठ शिक्षिका",
            joiningDateIso = "2020-07-01",
            workingDaysInMonth = 26,
            presentDays = 25,
            basicSalaryRs = 100000,
            allowances = listOf(SalaryComponentItem("a1", "भत्ता", 25000)),
            totalAllowancesRs = 25000,
            grossEarningsRs = 125000,
            netPayableRs = 125000,
            status = SalaryPaymentStatus.PAID,
            paidDateIso = "2026-12-17",
            paymentMode = PaymentMode.UPI
        )
        assertPdfFileWritten(
            SalaryPdfGenerator.generateSalarySlipPdf(
                context,
                SalarySlipPdfBundle(hindiSchool, salRec, SalaryRuleConfig("sch_1"), pageSize = SalarySlipPageSize.A4)
            ),
            "SalarySlipPdf"
        )
        assertPdfFileWritten(
            SalaryPdfGenerator.generateSalaryMonthSummaryPdf(
                context,
                SalaryMonthSummaryPdfBundle(hindiSchool, "2026-12", listOf(salRec), SalaryRuleConfig("sch_1"))
            ),
            "SalaryMonthSummaryPdf"
        )

        // 5. ExamsStockTransportPdfGenerator
        assertPdfFileWritten(
            ExamsStockTransportPdfGenerator.generateClassTimetablePdf(
                context,
                ExamTimetablePdfBundle(
                    hindiSchool,
                    ExamScheduleRecord("e1", "sch_1", "2026-2027", ExamCategoryType.HALF_YEARLY, "अर्धवार्षिक परीक्षा"),
                    "5th",
                    listOf(ExamScheduleEntry("e1", "5th", "गणित", "2026-12-17", "09:00", "12:00", 100))
                )
            ),
            "ExamTimetablePdf"
        )
        assertPdfFileWritten(
            ExamsStockTransportPdfGenerator.generateStockReportPdf(
                context,
                StockReportPdfBundle(
                    hindiSchool,
                    "2026-2027",
                    "2026-12-17",
                    listOf(
                        StockItemSummary(
                            OptionalFeeCatalogueItem("it_1", "गणवेश", 1250),
                            10, 10, 5, 0, 0, 15, false, 125000, 1234567
                        )
                    )
                )
            ),
            "StockReportPdf"
        )
        assertPdfFileWritten(
            ExamsStockTransportPdfGenerator.generateTransportMonthlySummaryPdf(
                context,
                TransportMonthlySummaryPdfBundle(
                    hindiSchool,
                    "2026-12-17",
                    TransportMonthlyProfitLossReport(
                        hindiSchool.name, "2026-2027", "DEC", "2026-12",
                        listOf(TransportVehicleCostSummary("r1", "उत्तर मार्ग", "UP-32-T-4455", "Bus", 1234567, 125000, 1109567, 25000, 100000, 1)),
                        0, 1234567, 125000, 1109567, 25000, 100000
                    )
                )
            ),
            "TransportMonthlySummaryPdf"
        )

        // 6. SessionPromotionAndImportPdfGenerator
        assertPdfFileWritten(
            SessionPromotionAndImportPdfGenerator.generatePromotionRegisterPdf(
                context,
                PromotionRegisterPdfBundle(
                    school = hindiSchool,
                    fromSession = "2025-2026",
                    toSession = "2026-2027",
                    className = "5th",
                    records = listOf(
                        PromotionRecord(
                            id = "p1", schoolId = "sch_1", transitionId = "tr_1",
                            fromSession = "2025-2026", toSession = "2026-2027",
                            oldStudentDocId = "o1", newStudentDocId = "n1",
                            admNo = hindiStudent.admNo, studentName = hindiStudent.name,
                            fatherName = hindiStudent.fatherName, mobile = hindiStudent.mobile,
                            fromClassName = "5th", fromSection = "A", fromRollNo = 7,
                            toClassName = "6th", toSection = "A", toRollNo = 7,
                            annualPercent = 88.5, annualResultStatus = ResultStatus.PASS,
                            decision = PromotionDecision.PROMOTED, isAlumni = false,
                            carriedForwardDueRs = 125000
                        )
                    ),
                    confirmedByName = "प्रधानाचार्य",
                    confirmedAtMs = 1797465600000L
                )
            ),
            "PromotionRegisterPdf"
        )
        val importRow = BulkImportPreviewRow(
            rowNumber = 2,
            values = ImportRowEditableValues(name = hindiStudent.name, className = "5th", section = "A"),
            normalizedMobile = "+919876543210",
            normalizedSecondMobile = "",
            problems = listOf(ImportRowProblem(ImportRowProblemKind.INVALID_MOBILE, "अमान्य मोबाइल संख्या", isBlocking = true)),
            action = ImportRowAction.ERROR
        )
        assertPdfFileWritten(
            SessionPromotionAndImportPdfGenerator.generateBulkImportReportPdf(
                context,
                BulkImportExecutionReport(
                    schoolName = hindiSchool.name,
                    session = "2026-2027",
                    fileName = "students.csv",
                    totalRows = 1, addedCount = 0, updatedCount = 0, skippedCount = 0, errorCount = 1,
                    updateMatchingEnabled = false,
                    actorName = "प्रधानाचार्य",
                    importedAtMs = 1797465600000L,
                    rows = listOf(importRow)
                )
            ),
            "BulkImportReportPdf"
        )
        assertPdfFileWritten(
            SessionPromotionAndImportPdfGenerator.generateBulkImportErrorReportPdf(
                context, hindiSchool.name, "2026-2027", "students.csv", listOf(importRow)
            ),
            "BulkImportErrorReportPdf"
        )
    }
}

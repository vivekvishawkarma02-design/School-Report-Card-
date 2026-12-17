package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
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
import com.example.domain.TransportDuesSummary
import com.example.domain.TransportMonthDueStudentRow
import com.example.domain.TransportMonthlyProfitLossReport
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportRouteSummary
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.domain.TransportVehicleCostSummary
import com.example.util.AdmissionFormPdfBundle
import com.example.util.CashBookDayBookPdfBundle
import com.example.util.CashBookMonthSummaryPdfBundle
import com.example.util.CertificatePdfBundle
import com.example.util.CertificatesAndCashBookPdfGenerator
import com.example.util.DuesListPdfBundle
import com.example.util.ExamTimetablePdfBundle
import com.example.util.ExamsStockTransportPdfGenerator
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.FeeReceiptPdfBundle
import com.example.util.PdfTypographyAndMoneyHelper
import com.example.util.PromotionRegisterPdfBundle
import com.example.util.SalaryMonthSummaryPdfBundle
import com.example.util.SalaryPdfGenerator
import com.example.util.SalarySlipPdfBundle
import com.example.util.SessionPromotionAndImportPdfGenerator
import com.example.util.StockReportPdfBundle
import com.example.util.TransportDuesPdfBundle
import com.example.util.TransportMonthlySummaryPdfBundle
import com.example.util.TransportRoutePdfBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfTypographyAndMoneyHelperTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val hindiSchool = SchoolEntity(
        id = 1L,
        name = "श्री सरस्वती विद्या मंदिर / Demo Public School",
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
        transportRouteId = "troute_1",
        transportRouteName = "उत्तर बस मार्ग",
        transportStopName = "मुख्य बाज़ार",
        transportMonthlyAmount = 125000
    )

    @Test
    fun indianMoneyGroupingAndPlainFormattingAreExact() {
        assertEquals("₹1,25,000", PdfTypographyAndMoneyHelper.money(125000))
        assertEquals("₹12,34,567", PdfTypographyAndMoneyHelper.money(1234567))
        assertEquals("₹999", PdfTypographyAndMoneyHelper.money(999))
        assertEquals("₹0", PdfTypographyAndMoneyHelper.money(0))
        assertEquals("-₹1,250", PdfTypographyAndMoneyHelper.money(-1250))
        assertEquals("₹12,34,56,789", PdfTypographyAndMoneyHelper.money(12_34_56_789L))
        assertEquals("+₹1,25,000", PdfTypographyAndMoneyHelper.money(125000, showPlusSign = true))
        assertEquals("-₹1,250", PdfTypographyAndMoneyHelper.money(-1250, showPlusSign = true))

        assertEquals("1,25,000", PdfTypographyAndMoneyHelper.moneyPlain(125000))
        assertEquals("12,34,567", PdfTypographyAndMoneyHelper.moneyPlain(1234567))
        assertEquals("0", PdfTypographyAndMoneyHelper.moneyPlain(0))
        assertEquals("-1,250", PdfTypographyAndMoneyHelper.moneyPlain(-1250))
    }

    @Test
    fun istDateAndDateTimeUseAsiaKolkataDeterministically() {
        val dec17IstMidnight = ZonedDateTime.of(2026, 12, 17, 0, 0, 0, 0, ZoneId.of("Asia/Kolkata"))
            .toInstant()
            .toEpochMilli()
        assertEquals("17 Dec 2026", PdfTypographyAndMoneyHelper.istDate(dec17IstMidnight))

        // 20:00 UTC on Dec 16 is 01:30 AM IST on Dec 17
        val dec16LateUtc = ZonedDateTime.of(2026, 12, 16, 20, 0, 0, 0, ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        assertEquals("17 Dec 2026", PdfTypographyAndMoneyHelper.istDate(dec16LateUtc))
        assertEquals("17 Dec 2026, 01:30 AM", PdfTypographyAndMoneyHelper.istDateTime(dec16LateUtc))

        assertEquals("17 Dec 2026", PdfTypographyAndMoneyHelper.istDateFromIso("2026-12-17"))
        assertEquals("17 Dec 2026", PdfTypographyAndMoneyHelper.istDateFromIso("17-12-2026"))
        assertEquals("", PdfTypographyAndMoneyHelper.istDate(0L))
        assertEquals("", PdfTypographyAndMoneyHelper.istDateTime(-5L))
    }

    @Test
    fun typefaceFallbackAndHindiWrapNeverCrashOrSplitGraphemes() {
        val nullReg = PdfTypographyAndMoneyHelper.regular(null)
        val nullBold = PdfTypographyAndMoneyHelper.bold(null)
        assertNotNull(nullReg)
        assertNotNull(nullBold)

        val loadedReg = PdfTypographyAndMoneyHelper.regular(context)
        val loadedBold = PdfTypographyAndMoneyHelper.bold(context)
        assertNotNull(loadedReg)
        assertNotNull(loadedBold)

        val paint = PdfTypographyAndMoneyHelper.paint(context, sizePx = 12f, bold = false, color = Color.BLACK)
        val sentence = "श्रीमती सुनीता देवी कक्षा ५ अ की छात्राओं का शुल्क विवरण और क्षत्रिय ज्ञानेश्वर श्रीवास्तव"
        val wrapped = PdfTypographyAndMoneyHelper.wrap(sentence, paint, maxWidth = 140f)
        assertTrue("Hindi wrap must return multiple lines for narrow width", wrapped.size >= 2)
        assertTrue("No wrapped line should be blank", wrapped.all { it.isNotBlank() })
        assertEquals(sentence, wrapped.joinToString(" "))

        // Narrow width forcing intra-word split must never leave combining mark / virama at start or end
        val singleConjunctWord = "श्रीकृष्णाचार्यविश्वकर्मा"
        val forcedSplit = PdfTypographyAndMoneyHelper.wrap(singleConjunctWord, paint, maxWidth = 42f)
        assertEquals(singleConjunctWord, forcedSplit.joinToString(""))
        for (line in forcedSplit) {
            assertTrue("Line should not start with Devanagari combining mark: '$line'", !isDevanagariCombiningMark(line.first()))
            assertTrue("Line should not end with Devanagari virama (halant): '$line'", line.last() != '\u094D')
        }

        val fitted = PdfTypographyAndMoneyHelper.fitText(singleConjunctWord, paint, maxWidth = 64f)
        assertTrue(fitted.endsWith("..."))
        val prefix = fitted.removeSuffix("...")
        if (prefix.isNotEmpty()) {
            assertTrue("fitText prefix must not end with virama (halant)", prefix.last() != '\u094D')
        }
    }

    @Test
    fun migratedGeneratorsUseHelperAndHaveZeroRawRupeeOrDefaultTypeface() {
        val utilDir = resolveUtilDir()
        val migratedFiles = listOf(
            "FeeAndStudentPdfGenerator.kt",
            "StudentAdmissionFormPdfGenerator.kt",
            "CertificatesAndCashBookPdfGenerator.kt",
            "SalaryPdfGenerator.kt",
            "ExamsStockTransportPdfGenerator.kt",
            "SessionPromotionAndImportPdfGenerator.kt"
        )
        val forbiddenTokens = listOf(
            "\"₹$",
            "\"₹\${",
            "\"Rs.",
            "\"Rs ",
            "Typeface.create(Typeface.DEFAULT"
        )
        val violations = mutableListOf<String>()

        for (fileName in migratedFiles) {
            val file = File(utilDir, fileName)
            assertTrue("Expected migrated PDF file to exist: ${file.absolutePath}", file.isFile)
            val content = file.readText()
            if (!content.contains("PdfTypographyAndMoneyHelper")) {
                violations += "$fileName: missing PdfTypographyAndMoneyHelper reference"
            }
            content.lineSequence().forEachIndexed { idx, line ->
                for (token in forbiddenTokens) {
                    if (line.contains(token)) {
                        violations += "$fileName:${idx + 1}: forbidden token [$token]"
                    }
                }
            }
        }
        if (violations.isNotEmpty()) {
            fail("Migrated PDF source-scan violations:\n" + violations.joinToString("\n"))
        }
    }

    @Test
    fun allSixMigratedGeneratorsRenderPreviewsWithHindiAndPreserveMathTotals() {
        // 1. FeeAndStudentPdfGenerator (Fee Receipt + Dues List with Hindi names + ₹1,25,000 / ₹12,34,567)
        val lineItems = listOf(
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
        )
        val expectedNetPayable = lineItems.sumOf { it.lineGrossAmount } - lineItems.sumOf { it.concessionAllocated }
        val receipt = FeeReceiptRecord(
            id = "rcp_d2a_1",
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
            lineItems = lineItems,
            totalBeforeConcession = 1234567,
            concessionMode = ConcessionMode.RUPEES,
            concessionScope = ConcessionScope.WHOLE_RECEIPT,
            concessionAmount = 125000,
            concessionRemark = "छात्रवृत्ति / Merit",
            concessionGivenByName = "प्रधानाचार्य",
            netPayableAmount = expectedNetPayable,
            amountPaid = expectedNetPayable,
            balanceDueOnReceipt = 0,
            paymentMode = PaymentMode.UPI,
            status = FeeReceiptStatus.ISSUED,
            receivedByUid = "u1",
            receivedByName = "श्रीमती सुनीता देवी",
            issuedAtMs = 1797465600000L
        )
        val receiptBundle = FeeReceiptPdfBundle(
            school = hindiSchool,
            receipt = receipt,
            totalStudentRemainingDueAfterReceipt = 125000
        )
        verifyRenderedPreview(
            FeeAndStudentPdfGenerator.renderFeeReceiptPreviewBitmap(receiptBundle, scale = 1, context = context),
            "FeeReceiptPreview"
        )
        assertEquals(1109567, receipt.netPayableAmount)

        // 2. StudentAdmissionFormPdfGenerator
        val admBundle = AdmissionFormPdfBundle(
            school = hindiSchool,
            session = "2026-2027",
            student = hindiStudent,
            siblingNamesSummary = "अन्वेशा शर्मा (3rd-B)"
        )
        verifyRenderedPreview(
            FeeAndStudentPdfGenerator.renderAdmissionFormPreviewBitmap(admBundle, scale = 1, context = context),
            "StudentAdmissionFormPreview"
        )

        // 3. CertificatesAndCashBookPdfGenerator
        val certBundle = CertificatePdfBundle(
            school = hindiSchool,
            certificate = SchoolCertificateRecord(
                id = "cert_d2a",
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
                promotionStatus = "कक्षा 6 में प्रोन्नत",
                feeDuesStatus = "सभी शुल्क जमा",
                status = CertificateStatus.ISSUED,
                issuedByUid = "u1",
                issuedByName = "प्रधानाचार्य",
                issuedAtMs = 1797465600000L
            )
        )
        verifyRenderedPreview(
            CertificatesAndCashBookPdfGenerator.renderCertificatePreviewBitmap(certBundle, scale = 1, context = context),
            "CertificatePreview"
        )

        val settings = CashBookSettingsConfig.buildDefault("sch_1").copy(defaultOpeningBalanceRs = 125000)
        val cashEntry = CashBookEntryRecord(
            id = "cb_d2a_1",
            schoolId = "sch_1",
            dateIso = "2026-12-17",
            entryType = CashBookEntryType.EXPENSE,
            category = "भवन निर्माण",
            amount = 125000,
            paymentMode = PaymentMode.UPI,
            note = "राशि ₹1,25,000 भुगतान",
            createdByUid = "u1",
            createdByName = "श्रीमती सुनीता देवी",
            createdAtMs = 1797465600000L
        )
        val daySummary = CashBookEngine.computeDaySummary(
            schoolId = "sch_1",
            dateIso = "2026-12-17",
            feeReceipts = listOf(receipt),
            entries = listOf(cashEntry),
            dayClosings = emptyList<CashBookDayClosingRecord>(),
            settings = settings
        )
        val monthSummary = CashBookEngine.computeMonthSummary(
            schoolId = "sch_1",
            yearMonth = "2026-12",
            feeReceipts = listOf(receipt),
            entries = listOf(cashEntry)
        )
        verifyRenderedPreview(
            CertificatesAndCashBookPdfGenerator.renderCashBookDayBookPreviewBitmaps(
                CashBookDayBookPdfBundle(hindiSchool, daySummary),
                scale = 1,
                context = context
            ).first(),
            "CashBookDayBookPreview"
        )
        verifyRenderedPreview(
            CertificatesAndCashBookPdfGenerator.renderCashBookMonthSummaryPreviewBitmaps(
                CashBookMonthSummaryPdfBundle(hindiSchool, monthSummary),
                scale = 1,
                context = context
            ).first(),
            "CashBookMonthSummaryPreview"
        )
        assertEquals(1109567, daySummary.feeIncomeTotal)
        assertEquals(125000, daySummary.totalMoneyOut)
        assertEquals(1109567, monthSummary.totalFeeIncome)
        assertEquals(125000, monthSummary.totalMoneyOut)

        // 4. SalaryPdfGenerator
        val salaryRecord = SalaryMonthlyRecord(
            id = "sal_d2a_1",
            schoolId = "sch_1",
            yearMonth = "2026-12",
            staffId = "t1",
            staffName = "श्रीमती सुनीता देवी",
            designation = "वरिष्ठ शिक्षिका",
            joiningDateIso = "2020-07-01",
            workingDaysInMonth = 26,
            presentDays = 25,
            absentDays = 1,
            basicSalaryRs = 100000,
            allowances = listOf(SalaryComponentItem("a1", "महंगाई भत्ता", 25000)),
            totalAllowancesRs = 25000,
            grossEarningsRs = 125000,
            fixedDeductions = listOf(SalaryComponentItem("d1", "पी.एफ.", 5000)),
            totalFixedDeductionsRs = 5000,
            manualAdjustmentRs = 0,
            netPayableRs = 120000,
            status = SalaryPaymentStatus.PAID,
            paidDateIso = "2026-12-17",
            paymentMode = PaymentMode.UPI
        )
        val salaryBundle = SalarySlipPdfBundle(
            school = hindiSchool,
            record = salaryRecord,
            ruleConfig = SalaryRuleConfig(schoolId = "sch_1"),
            remainingAdvanceBalanceRs = 0,
            pageSize = SalarySlipPageSize.A4
        )
        verifyRenderedPreview(
            SalaryPdfGenerator.renderSalarySlipPreviewBitmap(salaryBundle, scale = 1f, context = context),
            "SalarySlipPreview"
        )
        verifyRenderedPreview(
            SalaryPdfGenerator.renderSalaryMonthSummaryPreviewBitmaps(
                SalaryMonthSummaryPdfBundle(hindiSchool, "2026-12", listOf(salaryRecord), SalaryRuleConfig("sch_1"), isLocked = true),
                scale = 1f,
                context = context
            ).first(),
            "SalaryMonthSummaryPreview"
        )
        assertEquals(125000, salaryRecord.grossEarningsRs)
        assertEquals(120000, salaryRecord.netPayableRs)

        // 5. ExamsStockTransportPdfGenerator
        val stockBundle = StockReportPdfBundle(
            school = hindiSchool,
            session = "2026-2027",
            generatedDateIso = "2026-12-17",
            summaries = listOf(
                StockItemSummary(
                    item = OptionalFeeCatalogueItem("it_1", "गणवेश सेट", 1250, unit = "set", openingStock = 100, lowStockLevel = 20),
                    openingStock = 100,
                    purchasedIn = 100,
                    soldOnReceipts = 50,
                    cancelledReturnCount = 0,
                    manualAdjustmentsNet = 0,
                    currentStock = 150,
                    isLowStock = false,
                    totalPurchaseSpendRs = 125000,
                    estimatedStockValueRs = 1234567
                )
            )
        )
        verifyRenderedPreview(
            ExamsStockTransportPdfGenerator.renderStockReportPreviewBitmap(stockBundle, scale = 1, context = context),
            "ExamsStockReportPreview"
        )
        val route = TransportRouteRecord(
            id = "troute_1",
            schoolId = "sch_1",
            routeName = "उत्तर बस मार्ग",
            vehicleNumber = "UP-32-T-4455",
            vehicleType = "Bus",
            seatCapacity = 40,
            driverName = "रामप्रसाद यादव",
            driverPhone = "9876543210",
            monthlyFeeRs = 1250,
            stops = listOf(TransportStop("s1", "मुख्य बाज़ार", "07:30 AM", 1250))
        )
        verifyRenderedPreview(
            ExamsStockTransportPdfGenerator.renderTransportRouteListPreviewBitmap(
                TransportRoutePdfBundle(
                    hindiSchool,
                    "2026-2027",
                    "2026-12-17",
                    TransportRouteSummary(route, listOf(hindiStudent), 1, 39, false, 125000)
                ),
                scale = 1,
                context = context
            ),
            "TransportRouteListPreview"
        )
        verifyRenderedPreview(
            ExamsStockTransportPdfGenerator.renderTransportMonthlySummaryPreviewBitmap(
                TransportMonthlySummaryPdfBundle(
                    hindiSchool,
                    "2026-12-17",
                    TransportMonthlyProfitLossReport(
                        hindiSchool.name, "2026-2027", "DEC", "2026-12",
                        listOf(TransportVehicleCostSummary("troute_1", "उत्तर बस मार्ग", "UP-32-T-4455", "Bus", 1234567, 125000, 1109567, 25000, 100000, 1)),
                        0, 1234567, 125000, 1109567, 25000, 100000
                    )
                ),
                scale = 1,
                context = context
            ),
            "TransportMonthlySummaryPreview"
        )
        verifyRenderedPreview(
            ExamsStockTransportPdfGenerator.renderTransportDuesPreviewBitmaps(
                TransportDuesPdfBundle(
                    school = hindiSchool,
                    session = "2026-2027",
                    generatedDateIso = "2026-12-17",
                    duesSummary = TransportDuesSummary(
                        monthCode = "DEC",
                        rows = listOf(
                            TransportMonthDueStudentRow(hindiStudent, "stu_101", "troute_1", route.routeName, "मुख्य बाज़ार", TransportTripType.BOTH_WAYS, "DEC", 125000, 0, 125000)
                        ),
                        totalStudentsDue = 1,
                        totalExpectedRs = 125000,
                        totalCollectedRs = 0,
                        totalDueRs = 125000,
                        dueByRouteName = listOf(route.routeName to 125000)
                    ),
                    unassignedStudents = emptyList(),
                    routes = listOf(route)
                ),
                scale = 1,
                context = context
            ).first(),
            "TransportDuesPreview"
        )
        verifyRenderedPreview(
            ExamsStockTransportPdfGenerator.renderClassTimetablePreviewBitmap(
                ExamTimetablePdfBundle(
                    school = hindiSchool,
                    exam = ExamScheduleRecord("ex1", "sch_1", "2026-2027", ExamCategoryType.HALF_YEARLY, "अर्धवार्षिक परीक्षा"),
                    className = "5th",
                    entries = listOf(ExamScheduleEntry("e1", "5th", "गणित / Mathematics", "2026-12-17", "09:00", "12:00", 100))
                ),
                scale = 1,
                context = context
            ),
            "ExamTimetablePreview"
        )

        // 6. SessionPromotionAndImportPdfGenerator
        val promoBundle = PromotionRegisterPdfBundle(
            school = hindiSchool,
            fromSession = "2025-2026",
            toSession = "2026-2027",
            className = "5th",
            records = listOf(
                PromotionRecord(
                    id = "pr_1",
                    schoolId = "sch_1",
                    transitionId = "tr_1",
                    fromSession = "2025-2026",
                    toSession = "2026-2027",
                    oldStudentDocId = "old_1",
                    newStudentDocId = "new_1",
                    admNo = hindiStudent.admNo,
                    studentName = hindiStudent.name,
                    fatherName = hindiStudent.fatherName,
                    mobile = hindiStudent.mobile,
                    fromClassName = "5th",
                    fromSection = "A",
                    fromRollNo = 7,
                    toClassName = "6th",
                    toSection = "A",
                    toRollNo = 7,
                    annualPercent = 88.5,
                    annualResultStatus = ResultStatus.PASS,
                    decision = PromotionDecision.PROMOTED_BY_GRACE,
                    isAlumni = false,
                    graceRemark = "स्वास्थ्य कारण",
                    graceApprovedByName = "प्रधानाचार्य",
                    carriedForwardDueRs = 125000
                )
            ),
            confirmedByName = "प्रधानाचार्य",
            confirmedAtMs = 1797465600000L
        )
        verifyRenderedPreview(
            SessionPromotionAndImportPdfGenerator.renderPromotionRegisterPreviewBitmaps(promoBundle, context = context).first(),
            "PromotionRegisterPreview"
        )

        val importReport = BulkImportExecutionReport(
            schoolName = hindiSchool.name,
            session = "2026-2027",
            fileName = "students_2026.csv",
            totalRows = 1,
            addedCount = 1,
            updatedCount = 0,
            skippedCount = 0,
            errorCount = 0,
            updateMatchingEnabled = false,
            actorName = "प्रधानाचार्य",
            importedAtMs = 1797465600000L,
            rows = listOf(
                BulkImportPreviewRow(
                    rowNumber = 2,
                    values = ImportRowEditableValues(
                        admNo = hindiStudent.admNo,
                        name = hindiStudent.name,
                        fatherName = hindiStudent.fatherName,
                        className = "5th",
                        section = "A",
                        rollNo = "7",
                        mobile = "9876543210"
                    ),
                    normalizedMobile = "+919876543210",
                    normalizedSecondMobile = "",
                    problems = listOf(
                        ImportRowProblem(
                            kind = ImportRowProblemKind.INVALID_MOBILE,
                            message = "अमान्य मोबाइल संख्या: कृपया दस अंकों का सही मोबाइल नंबर दर्ज करें",
                            isBlocking = true
                        )
                    ),
                    action = ImportRowAction.ERROR
                )
            )
        )
        verifyRenderedPreview(
            SessionPromotionAndImportPdfGenerator.renderBulkImportReportPreviewBitmaps(importReport, context = context).first(),
            "BulkImportReportPreview"
        )
        verifyRenderedPreview(
            SessionPromotionAndImportPdfGenerator.renderBulkImportErrorReportPreviewBitmaps(
                schoolName = hindiSchool.name,
                session = "2026-2027",
                fileName = "students_2026.csv",
                previewRows = importReport.rows,
                context = context
            ).first(),
            "BulkImportErrorReportPreview"
        )

        val duesListBundle = DuesListPdfBundle(
            school = hindiSchool,
            session = "2026-2027",
            filterTitle = "All Classes",
            asOfDateIso = "2026-12-17",
            rows = emptyList()
        )
        verifyRenderedPreview(
            FeeAndStudentPdfGenerator.renderDuesListPreviewBitmaps(duesListBundle, scale = 1, context = context).first(),
            "DuesListPreview"
        )
    }

    private fun verifyRenderedPreview(preview: Bitmap, label: String) {
        var nonWhite = 0
        for (y in 0 until preview.height step 4) {
            for (x in 0 until preview.width step 4) {
                if (preview.getPixel(x, y) != Color.WHITE) nonWhite++
            }
        }
        preview.recycle()
        assertTrue("$label rendered bitmap should contain visible vector ink (nonWhite=$nonWhite)", nonWhite > 200)
    }

    private fun isDevanagariCombiningMark(ch: Char): Boolean {
        val type = Character.getType(ch)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun resolveUtilDir(): File {
        val candidates = listOf(
            File("src/main/java/com/example/util"),
            File("app/src/main/java/com/example/util")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate util directory from working dir: ${File(".").absolutePath}")
    }
}

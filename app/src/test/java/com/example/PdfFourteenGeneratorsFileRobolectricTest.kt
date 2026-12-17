package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.TermInfoEntity
import com.example.domain.AttendanceSummary
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdayPersonType
import com.example.domain.ChapterStatus
import com.example.domain.ClassDiaryEntry
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumProgressEngine
import com.example.domain.DayCalendarStatus
import com.example.domain.DayOfWeekCode
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.LeaveReason
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryCopyRecord
import com.example.domain.LibraryCopyStatus
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.LibraryPolicyEngine
import com.example.domain.LibrarySettingsRecord
import com.example.domain.MarkComponent
import com.example.domain.MarksheetRegisterEngine
import com.example.domain.MarksheetRegisterStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.PeriodSlot
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.ResultAnalysisAccessEvaluator
import com.example.domain.ResultAnalysisEngine
import com.example.domain.ResultAnalysisExamFilter
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.SlotType
import com.example.domain.StockItem
import com.example.domain.StockUnifiedItemSummary
import com.example.domain.StudentAttendanceEngine
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentRemarkRecord
import com.example.domain.SubjectWeeklyProgress
import com.example.domain.SubstitutionNeedItem
import com.example.domain.TeacherClassSubjectLoad
import com.example.domain.TeacherMonthlyAttendanceSummaryRow
import com.example.domain.TeacherWorkloadReportRow
import com.example.domain.TimetableCell
import com.example.domain.WorkloadReportPeriodMode
import com.example.util.BirthdayCardRequest
import com.example.util.ClassTimetablePrintBundle
import com.example.util.CurriculumPdfExporter
import com.example.util.DailyAttendancePdfBundle
import com.example.util.DiaryAndBirthdayPdfGenerator
import com.example.util.IdCardBatchPdfRequest
import com.example.util.IdCardPdfGenerator
import com.example.util.LibraryPdfExporter
import com.example.util.LibraryPdfReportKind
import com.example.util.MarksheetRegisterPdfGenerator
import com.example.util.MarksheetReprintPdfBundle
import com.example.util.PdfReportGenerator
import com.example.util.PdfTypographyAndMoneyHelper
import com.example.util.PrivacyDpdpExportGenerator
import com.example.util.RemarksPtmGatePdfGenerator
import com.example.util.ResultAnalysisPdfGenerator
import com.example.util.ResultAnalysisPdfRequest
import com.example.util.ResultAnalysisPdfType
import com.example.util.StockAndDocumentPdfGenerator
import com.example.util.StudentAttendancePdfGenerator
import com.example.util.StudentRemarkSummaryPdfRequest
import com.example.util.StudentReportBundle
import com.example.util.SubstitutionPdfGenerator
import com.example.util.SubstitutionSlipPrintBundle
import com.example.util.TeacherAttendanceMonthlyPrintBundle
import com.example.util.TeacherAttendancePdfGenerator
import com.example.util.TimetablePdfGenerator
import com.example.util.WeeklyDiaryPdfRequest
import com.example.util.WorkloadReportPdfGenerator
import com.example.util.WorkloadReportPrintBundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * Comprehensive D2-B verification for the 14 remaining PDF generators migrated to
 * [PdfTypographyAndMoneyHelper]:
 * 1. End-to-end file generation with short & 40-char long Hindi names + Indian money grouping
 * 2. Automated source scan enforcing zero legacy Typeface/SimpleDateFormat/raw rupee literals
 * 3. ID card 40-char Hindi name fit & conjunct/virama safety inside card text box
 * 4. Numerical regression invariance across Result Analysis, Marksheet Register & Student Attendance
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfFourteenGeneratorsFileRobolectricTest {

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

    private val longHindiName40 = "ऐश्वर्या श्रीवास्तव चंद्रशेखर वेंकटरमन द्विवेदी"

    private val shortHindiStudent = StudentEntity(
        id = 201L,
        schoolId = 1L,
        classId = 5L,
        session = "2026-2027",
        admNo = "ADM-201",
        name = "आर्यन शर्मा",
        fatherName = "श्री राजेश विश्वकर्मा",
        motherName = "श्रीमती सुनीता देवी",
        dob = "2016-05-10",
        mobile = "9876543210",
        address = "123 गांधी नगर, जयपुर",
        className = "5th",
        section = "A",
        rollNo = 1
    )

    private val longHindiStudent = shortHindiStudent.copy(
        id = 202L,
        admNo = "ADM-202",
        name = longHindiName40,
        rollNo = 2
    )

    private fun assertPdfFileWritten(file: File, label: String, checkPageComment: Boolean = true) {
        assertTrue("$label should exist: ${file.absolutePath}", file.exists())
        assertTrue("$label should be non-empty (${file.length()} B)", file.length() > 80L)
        val content = file.readText()
        assertTrue("$label should start with %PDF", content.startsWith("%PDF"))
        if (checkPageComment && "% pages=" in content) {
            val pages = Regex("% pages=(\\d+)").find(content)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            assertTrue("$label should render >= 1 page (was $pages)", pages >= 1)
        }
    }

    @Test
    fun allFourteenMigratedGeneratorsWriteValidPdfFilesWithHindiNames() {
        val subjects = listOf("Hindi", "Mathematics", "Science")
        val marksMap = subjects.flatMap { sub ->
            listOf(
                (sub to MarkComponent.T1_IA.key) to "9",
                (sub to MarkComponent.T1_UT.key) to "25",
                (sub to MarkComponent.T1_EXAM.key) to "54",
                (sub to MarkComponent.T2_IA.key) to "9",
                (sub to MarkComponent.T2_UT.key) to "27",
                (sub to MarkComponent.T2_EXAM.key) to "58"
            )
        }.toMap()

        // 1. PdfReportGenerator
        val perf = ReportCalculations.calculateStudentPerformance(longHindiStudent.id, subjects, marksMap, 33)
        assertPdfFileWritten(
            PdfReportGenerator.generateReportPdf(
                context = context,
                settings = SchoolSettingsEntity(),
                reportType = ReportType.ANNUAL,
                bundles = listOf(
                    StudentReportBundle(
                        student = longHindiStudent,
                        school = hindiSchool,
                        subjects = subjects,
                        marksBySubjectAndKey = marksMap,
                        performance = perf,
                        attendance = AttendanceSummary(88, 100, 92, 100),
                        coScholasticT1 = mapOf("DISCIPLINE" to "A1"),
                        coScholasticT2 = mapOf("DISCIPLINE" to "A1"),
                        term1Info = TermInfoEntity(longHindiStudent.id, 1, 88, 100, "उत्कृष्ट", "", "2026-10-15"),
                        term2Info = TermInfoEntity(longHindiStudent.id, 2, 92, 100, "प्रथम स्थान", "1", "2027-03-25"),
                        classTeacherName = "श्रीमती मीरा शर्मा"
                    )
                )
            ),
            "1_PdfReportGenerator"
        )

        // 2. ResultAnalysisPdfGenerator
        val raMarks = subjects.flatMap { sub ->
            listOf(
                MarkEntity(studentId = longHindiStudent.id, subjectName = sub, componentKey = MarkComponent.T1_IA.key, rawValue = "9"),
                MarkEntity(studentId = longHindiStudent.id, subjectName = sub, componentKey = MarkComponent.T1_UT.key, rawValue = "25"),
                MarkEntity(studentId = longHindiStudent.id, subjectName = sub, componentKey = MarkComponent.T1_EXAM.key, rawValue = "54")
            )
        }
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = MemberAccessProfile(
                uid = "u_owner",
                role = OrgRole.OWNER,
                status = MemberStatus.ACTIVE,
                allSchools = true,
                allowedSchoolIds = emptyList(),
                permissions = MemberPermissions.presetFor(OrgRole.OWNER)
            ),
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("5th"),
            subjectsByClass = mapOf("5th" to subjects),
            allStudents = listOf(shortHindiStudent, longHindiStudent),
            allMarks = raMarks
        )
        val raBundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "5th",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.HALF_YEARLY
        )
        assertPdfFileWritten(
            ResultAnalysisPdfGenerator.generatePdf(
                context,
                ResultAnalysisPdfRequest(
                    type = ResultAnalysisPdfType.CLASS_SUMMARY,
                    school = hindiSchool,
                    session = "2026-2027",
                    bundle = raBundle,
                    generatedByName = longHindiName40
                )
            ),
            "2_ResultAnalysisPdfGenerator"
        )

        // 3. MarksheetRegisterPdfGenerator
        val msRecord = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = "sch_1",
            studentDocId = "stu_202",
            student = longHindiStudent,
            subjects = subjects,
            marksBySubjectAndKey = marksMap,
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "प्रधानाचार्य",
            issuedAtMs = 1_797_465_600_000L,
            serial = "MS-2627-0001",
            sequenceNo = 1
        ).copy(id = "ms_202")
        assertPdfFileWritten(
            MarksheetRegisterPdfGenerator.generateReprintPdf(
                context,
                MarksheetReprintPdfBundle(school = hindiSchool, record = msRecord, classTeacherName = "श्रीमती मीरा शर्मा")
            ),
            "3_MarksheetRegisterPdfGenerator"
        )

        // 4. StudentAttendancePdfGenerator
        val attSheet = StudentAttendanceSheet(
            id = "satt_1",
            schoolId = "sch_1",
            session = "2026-2027",
            className = "5th",
            section = "A",
            date = "2026-12-17",
            entries = mapOf(
                "stu_201" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT, ""),
                "stu_202" to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY, "चिकित्सा अवकाश")
            )
        ).withRecomputedCounts()
        assertPdfFileWritten(
            StudentAttendancePdfGenerator.generateDailyAttendancePdf(
                context,
                DailyAttendancePdfBundle(
                    school = hindiSchool,
                    session = "2026-2027",
                    className = "5th",
                    section = "A",
                    dateIso = "2026-12-17",
                    classTeacherName = "श्रीमती मीरा शर्मा",
                    dayStatus = DayCalendarStatus.Working(isHalfWorkingDay = false, halfDayName = ""),
                    students = listOf("stu_201" to shortHindiStudent, "stu_202" to longHindiStudent),
                    sheet = attSheet
                )
            ),
            "4_StudentAttendancePdfGenerator"
        )

        // 5. TimetablePdfGenerator
        val p1 = PeriodSlot(id = "p1", type = SlotType.PERIOD, label = "Period 1", startMinutes = 480, endMinutes = 520)
        val periodStructure = SchoolPeriodStructure(
            schoolId = "sch_1",
            workingDays = DayOfWeekCode.defaultWorkingDays,
            slotsByDay = DayOfWeekCode.defaultWorkingDays.associateWith { listOf(p1) }
        )
        assertPdfFileWritten(
            TimetablePdfGenerator.generateClassTimetablePdf(
                context,
                listOf(
                    ClassTimetablePrintBundle(
                        school = hindiSchool,
                        session = "2026-2027",
                        className = "5th",
                        section = "A",
                        classTeacherName = longHindiName40,
                        periodStructure = periodStructure,
                        cells = listOf(
                            TimetableCell(
                                id = "cell_1",
                                schoolId = "sch_1",
                                session = "2026-2027",
                                className = "5th",
                                section = "A",
                                day = DayOfWeekCode.MON,
                                slotId = "p1",
                                subjectName = "गणित एवं विज्ञान",
                                teacherId = "t1",
                                teacherName = longHindiName40
                            )
                        ),
                        subjectProgress = listOf(SubjectWeeklyProgress("Mathematics", 1, 5))
                    )
                )
            ),
            "5_TimetablePdfGenerator"
        )

        // 6. CurriculumPdfExporter
        val currPlan = CurriculumPlanRecord(
            id = "curr_1",
            schoolId = "sch_1",
            session = "2026-2027",
            className = "5th",
            subjectName = "गणित",
            chapters = listOf(
                CurriculumChapter(
                    id = "c1",
                    order = 1,
                    title = "संख्या प्रणाली — $longHindiName40",
                    plannedStartDate = "2026-04-01",
                    plannedEndDate = "2026-04-15",
                    plannedPeriods = 8,
                    status = ChapterStatus.COMPLETED,
                    actualCompletedDate = "2026-04-12"
                )
            )
        )
        val currProgress = CurriculumProgressEngine.evaluatePlan(currPlan, todayIso = "2026-12-17")
        assertPdfFileWritten(
            CurriculumPdfExporter.generatePlanPdf(context, hindiSchool, currPlan, currProgress, "2026-12-17").getOrThrow(),
            "6_CurriculumPdfExporter"
        )

        // 7. DiaryAndBirthdayPdfGenerator
        val diaryBundle = DiaryAndBirthdayEngine.buildWeeklyDiaryBundle(
            schoolId = "sch_1",
            schoolName = hindiSchool.name,
            session = "2026-2027",
            className = "5th",
            section = "A",
            anchorDateIso = "2026-12-17",
            allDiaryEntries = listOf(
                ClassDiaryEntry(
                    id = "d1",
                    schoolId = "sch_1",
                    session = "2026-2027",
                    dateIso = "2026-12-17",
                    className = "5th",
                    section = "A",
                    subjectName = "हिन्दी साहित्य",
                    classwork = "कबीर के दोहे — $longHindiName40",
                    homework = "दोहे याद करें",
                    note = "अभिभावक हस्ताक्षर आवश्यक",
                    authorUid = "u1",
                    authorName = "आचार्य शर्मा"
                )
            )
        )
        assertPdfFileWritten(
            DiaryAndBirthdayPdfGenerator.generateWeeklyDiaryPdf(
                context,
                WeeklyDiaryPdfRequest(school = hindiSchool, weeklyBundle = diaryBundle, generatedByName = "प्रधानाचार्य")
            ),
            "7a_DiaryPdf"
        )
        assertPdfFileWritten(
            DiaryAndBirthdayPdfGenerator.generateBirthdayCardPdf(
                context,
                BirthdayCardRequest(
                    school = hindiSchool,
                    item = BirthdayOccurrenceItem(
                        personType = BirthdayPersonType.STUDENT,
                        personId = "ADM-202",
                        studentEntityId = 202L,
                        name = longHindiName40,
                        fatherOrSubtitle = "श्री राजेश विश्वकर्मा",
                        className = "5th",
                        section = "A",
                        admNoOrRole = "ADM-202",
                        rawDob = "2016-12-17",
                        birthYear = 2016,
                        birthMonth = 12,
                        birthDay = 17,
                        celebrationDateIso = "2026-12-17",
                        daysUntil = 0,
                        turningAge = 10,
                        rawMobile = "9876543210",
                        normalizedWhatsAppMobile = "+919876543210"
                    ),
                    wishMessage = "जन्मदिन की हार्दिक शुभकामनाएँ!",
                    hindiLabels = true
                )
            ),
            "7b_BirthdayCardPdf"
        )

        // 8. IdCardPdfGenerator
        val idResult = IdCardPdfGenerator.generateIdCardsBatchPdf(
            context,
            IdCardBatchPdfRequest(
                school = hindiSchool,
                session = "2026-2027",
                subjects = listOf(
                    IdCardSubjectData(
                        kind = IdCardSubjectKind.STUDENT,
                        uniqueId = "stu_202",
                        fullName = longHindiName40,
                        badgeCodeLabel = "Adm: ADM-202",
                        primaryRoleOrClassLine = "Class: 5th - A (Roll 2)",
                        secondaryLineLabel = "Father / पिता:",
                        secondaryLineValue = "श्री राजेश विश्वकर्मा",
                        dob = "2016-05-10",
                        residentialAddress = "123 गांधी नगर, लखनऊ",
                        session = "2026-2027"
                    )
                ),
                settings = IdCardPrintSettings(),
                isHindiLabels = true
            )
        )
        assertPdfFileWritten(idResult.pdfFile, "8_IdCardPdfGenerator")

        // 9. TeacherWorkloadAndAttendancePdfGenerator
        assertPdfFileWritten(
            WorkloadReportPdfGenerator.generateWorkloadPdf(
                context,
                WorkloadReportPrintBundle(
                    headerSchool = hindiSchool,
                    scopeTitle = "मुख्य शाखा",
                    session = "2026-2027",
                    referenceDateIso = "2026-12-17",
                    periodMode = WorkloadReportPeriodMode.WEEK,
                    rows = listOf(
                        TeacherWorkloadReportRow(
                            teacherId = "t1",
                            teacherName = longHindiName40,
                            active = true,
                            schoolIds = listOf("sch_1"),
                            schoolNames = listOf(hindiSchool.name),
                            classSubjectBreakdown = listOf(TeacherClassSubjectLoad("sch_1", hindiSchool.name, "5th", "A", "हिन्दी", 6)),
                            scheduledPeriodsPerWeek = 18,
                            maxWeeklyCapacity = 30,
                            freePeriodsPerWeek = 12,
                            substitutionsThisWeek = 2,
                            substitutionsThisMonth = 5,
                            totalLoadThisWeek = 20,
                            totalLoadThisMonth = 75,
                            perSchoolScheduledPeriods = mapOf("sch_1" to 18),
                            perSchoolSubsWeek = mapOf("sch_1" to 2),
                            perSchoolSubsMonth = mapOf("sch_1" to 5)
                        )
                    )
                )
            ),
            "9a_WorkloadPdfGenerator"
        )
        assertPdfFileWritten(
            TeacherAttendancePdfGenerator.generateMonthlyAttendancePdf(
                context,
                TeacherAttendanceMonthlyPrintBundle(
                    school = hindiSchool,
                    session = "2026-2027",
                    monthLabel = "दिसम्बर 2026",
                    year = 2026,
                    month1Based = 12,
                    rows = listOf(
                        TeacherMonthlyAttendanceSummaryRow(
                            teacherId = "t1",
                            teacherName = longHindiName40,
                            presentDays = 20,
                            halfDays = 2,
                            onLeaveDays = 1,
                            absentDays = 1,
                            unmarkedWorkingDays = 0,
                            totalWorkingDays = 24
                        )
                    )
                )
            ),
            "9b_TeacherAttendancePdfGenerator"
        )

        // 10. PrivacyDpdpExportGenerator
        assertPdfFileWritten(
            PrivacyDpdpExportGenerator.generatePrivacyNoticePdf(
                context = context,
                school = hindiSchool,
                profile = SchoolPrivacyProfile(
                    schoolId = "sch_1",
                    dataControllerName = hindiSchool.name,
                    grievanceOfficerName = longHindiName40,
                    grievanceOfficerPhone = "9876543210",
                    noticeVersion = "1.0",
                    noticeEffectiveDateIso = "2026-12-17"
                ),
                retentionSettings = SchoolRetentionSettings(schoolId = "sch_1"),
                isHindi = true
            ),
            "10_PrivacyDpdpExportGenerator"
        )

        // 11. LibraryPdfExporter (Indian money formatting for fine > ₹1,250)
        val libBooks = listOf(
            LibraryBookRecord(
                id = "b1",
                schoolId = "sch_1",
                title = "गोदान — मुंशी प्रेमचंद",
                author = "प्रेमचंद",
                category = "साहित्य",
                shelfLocation = "A-1",
                pricePaise = 125_000L,
                copies = listOf(LibraryCopyRecord("LIB-01", LibraryCopyStatus.ISSUED, currentLoanId = "l1")),
                activeLoanByAccession = mapOf("LIB-01" to "l1")
            )
        )
        val libLoans = listOf(
            LibraryLoanRecord(
                id = "l1",
                schoolId = "sch_1",
                bookId = "b1",
                bookTitle = "गोदान — मुंशी प्रेमचंद",
                accessionNumber = "LIB-01",
                borrowerType = LibraryBorrowerType.STUDENT,
                borrowerId = "stu_202",
                borrowerName = longHindiName40,
                borrowerClassName = "5th",
                borrowerSection = "A",
                borrowerAdmNo = "ADM-202",
                issueDateIso = "2026-11-01",
                dueDateIso = "2026-11-10",
                status = LibraryLoanStatus.ISSUED,
                fineDuePaise = 125_500L,
                fineStatus = LibraryFineStatus.PENDING
            )
        )
        val libSnap = LibraryPolicyEngine.computeReports(
            books = libBooks,
            loans = libLoans,
            settings = LibrarySettingsRecord(schoolId = "sch_1", finesEnabled = true, lateFinePerDayPaise = 500L),
            todayIso = "2026-12-17"
        )
        assertPdfFileWritten(
            LibraryPdfExporter.generateReportPdf(context, hindiSchool, LibraryPdfReportKind.OVERDUE, libBooks, libSnap, "2026-12-17").getOrThrow(),
            "11_LibraryPdfExporter"
        )

        // 12. StockAndDocumentPdfGenerator (Indian lakh money formatting)
        assertPdfFileWritten(
            StockAndDocumentPdfGenerator.generateUniversalStockSummaryPdf(
                context = context,
                school = hindiSchool,
                session = "2026-2027",
                generatedDateIso = "2026-12-17",
                summaries = listOf(
                    StockUnifiedItemSummary(
                        item = StockItem(
                            id = "itm_1",
                            schoolId = "sch_1",
                            categoryId = "cat_uniform",
                            name = "शीतकालीन गणवेश सेट — $longHindiName40",
                            unit = "सेट",
                            sellingPricePaise = 125_000L,
                            defaultCostPaise = 95_000L,
                            lowStockThreshold = 10
                        ),
                        categoryName = "गणवेश",
                        openingStock = 50,
                        totalIn = 100,
                        totalOut = 25,
                        currentStock = 125,
                        weightedAvgCostPaise = 95_000L,
                        valuationCostPaise = 11_875_000L,
                        valuationSalePaise = 15_625_000L
                    )
                )
            ),
            "12_StockAndDocumentPdfGenerator"
        )

        // 13. SubstitutionPdfGenerator
        assertPdfFileWritten(
            SubstitutionPdfGenerator.generateSubstitutionSlipPdf(
                context,
                SubstitutionSlipPrintBundle(
                    school = hindiSchool,
                    session = "2026-2027",
                    date = "2026-12-17",
                    items = listOf(
                        SubstitutionNeedItem(
                            date = "2026-12-17",
                            day = DayOfWeekCode.THU,
                            schoolId = "sch_1",
                            schoolName = hindiSchool.name,
                            session = "2026-2027",
                            className = "5th",
                            section = "A",
                            slotId = "p1",
                            slotNumber = 1,
                            slotLabel = "Period 1",
                            startMinutes = 480,
                            endMinutes = 520,
                            subjectName = "हिन्दी व्याकरण",
                            absentTeacherId = "t1",
                            absentTeacherName = longHindiName40,
                            leaveId = "lv_1",
                            leaveReason = LeaveReason.CASUAL_LEAVE,
                            existingSubstitution = null,
                            assignedSubstituteAlsoAbsent = false,
                            assignedSubstituteInactive = false,
                            needsSubstitute = true,
                            statusNotice = "स्थानापन्न आवश्यक",
                            recommendedCandidates = emptyList(),
                            manualOverrideCandidates = emptyList()
                        )
                    )
                )
            ),
            "13_SubstitutionPdfGenerator"
        )

        // 14. RemarksPtmGatePdfGenerator
        assertPdfFileWritten(
            RemarksPtmGatePdfGenerator.generateStudentRemarkSummaryPdf(
                context,
                StudentRemarkSummaryPdfRequest(
                    school = hindiSchool,
                    session = "2026-2027",
                    titleLabel = "छात्र टिप्पणी विवरण — $longHindiName40",
                    studentName = longHindiName40,
                    classSectionLabel = "5th-A",
                    admissionNo = "ADM-202",
                    remarks = listOf(
                        StudentRemarkRecord(
                            id = "r1",
                            schoolId = "sch_1",
                            session = "2026-2027",
                            studentId = "stu_202",
                            studentAdmNo = "ADM-202",
                            studentName = longHindiName40,
                            className = "5th",
                            section = "A",
                            rollNo = 2,
                            dateIso = "2026-12-17",
                            category = "प्रशंसा",
                            note = "वाद-विवाद प्रतियोगिता में प्रथम पुरस्कार प्राप्त किया",
                            authorUid = "u1",
                            authorName = "श्रीमती मीरा शर्मा"
                        )
                    ),
                    generatedByName = "प्रधानाचार्य",
                    generatedAtMs = 1_797_465_600_000L
                )
            ),
            "14_RemarksPtmGatePdfGenerator"
        )
    }

    @Test
    fun allFourteenSourceFilesUseHelperAndContainZeroLegacyTypefaceOrRawMoneyLiterals() {
        val candidateRoots = listOf(
            File("src/main/java/com/example/util"),
            File("app/src/main/java/com/example/util")
        )
        val utilDir = candidateRoots.firstOrNull { it.isDirectory }
            ?: error("Could not locate util source directory from ${File(".").absolutePath}")

        val fourteenFiles = listOf(
            "PdfReportGenerator.kt",
            "ResultAnalysisPdfGenerator.kt",
            "MarksheetRegisterPdfGenerator.kt",
            "StudentAttendancePdfGenerator.kt",
            "TimetablePdfGenerator.kt",
            "CurriculumPdfExporter.kt",
            "DiaryAndBirthdayPdfGenerator.kt",
            "IdCardPdfGenerator.kt",
            "TeacherWorkloadAndAttendancePdfGenerator.kt",
            "PrivacyDpdpExportGenerator.kt",
            "LibraryPdfExporter.kt",
            "StockAndDocumentPdfGenerator.kt",
            "SubstitutionPdfGenerator.kt",
            "RemarksPtmGatePdfGenerator.kt"
        )

        val forbiddenPatterns = listOf(
            Regex("Typeface\\.create\\("),
            Regex("Typeface\\.DEFAULT"),
            Regex("Typeface\\.SANS_SERIF"),
            Regex("Typeface\\.MONOSPACE"),
            Regex("SimpleDateFormat\\("),
            Regex("\"₹\\$"),
            Regex("\"Rs\\.")
        )

        val violations = mutableListOf<String>()
        fourteenFiles.forEach { fileName ->
            val file = File(utilDir, fileName)
            if (!file.exists()) {
                violations += "$fileName: file missing"
                return@forEach
            }
            val src = file.readText()
            if (!src.contains("PdfTypographyAndMoneyHelper")) {
                violations += "$fileName: missing PdfTypographyAndMoneyHelper reference"
            }
            forbiddenPatterns.forEach { pattern ->
                val hit = pattern.find(src)
                if (hit != null) {
                    violations += "$fileName: forbidden pattern ${pattern.pattern} (matched '${hit.value}')"
                }
            }
        }
        assertTrue(
            "Source hygiene violations found:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test
    fun idCardFitsFortyCharLongHindiNameInsideBoxWithoutMidClusterClipOrViramaDangle() {
        PdfTypographyAndMoneyHelper.warmUp(context)
        val portraitLayout = IdCardLayoutEngine.buildCanonicalFrontLayout(IdCardOrientation.PORTRAIT, detailRowCount = 4)
        val landscapeLayout = IdCardLayoutEngine.buildCanonicalFrontLayout(IdCardOrientation.LANDSCAPE, detailRowCount = 4)

        listOf(portraitLayout, landscapeLayout).forEach { layout ->
            val maxW = (layout.nameBox.width - 4f).coerceAtLeast(10f)
            val naturalFit = IdCardPdfGenerator.shrinkAndFitText(
                text = longHindiName40,
                initialSizePt = 8.6f,
                minSizePt = 5.2f,
                maxWidthPt = maxW,
                bold = true
            )
            assertTrue(
                "40+ char Hindi name (${naturalFit.measuredWidthPt} pt) must fit inside CR80 nameBox ($maxW pt)",
                naturalFit.measuredWidthPt <= maxW + 0.5f
            )

            // Also force tighter box constraint to verify shrink + grapheme-safe ellipsization path
            val fullWidth = IdCardPdfGenerator.verifyTextShapingHasGlyphs(longHindiName40, fontSizePt = 8.6f).advanceWidthPt
            val tightMaxW = minOf(maxW, (fullWidth * 0.45f).coerceAtLeast(16f))
            val tightFit = IdCardPdfGenerator.shrinkAndFitText(
                text = longHindiName40,
                initialSizePt = 8.6f,
                minSizePt = 5.2f,
                maxWidthPt = tightMaxW,
                bold = true
            )
            assertTrue("Constrained fitted width (${tightFit.measuredWidthPt}) must fit ($tightMaxW)", tightFit.measuredWidthPt <= tightMaxW + 0.5f)
            assertTrue("Constrained 40+ char Hindi name must shrink or ellipsize", tightFit.wasShrunk || tightFit.wasEllipsized)
            if (tightFit.wasEllipsized) {
                assertTrue("Ellipsized Hindi name must end with ellipsis", tightFit.fittedText.endsWith("…"))
                assertFalse(
                    "Ellipsized Hindi name must never end with dangling virama before ellipsis: '${tightFit.fittedText}'",
                    tightFit.fittedText.dropLast(1).endsWith("\u094D")
                )
            }
        }
    }

    @Test
    fun numericalRegressionsRemainIdenticalAcrossResultAnalysisMarksheetAndAttendance() {
        // 1. ResultAnalysis math invariance
        val s1 = shortHindiStudent
        val s2 = longHindiStudent
        val marks = listOf(
            MarkEntity(studentId = s1.id, subjectName = "Maths", componentKey = MarkComponent.T1_IA.key, rawValue = "9"),
            MarkEntity(studentId = s1.id, subjectName = "Maths", componentKey = MarkComponent.T1_UT.key, rawValue = "27"),
            MarkEntity(studentId = s1.id, subjectName = "Maths", componentKey = MarkComponent.T1_EXAM.key, rawValue = "54"),
            MarkEntity(studentId = s1.id, subjectName = "Hindi", componentKey = MarkComponent.T1_IA.key, rawValue = "8"),
            MarkEntity(studentId = s1.id, subjectName = "Hindi", componentKey = MarkComponent.T1_UT.key, rawValue = "22"),
            MarkEntity(studentId = s1.id, subjectName = "Hindi", componentKey = MarkComponent.T1_EXAM.key, rawValue = "50"),
            MarkEntity(studentId = s2.id, subjectName = "Maths", componentKey = MarkComponent.T1_IA.key, rawValue = "4"),
            MarkEntity(studentId = s2.id, subjectName = "Maths", componentKey = MarkComponent.T1_UT.key, rawValue = "8"),
            MarkEntity(studentId = s2.id, subjectName = "Maths", componentKey = MarkComponent.T1_EXAM.key, rawValue = "14"),
            MarkEntity(studentId = s2.id, subjectName = "Hindi", componentKey = MarkComponent.T1_IA.key, rawValue = "5"),
            MarkEntity(studentId = s2.id, subjectName = "Hindi", componentKey = MarkComponent.T1_UT.key, rawValue = "10"),
            MarkEntity(studentId = s2.id, subjectName = "Hindi", componentKey = MarkComponent.T1_EXAM.key, rawValue = "25")
        )
        val scoped = ResultAnalysisAccessEvaluator.scopeDataForMember(
            member = MemberAccessProfile(
                uid = "u_owner",
                role = OrgRole.OWNER,
                status = MemberStatus.ACTIVE,
                allSchools = true,
                allowedSchoolIds = emptyList(),
                permissions = MemberPermissions.presetFor(OrgRole.OWNER)
            ),
            teacherScope = null,
            schoolDocId = "sch_1",
            session = "2026-2027",
            schoolStableId = 1L,
            allClasses = listOf("5th"),
            subjectsByClass = mapOf("5th" to listOf("Maths", "Hindi")),
            allStudents = listOf(s1, s2),
            allMarks = marks
        )
        val raBundle = ResultAnalysisEngine.computeBundle(
            scopedData = scoped,
            schoolDocId = "sch_1",
            selectedClass = "5th",
            selectedSection = "A",
            examFilter = ResultAnalysisExamFilter.HALF_YEARLY
        )
        // Student 1: 90 + 80 = 170 / 200 = 85% (Pass); Student 2: 26 + 40 = 66 / 200 = 33% (Fail in Maths 26<33)
        assertEquals(2, raBundle.overview.totalStudents)
        assertEquals(1, raBundle.overview.passCount)
        assertEquals(1, raBundle.overview.failCount)
        assertTrue(abs(raBundle.overview.passPercent - 50.0) < 0.01)
        assertTrue(abs(raBundle.overview.averagePercent - 59.0) < 0.01)

        // 2. MarksheetRegister snapshot math invariance
        val subjects = listOf("Maths", "Hindi")
        val marksMap = mapOf(
            ("Maths" to MarkComponent.T1_IA.key) to "10",
            ("Maths" to MarkComponent.T1_UT.key) to "25",
            ("Maths" to MarkComponent.T1_EXAM.key) to "55",
            ("Maths" to MarkComponent.T2_IA.key) to "10",
            ("Maths" to MarkComponent.T2_UT.key) to "28",
            ("Maths" to MarkComponent.T2_EXAM.key) to "52",
            ("Hindi" to MarkComponent.T1_IA.key) to "9",
            ("Hindi" to MarkComponent.T1_UT.key) to "21",
            ("Hindi" to MarkComponent.T1_EXAM.key) to "50",
            ("Hindi" to MarkComponent.T2_IA.key) to "9",
            ("Hindi" to MarkComponent.T2_UT.key) to "21",
            ("Hindi" to MarkComponent.T2_EXAM.key) to "50"
        )
        val msRecord = MarksheetRegisterEngine.createDraftRecord(
            schoolDocId = "sch_1",
            studentDocId = "stu_201",
            student = s1,
            subjects = subjects,
            marksBySubjectAndKey = marksMap,
            reportType = ReportType.ANNUAL,
            passPercent = 33,
            issuedByUid = "u_owner",
            issuedByName = "Principal",
            issuedAtMs = 1_797_465_600_000L,
            serial = "MS-2627-0009",
            sequenceNo = 9
        )
        // Maths = 180/200, Hindi = 160/200 -> 340/400 = 85.0%
        assertEquals(340.0, msRecord.totalObtained, 0.001)
        assertEquals(400, msRecord.totalMax)
        assertEquals(85.0, msRecord.percentage, 0.01)
        assertEquals("A2", msRecord.grade)
        assertEquals(MarksheetRegisterStatus.ISSUED, msRecord.status)

        // 3. StudentAttendance weighted attendance invariance
        val calendar = SchoolCalendarConfig(
            schoolId = "sch_1",
            session = "2026-2027",
            term1StartDate = "2026-04-01",
            term1EndDate = "2026-09-30",
            term2StartDate = "2026-10-01",
            term2EndDate = "2027-03-31"
        )
        val attSheets = listOf(
            StudentAttendanceSheet(
                id = "a1", schoolId = "sch_1", session = "2026-2027",
                className = "5th", section = "A", date = "2026-04-06",
                entries = mapOf("stu_201" to StudentAttendanceEntry(StudentAttendanceStatus.PRESENT, ""))
            ),
            StudentAttendanceSheet(
                id = "a2", schoolId = "sch_1", session = "2026-2027",
                className = "5th", section = "A", date = "2026-04-07",
                entries = mapOf("stu_201" to StudentAttendanceEntry(StudentAttendanceStatus.LATE, ""))
            ),
            StudentAttendanceSheet(
                id = "a3", schoolId = "sch_1", session = "2026-2027",
                className = "5th", section = "A", date = "2026-04-08",
                entries = mapOf("stu_201" to StudentAttendanceEntry(StudentAttendanceStatus.HALF_DAY, ""))
            ),
            StudentAttendanceSheet(
                id = "a4", schoolId = "sch_1", session = "2026-2027",
                className = "5th", section = "A", date = "2026-04-09",
                entries = mapOf("stu_201" to StudentAttendanceEntry(StudentAttendanceStatus.ABSENT, ""))
            )
        )
        val attComp = StudentAttendanceEngine.computeStudentAttendanceForRange(
            studentDocId = "stu_201",
            schoolId = "sch_1",
            session = "2026-2027",
            calendar = calendar,
            sheets = attSheets,
            startDate = "2026-04-06",
            endDate = "2026-04-09"
        )
        // PRESENT(1.0) + LATE(1.0) + HALF_DAY(0.5) + ABSENT(0.0) = 2.5 -> rounds to 3 days out of 4 working days
        assertEquals(2.5, attComp.rawDaysPresent, 0.001)
        assertEquals(3, attComp.roundedDaysPresent)
        assertEquals(4, attComp.markedDays)
    }
}

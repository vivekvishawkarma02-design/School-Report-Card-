package com.example

import com.example.data.MarkEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.CalendarHoliday
import com.example.domain.ChapterStatus
import com.example.domain.ChildSummaryBuildInput
import com.example.domain.ChildSummaryContract
import com.example.domain.ChildSummaryEngine
import com.example.domain.ChildSummaryLocalSchemaValidator
import com.example.domain.ClassDiaryEntry
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionScope
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumPlanRecord
import com.example.domain.DayOfWeekCode
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.ExistingChildSummarySnapshot
import com.example.domain.FeeCellState
import com.example.domain.FeeHeadType
import com.example.domain.FeePolicyConfig
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeLineItemType
import com.example.domain.HalfWorkingDayEntry
import com.example.domain.InstallmentPartSpec
import com.example.domain.InstallmentPlanSpec
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFineMode
import com.example.domain.LateFinePolicySpec
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryBorrowerType
import com.example.domain.LibraryFineStatus
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibraryLoanStatus
import com.example.domain.MarkComponent
import com.example.domain.ParentMeetingRecord
import com.example.domain.PaymentMode
import com.example.domain.PeriodSlot
import com.example.domain.PromotionContinuityInputRow
import com.example.domain.PromotionContinuityPlanner
import com.example.domain.PromotionDecision
import com.example.domain.SchoolCalendarConfig
import com.example.domain.SchoolNoticeRecord
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SlotType
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceSheet
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentFeeAccountSummary
import com.example.domain.StudentFeeGridCell
import com.example.domain.StudentFeeMonthRow
import com.example.domain.StudentLifecycle
import com.example.domain.TimetableCell
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * Audit-only JVM fixture exporter that calls the REAL production engines:
 * - [ChildSummaryEngine.buildSummary]
 * - [PromotionContinuityPlanner.buildCarryPlan] (which delegates to `buildCarriedChildSummaryPayload`)
 *
 * Writes 4 deterministic JSON fixtures under `tests/fixtures/` using fake Hindi & English data only:
 * 1. `childsummary-real-small.json`
 * 2. `childsummary-real-medium.json`
 * 3. `childsummary-real-max-engine.json`
 * 4. `childsummary-real-promo-carry.json`
 */
class ChildSummaryRealFixtureExporterTest {

    private val orgId = "org_demo_audit_01"
    private val schoolId = "sch_demo_01"
    private val session = "2026-2027"
    private val todayIso = "2026-12-20"
    private val nowMs = 1_797_724_800_000L // 2026-12-20T00:00:00Z

    private fun resolveRepoRoot(): File {
        var cur = File(".").absoluteFile.canonicalFile
        repeat(6) {
            if (File(cur, "firestore.rules").exists()) return cur
            cur = cur.parentFile ?: return@repeat
        }
        error("Could not locate repo root containing firestore.rules from ${File(".").absolutePath}")
    }

    private fun fakeSchool() = SchoolEntity(
        id = 1L,
        name = "आदर्श पब्लिक स्कूल (Adarsh Public School)",
        address = "सिविल लाइन्स, काल्पनिक नगर"
    )

    private fun fakeStudent(
        id: Long = 101L,
        name: String = "आरव शर्मा (Aarav Sharma)",
        rollNo: Int = 7,
        usesTransport: Boolean = false
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        session = session,
        admNo = "DEMO-$id",
        name = name,
        fatherName = "राजेश शर्मा",
        motherName = "अदिति शर्मा",
        dob = "2016-05-14",
        mobile = "",
        address = "सेक्टर 12, काल्पनिक नगर",
        rollNo = rollNo,
        className = "5th",
        section = "A",
        usesTransport = usesTransport,
        transportRouteId = if (usesTransport) "bus_north_1" else "",
        transportRouteName = if (usesTransport) "उत्तर मार्ग 1 (North Route 1)" else "",
        transportStopId = if (usesTransport) "st_2" else "",
        transportStopName = if (usesTransport) "स्टेशन चौक (Station Chowk)" else "",
        transportTripType = TransportTripType.BOTH_WAYS.wireValue,
        status = StudentLifecycle.STATUS_ACTIVE
    )

    private fun fakeRoute() = TransportRouteRecord(
        id = "bus_north_1",
        schoolId = schoolId,
        routeName = "उत्तर मार्ग 1 (North Route 1)",
        vehicleNumber = "XX00AA0001",
        vehicleType = "School Bus",
        driverName = "Demo Driver",
        driverPhone = "",
        stops = listOf(
            TransportStop("st_1", "मुख्य द्वार (Main Gate)", "07:10"),
            TransportStop("st_2", "स्टेशन चौक (Station Chowk)", "07:25"),
            TransportStop("st_3", "सेक्टर 14 (Sector 14)", "07:40")
        ),
        active = true
    )

    private fun buildFeeAccount(
        studentDocId: String,
        student: StudentEntity,
        receiptCount: Int,
        pendingMonthLabels: List<String>,
        totalDue: Int
    ): StudentFeeAccountSummary {
        val monthCodes = listOf("APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC", "JAN", "FEB", "MAR")
        val rows = monthCodes.mapIndexed { idx, code ->
            val tuition = StudentFeeGridCell(
                monthCode = code,
                headType = FeeHeadType.TUITION,
                label = "Tuition $code",
                scheduledAmount = 1500,
                paidAmount = if (idx < 3) 1500 else 0,
                concessionAllocated = 0,
                remainingDue = if (idx < 3) 0 else 1500,
                state = if (idx < 3) FeeCellState.PAID else FeeCellState.DUE
            )
            val transport = if (student.usesTransport) {
                StudentFeeGridCell(
                    monthCode = code,
                    headType = FeeHeadType.TRANSPORT,
                    label = "Transport $code",
                    scheduledAmount = 600,
                    paidAmount = if (idx < 3) 600 else 0,
                    concessionAllocated = 0,
                    remainingDue = if (idx < 3) 0 else 600,
                    state = if (idx < 3) FeeCellState.PAID else FeeCellState.DUE
                )
            } else null
            StudentFeeMonthRow(code, code, tuition, transport, emptyList())
        }
        val receipts = (1..receiptCount).map { i ->
            val day = (i * 2).coerceAtMost(28).toString().padStart(2, '0')
            FeeReceiptRecord(
                id = "rcpt_$i",
                schoolId = schoolId,
                session = session,
                receiptNumber = "RCPT-2026-DEMO-${i.toString().padStart(4, '0')}",
                deviceNodeCode = "D1",
                sequenceNo = i,
                receiptDateIso = "2026-11-$day",
                studentId = studentDocId,
                studentName = student.name,
                studentAdmNo = student.admNo,
                fatherName = student.fatherName,
                className = student.className,
                section = student.section,
                rollNo = student.rollNo,
                lineItems = listOf(
                    FeeReceiptLineItem(
                        lineId = "ln_$i",
                        lineType = FeeLineItemType.GRID_CELL,
                        monthCode = monthCodes[(i - 1) % monthCodes.size],
                        headKey = "TUITION",
                        title = "Tuition Fee",
                        quantity = 1,
                        unitPrice = 1500,
                        lineGrossAmount = 1500
                    )
                ),
                totalBeforeConcession = 1500,
                concessionMode = ConcessionMode.NONE,
                concessionScope = ConcessionScope.WHOLE_RECEIPT,
                netPayableAmount = 1500,
                amountPaid = 1500,
                balanceDueOnReceipt = 0,
                paymentMode = if (i % 2 == 0) PaymentMode.UPI else PaymentMode.CASH,
                receivedByUid = "uid_demo_staff",
                receivedByName = "Demo Office",
                issuedAtMs = nowMs - (receiptCount - i) * 86_400_000L
            )
        }
        return StudentFeeAccountSummary(
            studentDocId = studentDocId,
            student = student,
            usesTransport = student.usesTransport,
            monthRows = rows,
            allCells = rows.flatMap { it.allApplicableCells() },
            totalScheduledFee = 25_200,
            totalPaidOnGrid = receiptCount * 1500,
            totalConcessionOnGrid = 0,
            totalRemainingDue = totalDue,
            dueMonthsList = pendingMonthLabels,
            receipts = receipts,
            activeOverride = null
        )
    }

    private fun buildAttendanceSheets(
        studentDocId: String,
        dayCount: Int
    ): List<StudentAttendanceSheet> {
        val statuses = listOf(
            StudentAttendanceStatus.PRESENT,
            StudentAttendanceStatus.PRESENT,
            StudentAttendanceStatus.PRESENT,
            StudentAttendanceStatus.ABSENT,
            StudentAttendanceStatus.LEAVE,
            StudentAttendanceStatus.LATE,
            StudentAttendanceStatus.HALF_DAY
        )
        // Generate consecutive days going backward from 2026-12-19 across Dec & Nov 2026
        val dates = ArrayList<String>()
        for (d in 19 downTo 1) dates.add(String.format(Locale.US, "2026-12-%02d", d))
        for (d in 30 downTo 1) dates.add(String.format(Locale.US, "2026-11-%02d", d))
        for (d in 31 downTo 1) dates.add(String.format(Locale.US, "2026-10-%02d", d))

        return dates.take(dayCount).mapIndexed { idx, iso ->
            StudentAttendanceSheet(
                id = "att_$iso",
                schoolId = schoolId,
                session = session,
                className = "5th",
                section = "A",
                date = iso,
                entries = mapOf(studentDocId to StudentAttendanceEntry(statuses[idx % statuses.size])),
                updatedByUid = "uid_demo_teacher",
                updatedByName = "Demo Teacher",
                clientEditedAtMs = nowMs - idx * 3_600_000L
            ).withRecomputedCounts()
        }
    }

    private fun buildMarksForSubjects(studentId: Long, subjects: List<String>): List<MarkEntity> {
        return subjects.flatMap { subj ->
            MarkComponent.entries.mapIndexed { idx, comp ->
                val score = when (comp.maxMarks) {
                    10 -> 8
                    30 -> 24 + (idx % 5)
                    else -> 48 + (idx % 10)
                }
                MarkEntity(
                    studentId = studentId,
                    subjectName = subj,
                    componentKey = comp.key,
                    rawValue = score.toString()
                )
            }
        }
    }

    private fun buildMaxFeePolicy(): FeePolicyConfig {
        val parts = (1..12).map { i ->
            val month = i.toString().padStart(2, '0')
            InstallmentPartSpec(
                partIndex = i,
                label = "किस्त $i",
                shareBps = if (i < 12) 833 else 837,
                dueDateIso = "2026-$month-10",
                coveredMonths = emptyList()
            )
        }
        return FeePolicyConfig(
            id = schoolId,
            schoolId = schoolId,
            lateFinePolicy = LateFinePolicySpec(
                enabled = true,
                mode = LateFineMode.FLAT_ONCE,
                amountPaise = 5000L,
                graceDays = 5,
                defaultDueDayOfMonth = 10
            ),
            installmentPolicy = InstallmentPolicySpec(
                enabled = true,
                plans = listOf(InstallmentPlanSpec("plan_12", "Monthly 12 Installments", parts)),
                classPlanAssignments = mapOf("5th" to "plan_12")
            ),
            parentPolicyNote = "मासिक शुल्क प्रत्येक माह की दस तारीख तक जमा करें। विलंब होने पर विद्यालय नीति के अनुसार विलंब शुल्क लागू होगा और सूचना दी जाएगी।"
        )
    }

    private fun buildPeriodStructure(days: List<DayOfWeekCode>, periodCount: Int): SchoolPeriodStructure {
        val slots = ArrayList<PeriodSlot>()
        var min = 480 // 08:00
        for (p in 1..periodCount) {
            slots.add(PeriodSlot("p$p", SlotType.PERIOD, "Period $p", min, min + 40))
            min += 40
            if (p == 3) {
                slots.add(PeriodSlot("b1", SlotType.SHORT_BREAK, "Recess", min, min + 15))
                min += 15
            } else if (p == 6) {
                slots.add(PeriodSlot("l1", SlotType.LUNCH, "Lunch", min, min + 30))
                min += 30
            }
        }
        return SchoolPeriodStructure(
            schoolId = schoolId,
            workingDays = days,
            slotsByDay = days.associateWith { slots }
        )
    }

    private fun buildSmallInput(): ChildSummaryBuildInput {
        val stuDocId = "stu_demo_small"
        val stu = fakeStudent(id = 101L, usesTransport = false)
        return ChildSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolId,
            school = fakeSchool(),
            studentDocId = stuDocId,
            student = stu,
            session = session,
            todayIso = todayIso,
            nowMs = nowMs,
            existingGuardianUids = listOf("uid_demo_parent_1"),
            attendanceSheets = buildAttendanceSheets(stuDocId, dayCount = 5),
            feeAccountSummary = buildFeeAccount(stuDocId, stu, receiptCount = 1, pendingMonthLabels = listOf("DEC"), totalDue = 1500),
            schoolNotices = listOf(
                SchoolNoticeRecord(
                    id = "n_small_1",
                    schoolId = schoolId,
                    title = "शीतकालीन अवकाश सूचना (Winter Break)",
                    bodyText = "विद्यालय 25 दिसम्बर से 3 जनवरी तक बंद रहेगा।",
                    noticeDateIso = "2026-12-18",
                    createdByUid = "uid_demo_owner",
                    createdByName = "Principal",
                    createdAtMs = nowMs - 86_400_000L
                )
            )
        )
    }

    private fun buildMediumInput(): ChildSummaryBuildInput {
        val stuDocId = "stu_demo_med"
        val stu = fakeStudent(id = 102L, name = "अदिति वर्मा (Aditi Verma)", rollNo = 12, usesTransport = true)
        val subjects = listOf("गणित (Mathematics)", "विज्ञान (Science)", "हिन्दी (Hindi)", "English", "Social Studies")
        val days = DayOfWeekCode.defaultWorkingDays
        val ps = buildPeriodStructure(days, periodCount = 6)
        val cells = days.flatMap { day ->
            (1..6).map { p ->
                TimetableCell(
                    id = "${day.name}_p$p",
                    schoolId = schoolId,
                    session = session,
                    className = "5th",
                    section = "A",
                    day = day,
                    slotId = "p$p",
                    subjectName = subjects[(p - 1) % subjects.size],
                    teacherId = "t_demo_$p",
                    teacherName = "Teacher $p",
                    clientEditedAtMs = nowMs - 10_000L
                )
            }
        }
        val cal = SchoolCalendarConfig(
            schoolId = schoolId,
            session = session,
            holidays = listOf(
                CalendarHoliday("h_1", "शीतकालीन अवकाश (Winter Break)", "2026-12-25", "2027-01-03"),
                CalendarHoliday("h_2", "गणतंत्र दिवस (Republic Day)", "2027-01-26", "2027-01-26")
            ),
            halfWorkingDays = listOf(
                HalfWorkingDayEntry("hw_1", "2026-12-22", "वार्षिक खेल दिवस (Sports Day)")
            )
        )
        return ChildSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolId,
            school = fakeSchool(),
            studentDocId = stuDocId,
            student = stu,
            session = session,
            todayIso = todayIso,
            nowMs = nowMs,
            existingGuardianUids = listOf("uid_demo_parent_1", "uid_demo_parent_2"),
            existingPhotoUrl = "https://cdn.school.example/photos/demo-med.jpg",
            attendanceSheets = buildAttendanceSheets(stuDocId, dayCount = 20),
            feeAccountSummary = buildFeeAccount(
                stuDocId,
                stu,
                receiptCount = 4,
                pendingMonthLabels = listOf("OCT", "NOV", "DEC"),
                totalDue = 6300
            ),
            studentMarks = buildMarksForSubjects(stu.id, subjects).filter { it.componentKey.startsWith("T1_") },
            subjectNames = subjects,
            schoolNotices = (1..4).map { i ->
                SchoolNoticeRecord(
                    id = "n_med_$i",
                    schoolId = schoolId,
                    title = "विद्यालय सूचना #$i — अभिभावक बैठक व परीक्षा",
                    bodyText = "सभी अभिभावकों से अनुरोध है कि छात्र डायरी नियमित रूप से देखें और समय पर हस्ताक्षर करें।",
                    noticeDateIso = "2026-12-${(10 + i).toString().padStart(2, '0')}",
                    pinned = i == 1,
                    createdByUid = "uid_demo_owner",
                    createdByName = "Principal",
                    createdAtMs = nowMs - i * 10_000L
                )
            },
            classDiaryEntries = (1..10).map { i ->
                ClassDiaryEntry(
                    id = "d_med_$i",
                    schoolId = schoolId,
                    session = session,
                    dateIso = "2026-12-${(10 + (i % 9)).toString().padStart(2, '0')}",
                    className = "5th",
                    section = "A",
                    subjectName = subjects[(i - 1) % subjects.size],
                    classwork = "अध्याय $i का मुख्य अभ्यास व उदाहरण पूर्ण किए।",
                    homework = "प्रश्न 1 से 8 तक कॉपी में हल करके लाएं।",
                    dueDateIso = "2026-12-21",
                    authorUid = "uid_demo_t1",
                    authorName = "Teacher 1",
                    updatedAtMs = nowMs - i * 1000L
                )
            },
            schoolCalendar = cal,
            transportRoutes = listOf(fakeRoute()),
            curriculumPlans = subjects.take(4).mapIndexed { idx, subj ->
                CurriculumPlanRecord(
                    id = "cp_med_$idx",
                    schoolId = schoolId,
                    session = session,
                    className = "5th",
                    subjectName = subj,
                    chapters = listOf(
                        CurriculumChapter("c1", 1, "अध्याय 1: मूल अवधारणा", status = ChapterStatus.COMPLETED, actualCompletedDate = "2026-10-10"),
                        CurriculumChapter("c2", 2, "अध्याय 2: अभ्यास कार्य", status = ChapterStatus.IN_PROGRESS, plannedEndDate = "2026-12-28")
                    ),
                    clientEditedAtMs = nowMs - idx * 5000L
                )
            },
            libraryBooks = listOf(
                LibraryBookRecord(id = "bk_1", schoolId = schoolId, title = "पंचतंत्र की कहानियाँ (Panchatantra)")
            ),
            libraryLoans = listOf(
                LibraryLoanRecord(
                    id = "ln_med_1",
                    schoolId = schoolId,
                    bookId = "bk_1",
                    bookTitle = "पंचतंत्र की कहानियाँ",
                    accessionNumber = "DEMO-ACC-1",
                    borrowerType = LibraryBorrowerType.STUDENT,
                    borrowerId = stuDocId,
                    borrowerName = stu.name,
                    issueDateIso = "2026-12-05",
                    dueDateIso = "2026-12-22",
                    status = LibraryLoanStatus.ISSUED
                )
            ),
            timetableCells = cells,
            periodStructure = ps
        )
    }

    private fun buildMaxEngineInput(): ChildSummaryBuildInput {
        val stuDocId = "stu_demo_max"
        val stu = fakeStudent(
            id = 103L,
            name = "आरव कुमार शर्मा — दीर्घ नाम परीक्षण (Aarav Kumar Sharma Extended Name Test)",
            rollNo = 42,
            usesTransport = true
        )
        // 12 long Hindi+English subjects (hits MAX_RESULT_SUBJECTS=12 and MAX_CURRICULUM_SUBJECTS=12)
        val subjects = listOf(
            "हिन्दी भाषा व व्याकरण (Hindi Literature)",
            "अंग्रेज़ी साहित्य व ग्रामर (English Lit)",
            "गणित व तार्किक अभ्यास (Mathematics Adv)",
            "विज्ञान एवं प्रयोगशाला (General Science)",
            "सामाजिक विज्ञान व इतिहास (Social Study)",
            "संस्कृत व्याकरण व श्लोक (Sanskrit Core)",
            "कम्प्यूटर विज्ञान व कोडिंग (Computer Sc)",
            "पर्यावरण अध्ययन व संरक्षण (EVS Project)",
            "नैतिक शिक्षा एवं जीवन कौशल (Moral Edu)",
            "चित्रकला एवं हस्तशिल्प (Art and Craft)",
            "संगीत एवं ललित कला (Music and Arts)",
            "शारीरिक शिक्षा व योग (Physical Educ)"
        )
        // 7 working days x 10 periods (hits MAX_TIMETABLE_DAYS=7 x 10)
        val allDays = DayOfWeekCode.entries.toList()
        val ps = buildPeriodStructure(allDays, periodCount = 10)
        val ttCells = allDays.flatMap { day ->
            (1..10).map { p ->
                TimetableCell(
                    id = "${day.name}_p$p",
                    schoolId = schoolId,
                    session = session,
                    className = "5th",
                    section = "A",
                    day = day,
                    slotId = "p$p",
                    subjectName = subjects[(p - 1) % subjects.size],
                    teacherId = "t_demo_$p",
                    teacherName = "Demo Teacher $p",
                    clientEditedAtMs = nowMs - 10_000L
                )
            }
        }
        // 20 max-length upcoming calendar items
        val holidays = (1..14).map { i ->
            val d = i.toString().padStart(2, '0')
            CalendarHoliday(
                id = "h_max_$i",
                name = "विद्यालय अवकाश व सांस्कृतिक कार्यक्रम क्रमांक $i — विशेष सूचना",
                startDate = "2027-01-$d",
                endDate = "2027-01-${(i + 1).toString().padStart(2, '0')}"
            )
        }
        val halfDays = (15..17).map { i ->
            HalfWorkingDayEntry(
                id = "hw_max_$i",
                date = "2027-01-${i.toString().padStart(2, '0')}",
                name = "अर्द्ध-दिवसीय शैक्षणिक एवं खेलकूद गतिविधि दिवस #$i"
            )
        }
        val exams = listOf(
            ExamScheduleRecord(
                id = "ex_max_1",
                schoolId = schoolId,
                session = session,
                examType = ExamCategoryType.HALF_YEARLY,
                title = "वार्षिक एवं अर्द्धवार्षिक मुख्य परीक्षा समय-सारिणी",
                entries = listOf(
                    ExamScheduleEntry("e1", "5th", "गणित", "2027-01-18", "09:00", "12:00"),
                    ExamScheduleEntry("e2", "5th", "विज्ञान", "2027-01-20", "09:00", "12:00")
                )
            )
        )
        val ptms = (19..20).map { i ->
            ParentMeetingRecord(
                id = "ptm_max_$i",
                schoolId = schoolId,
                session = session,
                title = "अभिभावक शिक्षक संवाद व प्रगति समीक्षा बैठक #$i",
                dateIso = "2027-01-${i.toString().padStart(2, '0')}",
                className = "ALL",
                section = "ALL",
                createdByUid = "uid_demo_owner",
                createdByName = "Principal"
            )
        }
        val notices = (1..10).map { i ->
            SchoolNoticeRecord(
                id = "n_max_$i",
                schoolId = schoolId,
                title = "महत्वपूर्ण विद्यालय परिपत्र संख्या $i: आगामी परीक्षा, परियोजना कार्य एवं अभिभावक सहभागिता हेतु आवश्यक दिशा-निर्देश जारी",
                bodyText = "सभी छात्र-छात्राओं एवं अभिभावकों को सूचित किया जाता है कि कक्षा 5A के सभी विषयों का पाठ्यक्रम समय पर पूर्ण हो रहा है। कृपया अपने बच्चे की अभ्यास पुस्तिका, परियोजना फ़ाइल तथा हस्ताक्षरित डायरी प्रतिदिन जाँचें। आगामी शैक्षणिक गतिविधियों एवं समय-सारिणी के लिए नियमित रूप से विद्यालय सूचना देखें।",
                noticeDateIso = "2026-12-${(10 + (i % 10)).toString().padStart(2, '0')}",
                pinned = i <= 2,
                createdByUid = "uid_demo_owner",
                createdByName = "Principal",
                createdAtMs = nowMs - i * 1000L
            )
        }
        val diary60 = (1..60).map { i ->
            val day = ((i - 1) % 28 + 1).toString().padStart(2, '0')
            val month = if (i <= 28) "10" else if (i <= 56) "11" else "12"
            ClassDiaryEntry(
                id = "d_max_$i",
                schoolId = schoolId,
                session = session,
                dateIso = "2026-$month-$day",
                className = "5th",
                section = "A",
                subjectName = subjects[(i - 1) % subjects.size],
                classwork = "अध्याय $i के सभी मुख्य बिंदु, उदाहरण एवं तालिकाएँ श्यामपट्ट पर समझाई गईं तथा कक्षा अभ्यास कार्य पूर्ण कराया गया।",
                homework = "पाठ्यपुस्तक पृष्ठ संख्या ${i + 10} से प्रश्न 1 से 12 तक साफ़ अक्षरों में अपनी गृहकार्य पुस्तिका में हल करें और याद करें।",
                dueDateIso = "2026-12-22",
                authorUid = "uid_demo_t1",
                authorName = "Teacher 1",
                updatedAtMs = nowMs - i * 1000L
            )
        }
        val currPlans = subjects.mapIndexed { idx, subj ->
            CurriculumPlanRecord(
                id = "cp_max_$idx",
                schoolId = schoolId,
                session = session,
                className = "5th",
                subjectName = subj,
                chapters = listOf(
                    CurriculumChapter("c1", 1, "अध्याय 1: प्रारंभिक अध्ययन", status = ChapterStatus.COMPLETED, actualCompletedDate = "2026-09-15"),
                    CurriculumChapter(
                        "c2",
                        2,
                        "अध्याय ${idx + 2}: प्राकृतिक संसाधनों का संरक्षण और पर्यावरण संतुलन का विस्तृत वैज्ञानिक अध्ययन व प्रयोगशाला",
                        status = ChapterStatus.IN_PROGRESS,
                        plannedEndDate = "2027-01-15"
                    )
                ),
                clientEditedAtMs = nowMs - idx * 2000L
            )
        }
        val books = (1..5).map { i ->
            LibraryBookRecord(
                id = "bk_max_$i",
                schoolId = schoolId,
                title = "पुस्तकालय संदर्भ ग्रंथ क्रमांक $i: भारतीय विज्ञान, इतिहास एवं नैतिक कथाओं का विस्तृत संकलन"
            )
        }
        val loans = (1..5).map { i ->
            LibraryLoanRecord(
                id = "ln_max_$i",
                schoolId = schoolId,
                bookId = "bk_max_$i",
                bookTitle = "Old Title $i",
                accessionNumber = "DEMO-ACC-$i",
                borrowerType = LibraryBorrowerType.STUDENT,
                borrowerId = stuDocId,
                borrowerName = stu.name,
                issueDateIso = "2026-11-20",
                dueDateIso = "2026-12-${(i * 2).toString().padStart(2, '0')}",
                status = LibraryLoanStatus.ISSUED,
                fineDuePaise = 2500L * i,
                finePaidPaise = 0L,
                fineStatus = LibraryFineStatus.PENDING
            )
        }
        val pendingMonths18 = (1..18).map { i -> "MONTH_${i.toString().padStart(2, '0')}_2026_PENDING" }
        // Provide 45 sheets so even after Sunday exclusions >= 31 working days remain for recentDays cap
        return ChildSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolId,
            school = fakeSchool(),
            studentDocId = stuDocId,
            student = stu,
            session = session,
            todayIso = todayIso,
            nowMs = nowMs,
            existingGuardianUids = listOf("uid_demo_g1", "uid_demo_g2", "uid_demo_g3", "uid_demo_g4"),
            existingPhotoUrl = "https://cdn.school.example/photos/demo-max-student-avatar.jpg",
            attendanceSheets = buildAttendanceSheets(stuDocId, dayCount = 45),
            feeAccountSummary = buildFeeAccount(
                stuDocId,
                stu,
                receiptCount = 10,
                pendingMonthLabels = pendingMonths18,
                totalDue = 28_500
            ),
            feePolicy = buildMaxFeePolicy(),
            studentMarks = buildMarksForSubjects(stu.id, subjects),
            subjectNames = subjects,
            schoolNotices = notices,
            classDiaryEntries = diary60,
            schoolCalendar = SchoolCalendarConfig(
                schoolId = schoolId,
                session = session,
                holidays = holidays,
                halfWorkingDays = halfDays
            ),
            examSchedules = exams,
            transportRoutes = listOf(fakeRoute()),
            curriculumPlans = currPlans,
            libraryBooks = books,
            libraryLoans = loans,
            timetableCells = ttCells,
            periodStructure = ps,
            parentMeetings = ptms
        )
    }

    @Test
    fun exportRealEngineFixtures() {
        val repoRoot = resolveRepoRoot()
        val outDir = File(repoRoot, "tests/fixtures").apply { mkdirs() }

        val small = ChildSummaryEngine.buildSummary(buildSmallInput())
        val medium = ChildSummaryEngine.buildSummary(buildMediumInput())
        val maxEngine = ChildSummaryEngine.buildSummary(buildMaxEngineInput())

        // Promotion carry payload produced by the REAL PromotionContinuityPlanner
        val oldSnap = ExistingChildSummarySnapshot(
            childKey = "stu_demo_max",
            orgId = orgId,
            schoolId = schoolId,
            guardianUids = listOf("uid_demo_g1", "uid_demo_g2", "uid_demo_g3", "uid_demo_g4"),
            rawPayload = maxEngine.payload
        )
        val carryPlan = PromotionContinuityPlanner.buildCarryPlan(
            orgId = orgId,
            schoolId = schoolId,
            rows = listOf(
                PromotionContinuityInputRow(
                    oldChildKey = "stu_demo_max",
                    newChildKey = "stu_demo_promoted_2027",
                    decision = PromotionDecision.PROMOTED,
                    toClassName = "6th",
                    toSection = "A",
                    toRollNo = 1
                )
            ),
            existingByChildKey = mapOf("stu_demo_max" to oldSnap),
            nowMs = nowMs
        )
        assertEquals(1, carryPlan.itemsNeedingNewWrite.size)
        val promoCarryPayload = carryPlan.itemsNeedingNewWrite.first().newSummaryPayload

        val exports = listOf(
            "childsummary-real-small.json" to small.payload,
            "childsummary-real-medium.json" to medium.payload,
            "childsummary-real-max-engine.json" to maxEngine.payload,
            "childsummary-real-promo-carry.json" to promoCarryPayload
        )

        for ((fileName, payload) in exports) {
            val json = toJson(payload)
            val bytes = json.toByteArray(Charsets.UTF_8).size
            File(outDir, fileName).writeText(json + "\n", Charsets.UTF_8)

            val estBytes = ChildSummaryEngine.estimateUtf8DocumentBytes(payload)
            val localVal = ChildSummaryLocalSchemaValidator.validate(
                orgId = orgId,
                childKey = payload["childKey"].toString(),
                payload = payload
            )
            val attendanceDays = ((payload["attendance"] as? Map<*, *>)?.get("recentDays") as? List<*>)?.size ?: 0
            val feesMap = payload["fees"] as? Map<*, *>
            val receipts = (feesMap?.get("lastReceipts") as? List<*>)?.size ?: 0
            val pendingMonths = (feesMap?.get("pendingMonths") as? List<*>)?.size ?: 0
            val installments = (feesMap?.get("installments") as? List<*>)?.size ?: 0
            val results = (payload["results"] as? List<*>)?.size ?: 0
            val notices = (payload["notices"] as? List<*>)?.size ?: 0
            val diary = (payload["diary"] as? List<*>)?.size ?: 0
            val curriculum = (payload["curriculum"] as? List<*>)?.size ?: 0
            val openLoans = ((payload["library"] as? Map<*, *>)?.get("openLoans") as? List<*>)?.size ?: 0
            val ttDays = ((payload["timetable"] as? Map<*, *>)?.get("days") as? List<*>)?.size ?: 0
            val calendar = (payload["calendar"] as? List<*>)?.size ?: 0

            println(
                "FIXTURE=$fileName jsonBytes=$bytes engineEstBytes=$estBytes topKeys=${payload.size} " +
                    "truncated=${payload["truncated"]} localValid=${localVal.valid} " +
                    "localReason='${localVal.failureReasonEn}' " +
                    "counts={attDays=$attendanceDays,receipts=$receipts,pendingMonths=$pendingMonths," +
                    "installments=$installments,results=$results,notices=$notices,diary=$diary," +
                    "curriculum=$curriculum,openLoans=$openLoans,ttDays=$ttDays,calendar=$calendar}"
            )
        }

        // Assert real engine payloads pass local validator
        assertTrue(
            "small must pass local validator",
            ChildSummaryLocalSchemaValidator.validate(orgId, "stu_demo_small", small.payload).valid
        )
        assertTrue(
            "medium must pass local validator",
            ChildSummaryLocalSchemaValidator.validate(orgId, "stu_demo_med", medium.payload).valid
        )
        assertTrue(
            "max-engine must pass local validator",
            ChildSummaryLocalSchemaValidator.validate(orgId, "stu_demo_max", maxEngine.payload).valid
        )

        // Confirm max-engine truly stays under 90,000 B engine cap & emits NO promo/link keys
        assertTrue(maxEngine.estimatedBytes < ChildSummaryContract.MAX_DOCUMENT_BYTES)
        assertFalse("lastLinkCode" in maxEngine.payload)
        assertFalse("studentRootId" in maxEngine.payload)
        assertFalse("promotedFromChildKey" in maxEngine.payload)
        assertFalse("promotedToChildKey" in maxEngine.payload)

        // Confirm promo-carry starts EMPTY (no stale heavy blocks) and contains promo keys
        assertTrue("studentRootId" in promoCarryPayload)
        assertTrue("promotedFromChildKey" in promoCarryPayload)
        assertFalse("transport" in promoCarryPayload)
        assertFalse("timetable" in promoCarryPayload)
        assertFalse("calendar" in promoCarryPayload)
        assertFalse("curriculum" in promoCarryPayload)
        assertFalse("library" in promoCarryPayload)
        assertFalse("nextEvent" in promoCarryPayload)
        assertEquals(0, (promoCarryPayload["diary"] as List<*>).size)
        assertEquals(0, (promoCarryPayload["results"] as List<*>).size)
        assertEquals(0, (promoCarryPayload["notices"] as List<*>).size)
        assertNotNull(promoCarryPayload["guardianUids"])

        // Confirm files exist
        exports.forEach { (name, _) ->
            assertTrue("Missing exported fixture $name", File(outDir, name).exists())
        }
    }

    private fun toJson(value: Any?, indent: Int = 0): String {
        val pad = "  ".repeat(indent)
        val innerPad = "  ".repeat(indent + 1)
        return when (value) {
            null -> "null"
            is Boolean -> if (value) "true" else "false"
            is Int, is Long, is Short, is Byte -> value.toString()
            is Double -> if (value.isFinite()) value.toString() else "0.0"
            is Float -> if (value.isFinite()) value.toString() else "0.0"
            is String -> jsonString(value)
            is Map<*, *> -> {
                if (value.isEmpty()) "{}"
                else value.entries.joinToString(
                    separator = ",\n",
                    prefix = "{\n",
                    postfix = "\n$pad}"
                ) { (k, v) -> "$innerPad${jsonString(k.toString())}: ${toJson(v, indent + 1)}" }
            }
            is Iterable<*> -> {
                val list = value.toList()
                if (list.isEmpty()) "[]"
                else list.joinToString(
                    separator = ",\n",
                    prefix = "[\n",
                    postfix = "\n$pad]"
                ) { item -> "$innerPad${toJson(item, indent + 1)}" }
            }
            else -> jsonString(value.toString())
        }
    }

    private fun jsonString(raw: String): String {
        val sb = StringBuilder(raw.length + 2)
        sb.append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }
}

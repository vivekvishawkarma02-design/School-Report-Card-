package com.example.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ClassGroupEntity
import com.example.data.LegacyBackupPayload
import com.example.data.ReportCardRepository
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMarkEditLog
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudMembershipEntry
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSavedRole
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.TimetableRepository
import com.example.domain.AdmissionEnquiryRecord
import com.example.domain.AutoGenerateConfig
import com.example.domain.AutoGenerateProgress
import com.example.domain.AutoGenerateResult
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.BirthdayPersonType
import com.example.domain.BusDriverLinkState
import com.example.domain.CalendarHoliday
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.CashBookSettingsConfig
import com.example.domain.CertificateType
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.ConcessionMode
import com.example.domain.ConcessionPolicySpec
import com.example.domain.ConcessionScope
import com.example.domain.ConsentEntry
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentStatus
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.CurriculumChapter
import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumTemplateRecord
import com.example.domain.CurriculumThresholdSettings
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DayOfWeekCode
import com.example.domain.DocumentTypeConfig
import com.example.domain.DuplicateConfidence
import com.example.domain.DuplicateStudentMatch
import com.example.domain.EnquirySettingsConfig
import com.example.domain.EntityLinkedRecordsSummary
import com.example.domain.EntityLookup
import com.example.domain.ExamCategoryType
import com.example.domain.ExamRoomRecord
import com.example.domain.ExamScheduleRecord
import com.example.domain.FeeLineItemType
import com.example.domain.FeeMessageTemplates
import com.example.domain.FeeMessageType
import com.example.domain.FeeReceiptLineItem
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.HalfWorkingDayEntry
import com.example.domain.HardConflictType
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IncidentLogRecord
import com.example.domain.InstallmentPolicySpec
import com.example.domain.LateFinePolicySpec
import com.example.domain.LeaveReason
import com.example.domain.LibraryBookRecord
import com.example.domain.LibraryLoanRecord
import com.example.domain.LibrarySettingsRecord
import com.example.domain.MemberAccessChangeDiff
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.NameAliasSet
import com.example.domain.OneTimeAdmissionFeePolicySpec
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.ParentMeetingRecord
import com.example.domain.PaymentMode
import com.example.domain.PeriodSlot
import com.example.domain.PromotionDecision
import com.example.domain.PtmStudentCallEntry
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.domain.ResolvedStudentDocumentItem
import com.example.domain.ResultStatus
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryRuleConfig
import com.example.domain.SchoolCertificateRecord
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.SessionCopyOptions
import com.example.domain.SessionTransitionRecord
import com.example.domain.SessionTransitionStatus
import com.example.domain.SiblingDiscountPolicySpec
import com.example.domain.SlotType
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.StockCategory
import com.example.domain.StockItem
import com.example.domain.StockSettings
import com.example.domain.StockSupplier
import com.example.domain.StockTransferRecord
import com.example.domain.StockUnifiedItemSummary
import com.example.domain.StockVariantBalance
import com.example.domain.StockVariantOption
import com.example.domain.StudentAttendanceEditLog
import com.example.domain.StudentAttendanceEntry
import com.example.domain.StudentAttendanceStatus
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentPromotionDraft
import com.example.domain.StudentRemarkRecord
import com.example.domain.SubstitutionNeedItem
import com.example.domain.TeacherLeaveRecord
import com.example.domain.TeacherProfile
import com.example.domain.TimetableCell
import com.example.domain.TimetableConflictNotice
import com.example.domain.TimetableHardConflict
import com.example.domain.TimetableUndoSnapshot
import com.example.domain.TransportDeleteCheckResult
import com.example.domain.TransportResolvedDisplay
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocumentType
import com.example.domain.WhatsAppBulkQueueState
import com.example.util.MembersActionErrorDialogState
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

enum class ModalRegistryKind {
    DIALOG,
    BOTTOM_SHEET,
    CUSTOM_DIALOG,
    FULL_SCREEN
}

data class DialogRegistryEntry(
    val id: String,
    val module: String,
    val sourceFile: String,
    val composableName: String,
    val kind: ModalRegistryKind,
    val expectedTitleEn: String,
    val expectedTitleHi: String = expectedTitleEn,
    val expectCancelOrClose: Boolean = true,
    val lazyContentExpected: Boolean = false,
    val content: @Composable (isHindi: Boolean) -> Unit
)

object DialogRegistryFixtures {
    const val SCHOOL_DOC_ID = "sch_m7"
    const val SCHOOL_NAME = "Adarsh Vidyalaya"
    const val SESSION = "2026-2027"
    const val TODAY_ISO = "2026-12-15"

    val schoolEntity = SchoolEntity(
        id = 1L,
        name = SCHOOL_NAME,
        address = "Jaipur",
        mobile = "9876543210",
        email = "office@school.test",
        active = true
    )

    val secondSchoolEntity = SchoolEntity(
        id = 2L,
        name = "Adarsh Vidyalaya Branch 2",
        address = "Ajmer",
        mobile = "9876500000",
        active = true
    )

    val classGroup = ClassGroupEntity(
        id = 1L,
        schoolId = 1L,
        name = "Primary",
        shortLabel = "PRI",
        sortOrder = 1
    )

    val schoolClass = SchoolClassEntity(
        id = 1L,
        schoolId = 1L,
        classGroupId = 1L,
        name = "6",
        sortOrder = 6
    )

    val student = StudentEntity(
        id = 101L,
        schoolId = 1L,
        classId = 1L,
        session = SESSION,
        admNo = "ADM-101",
        name = "Aarav Sharma",
        fatherName = "Rajesh Sharma",
        motherName = "Sunita Sharma",
        dob = "2015-05-12",
        mobile = "9876543210",
        address = "Jaipur",
        className = "6",
        section = "A",
        rollNo = 12
    )

    val secondStudent = StudentEntity(
        id = 102L,
        schoolId = 1L,
        classId = 1L,
        session = SESSION,
        admNo = "ADM-102",
        name = "Ananya Verma",
        fatherName = "Suresh Verma",
        motherName = "Kavita Verma",
        dob = "2015-08-20",
        mobile = "9876543211",
        address = "Jaipur",
        className = "6",
        section = "A",
        rollNo = 13
    )

    val ownerMember = CloudMember(
        id = "u_owner",
        uid = "u_owner",
        name = "R. Sharma",
        email = "owner@school.test",
        role = OrgRole.OWNER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = true,
        permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
    )

    val teacherMember = CloudMember(
        id = "u_teacher",
        uid = "u_teacher",
        name = "Meera Joshi",
        email = "meera@school.test",
        role = OrgRole.TEACHER.name,
        status = MemberStatus.ACTIVE.wireValue,
        allSchools = false,
        schools = listOf(SCHOOL_DOC_ID),
        permissions = MemberPermissions.presetFor(OrgRole.TEACHER).toFirestoreMap()
    )

    val savedRole = CloudSavedRole(
        id = "role_clerk",
        name = "Fee Clerk",
        permissions = MemberPermissions.presetFor(OrgRole.OFFICE_OPERATOR).toFirestoreMap()
    )

    val teacher = TeacherProfile(
        id = "t_1",
        name = "Meera Joshi",
        mobile = "9811122233",
        email = "meera@school.test",
        subjects = listOf("Mathematics", "Science")
    )

    val periodSlot = PeriodSlot(
        id = "slot_1",
        type = SlotType.PERIOD,
        label = "Period 1",
        startMinutes = 480,
        endMinutes = 520
    )

    val stockCategories = listOf(
        StockCategory(id = "cat_1", schoolId = SCHOOL_DOC_ID, name = "Stationery & ID", sortOrder = 1),
        StockCategory(id = "cat_2", schoolId = SCHOOL_DOC_ID, name = "Uniforms", sortOrder = 2)
    )

    val stockSuppliers = listOf(
        StockSupplier(id = "sup_1", schoolId = SCHOOL_DOC_ID, name = "Vidya Publishers", phone = "9810011122"),
        StockSupplier(id = "sup_2", schoolId = SCHOOL_DOC_ID, name = "Metro Uniforms", phone = "9810022233")
    )

    val stockItems: List<StockItem> = listOf(
        StockItem(
            id = "stk_id_card",
            schoolId = SCHOOL_DOC_ID,
            categoryId = "cat_1",
            name = "ID Card",
            unit = "pcs",
            sellingPricePaise = 8000L,
            defaultCostPaise = 4000L,
            lowStockThreshold = 10
        ),
        StockItem(
            id = "stk_shirt",
            schoolId = SCHOOL_DOC_ID,
            categoryId = "cat_2",
            name = "School Shirt",
            unit = "pcs",
            sellingPricePaise = 35000L,
            defaultCostPaise = 22000L,
            lowStockThreshold = 5,
            trackBySize = true,
            variants = listOf(
                StockVariantOption(key = "s", label = "Size S"),
                StockVariantOption(key = "m", label = "Size M")
            )
        ),
        StockItem(id = "stk_tie", schoolId = SCHOOL_DOC_ID, categoryId = "cat_2", name = "School Tie", defaultCostPaise = 4500L),
        StockItem(id = "stk_belt", schoolId = SCHOOL_DOC_ID, categoryId = "cat_2", name = "School Belt", defaultCostPaise = 6000L),
        StockItem(id = "stk_diary", schoolId = SCHOOL_DOC_ID, categoryId = "cat_1", name = "School Diary", defaultCostPaise = 5000L),
        StockItem(id = "stk_notebook", schoolId = SCHOOL_DOC_ID, categoryId = "cat_1", name = "Notebook Pack", defaultCostPaise = 18000L)
    )

    val stockSummaries: List<StockUnifiedItemSummary> = stockItems.mapIndexed { idx, itm ->
        StockUnifiedItemSummary(
            item = itm,
            categoryName = if (itm.categoryId == "cat_1") "Stationery & ID" else "Uniforms",
            currentStock = 24 + idx * 4,
            variantBalances = if (itm.trackBySize) {
                itm.variants.map { v ->
                    StockVariantBalance(
                        variantKey = v.key,
                        variantLabel = v.label,
                        currentQty = 12,
                        lowStockThreshold = 5,
                        isLowStock = false,
                        sellingPricePaise = itm.sellingPricePaise
                    )
                }
            } else emptyList()
        )
    }

    val stockTransfer = StockTransferRecord(
        id = "xfer_1",
        fromSchoolId = SCHOOL_DOC_ID,
        toSchoolId = "sch_m7_2",
        itemId = "stk_id_card",
        itemName = "ID Card",
        quantity = 15,
        transferGroupId = "grp_1"
    )

    val librarySettings = LibrarySettingsRecord(schoolId = SCHOOL_DOC_ID)

    val libraryBook = LibraryBookRecord(
        id = "bk_1",
        schoolId = SCHOOL_DOC_ID,
        title = "Mathematics Olympiad",
        author = "R. S. Aggarwal",
        pricePaise = 25000L
    )

    val libraryLoan = LibraryLoanRecord(
        id = "ln_1",
        schoolId = SCHOOL_DOC_ID,
        bookId = "bk_1",
        bookTitle = "Mathematics Olympiad",
        accessionNumber = "LIB-1001",
        borrowerName = "Aarav Sharma",
        borrowerClassName = "6",
        borrowerSection = "A",
        issueDateIso = "2026-12-01",
        dueDateIso = "2026-12-10"
    )

    val feeReceipt = FeeReceiptRecord(
        id = "rcp_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        receiptNumber = "RCP-2627-A1-0001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        receiptDateIso = TODAY_ISO,
        studentId = "101",
        studentName = "Aarav Sharma",
        studentAdmNo = "ADM-101",
        fatherName = "Rajesh Sharma",
        className = "6",
        section = "A",
        rollNo = 12,
        lineItems = listOf(
            FeeReceiptLineItem(
                lineId = "l1",
                lineType = FeeLineItemType.GRID_CELL,
                monthCode = "2026-12",
                headKey = "TUITION",
                title = "Tuition Fee (Dec)",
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
        paymentMode = PaymentMode.UPI,
        receivedByUid = "u_owner",
        receivedByName = "R. Sharma",
        issuedAtMs = 1765780000000L
    )

    val transportStop = TransportStop(stopId = "stop_1", stopName = "Jhotwara Circle", monthlyFeeRs = 900)

    val transportRoute = TransportRouteRecord(
        id = "rt_1",
        schoolId = SCHOOL_DOC_ID,
        routeName = "Route 1 — North",
        vehicleNumber = "RJ-14-PA-1234",
        monthlyFeeRs = 900,
        stops = listOf(transportStop)
    )

    val transportDisplay = TransportResolvedDisplay(
        route = transportRoute,
        routeName = transportRoute.routeName,
        stop = transportStop,
        stopName = transportStop.stopName,
        stopNeedsUpdate = false,
        tripType = TransportTripType.BOTH_WAYS,
        computedRouteOrStopFeeRs = 900,
        effectiveMonthlyFeeRs = 900,
        effectiveStartMonth = "2026-04",
        effectiveEndMonth = "2027-03",
        attentionFlags = emptyList()
    )

    val salaryProfile = StaffSalaryProfileRecord(
        id = "sal_1",
        staffId = "t_1",
        staffName = "Meera Joshi",
        designation = "Senior Teacher",
        basicMonthlySalaryRs = 25000
    )

    val salaryRecord = SalaryMonthlyRecord(
        id = "2026-12__t_1",
        schoolId = SCHOOL_DOC_ID,
        yearMonth = "2026-12",
        staffId = "t_1",
        staffName = "Meera Joshi",
        basicSalaryRs = 25000
    )

    val salaryAdvance = StaffSalaryAdvanceRecord(
        id = "adv_1",
        schoolId = SCHOOL_DOC_ID,
        staffId = "t_1",
        staffName = "Meera Joshi",
        advanceDateIso = TODAY_ISO,
        principalAmountRs = 5000,
        monthlyInstalmentRs = 1000
    )

    val curriculumChapter = CurriculumChapter(
        id = "ch_1",
        order = 1,
        title = "Knowing Our Numbers"
    )

    val curriculumPlan = CurriculumPlanRecord(
        id = "plan_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        className = "6",
        subjectName = "Mathematics",
        chapters = listOf(curriculumChapter)
    )

    val curriculumTemplate = CurriculumTemplateRecord(
        id = "tmpl_1",
        schoolId = SCHOOL_DOC_ID,
        name = "NCERT Class 6 Maths",
        subjectName = "Mathematics",
        chapters = listOf(curriculumChapter)
    )

    val consentPurpose = ConsentPurposeDefinition(
        key = "purpose_photo",
        nameEn = "Student Photo & ID Card",
        nameHi = "छात्र फोटो और आईडी कार्ड",
        descriptionEn = "Print photo on student ID card and register.",
        descriptionHi = "छात्र आईडी कार्ड और रजिस्टर पर फोटो उपयोग।"
    )

    val consentEntry = ConsentEntry(
        purposeKey = "purpose_photo",
        status = ConsentStatus.GIVEN,
        consentDateIso = TODAY_ISO
    )

    val documentType = DocumentTypeConfig(
        id = "doc_tc",
        schoolId = SCHOOL_DOC_ID,
        name = "Transfer Certificate"
    )

    val resolvedDocumentItem = ResolvedStudentDocumentItem(
        docType = documentType,
        entry = StudentDocumentEntry(status = StudentDocumentStatus.PENDING),
        effectiveStatus = StudentDocumentStatus.PENDING
    )

    val timetableCell = TimetableCell(
        id = "cell_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        className = "6",
        section = "A",
        day = DayOfWeekCode.MON,
        slotId = "slot_1",
        subjectName = "Mathematics",
        teacherId = "t_1",
        teacherName = "Meera Joshi"
    )

    val schoolUiState = SchoolUiState(
        isInitialized = true,
        phase10HindiLabels = false,
        activeOrg = CloudOrganisation(id = "org_m7", name = SCHOOL_NAME, ownerUid = "u_owner"),
        currentMember = ownerMember,
        schools = listOf(schoolEntity, secondSchoolEntity),
        schoolRecordsByDocId = mapOf(
            SCHOOL_DOC_ID to CloudSchoolRecord(
                docId = SCHOOL_DOC_ID,
                stableId = 1L,
                name = SCHOOL_NAME,
                address = "Jaipur",
                mobile = "9876543210",
                email = "office@school.test",
                logoBase64 = "",
                active = true,
                classGroups = emptyList(),
                classes = emptyList()
            )
        ),
        schoolDocIdByLongId = mapOf(1L to SCHOOL_DOC_ID, 2L to "sch_m7_2"),
        schoolClasses = listOf(schoolClass),
        filter = FilterSelection(schoolId = 1L, session = SESSION, className = "6", section = "A"),
        orgPlanStatus = OrgPlanStatusSnapshot(
            currentPlan = SchoolPlanTier.AARAMBH,
            state = SchoolPlanState.FREE,
            activeChildCount = 2,
            currentLimit = 200
        ),
        teachers = listOf(teacher),
        allStudents = listOf(student, secondStudent)
    )

    fun uiStateFor(isHindi: Boolean): SchoolUiState = schoolUiState.copy(phase10HindiLabels = isHindi)

    fun ensureFirebaseInitialized(context: Context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("school-report-card-test")
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .build()
            )
        }
    }

    fun buildTestViewModel(isHindi: Boolean = false): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        ensureFirebaseInitialized(app)
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore unused in Robolectric UI test") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_m7",
            currentUserId = "u_owner",
            orgRepo = orgRepo,
            academicRepo = OrgAcademicRepository(orgRepo),
            teachersSetupRepo = TeachersAndSetupRepository(orgRepo),
            timetableRepo = TimetableRepository(orgRepo),
            leavesSubsRepo = LeavesAndSubstitutionsRepository(orgRepo),
            teacherAttendanceRepo = TeacherAttendanceAndScopeRepository(orgRepo),
            studentAttendanceRepo = StudentAttendanceRepository(orgRepo),
            localRepo = ReportCardRepository(AppDatabase.getInstance(app).reportCardDao()),
            connectivityMonitor = NetworkConnectivityMonitor(app),
            offlinePrefs = OfflinePrefsStore(app),
            startCloudObservers = false,
            initialUiStateForTest = uiStateFor(isHindi)
        )
    }

    val certificateRecord = SchoolCertificateRecord(
        id = "cert_tc_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        certificateType = CertificateType.TC,
        certificateNumber = "TC-2026-001",
        deviceNodeCode = "A1",
        sequenceNo = 1,
        issueDateIso = TODAY_ISO,
        studentId = "101",
        studentName = student.name,
        studentAdmNo = student.admNo,
        fatherName = student.fatherName,
        motherName = student.motherName,
        dob = student.dob,
        className = student.className,
        section = student.section,
        rollNo = student.rollNo,
        issuedByUid = "u_owner",
        issuedByName = "R. Sharma",
        issuedAtMs = 1765780000000L
    )

    val studentRemark = StudentRemarkRecord(
        id = "rem_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        studentId = "101",
        studentAdmNo = student.admNo,
        studentName = student.name,
        className = student.className,
        section = student.section,
        dateIso = TODAY_ISO,
        category = "Behaviour",
        note = "Helps classmates during lab",
        authorUid = "u_owner",
        authorName = "R. Sharma"
    )

    val parentMeeting = ParentMeetingRecord(
        id = "ptm_1",
        schoolId = SCHOOL_DOC_ID,
        session = SESSION,
        title = "Term 1 PTM",
        dateIso = TODAY_ISO,
        createdByUid = "u_owner",
        createdByName = "R. Sharma"
    )

    val ptmEntry = PtmStudentCallEntry(
        studentId = "101",
        studentName = student.name,
        className = student.className,
        section = student.section
    )

    val idCardSubjectData = IdCardSubjectData(
        kind = IdCardSubjectKind.STAFF,
        uniqueId = "staff_t1",
        fullName = teacher.name,
        badgeCodeLabel = "Staff: T-01",
        primaryRoleOrClassLine = "Designation: Senior Teacher",
        secondaryLineLabel = "Subjects:",
        secondaryLineValue = "Mathematics, Science",
        mobile = teacher.mobile
    )

    val promotionDraft = StudentPromotionDraft(
        schoolDocId = SCHOOL_DOC_ID,
        oldStudentDocId = "101",
        student = student,
        annualPercent = 78.5,
        annualResultStatus = ResultStatus.PASS,
        hasAnyAnnualMarks = true,
        proposedDecision = PromotionDecision.PROMOTED,
        decision = PromotionDecision.PROMOTED,
        toClassName = "7",
        toSection = "A",
        toRollNo = 1
    )

    val transitionRecord = SessionTransitionRecord(
        id = "tr_1",
        schoolId = SCHOOL_DOC_ID,
        fromSession = "2025-2026",
        toSession = SESSION,
        startDateIso = "2026-04-01",
        endDateIso = "2027-03-31",
        status = SessionTransitionStatus.COMPLETED,
        copyOptions = SessionCopyOptions()
    )

    val birthdayItem = BirthdayOccurrenceItem(
        personType = BirthdayPersonType.STUDENT,
        personId = "101",
        studentEntityId = 101L,
        name = student.name,
        fatherOrSubtitle = student.fatherName,
        className = student.className,
        section = student.section,
        admNoOrRole = student.admNo,
        rawDob = student.dob,
        birthYear = 2015,
        birthDay = 15,
        birthMonth = 12,
        celebrationDateIso = TODAY_ISO,
        daysUntil = 0,
        turningAge = 11,
        rawMobile = student.mobile,
        normalizedWhatsAppMobile = "919876543210"
    )
}

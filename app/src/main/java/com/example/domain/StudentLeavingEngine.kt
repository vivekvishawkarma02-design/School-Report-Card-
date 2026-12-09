package com.example.domain

import com.example.data.StudentEntity
import java.util.Locale

/**
 * Pure domain planner and validator for the atomic "Leaving School" lifecycle:
 * - TC issue + mark Left in ONE atomic batch (or mark Left without TC)
 * - Dues check & computed TC dues wording from the single [FeeCollectionEngine]
 * - Transport removal with fare capped at end of leaving month + preserved history snapshot
 * - Authorized pickup closure (`active = false`) and open/future gate pass cancellation
 * - Deterministic chunking below Firestore's 500-write batch limit with resume marker (`leavingInProgress`)
 * - Owner-only TC cancellation (with post-cancel checklist) and re-admission (with N7 plan limit check)
 * - Bonafide duplicate & post-TC warnings (Bonafide NEVER removes a student)
 */
object StudentLeavingEngine {

    /**
     * Configurable policy: when true, transport fare is charged up to the END of the leaving month
     * (inclusive) and stops for all subsequent months; past unpaid dues remain intact.
     */
    const val TRANSPORT_CHARGE_UNTIL_END_OF_LEAVING_MONTH = true

    /**
     * Safe per-WriteBatch operation cap strictly below Firestore's 500-write limit.
     */
    const val MAX_WRITES_PER_BATCH = 450

    const val AUDIT_ACTION_STUDENT_LEFT = "studentLeft"
    const val AUDIT_ACTION_TC_CANCELLED = "tcCancelled"
    const val AUDIT_ACTION_STUDENT_READMITTED = "studentReadmitted"
    const val AUDIT_ACTION_TC_PROCEED_WITH_DUES = "tcProceedWithDues"

    const val DUES_CLEARED_WORDING = "All school dues cleared"

    val DEFAULT_MONTH_ORDER: List<String> = listOf(
        "APR", "MAY", "JUN", "JUL", "AUG", "SEP",
        "OCT", "NOV", "DEC", "JAN", "FEB", "MAR"
    )

    private val MONTH_NUM_TO_CODE = listOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
    )

    // -------------------------------------------------------------------------
    // 1. DUES WARNING & COMPUTED TC WORDING (SINGLE FEE ENGINE)
    // -------------------------------------------------------------------------

    data class LeavingDueLineItem(
        val labelEn: String,
        val labelHi: String,
        val amountRs: Int,
        val headType: FeeHeadType? = null
    )

    data class StudentLeavingDuesSummary(
        val totalRemainingDueRs: Int,
        val itemisedLines: List<LeavingDueLineItem>,
        val isCleared: Boolean,
        val computedTcDuesWording: String,
        val refundableCautionDueRs: Int = 0
    )

    /**
     * Computes a student's outstanding dues exclusively via [FeeCollectionEngine.computeStudentFeeAccount]
     * (zero duplicate dues logic) and derives the exact TC dues wording.
     */
    fun computeDuesSummaryForLeaving(
        structure: FeeStructureConfig,
        student: StudentEntity,
        studentDocId: String,
        override: StudentFeeOverride?,
        receiptsForStudent: List<FeeReceiptRecord>,
        routes: List<TransportRouteRecord> = emptyList(),
        aliasSet: NameAliasSet = NameAliasSet.EMPTY,
        policy: FeePolicyConfig? = null,
        asOfDateIso: String = LeaveSubDateUtils.todayIso(),
        schoolCalendar: SchoolCalendarConfig? = null
    ): StudentLeavingDuesSummary {
        val account = FeeCollectionEngine.computeStudentFeeAccount(
            structure = structure,
            student = student,
            studentDocId = studentDocId,
            override = override,
            receiptsForStudent = receiptsForStudent,
            routes = routes,
            aliasSet = aliasSet
        )
        return summarizeAccountForLeaving(
            account = account,
            policy = policy,
            asOfDateIso = asOfDateIso,
            schoolCalendar = schoolCalendar
        )
    }

    fun summarizeAccountForLeaving(
        account: StudentFeeAccountSummary,
        policy: FeePolicyConfig? = null,
        asOfDateIso: String = LeaveSubDateUtils.todayIso(),
        schoolCalendar: SchoolCalendarConfig? = null
    ): StudentLeavingDuesSummary {
        val lines = mutableListOf<LeavingDueLineItem>()

        val prevDue = account.previousSessionDueCell?.remainingDue?.coerceAtLeast(0) ?: 0
        if (prevDue > 0) {
            lines += LeavingDueLineItem(
                labelEn = "Previous Session Due",
                labelHi = "पिछले सत्र की बकाया",
                amountRs = prevDue,
                headType = FeeHeadType.PREVIOUS_SESSION_DUE
            )
        }

        val stockDueSum = account.stockDueCells.sumOf { it.remainingDue.coerceAtLeast(0) }
        if (stockDueSum > 0) {
            lines += LeavingDueLineItem(
                labelEn = "Stock / Material Dues",
                labelHi = "स्टॉक / सामग्री बकाया",
                amountRs = stockDueSum,
                headType = FeeHeadType.STOCK_DUE
            )
        }

        val tuitionCells = account.monthRows.map { it.tuitionCell }.filter { it.remainingDue > 0 }
        val tuitionSum = tuitionCells.sumOf { it.remainingDue }
        if (tuitionSum > 0) {
            val months = tuitionCells.joinToString(", ") { it.monthCode }
            lines += LeavingDueLineItem(
                labelEn = "Tuition ($months)",
                labelHi = "ट्यूशन शुल्क ($months)",
                amountRs = tuitionSum,
                headType = FeeHeadType.TUITION
            )
        }

        val transportCells = account.monthRows.mapNotNull { it.transportCell }.filter { it.remainingDue > 0 }
        val transportSum = transportCells.sumOf { it.remainingDue }
        if (transportSum > 0) {
            val months = transportCells.joinToString(", ") { it.monthCode }
            lines += LeavingDueLineItem(
                labelEn = "Transport ($months)",
                labelHi = "परिवहन शुल्क ($months)",
                amountRs = transportSum,
                headType = FeeHeadType.TRANSPORT
            )
        }

        val examCells = account.monthRows.flatMap { it.examCells }.filter { it.remainingDue > 0 }
        val examSum = examCells.sumOf { it.remainingDue }
        if (examSum > 0) {
            val names = examCells.map { it.label }.distinct().joinToString(", ")
            lines += LeavingDueLineItem(
                labelEn = "Exam Fee ($names)",
                labelHi = "परीक्षा शुल्क ($names)",
                amountRs = examSum,
                headType = FeeHeadType.EXAM_YEARLY
            )
        }

        val baseTotalDue = account.totalRemainingDue.coerceAtLeast(0)
        val itemisedSum = lines.sumOf { it.amountRs }
        val residual = (baseTotalDue - itemisedSum).coerceAtLeast(0)
        if (residual > 0) {
            lines += LeavingDueLineItem(
                labelEn = "Other Pending Charges",
                labelHi = "अन्य बकाया मद",
                amountRs = residual,
                headType = null
            )
        }

        val lateFineRs = if (policy != null && policy.lateFinePolicy.enabled && baseTotalDue > 0) {
            val finePaise = FeePolicyEngine.computeAccountOverdueLateFinePaise(
                policy = policy,
                student = account.student,
                session = account.student.session,
                account = account,
                todayIso = asOfDateIso,
                schoolCalendar = schoolCalendar
            )
            FeePolicyConfig.paiseToWholeRupees(finePaise, policy.roundingMode)
        } else {
            0
        }
        if (lateFineRs > 0) {
            lines += LeavingDueLineItem(
                labelEn = "Late Fine (as of leaving)",
                labelHi = "विलंब शुल्क (विद्यालय छोड़ने तक)",
                amountRs = lateFineRs,
                headType = null
            )
        }

        val cautionPaise = if (policy != null) {
            FeePolicyEngine.computeRefundableCautionPaidPaise(policy, account.studentDocId, account.receipts)
        } else {
            account.receipts.filter { !it.isCancelled }.sumOf { it.policySnapshot?.refundableCautionPaise ?: 0L }
        }
        val cautionRefundDueRs = FeePolicyConfig.paiseToWholeRupees(
            cautionPaise,
            policy?.roundingMode ?: FeeRoundingMode.NEAREST
        )

        val totalDue = baseTotalDue + lateFineRs
        val isCleared = totalDue == 0
        val wording = if (isCleared) {
            DUES_CLEARED_WORDING
        } else {
            "Dues pending: ₹$totalDue"
        }
        return StudentLeavingDuesSummary(
            totalRemainingDueRs = totalDue,
            itemisedLines = lines,
            isCleared = isCleared,
            computedTcDuesWording = wording,
            refundableCautionDueRs = cautionRefundDueRs
        )
    }

    /**
     * Resolves the final TC dues wording. Never silently writes "All school dues cleared"
     * when [duesSummary.totalRemainingDueRs] > 0.
     */
    fun resolveTcDuesWording(
        duesSummary: StudentLeavingDuesSummary,
        ownerSelectedWording: String = ""
    ): String {
        if (duesSummary.isCleared) {
            return DUES_CLEARED_WORDING
        }
        val cleanCustom = StudentLifecycle.scrubSensitiveIdNumbers(ownerSelectedWording).trim()
        return if (cleanCustom.isNotBlank() && !cleanCustom.equals(DUES_CLEARED_WORDING, ignoreCase = true)) {
            cleanCustom.take(120)
        } else {
            duesSummary.computedTcDuesWording
        }
    }

    // -------------------------------------------------------------------------
    // 2. BONAFIDE WARNINGS (BONAFIDE NEVER REMOVES STUDENT)
    // -------------------------------------------------------------------------

    data class BonafideIssueWarning(
        val hasDuplicateInSession: Boolean = false,
        val existingBonafideNumber: String = "",
        val existingBonafideDateIso: String = "",
        val isAfterTcOrLeft: Boolean = false,
        val existingTcNumber: String = ""
    ) {
        val hasAnyWarning: Boolean get() = hasDuplicateInSession || isAfterTcOrLeft
    }

    fun evaluateBonafideWarnings(
        student: StudentEntity,
        session: String,
        studentDocId: String,
        schoolDocId: String,
        certificates: List<SchoolCertificateRecord>
    ): BonafideIssueWarning {
        val existingBonafide = StudentLifecycle.resolveBonafideMarker(
            student = student,
            certificates = certificates,
            session = session,
            studentDocId = studentDocId,
            schoolDocId = schoolDocId
        )
        val tcMarker = StudentLifecycle.resolveTcMarker(
            student = student,
            studentDocId = studentDocId,
            certificates = certificates,
            schoolDocId = schoolDocId
        )
        val isLeftOrTc = tcMarker != null || StudentLifecycle.isLeft(
            student = student,
            studentDocId = studentDocId,
            certificates = certificates,
            schoolDocId = schoolDocId
        )
        return BonafideIssueWarning(
            hasDuplicateInSession = existingBonafide != null,
            existingBonafideNumber = existingBonafide?.certificateNumber.orEmpty(),
            existingBonafideDateIso = existingBonafide?.issueDateIso.orEmpty(),
            isAfterTcOrLeft = isLeftOrTc,
            existingTcNumber = tcMarker?.tcNumber.orEmpty()
        )
    }

    // -------------------------------------------------------------------------
    // 3. TRANSPORT END-MONTH HELPER
    // -------------------------------------------------------------------------

    /**
     * Resolves the inclusive transport end month for a leaving student.
     * When [chargeUntilEndOfLeavingMonth] is true, transport fare continues through the leaving month
     * and stops for all months after it. If the student already had an earlier `transportEndMonth`,
     * the earlier month is kept.
     */
    fun resolveTransportEndMonthForLeaving(
        student: StudentEntity,
        leftDateIso: String,
        monthOrder: List<String> = DEFAULT_MONTH_ORDER,
        chargeUntilEndOfLeavingMonth: Boolean = TRANSPORT_CHARGE_UNTIL_END_OF_LEAVING_MONTH
    ): String {
        val ordered = monthOrder.ifEmpty { DEFAULT_MONTH_ORDER }
            .map { it.trim().uppercase(Locale.US) }
        val parts = leftDateIso.trim().split("-")
        val leavingMonthIdxInYear = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }
        val rawLeavingCode = leavingMonthIdxInYear?.let { MONTH_NUM_TO_CODE[it - 1] }
            ?: ordered.lastOrNull()
            ?: "MAR"

        val idxInOrder = ordered.indexOfFirst { it.equals(rawLeavingCode, ignoreCase = true) }
        val targetIdx = if (idxInOrder < 0) {
            ordered.lastIndex
        } else if (chargeUntilEndOfLeavingMonth) {
            idxInOrder
        } else {
            (idxInOrder - 1).coerceAtLeast(0)
        }
        val computedCode = ordered.getOrElse(targetIdx) { rawLeavingCode }

        val existingEnd = student.transportEndMonth.trim().uppercase(Locale.US)
        if (existingEnd.isNotBlank()) {
            val existingIdx = ordered.indexOfFirst { it.equals(existingEnd, ignoreCase = true) }
            if (existingIdx in 0..targetIdx) {
                return existingEnd
            }
        }
        return computedCode
    }

    // -------------------------------------------------------------------------
    // 4. ATOMIC "LEAVE SCHOOL" BATCH PLANNER (CHUNKED <= 450 OPS / BATCH)
    // -------------------------------------------------------------------------

    enum class BatchOpKind {
        UPDATE_STUDENT,
        CREATE_TC_CERTIFICATE,
        CLOSE_AUTHORIZED_PICKUP,
        CANCEL_GATE_PASS,
        CREATE_AUDIT_LOG
    }

    data class PlannedWriteOp(
        val kind: BatchOpKind,
        val collectionPath: String,
        val docId: String,
        val isSetCreate: Boolean,
        val fields: Map<String, Any>
    )

    data class LeaveSchoolRequest(
        val orgId: String,
        val schoolDocId: String,
        val studentDocId: String,
        val student: StudentEntity,
        val session: String,
        val leftDateIso: String,
        val leftReason: String,
        val issueTc: Boolean,
        val lastAttendanceDateIso: String = leftDateIso,
        val conduct: String = "Good",
        val promotionStatus: String = "",
        val remarks: String = "",
        val duesSummary: StudentLeavingDuesSummary? = null,
        val ownerSelectedTcDuesWording: String = "",
        val proceedWithDuesReason: String = "",
        val reissuedFromCert: SchoolCertificateRecord? = null,
        val deviceNodeCode: String = "APP",
        val existingCertificates: List<SchoolCertificateRecord> = emptyList(),
        val studentPickups: List<AuthorizedPickupPerson> = emptyList(),
        val studentGatePasses: List<GatePassRecord> = emptyList(),
        val monthOrder: List<String> = DEFAULT_MONTH_ORDER,
        val actorUid: String,
        val actorName: String,
        val isOwner: Boolean,
        val nowMs: Long = System.currentTimeMillis(),
        val maxWritesPerBatch: Int = MAX_WRITES_PER_BATCH
    )

    data class LeaveSchoolPlan(
        val updatedStudent: StudentEntity,
        val tcRecord: SchoolCertificateRecord?,
        val transportSnapshot: StudentLifecycle.TransportHistorySnapshot?,
        val closedPickupIds: List<String>,
        val cancelledGatePassIds: List<String>,
        val chunks: List<List<PlannedWriteOp>>,
        val hookContext: LeavingHookContext,
        val auditDocId: String,
        val isResumedRun: Boolean = false
    ) {
        val totalWriteOps: Int get() = chunks.sumOf { it.size }
        val isSingleAtomicBatch: Boolean get() = chunks.size == 1
    }

    sealed class LeaveSchoolPlanResult {
        data class Ready(val plan: LeaveSchoolPlan) : LeaveSchoolPlanResult()
        data class AlreadyCompleted(val existingTcNumber: String) : LeaveSchoolPlanResult()
        data class Rejected(val messageEn: String, val messageHi: String) : LeaveSchoolPlanResult()
    }

    fun planLeaveSchool(request: LeaveSchoolRequest): LeaveSchoolPlanResult {
        if (!request.isOwner) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Only the Organisation Owner can issue a TC or mark a student as Left.",
                messageHi = "केवल संस्था के मालिक (Owner) ही TC जारी कर सकते हैं या छात्र को 'छोड़ा (Left)' चिह्नित कर सकते हैं।"
            )
        }
        if (request.orgId.isBlank() || request.schoolDocId.isBlank() || request.studentDocId.isBlank()) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Missing school or student record ID.",
                messageHi = "स्कूल या छात्र का रिकॉर्ड ID उपलब्ध नहीं है।"
            )
        }
        if (!LeaveSubDateUtils.isValidIsoDate(request.leftDateIso)) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Please enter a valid leaving date (YYYY-MM-DD).",
                messageHi = "कृपया सही छोड़ने की तिथि (YYYY-MM-DD) दर्ज करें।"
            )
        }
        val cleanReason = StudentLifecycle.scrubSensitiveIdNumbers(request.leftReason).trim()
        if (cleanReason.length < 3) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Please enter a reason for leaving (at least 3 characters).",
                messageHi = "कृपया विद्यालय छोड़ने का कारण दर्ज करें (कम से कम 3 अक्षर)।"
            )
        }

        val student = request.student
        if (StudentLifecycle.isArchived(student)) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Archived student cannot be marked Left. Restore first if needed.",
                messageHi = "संग्रहीत (Archived) छात्र को Left नहीं किया जा सकता।"
            )
        }

        val existingActiveTc = StudentLifecycle.resolveTcMarker(
            student = student,
            studentDocId = request.studentDocId,
            certificates = request.existingCertificates,
            schoolDocId = request.schoolDocId
        )

        // Idempotency guard: if student already finished leaving (not mid-resume), never double-issue TC!
        if (StudentLifecycle.isLeft(student) && !student.leavingInProgress) {
            if (!request.issueTc || existingActiveTc != null) {
                return LeaveSchoolPlanResult.AlreadyCompleted(
                    existingTcNumber = existingActiveTc?.tcNumber ?: student.leftTcNumber
                )
            }
        }
        if (request.issueTc && existingActiveTc != null && !student.leavingInProgress) {
            return LeaveSchoolPlanResult.AlreadyCompleted(existingTcNumber = existingActiveTc.tcNumber)
        }

        val duesSummary = request.duesSummary
        val cleanProceedReason = StudentLifecycle.scrubSensitiveIdNumbers(request.proceedWithDuesReason).trim()
        if (request.issueTc && duesSummary != null && !duesSummary.isCleared && cleanProceedReason.length < 3) {
            return LeaveSchoolPlanResult.Rejected(
                messageEn = "Student has ₹${duesSummary.totalRemainingDueRs} pending dues. Collect dues first or enter a reason to proceed anyway.",
                messageHi = "छात्र पर ₹${duesSummary.totalRemainingDueRs} बकाया है। पहले शुल्क जमा करें या आगे बढ़ने का कारण दर्ज करें।"
            )
        }

        val isResumed = student.leavingInProgress
        val cleanActorName = request.actorName.trim().ifBlank { "Owner" }.take(120)
        val cleanRemarks = StudentLifecycle.scrubSensitiveIdNumbers(request.remarks).trim().take(300)
        val cleanLastAtt = request.lastAttendanceDateIso.trim().ifBlank { request.leftDateIso }

        // 1. Determine TC record (if issuing TC and not already created on an earlier chunk)
        val tcRecord: SchoolCertificateRecord? = if (request.issueTc && existingActiveTc == null) {
            val (certNo, seqNo) = CertificateEngine.generateNextCertificateNumber(
                schoolId = request.schoolDocId,
                session = request.session,
                certificateType = CertificateType.TC,
                deviceNodeCode = request.deviceNodeCode,
                existingCertificates = request.existingCertificates
            )
            val computedDuesText = if (duesSummary != null) {
                resolveTcDuesWording(duesSummary, request.ownerSelectedTcDuesWording)
            } else {
                resolveTcDuesWording(
                    StudentLeavingDuesSummary(0, emptyList(), true, DUES_CLEARED_WORDING),
                    request.ownerSelectedTcDuesWording
                )
            }
            val certId = SchoolCertificateRecord.makeDocId(request.schoolDocId, request.session, certNo)
            SchoolCertificateRecord(
                id = certId,
                schoolId = request.schoolDocId,
                session = request.session.trim(),
                certificateType = CertificateType.TC,
                certificateNumber = certNo,
                deviceNodeCode = request.deviceNodeCode.trim().uppercase(Locale.US)
                    .replace(Regex("[^A-Z0-9]"), "")
                    .take(4)
                    .ifEmpty { "A1" },
                sequenceNo = seqNo,
                issueDateIso = request.leftDateIso.trim(),
                studentId = request.studentDocId,
                studentName = student.name.trim(),
                studentAdmNo = student.admNo.trim(),
                fatherName = student.fatherName.trim(),
                motherName = student.motherName.trim(),
                dob = student.dob.trim(),
                className = student.className.trim(),
                section = student.section.trim().ifBlank { "A" },
                rollNo = student.rollNo.coerceAtLeast(1),
                admissionDate = student.admissionDate.trim(),
                address = student.address.trim(),
                reasonForLeaving = cleanReason.take(300),
                lastAttendanceDateIso = cleanLastAtt.take(20),
                conduct = request.conduct.trim().ifBlank { "Good" }.take(80),
                promotionStatus = request.promotionStatus.trim().take(120),
                feeDuesStatus = computedDuesText.take(120),
                remarks = cleanRemarks,
                status = CertificateStatus.ISSUED,
                issuedByUid = request.actorUid.trim(),
                issuedByName = cleanActorName,
                issuedAtMs = request.nowMs,
                reissuedFromCertId = request.reissuedFromCert?.id.orEmpty(),
                reissuedFromCertNumber = request.reissuedFromCert?.certificateNumber.orEmpty()
            )
        } else {
            null
        }

        val effectiveTcNumber = tcRecord?.certificateNumber
            ?: existingActiveTc?.tcNumber
            ?: student.leftTcNumber.trim()
        val effectiveTcIssuedAtMs = if (effectiveTcNumber.isNotBlank()) {
            tcRecord?.issuedAtMs ?: student.leftTcIssuedAtMs.takeIf { it > 0L } ?: request.nowMs
        } else {
            0L
        }

        // 2. Transport removal + historical window preserved up to END of leaving month
        val existingSnapshot = StudentLifecycle.TransportHistorySnapshot.fromStorageString(student.transportHistorySnapshot)
        val hadTransport = student.usesTransport ||
            student.transportRouteId.isNotBlank() ||
            student.transportRouteName.isNotBlank() ||
            student.transportMonthlyAmount > 0
        val effectiveTransportEndMonth = if (hadTransport) {
            resolveTransportEndMonthForLeaving(
                student = student,
                leftDateIso = request.leftDateIso,
                monthOrder = request.monthOrder,
                chargeUntilEndOfLeavingMonth = TRANSPORT_CHARGE_UNTIL_END_OF_LEAVING_MONTH
            )
        } else {
            student.transportEndMonth
        }
        val transportSnapshot = existingSnapshot ?: StudentLifecycle.TransportHistorySnapshot.fromStudent(
            student = student,
            endMonthCode = effectiveTransportEndMonth,
            capturedDateIso = request.leftDateIso
        )
        val transportSnapshotStr = transportSnapshot?.toStorageString().orEmpty().take(600)

        // 3. Append leaving history entry (avoid duplicate on resumed run)
        val updatedHistoryJson = if (isResumed) {
            student.leavingHistoryJson
        } else {
            StudentLifecycle.appendLeavingHistory(
                existingRaw = student.leavingHistoryJson,
                entry = StudentLifecycle.LeavingHistoryEntry(
                    eventType = StudentLifecycle.EVENT_LEFT,
                    dateIso = request.leftDateIso.trim(),
                    reason = cleanReason,
                    tcNumber = effectiveTcNumber,
                    actorUid = request.actorUid.trim(),
                    actorName = cleanActorName,
                    timestampMs = request.nowMs
                )
            )
        }

        val updatedStudent = student.copy(
            status = StudentLifecycle.STATUS_LEFT,
            leftDate = request.leftDateIso.trim().take(40),
            leftReason = cleanReason.take(300),
            leftTcNumber = effectiveTcNumber.take(60),
            leftTcIssuedAtMs = effectiveTcIssuedAtMs,
            leftBy = request.actorUid.trim().take(128),
            leavingInProgress = false,
            usesTransport = false,
            transportRouteId = "",
            transportRouteName = "",
            transportStopId = "",
            transportStopName = "",
            transportEndMonth = effectiveTransportEndMonth.take(10),
            transportHistorySnapshot = transportSnapshotStr,
            leavingHistoryJson = updatedHistoryJson
        )

        // 4. Linked records to close/cancel
        val studentKeySet = setOf(request.studentDocId.trim(), student.id.toString()).filter { it.isNotBlank() }.toSet()
        val pickupsToClose = request.studentPickups.filter { pickup ->
            pickup.schoolId == request.schoolDocId &&
                pickup.studentId in studentKeySet &&
                pickup.active
        }
        val gatePassesToCancel = request.studentGatePasses.filter { gp ->
            gp.schoolId == request.schoolDocId &&
                gp.studentId in studentKeySet &&
                !gp.isCancelled &&
                gp.dateIso >= request.leftDateIso.trim()
        }

        val studentPath = "organisations/${request.orgId}/schools/${request.schoolDocId}/students"
        val certPath = "organisations/${request.orgId}/schoolCertificates"
        val pickupPath = "organisations/${request.orgId}/studentAuthorizedPickups"
        val gatePassPath = "organisations/${request.orgId}/gatePasses"
        val auditPath = "organisations/${request.orgId}/auditLog"

        fun buildStudentFields(inProgress: Boolean): Map<String, Any> = linkedMapOf<String, Any>(
            "status" to StudentLifecycle.STATUS_LEFT,
            "leftDate" to updatedStudent.leftDate,
            "leftReason" to updatedStudent.leftReason,
            "leftTcNumber" to updatedStudent.leftTcNumber,
            "leftTcIssuedAtMs" to updatedStudent.leftTcIssuedAtMs,
            "leftBy" to updatedStudent.leftBy,
            "leavingInProgress" to inProgress,
            "usesTransport" to false,
            "transportRouteId" to "",
            "transportRouteName" to "",
            "transportStopId" to "",
            "transportStopName" to "",
            "transportEndMonth" to updatedStudent.transportEndMonth,
            "transportHistorySnapshot" to updatedStudent.transportHistorySnapshot,
            "leavingHistoryJson" to updatedStudent.leavingHistoryJson
        )

        val pickupOps = pickupsToClose.map { pickup ->
            PlannedWriteOp(
                kind = BatchOpKind.CLOSE_AUTHORIZED_PICKUP,
                collectionPath = pickupPath,
                docId = pickup.id,
                isSetCreate = false,
                fields = mapOf(
                    "active" to false,
                    "closedDateIso" to request.leftDateIso.trim().take(16),
                    "closedReason" to "Student left",
                    "updatedByUid" to request.actorUid.trim().take(128),
                    "updatedByName" to cleanActorName,
                    "updatedAtMs" to request.nowMs
                )
            )
        }

        val gatePassOps = gatePassesToCancel.map { gp ->
            PlannedWriteOp(
                kind = BatchOpKind.CANCEL_GATE_PASS,
                collectionPath = gatePassPath,
                docId = gp.id,
                isSetCreate = false,
                fields = mapOf(
                    "status" to GatePassRecord.STATUS_CANCELLED,
                    "cancelReason" to "Student left",
                    "cancelledAtMs" to request.nowMs,
                    "cancelledByUid" to request.actorUid.trim().take(128),
                    "cancelledByName" to cleanActorName
                )
            )
        }

        val auditDocId = "audit_left_${request.studentDocId.take(24)}_${request.leftDateIso.replace("-", "")}"
        val beforeAfterSummary = buildString {
            append("Student '${student.name.take(40)}' (${student.admNo.take(20)}) ")
            append("${student.status}->LEFT on ${request.leftDateIso}")
            if (effectiveTcNumber.isNotBlank()) append(" TC:$effectiveTcNumber")
            if (transportSnapshot != null) append(" transport:off(${transportSnapshot.monthRangeLabel()})")
            if (pickupsToClose.isNotEmpty()) append(" pickupsClosed:${pickupsToClose.size}")
            if (gatePassesToCancel.isNotEmpty()) append(" passesCancelled:${gatePassesToCancel.size}")
            if (duesSummary != null && !duesSummary.isCleared) {
                append(" dues:Rs${duesSummary.totalRemainingDueRs}")
                if (cleanProceedReason.isNotBlank()) append(" override:$cleanProceedReason")
            }
        }.let { StudentLifecycle.scrubSensitiveIdNumbers(it).take(300) }

        val auditOps = mutableListOf(
            PlannedWriteOp(
                kind = BatchOpKind.CREATE_AUDIT_LOG,
                collectionPath = auditPath,
                docId = auditDocId,
                isSetCreate = true,
                fields = mapOf(
                    "actorUid" to request.actorUid.trim().take(128),
                    "actorName" to cleanActorName,
                    "action" to AUDIT_ACTION_STUDENT_LEFT,
                    "targetType" to "student",
                    "targetId" to request.studentDocId.take(128),
                    "schoolId" to request.schoolDocId.take(128),
                    "summary" to beforeAfterSummary
                )
            )
        )
        if (request.issueTc && duesSummary != null && !duesSummary.isCleared) {
            val duesAuditId = "audit_tc_due_${request.studentDocId.take(22)}_${request.leftDateIso.replace("-", "")}"
            val duesSummaryText = StudentLifecycle.scrubSensitiveIdNumbers(
                "Owner proceeded with TC ($effectiveTcNumber) for '${student.name.take(40)}' despite ₹${duesSummary.totalRemainingDueRs} dues. Reason: $cleanProceedReason"
            ).take(300)
            auditOps += PlannedWriteOp(
                kind = BatchOpKind.CREATE_AUDIT_LOG,
                collectionPath = auditPath,
                docId = duesAuditId,
                isSetCreate = true,
                fields = mapOf(
                    "actorUid" to request.actorUid.trim().take(128),
                    "actorName" to cleanActorName,
                    "action" to AUDIT_ACTION_TC_PROCEED_WITH_DUES,
                    "targetType" to "student",
                    "targetId" to request.studentDocId.take(128),
                    "schoolId" to request.schoolDocId.take(128),
                    "summary" to duesSummaryText
                )
            )
        }

        val tcOpList = if (tcRecord != null) {
            listOf(
                PlannedWriteOp(
                    kind = BatchOpKind.CREATE_TC_CERTIFICATE,
                    collectionPath = certPath,
                    docId = tcRecord.id,
                    isSetCreate = true,
                    fields = tcRecord.toCreateFirestoreMap() + mapOf(
                        "createdAt" to "__SERVER_TS__",
                        "updatedAt" to "__SERVER_TS__"
                    )
                )
            )
        } else {
            emptyList()
        }

        val linkedOps = pickupOps + gatePassOps
        val cap = request.maxWritesPerBatch.coerceIn(4, MAX_WRITES_PER_BATCH)
        val singleBatchTotal = 1 + tcOpList.size + linkedOps.size + auditOps.size

        val chunks: List<List<PlannedWriteOp>> = if (singleBatchTotal <= cap) {
            listOf(
                listOf(
                    PlannedWriteOp(
                        kind = BatchOpKind.UPDATE_STUDENT,
                        collectionPath = studentPath,
                        docId = request.studentDocId,
                        isSetCreate = false,
                        fields = buildStudentFields(inProgress = false)
                    )
                ) + tcOpList + linkedOps + auditOps
            )
        } else {
            // Deterministic chunking: chunk 0 sets leavingInProgress=true + TC + first linked slice;
            // final chunk clears leavingInProgress=false + audit log(s).
            val builtChunks = mutableListOf<List<PlannedWriteOp>>()
            val headOps = listOf(
                PlannedWriteOp(
                    kind = BatchOpKind.UPDATE_STUDENT,
                    collectionPath = studentPath,
                    docId = request.studentDocId,
                    isSetCreate = false,
                    fields = buildStudentFields(inProgress = true)
                )
            ) + tcOpList
            val tailOps = listOf(
                PlannedWriteOp(
                    kind = BatchOpKind.UPDATE_STUDENT,
                    collectionPath = studentPath,
                    docId = request.studentDocId,
                    isSetCreate = false,
                    fields = mapOf("leavingInProgress" to false)
                )
            ) + auditOps

            var cursor = 0
            val firstCapacity = (cap - headOps.size).coerceAtLeast(1)
            val firstLinked = linkedOps.subList(0, minOf(firstCapacity, linkedOps.size))
            builtChunks += headOps + firstLinked
            cursor += firstLinked.size

            while (cursor < linkedOps.size) {
                val remaining = linkedOps.size - cursor
                if (remaining + tailOps.size <= cap) {
                    builtChunks += linkedOps.subList(cursor, linkedOps.size) + tailOps
                    cursor = linkedOps.size
                } else {
                    val take = minOf(cap, remaining)
                    builtChunks += linkedOps.subList(cursor, cursor + take)
                    cursor += take
                }
            }
            if (builtChunks.last().none { it.kind == BatchOpKind.CREATE_AUDIT_LOG }) {
                builtChunks += tailOps
            }
            builtChunks
        }

        val hookContext = LeavingHookContext(
            orgId = request.orgId,
            schoolDocId = request.schoolDocId,
            studentDocId = request.studentDocId,
            studentAdmNo = student.admNo,
            studentName = student.name,
            session = request.session,
            leftDateIso = request.leftDateIso.trim(),
            tcNumber = effectiveTcNumber,
            triggeredAtMs = request.nowMs
        )

        return LeaveSchoolPlanResult.Ready(
            LeaveSchoolPlan(
                updatedStudent = updatedStudent,
                tcRecord = tcRecord,
                transportSnapshot = transportSnapshot,
                closedPickupIds = pickupsToClose.map { it.id },
                cancelledGatePassIds = gatePassesToCancel.map { it.id },
                chunks = chunks,
                hookContext = hookContext,
                auditDocId = auditDocId,
                isResumedRun = isResumed
            )
        )
    }

    // -------------------------------------------------------------------------
    // 5. TC CANCEL & RE-ADMISSION PLANNERS (OWNER-ONLY)
    // -------------------------------------------------------------------------

    data class TcCancelChecklist(
        val hadTransport: Boolean,
        val previousRouteLabel: String,
        val closedPickupCount: Int
    )

    data class TcCancelPlan(
        val cancelledCert: SchoolCertificateRecord,
        val restoredStudent: StudentEntity?,
        val checklist: TcCancelChecklist,
        val ops: List<PlannedWriteOp>
    )

    sealed class TcCancelPlanResult {
        data class Ready(val plan: TcCancelPlan) : TcCancelPlanResult()
        data class Rejected(val messageEn: String, val messageHi: String) : TcCancelPlanResult()
    }

    fun planCancelTc(
        orgId: String,
        cert: SchoolCertificateRecord,
        student: StudentEntity?,
        studentDocId: String,
        closedPickupsForStudent: List<AuthorizedPickupPerson>,
        cancelReason: String,
        actorUid: String,
        actorName: String,
        isOwner: Boolean,
        todayIso: String = LeaveSubDateUtils.todayIso(),
        nowMs: Long = System.currentTimeMillis()
    ): TcCancelPlanResult {
        if (!isOwner) {
            return TcCancelPlanResult.Rejected(
                messageEn = "Only the Organisation Owner can cancel a Transfer Certificate.",
                messageHi = "केवल संस्था के मालिक (Owner) ही ट्रांसफर सर्टिफिकेट (TC) रद्द कर सकते हैं।"
            )
        }
        if (cert.certificateType != CertificateType.TC) {
            return TcCancelPlanResult.Rejected(
                messageEn = "This cancellation flow is for Transfer Certificates only.",
                messageHi = "यह प्रक्रिया केवल ट्रांसफर सर्टिफिकेट (TC) के लिए है।"
            )
        }
        if (cert.isCancelled) {
            return TcCancelPlanResult.Rejected(
                messageEn = "This TC is already cancelled.",
                messageHi = "यह TC पहले से रद्द है।"
            )
        }
        val cleanReason = StudentLifecycle.scrubSensitiveIdNumbers(cancelReason).trim()
        if (cleanReason.length < 3) {
            return TcCancelPlanResult.Rejected(
                messageEn = "Please enter a cancellation reason (at least 3 characters).",
                messageHi = "कृपया रद्द करने का कारण दर्ज करें (कम से कम 3 अक्षर)।"
            )
        }

        val cleanActorName = actorName.trim().ifBlank { "Owner" }.take(120)
        val cancelledCert = cert.copy(
            status = CertificateStatus.CANCELLED,
            cancelledAtMs = nowMs,
            cancelledByUid = actorUid.trim(),
            cancelledByName = cleanActorName,
            cancelReason = cleanReason.take(300)
        )

        val ops = mutableListOf<PlannedWriteOp>()
        ops += PlannedWriteOp(
            kind = BatchOpKind.CREATE_TC_CERTIFICATE,
            collectionPath = "organisations/$orgId/schoolCertificates",
            docId = cert.id,
            isSetCreate = false,
            fields = mapOf(
                "status" to CertificateStatus.CANCELLED.wireValue,
                "cancelledAtMs" to nowMs,
                "cancelledByUid" to actorUid.trim().take(128),
                "cancelledByName" to cleanActorName,
                "cancelReason" to cleanReason.take(300)
            )
        )

        val restoredStudent = if (student != null && studentDocId.isNotBlank() && !StudentLifecycle.isArchived(student)) {
            val updatedHistory = StudentLifecycle.appendLeavingHistory(
                existingRaw = student.leavingHistoryJson,
                entry = StudentLifecycle.LeavingHistoryEntry(
                    eventType = StudentLifecycle.EVENT_TC_CANCELLED,
                    dateIso = todayIso,
                    reason = cleanReason,
                    tcNumber = cert.certificateNumber,
                    actorUid = actorUid.trim(),
                    actorName = cleanActorName,
                    timestampMs = nowMs
                )
            )
            // Restore student to ACTIVE without silently restoring transport or pickups!
            val restored = student.copy(
                status = StudentLifecycle.STATUS_ACTIVE,
                leftDate = "",
                leftReason = "",
                leftTcNumber = "",
                leftTcIssuedAtMs = 0L,
                leftBy = "",
                leavingInProgress = false,
                leavingHistoryJson = updatedHistory
            )
            ops += PlannedWriteOp(
                kind = BatchOpKind.UPDATE_STUDENT,
                collectionPath = "organisations/$orgId/schools/${cert.schoolId}/students",
                docId = studentDocId,
                isSetCreate = false,
                fields = mapOf(
                    "status" to StudentLifecycle.STATUS_ACTIVE,
                    "leftDate" to "",
                    "leftReason" to "",
                    "leftTcNumber" to "",
                    "leftTcIssuedAtMs" to 0L,
                    "leftBy" to "",
                    "leavingInProgress" to false,
                    "leavingHistoryJson" to updatedHistory
                )
            )
            restored
        } else {
            null
        }

        val auditSummary = StudentLifecycle.scrubSensitiveIdNumbers(
            "Cancelled TC ${cert.certificateNumber} for '${cert.studentName.take(40)}'; student restored to ACTIVE. Reason: $cleanReason"
        ).take(300)
        ops += PlannedWriteOp(
            kind = BatchOpKind.CREATE_AUDIT_LOG,
            collectionPath = "organisations/$orgId/auditLog",
            docId = "audit_tccancel_${cert.id.take(24)}_${nowMs % 100000}",
            isSetCreate = true,
            fields = mapOf(
                "actorUid" to actorUid.trim().take(128),
                "actorName" to cleanActorName,
                "action" to AUDIT_ACTION_TC_CANCELLED,
                "targetType" to "student",
                "targetId" to studentDocId.ifBlank { cert.studentId }.take(128),
                "schoolId" to cert.schoolId.take(128),
                "summary" to auditSummary
            )
        )

        val snap = student?.transportHistorySnapshot?.let { StudentLifecycle.TransportHistorySnapshot.fromStorageString(it) }
        val prevRouteLabel = buildList {
            snap?.routeName?.takeIf { it.isNotBlank() }?.let { add(it) }
            snap?.stopName?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.joinToString(" - ")
        val checklist = TcCancelChecklist(
            hadTransport = snap?.hasRouteOrFare == true,
            previousRouteLabel = prevRouteLabel,
            closedPickupCount = closedPickupsForStudent.count { !it.active }
        )

        return TcCancelPlanResult.Ready(
            TcCancelPlan(
                cancelledCert = cancelledCert,
                restoredStudent = restoredStudent,
                checklist = checklist,
                ops = ops
            )
        )
    }

    data class ReadmitPlan(
        val restoredStudent: StudentEntity,
        val ops: List<PlannedWriteOp>
    )

    sealed class ReadmitPlanResult {
        data class Ready(val plan: ReadmitPlan) : ReadmitPlanResult()
        data class PlanLimitBlocked(val messageEn: String, val messageHi: String) : ReadmitPlanResult()
        data class Rejected(val messageEn: String, val messageHi: String) : ReadmitPlanResult()
    }

    fun planReadmitLeftStudent(
        orgId: String,
        schoolDocId: String,
        studentDocId: String,
        student: StudentEntity,
        targetSession: String,
        targetClassName: String,
        targetSection: String,
        targetClassDocId: String,
        reason: String,
        actorUid: String,
        actorName: String,
        isOwner: Boolean,
        effectivePlanStatus: OrgPlanStatusSnapshot?,
        currentActiveChildrenInSession: Int,
        todayIso: String = LeaveSubDateUtils.todayIso(),
        nowMs: Long = System.currentTimeMillis()
    ): ReadmitPlanResult {
        if (!isOwner) {
            return ReadmitPlanResult.Rejected(
                messageEn = "Only the Organisation Owner can re-admit a Left student.",
                messageHi = "केवल संस्था के मालिक (Owner) ही छात्र का पुनः प्रवेश (Re-admission) कर सकते हैं।"
            )
        }
        if (!StudentLifecycle.isLeft(student)) {
            return ReadmitPlanResult.Rejected(
                messageEn = "Only a Left student can be re-admitted.",
                messageHi = "केवल विद्यालय छोड़ चुके (Left) छात्र का ही पुनः प्रवेश किया जा सकता है।"
            )
        }
        val cleanReason = StudentLifecycle.scrubSensitiveIdNumbers(reason).trim()
        if (cleanReason.length < 3) {
            return ReadmitPlanResult.Rejected(
                messageEn = "Please enter a reason for re-admission (at least 3 characters).",
                messageHi = "कृपया पुनः प्रवेश का कारण दर्ज करें (कम से कम 3 अक्षर)।"
            )
        }

        // Check N7 plan child-limit BEFORE re-activating!
        if (effectivePlanStatus != null) {
            val check = SchoolPlanEngine.checkCanAddNewStudents(
                planStatus = effectivePlanStatus.copy(activeChildCount = currentActiveChildrenInSession),
                addingCount = 1
            )
            if (!check.allowed) {
                val limitText = if (check.isUnlimitedDisplay) "Unlimited" else check.currentLimit.toString()
                return ReadmitPlanResult.PlanLimitBlocked(
                    messageEn = "Active child limit (${check.activeCount}/$limitText) reached on ${check.currentPlan.nameEn}. Upgrade plan to re-admit this student.",
                    messageHi = "${check.currentPlan.nameHi} प्लान की सक्रिय छात्र सीमा (${check.activeCount}/$limitText) पूरी हो गई है। पुनः प्रवेश के लिए प्लान अपग्रेड करें।"
                )
            }
        }

        val cleanActorName = actorName.trim().ifBlank { "Owner" }.take(120)
        val cleanSession = targetSession.trim().ifBlank { student.session }
        val cleanClass = targetClassName.trim().ifBlank { student.className }
        val cleanSec = targetSection.trim().uppercase(Locale.US).ifBlank { student.section.ifBlank { "A" } }

        val updatedHistory = StudentLifecycle.appendLeavingHistory(
            existingRaw = student.leavingHistoryJson,
            entry = StudentLifecycle.LeavingHistoryEntry(
                eventType = StudentLifecycle.EVENT_READMITTED,
                dateIso = todayIso,
                reason = cleanReason,
                tcNumber = student.leftTcNumber,
                actorUid = actorUid.trim(),
                actorName = cleanActorName,
                timestampMs = nowMs,
                targetSession = cleanSession,
                targetClassName = cleanClass
            )
        )

        val restored = student.copy(
            session = cleanSession,
            className = cleanClass,
            section = cleanSec,
            status = StudentLifecycle.STATUS_ACTIVE,
            leftDate = "",
            leftReason = "",
            leftTcNumber = "",
            leftTcIssuedAtMs = 0L,
            leftBy = "",
            leavingInProgress = false,
            leavingHistoryJson = updatedHistory
        )

        val studentFields = linkedMapOf<String, Any>(
            "session" to cleanSession.take(30),
            "className" to cleanClass.take(40),
            "section" to cleanSec.take(10),
            "status" to StudentLifecycle.STATUS_ACTIVE,
            "leftDate" to "",
            "leftReason" to "",
            "leftTcNumber" to "",
            "leftTcIssuedAtMs" to 0L,
            "leftBy" to "",
            "leavingInProgress" to false,
            "leavingHistoryJson" to updatedHistory
        )
        if (targetClassDocId.isNotBlank()) {
            studentFields["classId"] = targetClassDocId.take(128)
        }

        val auditSummary = StudentLifecycle.scrubSensitiveIdNumbers(
            "Re-admitted '${student.name.take(40)}' (${student.admNo.take(20)}) LEFT->ACTIVE in $cleanSession $cleanClass-$cleanSec. Reason: $cleanReason"
        ).take(300)

        val ops = listOf(
            PlannedWriteOp(
                kind = BatchOpKind.UPDATE_STUDENT,
                collectionPath = "organisations/$orgId/schools/$schoolDocId/students",
                docId = studentDocId,
                isSetCreate = false,
                fields = studentFields
            ),
            PlannedWriteOp(
                kind = BatchOpKind.CREATE_AUDIT_LOG,
                collectionPath = "organisations/$orgId/auditLog",
                docId = "audit_readmit_${studentDocId.take(22)}_${nowMs % 100000}",
                isSetCreate = true,
                fields = mapOf(
                    "actorUid" to actorUid.trim().take(128),
                    "actorName" to cleanActorName,
                    "action" to AUDIT_ACTION_STUDENT_READMITTED,
                    "targetType" to "student",
                    "targetId" to studentDocId.take(128),
                    "schoolId" to schoolDocId.take(128),
                    "summary" to auditSummary
                )
            )
        )

        return ReadmitPlanResult.Ready(ReadmitPlan(restoredStudent = restored, ops = ops))
    }
}

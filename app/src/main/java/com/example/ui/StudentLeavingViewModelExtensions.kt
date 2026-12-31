package com.example.ui
import com.example.domain.i18n.suiteUiStr

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.LeaveSchoolExecutionResult
import com.example.domain.FeeStructureConfig
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCertificateRecord
import com.example.domain.StudentLeavingEngine
import com.example.domain.StudentLifecycle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

/**
 * ViewModel extensions for the M7 unified student leaving lifecycle:
 * - Computing student dues for TC warning via the single [com.example.domain.FeeCollectionEngine]
 * - Evaluating Bonafide duplicate / after-TC warnings (Bonafide never removes student)
 * - Executing ONE atomic "Leave School" batch (TC + Left, or Left without TC)
 * - Executing Owner-only TC Cancel + Student Restoration (with post-cancel checklist)
 * - Executing Owner-only Re-admission with N7 plan child-limit enforcement
 */

fun SchoolViewModel.computeStudentLeavingDues(
    student: StudentEntity,
    asOfDateIso: String = LeaveSubDateUtils.todayIso()
): StudentLeavingEngine.StudentLeavingDuesSummary {
    val state = uiState.value
    val account = state.computeStudentFeeAccount(student)
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val session = student.session.ifBlank { state.filter.session }
    val calendar = state.schoolCalendars.firstOrNull {
        it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
    }
    return StudentLeavingEngine.summarizeAccountForLeaving(
        account = account,
        policy = state.feePolicyForSchool(schoolDocId),
        asOfDateIso = asOfDateIso,
        schoolCalendar = calendar
    )
}

fun SchoolViewModel.evaluateBonafideWarningsForStudent(
    student: StudentEntity
): StudentLeavingEngine.BonafideIssueWarning {
    val state = uiState.value
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id).ifBlank { student.id.toString() }
    val session = student.session.ifBlank { state.filter.session }
    return StudentLeavingEngine.evaluateBonafideWarnings(
        student = student,
        session = session,
        studentDocId = studentDocId,
        schoolDocId = schoolDocId,
        certificates = state.schoolCertificates
    )
}

/**
 * Executes the ONE atomic "Leave School" step (with or without TC).
 * Shows [com.example.ui.designsystem.LogoLoadingCard] via [SchoolViewModel.feedbackController]
 * while the batch commits, emits all success/error banners via [feedbackController],
 * and fires post-commit hooks without ever rolling back a committed leave.
 */
fun SchoolViewModel.executeAtomicStudentLeave(
    student: StudentEntity,
    leftDateIso: String,
    leftReason: String,
    issueTc: Boolean,
    lastAttendanceDateIso: String = leftDateIso,
    conduct: String = "Good",
    promotionStatus: String = "",
    remarks: String = "",
    duesSummary: StudentLeavingEngine.StudentLeavingDuesSummary? = null,
    ownerSelectedTcDuesWording: String = "",
    proceedWithDuesReason: String = "",
    reissuedFromCert: SchoolCertificateRecord? = null,
    onResult: (Boolean, String?, LeaveSchoolExecutionResult?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    val rec = activeSchoolRecord(student.schoolId) ?: activeSchoolRecord() ?: run {
        val msg = suiteUiStr(isHi, "स्कूल रिकॉर्ड नहीं मिला।", "School not found.")
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    if (!state.isOwner) {
        val msg = p10Label(
            isHi,
            "केवल संस्था स्वामी ही TC जारी कर सकते हैं या छात्र को विद्यालय से छोड़ना चिह्नित कर सकते हैं।",
            "Only the Organisation Owner can issue a TC or mark a student as Left."
        )
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        val msg = suiteUiStr(isHi, "छात्र का रिकॉर्ड अभी सिंक नहीं हुआ है।", "Student record not synced yet.")
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }

    val session = student.session.ifBlank { state.filter.session }
    val nodeCode = state.deviceNodeCode.ifBlank { offlinePrefs.getOrCreateDeviceNodeCode(currentUserId) }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Owner"
    val feeStructure = state.feeStructureForSchool(rec.docId, session)
    val monthOrder = feeStructure.monthOrder.ifEmpty { StudentLeavingEngine.DEFAULT_MONTH_ORDER }

    viewModelScope.launch {
        feedbackController.showLoading(
            if (issueTc) p10Label(isHi, "TC जारी हो रहा है और छात्र रिकॉर्ड अपडेट हो रहा है…", "Issuing TC and updating student records…")
            else p10Label(isHi, "छात्र को विद्यालय छोड़ने की प्रक्रिया पूरी हो रही है…", "Updating student leaving records…")
        )
        try {
            // Ensure linked pickup persons and gate passes are available even if Gate tab wasn't opened
            val (pickups, gatePasses) = if (ModuleKey.GATE_VISITOR in _loadedModules.value) {
                state.authorizedPickups to state.gatePasses
            } else {
                studentLeavingRepo.fetchStudentLinkedGateRecords(
                    orgId = orgId,
                    schoolDocId = rec.docId,
                    studentDocId = studentDocId
                )
            }

            val cleanLeftDate = leftDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() }
            val effectiveDues = duesSummary ?: if (issueTc) {
                computeStudentLeavingDues(student, asOfDateIso = cleanLeftDate)
            } else null

            val planResult = StudentLeavingEngine.planLeaveSchool(
                StudentLeavingEngine.LeaveSchoolRequest(
                    orgId = orgId,
                    schoolDocId = rec.docId,
                    studentDocId = studentDocId,
                    student = student,
                    session = session,
                    leftDateIso = leftDateIso.trim().ifBlank { LeaveSubDateUtils.todayIso() },
                    leftReason = leftReason,
                    issueTc = issueTc,
                    lastAttendanceDateIso = lastAttendanceDateIso.trim().ifBlank { leftDateIso.trim() },
                    conduct = conduct,
                    promotionStatus = promotionStatus,
                    remarks = remarks,
                    duesSummary = effectiveDues,
                    ownerSelectedTcDuesWording = ownerSelectedTcDuesWording,
                    proceedWithDuesReason = proceedWithDuesReason,
                    reissuedFromCert = reissuedFromCert,
                    deviceNodeCode = nodeCode,
                    existingCertificates = state.schoolCertificates,
                    studentPickups = pickups,
                    studentGatePasses = gatePasses,
                    monthOrder = monthOrder,
                    actorUid = currentUserId,
                    actorName = actorName,
                    isOwner = state.isOwner
                )
            )

            when (planResult) {
                is StudentLeavingEngine.LeaveSchoolPlanResult.Rejected -> {
                    val msg = p10Label(isHi, planResult.messageHi, planResult.messageEn)
                    feedbackController.showError(msg)
                    onResult(false, msg, null)
                }

                is StudentLeavingEngine.LeaveSchoolPlanResult.AlreadyCompleted -> {
                    val tcTag = planResult.existingTcNumber.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                    val msg = p10Fmt(
                        isHi,
                        "{0} पहले ही विद्यालय छोड़ चुके हैं{1}।",
                        "{0} is already marked Left{1}.",
                        student.name,
                        tcTag
                    )
                    feedbackController.showInfo(msg)
                    onResult(true, null, null)
                }

                is StudentLeavingEngine.LeaveSchoolPlanResult.Ready -> {
                    val execRes = studentLeavingRepo.executeLeaveSchoolPlan(planResult.plan)
                    execRes.onSuccess { result ->
                        val tcNo = result.plan.tcRecord?.certificateNumber.orEmpty()
                        val successMsg = if (tcNo.isNotBlank()) {
                            p10Fmt(
                                isHi,
                                "TC {0} जारी हुआ और {1} को विद्यालय से छोड़ा हुआ चिह्नित किया गया।",
                                "Issued TC {0} and marked {1} as Left.",
                                tcNo,
                                student.name
                            )
                        } else {
                            p10Fmt(
                                isHi,
                                "{0} को विद्यालय से छोड़ा हुआ चिह्नित किया गया।",
                                "Marked {0} as Left School.",
                                student.name
                            )
                        }
                        feedbackController.showSuccess(successMsg)
                        if (result.failedHooks.isNotEmpty()) {
                            val hookNames = result.failedHooks.joinToString(", ") { it.hookName }
                            feedbackController.showInfo(
                                p10Fmt(
                                    isHi,
                                    "छात्र छोड़ने की प्रक्रिया पूरी हुई, पर कुछ सहायक कार्य अधूरे रहे: {0}",
                                    "Leave saved; follow-up hook warning: {0}",
                                    hookNames
                                )
                            )
                        }
                        onResult(true, null, result)
                    }.onFailure { err ->
                        val msg = friendlyFirestoreErrorMessage(
                            err,
                            suiteUiStr(isHi, "प्रक्रिया पूरी नहीं हो सकी। कोई बदलाव नहीं किया गया।", "Could not complete leave action. No changes were written.")
                        )
                        feedbackController.showError(msg)
                        onResult(false, msg, null)
                    }
                }
            }
        } finally {
            feedbackController.hideLoading()
        }
    }
}

/**
 * Owner-only atomic TC cancellation: marks TC CANCELLED (never deleted, serial preserved),
 * restores student to ACTIVE (without silently restoring transport or pickups),
 * writes audit log, and returns [StudentLeavingEngine.TcCancelChecklist].
 */
fun SchoolViewModel.cancelTcAndRestoreStudent(
    cert: SchoolCertificateRecord,
    cancelReason: String,
    onResult: (Boolean, String?, StudentLeavingEngine.TcCancelChecklist?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(
            isHi,
            "केवल संस्था स्वामी ही TC रद्द कर सकते हैं।",
            "Only the Organisation Owner can cancel a Transfer Certificate."
        )
        feedbackController.showError(msg)
        onResult(false, msg, null)
        return
    }
    val student = state.allStudents.firstOrNull { st ->
        state.studentDocIdFor(st.id) == cert.studentId ||
            (st.admNo.equals(cert.studentAdmNo, ignoreCase = true) &&
                activeSchoolRecord(st.schoolId)?.docId == cert.schoolId)
    }
    val studentDocId = student?.let { state.studentDocIdFor(it.id) }.orEmpty().ifBlank { cert.studentId }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Owner"

    viewModelScope.launch {
        feedbackController.showLoading(
            suiteUiStr(isHi, "TC रद्द हो रहा है और छात्र को पुनः सक्रिय किया जा रहा है...", "Cancelling TC and restoring student...")
        )
        try {
            val closedPickups = if (ModuleKey.GATE_VISITOR in _loadedModules.value) {
                state.authorizedPickups.filter {
                    it.schoolId == cert.schoolId && it.studentId == studentDocId && !it.active
                }
            } else {
                studentLeavingRepo.fetchStudentLinkedGateRecords(orgId, cert.schoolId, studentDocId)
                    .first.filter { !it.active }
            }

            val planRes = StudentLeavingEngine.planCancelTc(
                orgId = orgId,
                cert = cert,
                student = student,
                studentDocId = studentDocId,
                closedPickupsForStudent = closedPickups,
                cancelReason = cancelReason,
                actorUid = currentUserId,
                actorName = actorName,
                isOwner = state.isOwner
            )

            when (planRes) {
                is StudentLeavingEngine.TcCancelPlanResult.Rejected -> {
                    val msg = p10Label(isHi, planRes.messageHi, planRes.messageEn)
                    feedbackController.showError(msg)
                    onResult(false, msg, null)
                }

                is StudentLeavingEngine.TcCancelPlanResult.Ready -> {
                    studentLeavingRepo.executeCancelTcPlan(planRes.plan)
                        .onSuccess { committed ->
                            val msg = p10Fmt(
                                isHi,
                                "TC {0} रद्द हुआ और {1} पुनः सक्रिय हैं।",
                                "Cancelled TC {0} and restored {1} to ACTIVE.",
                                cert.certificateNumber,
                                cert.studentName
                            )
                            if (student != null) {
                                scheduleChildSummarySyncForStudent(
                                    student = student.copy(
                                        status = com.example.domain.StudentLifecycle.STATUS_ACTIVE,
                                        leftDate = "",
                                        leftReason = ""
                                    ),
                                    studentDocId = studentDocId,
                                    schoolDocId = cert.schoolId,
                                    trigger = com.example.domain.ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN,
                                    forceWrite = true
                                )
                            }
                            feedbackController.showSuccess(msg)
                            onResult(true, null, committed.checklist)
                        }
                        .onFailure { err ->
                            val msg = friendlyFirestoreErrorMessage(
                                err,
                                suiteUiStr(isHi, "TC रद्द नहीं हो सका।", "Unable to cancel TC.")
                            )
                            feedbackController.showError(msg)
                            onResult(false, msg, null)
                        }
                }
            }
        } finally {
            feedbackController.hideLoading()
        }
    }
}

/**
 * Owner-only re-admission of a Left student into a chosen session/class/section.
 * Checks N7 plan active-child limit BEFORE re-activating!
 */
fun SchoolViewModel.readmitLeftStudent(
    student: StudentEntity,
    targetSession: String,
    targetClassName: String,
    targetSection: String,
    reason: String,
    onPlanLimitBlocked: (String) -> Unit = {},
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(
            isHi,
            "केवल संस्था स्वामी ही पुनः प्रवेश कर सकते हैं।",
            "Only the Organisation Owner can re-admit a Left student."
        )
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: activeSchoolRecord() ?: run {
        val msg = suiteUiStr(isHi, "स्कूल रिकॉर्ड नहीं मिला।", "School not found.")
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        val msg = suiteUiStr(isHi, "छात्र का रिकॉर्ड सिंक नहीं हुआ है।", "Student record not synced yet.")
        feedbackController.showError(msg)
        onResult(false, msg)
        return
    }
    val cleanSession = targetSession.trim().ifBlank { state.filter.session }
    val clsDocId = rec.classes.firstOrNull {
        it.name.equals(targetClassName.trim(), ignoreCase = true)
    }?.id.orEmpty()
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Owner"

    val currentActiveCount = StudentLifecycle.countActiveInSession(
        students = state.allStudents,
        currentSession = cleanSession,
        studentDocIdByLongId = state.studentDocIdByLongId,
        certificates = state.schoolCertificates,
        schoolDocIdByLongId = state.schoolDocIdByLongId
    )

    val planRes = StudentLeavingEngine.planReadmitLeftStudent(
        orgId = orgId,
        schoolDocId = rec.docId,
        studentDocId = studentDocId,
        student = student,
        targetSession = cleanSession,
        targetClassName = targetClassName,
        targetSection = targetSection,
        targetClassDocId = clsDocId,
        reason = reason,
        actorUid = currentUserId,
        actorName = actorName,
        isOwner = state.isOwner,
        effectivePlanStatus = state.orgPlanStatus,
        currentActiveChildrenInSession = currentActiveCount
    )

    when (planRes) {
        is StudentLeavingEngine.ReadmitPlanResult.PlanLimitBlocked -> {
            val msg = p10Label(isHi, planRes.messageHi, planRes.messageEn)
            feedbackController.showError(msg)
            onPlanLimitBlocked(msg)
            onResult(false, msg)
        }

        is StudentLeavingEngine.ReadmitPlanResult.Rejected -> {
            val msg = p10Label(isHi, planRes.messageHi, planRes.messageEn)
            feedbackController.showError(msg)
            onResult(false, msg)
        }

        is StudentLeavingEngine.ReadmitPlanResult.Ready -> {
            viewModelScope.launch {
                feedbackController.showLoading(
                    com.example.domain.i18n.suiteUiFmt(
                        isHi,
                        "{0} का पुनः प्रवेश हो रहा है...",
                        "Re-admitting {0}...",
                        student.name
                    )
                )
                try {
                    studentLeavingRepo.executeReadmitPlan(planRes.plan)
                        .onSuccess {
                            val msg = com.example.domain.i18n.suiteUiFmt(
                                isHi,
                                "{0} का पुनः प्रवेश ({1} • {2}-{3}) पूरा हुआ।",
                                "Re-admitted {0} ({1} • {2}-{3}).",
                                student.name,
                                cleanSession,
                                targetClassName,
                                targetSection
                            )
                            scheduleChildSummarySyncForStudent(
                                student = student.copy(
                                    status = com.example.domain.StudentLifecycle.STATUS_ACTIVE,
                                    session = cleanSession,
                                    className = targetClassName,
                                    section = targetSection,
                                    leftDate = "",
                                    leftReason = ""
                                ),
                                studentDocId = studentDocId,
                                schoolDocId = rec.docId,
                                trigger = com.example.domain.ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN,
                                forceWrite = true
                            )
                            feedbackController.showSuccess(msg)
                            onResult(true, null)
                        }
                        .onFailure { err ->
                            val msg = friendlyFirestoreErrorMessage(
                                err,
                                suiteUiStr(isHi, "पुनः प्रवेश पूरा नहीं हो सका।", "Unable to re-admit student.")
                            )
                            feedbackController.showError(msg)
                            onResult(false, msg)
                        }
                } finally {
                    feedbackController.hideLoading()
                }
            }
        }
    }
}

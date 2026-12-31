package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.domain.OrgAccessEvaluator
import com.example.domain.PaymentMode
import com.example.domain.PulledStaffAttendanceCounts
import com.example.domain.SalaryAccessEvaluator
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalaryRuleConfig
import com.example.domain.SalarySlipPageSize
import com.example.domain.SignatureDocumentType
import com.example.domain.StaffSalaryAdvanceRecord
import com.example.domain.StaffSalaryEngine
import com.example.domain.StaffSalaryProfileRecord
import com.example.util.SalaryMonthSummaryPdfBundle
import com.example.util.SalaryPdfGenerator
import com.example.util.SalarySlipPdfBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// =============================================================================
// VIEWMODEL EXTENSIONS: STAFF SALARY
// =============================================================================

fun SchoolViewModel.saveSalaryRuleConfigForActiveSchool(
    updatedConfig: SalaryRuleConfig,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक सक्रिय स्कूल चुनें।", "Please select an active school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "वेतन सेटिंग संपादित करने की अनुमति नहीं है।", "You do not have permission to edit Salary settings.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val previousConfig = state.salaryRuleConfigForSchool(schoolDocId)
    if (updatedConfig.allowTeachersToViewOwnSlips != previousConfig.allowTeachersToViewOwnSlips &&
        !OrgAccessEvaluator.isOwner(state.accessProfile)
    ) {
        val msg = p10Label(hi, "शिक्षक वेतन पर्ची दृश्यता केवल संस्था स्वामी बदल सकते हैं।", "Only the Organisation Owner can enable or disable teacher salary slip visibility.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val normalized = updatedConfig.copy(
        id = SalaryRuleConfig.defaultdocId(schoolDocId),
        schoolId = schoolDocId
    )
    salaryRepo.saveSalaryRuleConfig(
        orgId = orgId,
        config = normalized,
        existingSchoolMonthlyRecords = state.salaryMonthlyRecords.filter { it.schoolId == schoolDocId }
    )
    val savedMsg = p10Label(hi, "वेतन नियम अपडेट हो गए।", "Salary rules updated.")
    emitMessage(savedMsg)
    onResult(true, savedMsg)
}

/**
 * 1-tap sync of active teachers into `staffSalaryProfiles` so staff setup takes seconds.
 */
fun SchoolViewModel.syncTeachersToSalaryProfiles(
    defaultBasicRs: Int = 15000,
    onResult: (Int) -> Unit = {}
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        emitMessage(p10Label(hi, "कृपया पहले एक सक्रिय स्कूल चुनें।", "Please select an active school first."))
        return
    }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        emitMessage(p10Label(hi, "स्टाफ वेतन सेटअप संपादित करने की अनुमति नहीं है।", "You do not have permission to edit Staff Salary setup."))
        return
    }
    val rule = state.salaryRuleConfigForSchool(schoolDocId)
    val existingByStaffId = state.staffSalaryProfiles.associateBy { it.staffId }
    val teachersForSchool = state.effectivePhase12Teachers.filter {
        it.active && (it.schoolIds.isEmpty() || schoolDocId in it.schoolIds)
    }
    var addedCount = 0
    for (teacher in teachersForSchool) {
        val existing = existingByStaffId[teacher.id]
        if (existing == null) {
            val profile = StaffSalaryProfileRecord(
                id = StaffSalaryProfileRecord.docIdForStaff(teacher.id),
                staffId = teacher.id,
                staffName = teacher.name,
                designation = "Teacher",
                isTeachingStaff = true,
                linkedMemberUid = teacher.linkedMemberUid,
                joiningDateIso = "",
                allSchools = teacher.schoolIds.size > 1,
                schoolIds = if (teacher.schoolIds.isEmpty()) listOf(schoolDocId) else teacher.schoolIds,
                primarySchoolId = schoolDocId,
                basicMonthlySalaryRs = defaultBasicRs.coerceAtLeast(0),
                allowances = rule.defaultAllowances,
                fixedDeductions = rule.defaultDeductions,
                active = true
            )
            salaryRepo.saveStaffSalaryProfile(orgId, profile)
            addedCount++
        } else if (existing.linkedMemberUid != teacher.linkedMemberUid && teacher.linkedMemberUid.isNotBlank()) {
            salaryRepo.saveStaffSalaryProfile(
                orgId,
                existing.copy(linkedMemberUid = teacher.linkedMemberUid, staffName = teacher.name)
            )
        }
    }
    if (addedCount > 0) {
        emitMessage(p10Fmt(hi, "{0} शिक्षक स्टाफ वेतन सेटअप में जोड़े गए।", "Imported {0} teacher(s) into Staff Salary Setup.", addedCount))
    } else {
        emitMessage(p10Label(hi, "इस स्कूल के सभी सक्रिय शिक्षक पहले से वेतन सेटअप में हैं।", "All active teachers for this school are already in Staff Salary Setup."))
    }
    onResult(addedCount)
}

fun SchoolViewModel.saveStaffSalaryProfileForActiveSchool(
    profile: StaffSalaryProfileRecord,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक सक्रिय स्कूल चुनें।", "Please select an active school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "स्टाफ वेतन सेटअप संपादित करने की अनुमति नहीं है।", "You do not have permission to edit Staff Salary setup.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (profile.staffName.trim().isEmpty()) {
        val msg = p10Label(hi, "स्टाफ का नाम आवश्यक है।", "Staff name is required.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val schoolIds = if (profile.allSchools) {
        state.schoolDocIdByLongId.values.toList().ifEmpty { listOf(schoolDocId) }
    } else {
        profile.schoolIds.ifEmpty { listOf(schoolDocId) }
    }
    val normalized = profile.copy(
        primarySchoolId = profile.primarySchoolId.ifBlank { schoolDocId },
        schoolIds = schoolIds
    )
    salaryRepo.saveStaffSalaryProfile(orgId, normalized)
    val savedMsg = p10Fmt(hi, "{0} का वेतन सेटअप सेव हो गया।", "Saved salary setup for {0}.", normalized.staffName)
    emitMessage(savedMsg)
    onResult(true, savedMsg)
}

fun SchoolViewModel.deleteStaffSalaryProfileForActiveSchool(profile: StaffSalaryProfileRecord) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        emitMessage(p10Label(hi, "स्टाफ वेतन सेटअप हटाने की अनुमति नहीं है।", "You do not have permission to delete Staff Salary setup."))
        return
    }
    salaryRepo.deleteStaffSalaryProfile(orgId, profile.id)
    emitMessage(p10Fmt(hi, "{0} का वेतन प्रोफ़ाइल हटाया गया।", "Removed salary profile for {0}.", profile.staffName))
}

/**
 * Pulls present, absent, leave, half-day, and late days from teacher attendance
 * for all active staff profiles assigned to the active school and computes/saves the monthly sheet.
 */
fun SchoolViewModel.pullAttendanceAndComputeMonthlySalarySheet(
    yearMonth: String,
    lockOverrideReason: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        val msg = p10Label(hi, "कृपया पहले एक सक्रिय स्कूल चुनें।", "Please select an active school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "मासिक वेतन शीट संपादित करने की अनुमति नहीं है।", "You do not have permission to edit the monthly salary sheet.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val isLocked = state.isSalaryMonthLocked(schoolDocId, yearMonth)
    val lockErr = StaffSalaryEngine.validatePostLockChange(isLocked, lockOverrideReason)
    if (lockErr != null) {
        emitMessage(lockErr)
        onResult(false, lockErr)
        return
    }

    val profiles = state.staffSalaryProfiles.filter { it.active && it.appliesToSchool(schoolDocId) }
    if (profiles.isEmpty()) {
        val msg = p10Label(hi, "कोई स्टाफ वेतन प्रोफ़ाइल नहीं मिला। पहले स्टाफ सेटअप टैब में स्टाफ जोड़ें या सिंक करें।", "No staff salary profiles found. Add or sync staff in the Staff Setup tab first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }

    viewModelScope.launch {
        awaitTeacherAttendanceMonthLoaded(yearMonth)
        val freshState = uiState.value
        val ruleConfig = freshState.salaryRuleConfigForSchool(schoolDocId)
        val periodStructure = freshState.periodStructureForSchool(schoolDocId)
        val existingByStaffId = freshState.salaryMonthlyRecords
            .filter { it.schoolId == schoolDocId && it.yearMonth == yearMonth }
            .associateBy { it.staffId }
        val activeAdvances = freshState.staffSalaryAdvances.filter { it.schoolId == schoolDocId }

        val computedRecords = profiles.map { prof ->
            val existing = existingByStaffId[prof.staffId]
            val pulledCounts = StaffSalaryEngine.pullMonthlyAttendanceCounts(
                schoolId = schoolDocId,
                yearMonth = yearMonth,
                staffId = prof.staffId,
                staffName = prof.staffName,
                periodStructure = periodStructure,
                attendanceRecords = freshState.effectivePhase12TeacherAttendance,
                approvedLeaves = freshState.effectivePhase12TeacherLeaves
            )
            // If non-teaching staff has no teacher attendance rows marked yet, default presentDays to workingDays
            // unless existing record already has attendance edited
            val totalMarked = pulledCounts.presentDays + pulledCounts.absentDays + pulledCounts.onLeaveDays + pulledCounts.halfDays
            val effectiveCounts = when {
                totalMarked > 0 -> pulledCounts
                existing != null -> PulledStaffAttendanceCounts(
                    workingDaysInMonth = pulledCounts.workingDaysInMonth,
                    presentDays = existing.presentDays,
                    absentDays = existing.absentDays,
                    onLeaveDays = existing.onLeaveDays,
                    halfDays = existing.halfDays,
                    lateDays = existing.lateDays
                )
                !prof.isTeachingStaff -> pulledCounts.copy(presentDays = pulledCounts.workingDaysInMonth)
                else -> pulledCounts
            }

            StaffSalaryEngine.computeMonthlySalary(
                schoolId = schoolDocId,
                yearMonth = yearMonth,
                profile = prof,
                ruleConfig = ruleConfig,
                attendanceCounts = effectiveCounts,
                activeAdvances = activeAdvances,
                overrideAdvanceDeductionRs = existing?.advanceDeductionRs,
                manualAdjustmentRs = existing?.manualAdjustmentRs ?: 0,
                adjustmentRemark = existing?.adjustmentRemark.orEmpty(),
                existingRecord = existing
            ).record
        }

        salaryRepo.saveSalaryMonthlyRecordsBatch(
            orgId = orgId,
            records = computedRecords,
            isMonthLocked = isLocked,
            lockOverrideReason = lockOverrideReason,
            auditAction = "SHEET_COMPUTED"
        )
        val doneMsg = p10Fmt(freshState.phase10HindiLabels, "{0} स्टाफ सदस्यों के लिए मासिक वेतन शीट तैयार हो गई ({1})।", "Computed monthly salary sheet for {0} staff member(s) ({1}).", computedRecords.size, yearMonth)
        emitMessage(doneMsg)
        onResult(true, doneMsg)
    }
}

/**
 * Updates a single staff member's monthly salary sheet (attendance counts, advance deduction override,
 * and hand adjustment with mandatory remark).
 */
fun SchoolViewModel.updateSingleStaffMonthlySalary(
    existingRecord: SalaryMonthlyRecord,
    presentDays: Int,
    absentDays: Int,
    onLeaveDays: Int,
    halfDays: Int,
    lateDays: Int,
    advanceDeductionRs: Int,
    manualAdjustmentRs: Int,
    adjustmentRemark: String,
    lockOverrideReason: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = existingRecord.schoolId.ifBlank { state.activeSchoolDocId }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "वेतन रिकॉर्ड संपादित करने की अनुमति नहीं है।", "You do not have permission to edit salary records.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val adjErr = StaffSalaryEngine.validateManualAdjustment(manualAdjustmentRs, adjustmentRemark)
    if (adjErr != null) {
        emitMessage(adjErr)
        onResult(false, adjErr)
        return
    }
    val isLocked = state.isSalaryMonthLocked(schoolDocId, existingRecord.yearMonth)
    val lockErr = StaffSalaryEngine.validatePostLockChange(isLocked, lockOverrideReason)
    if (lockErr != null) {
        emitMessage(lockErr)
        onResult(false, lockErr)
        return
    }

    val ruleConfig = state.salaryRuleConfigForSchool(schoolDocId)
    val profile = state.staffSalaryProfiles.firstOrNull { it.staffId == existingRecord.staffId }
        ?: StaffSalaryProfileRecord(
            id = StaffSalaryProfileRecord.docIdForStaff(existingRecord.staffId),
            staffId = existingRecord.staffId,
            staffName = existingRecord.staffName,
            designation = existingRecord.designation,
            linkedMemberUid = existingRecord.staffUid,
            joiningDateIso = existingRecord.joiningDateIso,
            primarySchoolId = schoolDocId,
            basicMonthlySalaryRs = existingRecord.basicSalaryRs,
            allowances = existingRecord.allowances,
            fixedDeductions = existingRecord.fixedDeductions
        )

    val counts = PulledStaffAttendanceCounts(
        workingDaysInMonth = existingRecord.workingDaysInMonth.coerceAtLeast(1),
        presentDays = presentDays.coerceAtLeast(0),
        absentDays = absentDays.coerceAtLeast(0),
        onLeaveDays = onLeaveDays.coerceAtLeast(0),
        halfDays = halfDays.coerceAtLeast(0),
        lateDays = lateDays.coerceAtLeast(0)
    )
    val activeAdvances = state.staffSalaryAdvances.filter { it.schoolId == schoolDocId }

    val computed = StaffSalaryEngine.computeMonthlySalary(
        schoolId = schoolDocId,
        yearMonth = existingRecord.yearMonth,
        profile = profile,
        ruleConfig = ruleConfig,
        attendanceCounts = counts,
        activeAdvances = activeAdvances,
        overrideAdvanceDeductionRs = advanceDeductionRs.coerceAtLeast(0),
        manualAdjustmentRs = manualAdjustmentRs,
        adjustmentRemark = adjustmentRemark,
        existingRecord = existingRecord
    ).record

    val auditAction = if (manualAdjustmentRs != 0) "MANUAL_ADJUSTMENT" else "SHEET_SAVED"
    salaryRepo.saveSalaryMonthlyRecordsBatch(
        orgId = orgId,
        records = listOf(computed),
        isMonthLocked = isLocked,
        lockOverrideReason = lockOverrideReason,
        auditAction = auditAction
    )
    val savedMsg = p10Fmt(hi, "{0} का वेतन अपडेट हो गया (शुद्ध {1})।", "Updated salary for {0} (Net {1}).", computed.staffName, com.example.ui.design.formatIndianRupees(computed.netPayableRs))
    emitMessage(savedMsg)
    onResult(true, savedMsg)
}

fun SchoolViewModel.markStaffSalaryPaid(
    record: SalaryMonthlyRecord,
    paidDateIso: String,
    paymentMode: PaymentMode,
    paymentReference: String,
    lockOverrideReason: String = "",
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = record.schoolId.ifBlank { state.activeSchoolDocId }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "वेतन भुगतान चिह्नित करने की अनुमति नहीं है।", "You do not have permission to mark salary paid.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (paidDateIso.trim().isEmpty()) {
        val msg = p10Label(hi, "कृपया वैध भुगतान तिथि दर्ज करें।", "Please enter a valid payment date.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val isLocked = state.isSalaryMonthLocked(schoolDocId, record.yearMonth)
    val lockErr = StaffSalaryEngine.validatePostLockChange(isLocked, lockOverrideReason)
    if (lockErr != null) {
        emitMessage(lockErr)
        onResult(false, lockErr)
        return
    }
    val activeAdvances = state.staffSalaryAdvances.filter { it.schoolId == schoolDocId }
    salaryRepo.markSalaryRecordPaid(
        orgId = orgId,
        record = record,
        paidDateIso = paidDateIso,
        paymentMode = paymentMode,
        paymentReference = paymentReference,
        activeAdvances = activeAdvances,
        isMonthLocked = isLocked,
        lockOverrideReason = lockOverrideReason
    )
    val paidMsg = p10Fmt(hi, "{0} का वेतन ({1}) भुगतान चिह्नित हो गया और रोकड़ बही में स्वतः जोड़ा गया।", "Marked {0}'s salary ({1}) as Paid. Added automatically to Cash Book.", record.staffName, com.example.ui.design.formatIndianRupees(record.netPayableRs))
    emitMessage(paidMsg)
    onResult(true, paidMsg)
}

fun SchoolViewModel.issueStaffSalaryAdvance(
    staffId: String,
    staffName: String,
    staffUid: String,
    advanceDateIso: String,
    principalAmountRs: Int,
    monthlyInstalmentRs: Int,
    paymentMode: PaymentMode,
    note: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "वेतन अग्रिम जारी करने की अनुमति नहीं है।", "You do not have permission to issue salary advances.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (staffId.isBlank() || staffName.isBlank()) {
        val msg = p10Label(hi, "कृपया एक स्टाफ सदस्य चुनें।", "Please select a staff member.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (principalAmountRs <= 0) {
        val msg = p10Label(hi, "अग्रिम राशि ₹0 से अधिक होनी चाहिए।", "Advance amount must be greater than ₹0.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val advance = StaffSalaryAdvanceRecord(
        schoolId = schoolDocId,
        staffId = staffId,
        staffName = staffName,
        staffUid = staffUid,
        advanceDateIso = advanceDateIso.trim(),
        principalAmountRs = principalAmountRs,
        monthlyInstalmentRs = monthlyInstalmentRs.coerceIn(0, principalAmountRs),
        repaidAmountRs = 0,
        paymentMode = paymentMode,
        note = note.trim()
    )
    salaryRepo.createSalaryAdvance(orgId, advance)
    val issuedMsg = p10Fmt(hi, "{1} को {0} का अग्रिम जारी किया गया।", "Issued advance of {0} to {1}.", com.example.ui.design.formatIndianRupees(principalAmountRs), staffName)
    emitMessage(issuedMsg)
    onResult(true, issuedMsg)
}

fun SchoolViewModel.recordStaffAdvanceManualRepayment(
    advance: StaffSalaryAdvanceRecord,
    repaymentAmountRs: Int,
    dateIso: String,
    paymentMode: PaymentMode,
    note: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = advance.schoolId.ifBlank { state.activeSchoolDocId }
    if (!SalaryAccessEvaluator.canEditSalary(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "अग्रिम वापसी दर्ज करने की अनुमति नहीं है।", "You do not have permission to record advance repayments.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (repaymentAmountRs <= 0 || repaymentAmountRs > advance.remainingBalanceRs) {
        val msg = p10Fmt(hi, "वापसी राशि {0} और {1} के बीच होनी चाहिए।", "Repayment amount must be between {0} and {1}.", com.example.ui.design.formatIndianRupees(1), com.example.ui.design.formatIndianRupees(advance.remainingBalanceRs))
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    salaryRepo.recordManualAdvanceRepayment(
        orgId = orgId,
        advance = advance,
        repaymentAmountRs = repaymentAmountRs,
        dateIso = dateIso,
        paymentMode = paymentMode,
        note = note
    )
    val repayMsg = p10Fmt(hi, "{1} के लिए {0} की वापसी दर्ज हो गई।", "Recorded repayment of {0} for {1}.", com.example.ui.design.formatIndianRupees(repaymentAmountRs), advance.staffName)
    emitMessage(repayMsg)
    onResult(true, repayMsg)
}

fun SchoolViewModel.setFinishedSalaryMonthLock(
    yearMonth: String,
    locked: Boolean,
    note: String,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!SalaryAccessEvaluator.canLockOrUnlockSalaryMonth(state.accessProfile)) {
        val msg = p10Label(hi, "वेतन माह लॉक या अनलॉक केवल संस्था स्वामी कर सकते हैं।", "Only the Organisation Owner can lock or unlock a salary month.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (!locked && note.trim().isEmpty()) {
        val msg = p10Label(hi, "कृपया इस वेतन माह को अनलॉक करने का कारण दर्ज करें।", "Please enter a reason to unlock this salary month.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    salaryRepo.setSalaryMonthLock(
        orgId = orgId,
        schoolId = schoolDocId,
        yearMonth = yearMonth,
        locked = locked,
        note = note
    )
    val lockMsg = if (locked) {
        p10Fmt(hi, "वेतन माह {0} लॉक किया गया।", "Locked salary month {0}.", yearMonth)
    } else {
        p10Fmt(hi, "वेतन माह {0} अनलॉक किया गया (ऑडिट लॉग में दर्ज)।", "Unlocked salary month {0} (logged in audit trail).", yearMonth)
    }
    emitMessage(lockMsg)
    onResult(true, lockMsg)
}

fun SchoolViewModel.generateSalarySlipPdfAndPreview(
    record: SalaryMonthlyRecord,
    pageSize: SalarySlipPageSize = SalarySlipPageSize.A4,
    printSignaturesOverride: Boolean? = null
) {
    val docDate = record.paidDateIso.trim().takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        ?: "${record.yearMonth.takeIf { it.matches(Regex("\\d{4}-\\d{2}")) } ?: "2026-04"}-28"
    val requiredModules = if (uiState.value.canViewSalary) {
        arrayOf(ModuleKey.SIGNATURE, ModuleKey.SALARY)
    } else {
        arrayOf(ModuleKey.SIGNATURE)
    }

    launchSignedDocumentPdfJob(
        requiredModules = requiredModules,
        title = "${record.staffName} • Salary Slip (${record.yearMonth}, ${pageSize.wireValue})",
        sizeLabel = pageSize.label,
        onTogglePrintSignatures = { enabled ->
            generateSalarySlipPdfAndPreview(record, pageSize, printSignaturesOverride = enabled)
        },
        resolveSignatureSummary = { state ->
            val schoolDocId = record.schoolId.ifBlank { state.activeSchoolDocId }
            state.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.SALARY_SLIP,
                documentDateIso = docDate,
                schoolDocId = schoolDocId,
                printEnabledOverride = printSignaturesOverride,
                decodeBitmaps = false
            )
        }
    ) { state ->
        val schoolDocId = record.schoolId.ifBlank { state.activeSchoolDocId }
        val schoolRecord = state.schoolRecordsByDocId[schoolDocId]
        val schoolEntity = schoolRecord?.toSchoolEntity() ?: state.activeSchool
        val ruleConfig = state.salaryRuleConfigForSchool(schoolDocId)
        val remainingAdvance = state.staffSalaryAdvances
            .filter { it.schoolId == schoolDocId && it.staffId == record.staffId }
            .sumOf { it.remainingBalanceRs }
        val resolvedSigs = state.resolveDocumentSignaturesForPrint(
            documentType = SignatureDocumentType.SALARY_SLIP,
            documentDateIso = docDate,
            schoolDocId = schoolDocId,
            printEnabledOverride = printSignaturesOverride,
            decodeBitmaps = true
        )
        val bundle = SalarySlipPdfBundle(
            school = schoolEntity,
            record = record,
            ruleConfig = ruleConfig,
            remainingAdvanceBalanceRs = remainingAdvance,
            pageSize = pageSize,
            schoolLogoBase64 = schoolEntity.logoBase64,
            signatures = resolvedSigs
        )
        SalaryPdfGenerator.generateSalarySlipPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateSalaryMonthSummaryPdfAndPreview(
    yearMonth: String
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val schoolRecord = state.schoolRecordsByDocId[schoolDocId]
    val schoolEntity = schoolRecord?.toSchoolEntity() ?: state.activeSchool
    val ruleConfig = state.salaryRuleConfigForSchool(schoolDocId)
    val records = state.salaryMonthlyRecords
        .filter { it.schoolId == schoolDocId && it.yearMonth == yearMonth }
    val isLocked = state.isSalaryMonthLocked(schoolDocId, yearMonth)

    val bundle = SalaryMonthSummaryPdfBundle(
        school = schoolEntity,
        yearMonth = yearMonth,
        records = records,
        ruleConfig = ruleConfig,
        isLocked = isLocked,
        schoolLogoBase64 = schoolEntity.logoBase64
    )
    launchDocumentPdfJob(
        title = "Monthly Salary Summary ($yearMonth)",
        sizeLabel = "A4 Portrait"
    ) {
        SalaryPdfGenerator.generateSalaryMonthSummaryPdf(appContext, bundle)
    }
}

fun SchoolViewModel.exportSalaryMonthCsvFile(
    yearMonth: String,
    onReady: (File) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val schoolName = state.activeSchool.name.ifBlank { "School" }
    val records = state.salaryMonthlyRecords
        .filter { it.schoolId == schoolDocId && it.yearMonth == yearMonth }
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            val csvText = StaffSalaryEngine.buildMonthlySalaryCsv(schoolName, yearMonth, records)
            val dir = File(appContext.cacheDir, "reports").apply { mkdirs() }
            val out = File(dir, "Salary_Sheet_${yearMonth}.csv")
            out.writeText(csvText)
            out
        }
        onReady(file)
    }
}

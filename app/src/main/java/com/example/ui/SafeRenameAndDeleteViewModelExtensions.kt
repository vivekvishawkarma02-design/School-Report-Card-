package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.SchoolClassEntity
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.domain.CurrentSessionPropagationPlan
import com.example.domain.CurrentSessionPropagationPlanner
import com.example.domain.EntityDeletionAnalyzer
import com.example.domain.EntityLinkedRecordsSummary
import com.example.domain.NameAliasResolver
import com.example.domain.NameAliasSet
import com.example.domain.LeaveSubDateUtils
import com.example.domain.RenameAliasRecord
import com.example.domain.RenameTargetType
import com.example.domain.TeacherProfile
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

data class PropagationProgressState(
    val isRunning: Boolean = false,
    val doneOps: Int = 0,
    val totalOps: Int = 0,
    val stepLabel: String = "",
    val errorMessage: String? = null,
    val completedSummary: String? = null
)

private fun SchoolViewModel.studentsWithDocIdsForSchool(schoolDocId: String, schoolStableId: Long): List<Pair<String, StudentEntity>> {
    val state = uiState.value
    return state.allStudents
        .filter { it.schoolId == schoolStableId }
        .mapNotNull { st ->
            val docId = state.studentDocIdFor(st.id)
            if (docId.isBlank()) null else docId to st
        }
}

private fun SchoolViewModel.allMarksWithSchoolDocId(): List<Pair<String, com.example.data.MarkEntity>> {
    val state = uiState.value
    val byStudentId = state.allStudents.associate { st ->
        st.id to state.schoolDocIdByLongId[st.schoolId].orEmpty()
    }
    return state.allMarks.mapNotNull { mark ->
        val schId = byStudentId[mark.studentId].orEmpty()
        if (schId.isBlank()) null else schId to mark
    }
}

private fun SchoolViewModel.marksWithMetaForSchool(schoolDocId: String): List<Pair<String, Triple<String, String, com.example.data.MarkEntity>>> {
    return currentMarksByDocId().entries.mapNotNull { (docId, rec) ->
        if (rec.schoolDocId == schoolDocId) {
            docId to Triple(rec.schoolDocId, rec.className, rec.entity)
        } else null
    }
}

fun SchoolViewModel.previewStudentDeletion(student: StudentEntity): EntityLinkedRecordsSummary {
    val state = uiState.value
    val schDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    val stuDocId = state.studentDocIdFor(student.id)
    return EntityDeletionAnalyzer.analyzeStudent(
        student = student,
        studentDocId = stuDocId,
        schoolDocId = schDocId,
        allMarks = state.allMarks,
        allCoScholasticStudentIds = state.allCoScholastic.mapTo(mutableSetOf()) { it.studentId },
        allTermInfoStudentIds = state.allTermInfos.mapTo(mutableSetOf()) { it.studentId },
        feeReceipts = state.effectivePhase14FeeReceipts,
        feeOverrides = state.effectivePhase14FeeOverrides,
        attendanceSheets = state.studentAttendanceSheets,
        authorizedPickups = state.authorizedPickups,
        studentRemarks = state.studentRemarks,
        parentMeetings = state.parentMeetings,
        gatePasses = state.gatePasses,
        examSeatings = state.examSeatings,
        certificates = state.schoolCertificates,
        promotionRecords = state.promotionRecords,
        admissionEnquiries = state.admissionEnquiries,
        birthdayWishes = state.birthdayWishes
    )
}

fun SchoolViewModel.previewTeacherDeletion(teacher: TeacherProfile): EntityLinkedRecordsSummary {
    val state = uiState.value
    return EntityDeletionAnalyzer.analyzeTeacher(
        teacher = teacher,
        classAssignments = state.classAssignments,
        timetableCells = state.timetableCells,
        substitutions = state.substitutions,
        teacherLeaves = state.effectivePhase12TeacherLeaves,
        examDuties = state.examDuties,
        teacherAttendance = state.effectivePhase12TeacherAttendance,
        salaryProfiles = state.staffSalaryProfiles,
        salaryMonthlyRecords = state.salaryMonthlyRecords,
        salaryAdvances = state.staffSalaryAdvances
    )
}

fun SchoolViewModel.previewClassDeletion(schoolClass: SchoolClassEntity): EntityLinkedRecordsSummary {
    val state = uiState.value
    val schDocId = state.schoolDocIdByLongId[schoolClass.schoolId] ?: state.activeSchoolDocId
    val aliases = state.aliasSetForSchool(schDocId)
    return EntityDeletionAnalyzer.analyzeClass(
        schoolClass = schoolClass,
        schoolDocId = schDocId,
        aliasSet = aliases,
        allStudents = state.allStudents,
        allMarksWithSchool = allMarksWithSchoolDocId(),
        feeStructures = state.effectivePhase14FeeStructures,
        classAssignments = state.classAssignments,
        timetableCells = state.timetableCells,
        substitutions = state.substitutions,
        attendanceSheets = state.studentAttendanceSheets,
        examSchedules = state.examSchedules,
        classDiaryEntries = state.classDiaryEntries,
        certificates = state.schoolCertificates,
        promotionRecords = state.promotionRecords
    )
}

fun SchoolViewModel.previewSubjectDeletion(subject: SubjectEntity): EntityLinkedRecordsSummary {
    val state = uiState.value
    val schDocId = state.schoolDocIdByLongId[subject.schoolId] ?: state.activeSchoolDocId
    val aliases = state.aliasSetForSchool(schDocId)
    val classesInGroup = state.schoolClasses.filter {
        it.schoolId == subject.schoolId && it.classGroupId == subject.classGroupId
    }
    return EntityDeletionAnalyzer.analyzeSubject(
        subject = subject,
        schoolDocId = schDocId,
        aliasSet = aliases,
        schoolClassesInGroup = classesInGroup,
        allStudents = state.allStudents,
        allMarksWithSchool = allMarksWithSchoolDocId(),
        subjectRules = state.subjectRules,
        classAssignments = state.classAssignments,
        timetableCells = state.timetableCells,
        substitutions = state.substitutions,
        examSchedules = state.examSchedules,
        classDiaryEntries = state.classDiaryEntries
    )
}

fun SchoolViewModel.archiveStudent(
    student: StudentEntity,
    reason: String = "Archived by Owner",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "छात्रों को संग्रहीत करने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can archive students.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."))
        return
    }
    val docId = state.studentDocIdFor(student.id)
    if (docId.isBlank()) {
        onResult(false, p10Label(hi, "छात्र क्लाउड आईडी नहीं मिली।", "Student cloud ID not found."))
        return
    }
    viewModelScope.launch {
        academicRepo.archiveOrRestoreStudent(
            orgId = orgId,
            schoolDocId = rec.docId,
            studentDocId = docId,
            studentName = student.name,
            archive = true,
            reason = reason.trim().ifBlank { "Archived safely" },
            archivedDateIso = LeaveSubDateUtils.todayIso()
        ).onSuccess {
            if (_filter.value.selectedStudentId == student.id) {
                _filter.value = _filter.value.copy(selectedStudentId = null)
            }
            val nowMs = System.currentTimeMillis()
            val archivedDate = LeaveSubDateUtils.todayIso()
            val leftStudent = student.copy(
                status = com.example.domain.StudentLifecycle.STATUS_LEFT,
                leftDate = archivedDate
            )
            val patchedArchiveState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == student.id) leftStudent else it }
            )
            if (student.usesTransport) {
                busViewerPublisher.clearChildGuardianCache(docId)
                publishBusSummaryImmediateForStudentChange(
                    schoolDocId = rec.docId,
                    affectedStudents = listOf(student),
                    trigger = com.example.domain.BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE,
                    stateOverride = patchedArchiveState
                )
                publishBusViewersImmediateForStudentChange(
                    schoolDocId = rec.docId,
                    affectedStudents = listOf(student),
                    trigger = com.example.domain.BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE,
                    stateOverride = patchedArchiveState
                )
            }
            val leftSummary = buildChildSummarySnapshot(
                student = leftStudent,
                studentDocId = docId,
                schoolDocId = rec.docId,
                state = patchedArchiveState,
                nowMs = nowMs
            )
            runCatching { parentLinkRepo.revokeAllCodesForChild(orgId, docId) }
            runCatching {
                parentLinkRepo.markChildSummaryLeft(
                    orgId = orgId,
                    childKey = docId,
                    leftDateIso = archivedDate,
                    fallbackNowMs = nowMs,
                    updatedSummary = leftSummary
                )
            }
            childSummaryPublisher.recordExternalTrigger(
                childKey = docId,
                trigger = com.example.domain.ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN,
                outcome = "ARCHIVED",
                publishedAtMs = nowMs,
                documentBytes = leftSummary.estimatedBytes,
                truncated = leftSummary.truncated,
                timestampMs = nowMs
            )
            emitMessage(p10Fmt(hi, "{0} को संग्रहीत किया गया (इतिहास व रसीदें सुरक्षित)।", "Archived {0} (history & receipts preserved)", student.name))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "छात्र को संग्रहीत नहीं किया जा सका।", "Unable to archive student."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.restoreStudent(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "संग्रहीत छात्रों को पुनः सक्रिय करने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can restore archived students.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."))
        return
    }
    val docId = state.studentDocIdFor(student.id)
    if (docId.isBlank()) {
        onResult(false, p10Label(hi, "छात्र क्लाउड आईडी नहीं मिली।", "Student cloud ID not found."))
        return
    }
    viewModelScope.launch {
        academicRepo.archiveOrRestoreStudent(
            orgId = orgId,
            schoolDocId = rec.docId,
            studentDocId = docId,
            studentName = student.name,
            archive = false
        ).onSuccess {
            val restored = student.copy(
                status = com.example.domain.StudentLifecycle.STATUS_ACTIVE,
                leftDate = "",
                leftReason = ""
            )
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == restored.id) restored else it }
            )
            scheduleChildSummarySyncForStudent(
                student = restored,
                studentDocId = docId,
                schoolDocId = rec.docId,
                trigger = com.example.domain.ChildSummaryTrigger.STUDENT_LEFT_OR_REJOIN,
                forceWrite = true,
                stateOverride = patchedState
            )
            emitMessage(p10Fmt(hi, "{0} को पुनः सक्रिय किया गया।", "Restored {0} to Active", student.name))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "छात्र को पुनः सक्रिय नहीं किया जा सका।", "Unable to restore student."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.confirmHardDeleteStudent(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "छात्रों को स्थायी रूप से हटाने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can permanently delete students.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val summary = previewStudentDeletion(student)
    if (!summary.canHardDelete) {
        val msg = p10Fmt(hi, "'{0}' को हटाया नहीं जा सकता: {1} जुड़े रिकॉर्ड मौजूद हैं। इसके बजाय संग्रहीत करें।", "Cannot delete '{0}': {1} linked record(s) exist. Archive instead.", student.name, summary.totalLinkedRecords)
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."))
        return
    }
    val docId = state.studentDocIdFor(student.id)
    if (docId.isBlank()) {
        onResult(false, p10Label(hi, "छात्र क्लाउड आईडी नहीं मिली।", "Student cloud ID not found."))
        return
    }
    viewModelScope.launch {
        academicRepo.deleteStudent(orgId, rec.docId, docId, student.name)
            .onSuccess {
                if (_filter.value.selectedStudentId == student.id) {
                    _filter.value = _filter.value.copy(selectedStudentId = null)
                }
                emitMessage(p10Fmt(hi, "{0} को स्थायी रूप से हटाया गया।", "Permanently deleted {0}", student.name))
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "छात्र को हटाया नहीं जा सका।", "Unable to delete student."))
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.confirmHardDeleteTeacher(
    teacher: TeacherProfile,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "शिक्षकों को स्थायी रूप से हटाने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can permanently delete teachers.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val summary = previewTeacherDeletion(teacher)
    teachersSetupRepo.deleteTeacher(orgId, teacher, state.classAssignments, blockingSummary = summary)
        .onSuccess {
            emitMessage(p10Fmt(hi, "शिक्षक '{0}' हटाया गया।", "Deleted teacher '{0}'", teacher.name))
            onResult(true, null)
        }
        .onFailure { err ->
            val msg = err.message ?: friendlyFirestoreErrorMessage(err, p10Label(hi, "शिक्षक हटाया नहीं जा सका।", "Could not delete teacher."))
            emitMessage(msg)
            onResult(false, msg)
        }
}

fun SchoolViewModel.confirmDeleteSchoolClass(
    schoolClass: SchoolClassEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "कक्षाएँ हटाने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can delete classes.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(schoolClass.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."))
        return
    }
    val summary = previewClassDeletion(schoolClass)
    if (!summary.canHardDelete) {
        val msg = p10Fmt(hi, "कक्षा '{0}' हटाई नहीं जा सकती: {1} जुड़े रिकॉर्ड हैं। इसके बजाय उपनाम के साथ नाम बदलें।", "Cannot delete class '{0}': {1} linked record(s) exist. Rename with an alias instead.", schoolClass.name, summary.totalLinkedRecords)
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val remaining = rec.classes
        .filterNot { com.example.data.cloud.StableDocId.toLong("${rec.docId}_cls_${it.id}") == schoolClass.id }
        .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classes = remaining))
            .onSuccess {
                emitMessage(p10Fmt(hi, "कक्षा '{0}' हटाई गई।", "Removed class '{0}'", schoolClass.name))
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "कक्षा हटाई नहीं जा सकी।", "Unable to remove class."))
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.confirmDeleteSubject(
    subject: SubjectEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "विषय हटाने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can remove subjects.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val rec = activeSchoolRecord(subject.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."))
        return
    }
    val summary = previewSubjectDeletion(subject)
    if (!summary.canHardDelete) {
        val msg = p10Fmt(hi, "विषय '{0}' हटाया नहीं जा सकता: {1} जुड़े रिकॉर्ड हैं। इसके बजाय उपनाम के साथ नाम बदलें।", "Cannot remove subject '{0}': {1} linked record(s) exist. Rename with an alias instead.", subject.name, summary.totalLinkedRecords)
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val updatedGroups = rec.classGroups.map { grp ->
        if (com.example.data.cloud.StableDocId.toLong("${rec.docId}_grp_${grp.id}") == subject.classGroupId) {
            grp.copy(subjects = grp.subjects.filterNot { it.equals(subject.name, ignoreCase = true) })
        } else grp
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = updatedGroups))
            .onSuccess {
                emitMessage(p10Fmt(hi, "विषय '{0}' हटाया गया।", "Removed subject {0}", subject.name))
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "विषय हटाया नहीं जा सका।", "Unable to remove subject."))
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.renameClassWithAlias(
    schoolClass: SchoolClassEntity,
    newName: String,
    newClassGroupId: Long = schoolClass.classGroupId,
    onResult: (Boolean, String?, RenameAliasRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "कक्षाओं का नाम बदलने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can rename classes.")
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    val rec = activeSchoolRecord(schoolClass.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."), null)
        return
    }
    val cleanNew = newName.trim()
    val aliases = NameAliasSet.fromRecords(
        records = rec.renameAliases,
        currentClassNames = rec.classes.map { it.name },
        currentSubjectNames = rec.classGroups.flatMap { it.subjects }
    )
    val validation = NameAliasResolver.validateNameOrRename(
        targetType = RenameTargetType.CLASS,
        oldName = schoolClass.name,
        newName = cleanNew,
        existingCurrentNames = rec.classes.map { it.name },
        aliasSet = aliases
    )
    if (!validation.isAllowed) {
        val msg = validation.blockingReason ?: "Cannot rename class."
        onResult(false, msg, null)
        return
    }
    val groupDocId = rec.classGroups.firstOrNull {
        com.example.data.cloud.StableDocId.toLong("${rec.docId}_grp_${it.id}") == newClassGroupId
    }?.id ?: rec.classes.firstOrNull {
        com.example.data.cloud.StableDocId.toLong("${rec.docId}_cls_${it.id}") == schoolClass.id
    }?.classGroupId.orEmpty()
    val updatedClasses = rec.classes.map { item ->
        if (com.example.data.cloud.StableDocId.toLong("${rec.docId}_cls_${item.id}") == schoolClass.id) {
            item.copy(name = cleanNew, classGroupId = groupDocId.ifBlank { item.classGroupId })
        } else item
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: orgRepo.currentEditorName()
    val newAlias = RenameAliasRecord(
        id = "cls_${System.currentTimeMillis()}_${schoolClass.name.take(10)}",
        targetType = RenameTargetType.CLASS,
        schoolId = rec.docId,
        oldName = schoolClass.name.trim(),
        newName = cleanNew,
        renamedAtMs = System.currentTimeMillis(),
        renamedByUid = currentUserId,
        renamedByName = actorName
    )
    val updatedAliases = NameAliasResolver.appendAliasSafely(rec.renameAliases, newAlias)
    viewModelScope.launch {
        academicRepo.saveSchoolRenameWithAlias(
            orgId = orgId,
            schoolDocId = rec.docId,
            schoolName = rec.name,
            updatedGroups = rec.classGroups,
            updatedClasses = updatedClasses,
            updatedAliases = updatedAliases,
            auditAction = "CLASS_RENAMED_ALIAS",
            auditSummary = "Renamed class '${schoolClass.name}' -> '$cleanNew' (alias saved)"
        ).onSuccess {
            if (_filter.value.schoolId == schoolClass.schoolId &&
                aliases.classesMatch(_filter.value.className, schoolClass.name)
            ) {
                _filter.value = _filter.value.copy(className = cleanNew)
            }
            emitMessage(p10Fmt(hi, "कक्षा '{0}' → '{1}' में बदली गई (पुराने रिकॉर्ड जुड़े रहेंगे)।", "Renamed class '{0}' -> '{1}' (old records remain linked)", schoolClass.name, cleanNew))
            onResult(true, null, newAlias)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "कक्षा का नाम बदला नहीं जा सका।", "Unable to rename class."))
            emitMessage(msg)
            onResult(false, msg, null)
        }
    }
}

fun SchoolViewModel.renameSectionWithAlias(
    schoolId: Long,
    className: String,
    oldSection: String,
    newSection: String,
    onResult: (Boolean, String?, RenameAliasRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "सेक्शन का नाम बदलने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can rename sections.")
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    val rec = activeSchoolRecord(schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."), null)
        return
    }
    val cleanNew = newSection.trim().uppercase()
    val cleanOld = oldSection.trim().uppercase()
    val aliases = NameAliasSet.fromRecords(
        records = rec.renameAliases,
        currentClassNames = rec.classes.map { it.name },
        currentSubjectNames = rec.classGroups.flatMap { it.subjects }
    )
    val existingSecs = state.sectionsForSchoolClass(schoolId, className)
    val validation = NameAliasResolver.validateNameOrRename(
        targetType = RenameTargetType.SECTION,
        oldName = cleanOld,
        newName = cleanNew,
        existingCurrentNames = existingSecs,
        aliasSet = aliases,
        classNameScope = className.trim()
    )
    if (!validation.isAllowed) {
        val msg = validation.blockingReason ?: "Cannot rename section."
        onResult(false, msg, null)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: orgRepo.currentEditorName()
    val newAlias = RenameAliasRecord(
        id = "sec_${System.currentTimeMillis()}_${cleanOld.take(6)}",
        targetType = RenameTargetType.SECTION,
        schoolId = rec.docId,
        oldName = cleanOld,
        newName = cleanNew,
        classNameScope = className.trim(),
        renamedAtMs = System.currentTimeMillis(),
        renamedByUid = currentUserId,
        renamedByName = actorName
    )
    val updatedAliases = NameAliasResolver.appendAliasSafely(rec.renameAliases, newAlias)
    viewModelScope.launch {
        academicRepo.saveSchoolRenameWithAlias(
            orgId = orgId,
            schoolDocId = rec.docId,
            schoolName = rec.name,
            updatedGroups = rec.classGroups,
            updatedClasses = rec.classes,
            updatedAliases = updatedAliases,
            auditAction = "SECTION_RENAMED_ALIAS",
            auditSummary = "Renamed section '$cleanOld' -> '$cleanNew' in ${className.ifBlank { "All classes" }} (alias saved)"
        ).onSuccess {
            if (_filter.value.schoolId == schoolId &&
                _filter.value.section.equals(cleanOld, ignoreCase = true)
            ) {
                _filter.value = _filter.value.copy(section = cleanNew)
            }
            emitMessage(p10Fmt(hi, "सेक्शन उपनाम '{0}' → '{1}' सेव हो गया।", "Saved section alias '{0}' -> '{1}'", cleanOld, cleanNew))
            onResult(true, null, newAlias)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "सेक्शन उपनाम सेव नहीं हो सका।", "Unable to save section alias."))
            emitMessage(msg)
            onResult(false, msg, null)
        }
    }
}

fun SchoolViewModel.renameSubjectWithAlias(
    subject: SubjectEntity,
    newName: String,
    onResult: (Boolean, String?, RenameAliasRecord?) -> Unit = { _, _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val msg = p10Label(hi, "विषयों का नाम बदलने की अनुमति केवल संस्था स्वामी को है।", "Only the Owner can rename subjects.")
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    val rec = activeSchoolRecord(subject.schoolId) ?: run {
        onResult(false, p10Label(hi, "स्कूल रिकॉर्ड नहीं मिला।", "School record not found."), null)
        return
    }
    val cleanNew = newName.trim().uppercase()
    val aliases = NameAliasSet.fromRecords(
        records = rec.renameAliases,
        currentClassNames = rec.classes.map { it.name },
        currentSubjectNames = rec.classGroups.flatMap { it.subjects }
    )
    val groupSubjects = rec.classGroups
        .firstOrNull { com.example.data.cloud.StableDocId.toLong("${rec.docId}_grp_${it.id}") == subject.classGroupId }
        ?.subjects
        .orEmpty()
    val validation = NameAliasResolver.validateNameOrRename(
        targetType = RenameTargetType.SUBJECT,
        oldName = subject.name,
        newName = cleanNew,
        existingCurrentNames = groupSubjects,
        aliasSet = aliases
    )
    if (!validation.isAllowed) {
        val msg = validation.blockingReason ?: "Cannot rename subject."
        emitMessage(msg)
        onResult(false, msg, null)
        return
    }
    val updatedGroups = rec.classGroups.map { grp ->
        if (com.example.data.cloud.StableDocId.toLong("${rec.docId}_grp_${grp.id}") == subject.classGroupId) {
            grp.copy(subjects = grp.subjects.map { if (it.equals(subject.name, ignoreCase = true)) cleanNew else it })
        } else grp
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: orgRepo.currentEditorName()
    val newAlias = RenameAliasRecord(
        id = "sub_${System.currentTimeMillis()}_${subject.name.take(8)}",
        targetType = RenameTargetType.SUBJECT,
        schoolId = rec.docId,
        oldName = subject.name.trim(),
        newName = cleanNew,
        renamedAtMs = System.currentTimeMillis(),
        renamedByUid = currentUserId,
        renamedByName = actorName
    )
    val updatedAliases = NameAliasResolver.appendAliasSafely(rec.renameAliases, newAlias)
    viewModelScope.launch {
        academicRepo.saveSchoolRenameWithAlias(
            orgId = orgId,
            schoolDocId = rec.docId,
            schoolName = rec.name,
            updatedGroups = updatedGroups,
            updatedClasses = rec.classes,
            updatedAliases = updatedAliases,
            auditAction = "SUBJECT_RENAMED_ALIAS",
            auditSummary = "Renamed subject '${subject.name}' -> '$cleanNew' (alias saved)"
        ).onSuccess {
            emitMessage(p10Fmt(hi, "विषय '{0}' → '{1}' में बदला गया (पुराने अंक जुड़े रहेंगे)।", "Renamed subject '{0}' -> '{1}' (old marks remain linked)", subject.name, cleanNew))
            onResult(true, null, newAlias)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "विषय का नाम बदला नहीं जा सका।", "Unable to rename subject."))
            emitMessage(msg)
            onResult(false, msg, null)
        }
    }
}

fun SchoolViewModel.buildCurrentSessionPropagationPlan(alias: RenameAliasRecord): CurrentSessionPropagationPlan {
    val state = uiState.value
    val rec = state.schoolRecordsByDocId[alias.schoolId] ?: activeSchoolRecord()
    val schoolDocId = rec?.docId ?: alias.schoolId
    val schoolStableId = rec?.stableId ?: state.activeSchool.id
    val aliases = state.aliasSetForSchool(schoolDocId)
    return CurrentSessionPropagationPlanner.buildPlan(
        alias = alias,
        schoolDocId = schoolDocId,
        schoolStableId = schoolStableId,
        activeSession = state.filter.session,
        aliasSet = aliases,
        studentsWithDocIds = studentsWithDocIdsForSchool(schoolDocId, schoolStableId),
        marksWithMeta = marksWithMetaForSchool(schoolDocId),
        feeStructures = state.effectivePhase14FeeStructures,
        classAssignments = state.classAssignments,
        subjectRules = state.subjectRules,
        timetableCells = state.timetableCells,
        substitutions = state.substitutions,
        attendanceSheets = state.studentAttendanceSheets,
        examSchedules = state.examSchedules,
        teacherScopes = state.allTeacherScopes
    )
}

fun SchoolViewModel.runCurrentSessionPropagation(
    plan: CurrentSessionPropagationPlan,
    onFinished: (Result<Int>) -> Unit = {}
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!state.isOwner) {
        val err = IllegalStateException(p10Label(hi, "वर्तमान सत्र रिकॉर्ड में नाम परिवर्तन केवल संस्था स्वामी फैला सकते हैं।", "Only the Owner can propagate renames to current session records."))
        _propagationState.value = PropagationProgressState(
            isRunning = false,
            errorMessage = err.message
        )
        onFinished(Result.failure(err))
        return
    }
    if (_propagationState.value.isRunning) return
    val schoolRec = state.schoolRecordsByDocId[plan.schoolId] ?: activeSchoolRecord()
    val aliases = state.aliasSetForSchool(plan.schoolId)
    _propagationState.value = PropagationProgressState(
        isRunning = true,
        doneOps = 0,
        totalOps = plan.totalWriteOps,
        stepLabel = p10Fmt(hi, "{0} रिकॉर्ड तैयार हो रहे हैं…", "Preparing {0} record(s)…", plan.totalDocsToUpdate)
    )
    viewModelScope.launch {
        val result = academicRepo.executeCurrentSessionPropagationChunked(
            orgId = orgId,
            plan = plan,
            aliasSet = aliases,
            schoolRecord = schoolRec,
            marksByDocId = currentMarksByDocId(),
            feeStructuresById = state.effectivePhase14FeeStructures.associateBy { it.id },
            classAssignmentsById = state.classAssignments.associateBy { it.id },
            subjectRulesById = state.subjectRules.associateBy { it.id },
            timetableCellsById = state.timetableCells.associateBy { it.id },
            substitutionsById = state.substitutions.associateBy { it.id },
            attendanceSheetsById = state.studentAttendanceSheets.associateBy { it.id },
            examSchedulesById = state.examSchedules.associateBy { it.id },
            teacherScopesByUid = state.allTeacherScopes,
            onProgress = { done, total, label ->
                _propagationState.value = _propagationState.value.copy(
                    isRunning = true,
                    doneOps = done,
                    totalOps = total,
                    stepLabel = label
                )
            }
        )
        result.onSuccess { ops ->
            val msg = if (ops == 0) {
                p10Fmt(hi, "सभी वर्तमान सत्र रिकॉर्ड पहले से '{0}' से मेल खाते हैं।", "All current-session records already match '{0}'.", plan.newName)
            } else {
                p10Fmt(hi, "{0} रिकॉर्ड ({1} चरण) '{2}' में अपडेट हुए।", "Updated {0} record(s) ({1} ops) to '{2}'.", plan.totalDocsToUpdate, ops, plan.newName)
            }
            _propagationState.value = PropagationProgressState(
                isRunning = false,
                doneOps = plan.totalWriteOps,
                totalOps = plan.totalWriteOps,
                stepLabel = msg,
                completedSummary = msg
            )
            emitMessage(msg)
        }.onFailure { err ->
            val msg = err.message ?: p10Label(hi, "लेखन त्रुटि के कारण अद्यतन रुक गया।", "Propagation stopped due to write error.")
            _propagationState.value = _propagationState.value.copy(
                isRunning = false,
                errorMessage = msg
            )
            emitMessage(msg)
        }
        onFinished(result)
    }
}

fun SchoolViewModel.clearPropagationState() {
    _propagationState.value = PropagationProgressState()
}

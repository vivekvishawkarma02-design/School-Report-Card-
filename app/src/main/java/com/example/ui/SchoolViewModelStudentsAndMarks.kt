package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.MarkEntity
import com.example.data.MarkUndoSnapshot
import com.example.data.SchoolSettingsEntity
import com.example.data.StudentEntity
import com.example.data.TermInfoEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.StableDocId
import com.example.domain.AppModule
import com.example.domain.DefaultSubjects
import com.example.domain.ExamPublishLockEngine
import com.example.domain.LocalPendingMarkEdit
import com.example.domain.MarkComponent
import com.example.domain.MarkValidationResult
import com.example.domain.ReportCalculations
import com.example.util.BackupAndCsvManager
import com.example.util.PdfExportHelper
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// -------------------------------------------------------------------------
// STUDENTS CRUD & CSV IMPORT (Cloud Firestore)
// -------------------------------------------------------------------------
suspend fun SchoolViewModel.suggestRollNo(schoolId: Long, session: String, className: String, section: String): Int {
    val existingMax = uiState.value.allStudents
        .filter {
            it.schoolId == schoolId &&
                it.session == session &&
                it.className.equals(className, ignoreCase = true) &&
                it.section.equals(section, ignoreCase = true)
        }
        .maxOfOrNull { it.rollNo } ?: 0
    return existingMax + 1
}

fun SchoolViewModel.saveStudent(student: StudentEntity, onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
    if (!uiState.value.canEdit(AppModule.STUDENTS) && !uiState.value.canEditStudentRegister) {
        onResult(false, "You only have view access to students.")
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: activeSchoolRecord() ?: run {
        onResult(false, "Active school not found.")
        return
    }
    val existingDocId = if (student.id != 0L) studentDocIdByLongId[student.id]?.first else null
    if (existingDocId.isNullOrBlank()) {
        val limitCheck = checkCanAddNewStudentsForPlan(1)
        if (!limitCheck.allowed) {
            val blockedMsg = formatStudentLimitBlockedMessage(limitCheck, uiState.value.phase10HindiLabels)
            feedbackController.showError(blockedMsg)
            onResult(false, blockedMsg)
            return
        }
    }
    val dup = uiState.value.allStudents.any {
        it.schoolId == rec.stableId &&
            it.session == student.session &&
            it.admNo.equals(student.admNo.trim(), ignoreCase = true) &&
            it.id != student.id
    }
    if (dup) {
        onResult(false, "Admission No. '${student.admNo.trim()}' already exists in this session.")
        return
    }
    val clsDocId = rec.classes.firstOrNull {
        it.name.equals(student.className.trim(), ignoreCase = true)
    }?.id.orEmpty()

    viewModelScope.launch {
        val res = academicRepo.saveStudent(
            orgId = orgId,
            schoolDocId = rec.docId,
            existingDocId = existingDocId,
            student = student,
            classDocId = clsDocId
        )
        res.onSuccess { docId ->
            _filter.value = _filter.value.copy(
                schoolId = rec.stableId,
                session = student.session,
                className = student.className,
                section = student.section.uppercase().ifEmpty { "A" },
                selectedStudentId = StableDocId.toLong(docId)
            )
            scheduleChildSummarySyncForStudent(
                student = student,
                studentDocId = docId,
                schoolDocId = rec.docId,
                trigger = com.example.domain.ChildSummaryTrigger.STUDENT_PROFILE
            )
            emitMessage(if (existingDocId == null) "Added ${student.name}" else "Updated ${student.name}")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to save student."))
        }
    }
}

fun SchoolViewModel.deleteStudent(student: StudentEntity) {
    confirmHardDeleteStudent(student)
}

fun SchoolViewModel.importStudentsFromCsvUri(uri: Uri) {
    if (!uiState.value.canEdit(AppModule.STUDENTS) && !uiState.value.canEditStudentRegister) {
        emitMessage("You do not have permission to import students.")
        return
    }
    val state = uiState.value
    val rec = activeSchoolRecord(state.activeSchool.id) ?: return
    viewModelScope.launch {
        val summary = withContext(Dispatchers.IO) {
            val csvText = PdfExportHelper.readTextFromUri(appContext, uri)
                ?: return@withContext "Could not read CSV file."
            val startRoll = suggestRollNo(
                rec.stableId,
                state.filter.session,
                state.effectiveClassName,
                state.filter.section
            )
            val parsed = BackupAndCsvManager.parseStudentsCsv(
                csvText = csvText,
                schoolId = rec.stableId,
                schoolClasses = state.activeSchoolClasses,
                defaultSession = state.filter.session,
                defaultClass = state.effectiveClassName,
                defaultSection = state.filter.section,
                startingRollNo = startRoll
            )
            var imported = 0
            var duplicates = 0
            val existingAdms = state.allStudents
                .filter { it.schoolId == rec.stableId && it.session == state.filter.session }
                .map { it.admNo.trim().lowercase() }
                .toMutableSet()
            val pendingAdds = parsed.parsedStudents.count { it.admNo.trim().lowercase() !in existingAdms }
            val importEval = evaluateBulkImportForPlan(addRowsCount = pendingAdds, updateRowsCount = 0)
            if (!importEval.allowed) {
                val isHi = state.phase10HindiLabels
                val nextName = importEval.recommendedPlan.displayName(isHi)
                val limitMsg = if (isHi) {
                    "${importEval.rowsOverLimit} पंक्तियाँ वर्तमान प्लान सीमा (${importEval.activeCount}/${importEval.currentLimit}) से अधिक हैं। आगे बढ़ाने के लिए $nextName प्लान चुनें।"
                } else {
                    "${importEval.rowsOverLimit} row(s) exceed your current plan limit (${importEval.activeCount}/${importEval.currentLimit}). Upgrade to $nextName to import them."
                }
                feedbackController.showError(limitMsg)
                return@withContext limitMsg
            }
            for (st in parsed.parsedStudents) {
                val key = st.admNo.trim().lowercase()
                if (key in existingAdms) {
                    duplicates++
                    continue
                }
                val clsDocId = rec.classes.firstOrNull {
                    it.name.equals(st.className, ignoreCase = true)
                }?.id.orEmpty()
                val r = academicRepo.saveStudent(orgId, rec.docId, null, st, clsDocId)
                if (r.isSuccess) {
                    existingAdms.add(key)
                    imported++
                } else {
                    duplicates++
                }
            }
            if (imported > 0) {
                val transportImported = parsed.parsedStudents.any { it.usesTransport }
                if (transportImported) {
                    scheduleBusSummarySyncForSchool(
                        schoolDocId = rec.docId,
                        trigger = com.example.domain.BusSummaryTrigger.STUDENT_PROFILE_EDIT
                    )
                }
            }
            buildString {
                append("CSV Import (${rec.name}): $imported added")
                if (duplicates > 0) append(", $duplicates skipped")
                if (parsed.skippedRows > 0) append(", ${parsed.skippedRows} invalid skipped")
            }
        }
        emitMessage(summary)
    }
}

// -------------------------------------------------------------------------
// MARKS ENTRY + VALIDATION + UNDO (Cloud Firestore)
// -------------------------------------------------------------------------
fun SchoolViewModel.saveMark(
    student: StudentEntity,
    subjectName: String,
    component: MarkComponent,
    rawInput: String
): MarkValidationResult {
    if (!uiState.value.canEditMarkFor(student, subjectName, component.key)) {
        emitMessage("You do not have permission to edit ${component.shortLabel} marks for ${student.className}-${student.section} • $subjectName.")
        return MarkValidationResult.Invalid("Access restricted")
    }
    if (AcademicDepthFlags.isExamPublishLockEnabled()) {
        val state = uiState.value
        val rec = activeSchoolRecord(student.schoolId)
        val locks = if (rec != null) {
            offlinePrefs.loadExamPublishLocks(orgId, rec.docId, state.filter.session)
        } else {
            emptyList()
        }
        if (ExamPublishLockEngine.isComponentLocked(locks, component.key, student.className, student.section)) {
            emitMessage("Exam marks are published & locked for ${student.className}-${student.section}. Ask Owner/Admin to unlock with a reason.")
            return MarkValidationResult.Invalid("Exam locked")
        }
    }
    val validation = ReportCalculations.validateMarkInput(rawInput, component.maxMarks)
    if (validation is MarkValidationResult.Valid) {
        val rec = activeSchoolRecord(student.schoolId) ?: return validation
        val stuDocId = studentDocIdByLongId[student.id]?.first ?: return validation
        val prev = uiState.value.marksMapForStudent(student.id)[subjectName to component.key].orEmpty()
        val markDocId = OrgAcademicRepository.makeMarkDocId(stuDocId, subjectName, component.key)
        val exists = markDocId in existingMarkDocIds
        val nowMs = System.currentTimeMillis()

        if (prev != validation.normalized) {
            offlinePrefs.upsertPendingMarkEdit(
                uid = currentUserId,
                edit = LocalPendingMarkEdit(
                    orgId = orgId,
                    schoolDocId = rec.docId,
                    markDocId = markDocId,
                    studentDocId = stuDocId,
                    studentName = student.name,
                    className = student.className,
                    subjectName = subjectName,
                    componentKey = component.key,
                    localValue = validation.normalized,
                    clientEditedAtMs = nowMs
                )
            )
        }

        val res = academicRepo.saveMark(
            orgId = orgId,
            schoolDocId = rec.docId,
            studentDocId = stuDocId,
            studentName = student.name,
            className = student.className,
            subjectName = subjectName,
            componentKey = component.key,
            oldValue = prev,
            normalizedValue = validation.normalized,
            existingMarkExists = exists,
            clientEditedAtMs = nowMs
        )
        res.onSuccess {
            didSaveMarksInCurrentVisit = true
            if (prev != validation.normalized) {
                _lastUndo.value = MarkUndoSnapshot(
                    studentId = student.id,
                    studentName = student.name,
                    subjectName = subjectName,
                    componentKey = component.key,
                    componentLabel = component.shortLabel,
                    previousRawValue = prev
                )
            }
            val updatedMark = MarkEntity(
                studentId = student.id,
                subjectName = subjectName,
                componentKey = component.key,
                rawValue = validation.normalized
            )
            val patchedState = uiState.value.copy(
                allMarks = uiState.value.allMarks.filterNot {
                    it.studentId == student.id &&
                        it.subjectName.equals(subjectName, ignoreCase = true) &&
                        it.componentKey == component.key
                } + updatedMark
            )
            scheduleChildSummarySyncForStudent(
                student = student,
                studentDocId = stuDocId,
                schoolDocId = rec.docId,
                trigger = com.example.domain.ChildSummaryTrigger.RESULTS,
                stateOverride = patchedState
            )
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to save mark."))
        }
    }
    return validation
}

fun SchoolViewModel.undoLastMarkEdit() {
    val snapshot = _lastUndo.value ?: return
    val (_, student) = studentDocIdByLongId[snapshot.studentId] ?: return
    val rec = activeSchoolRecord(student.schoolId) ?: return
    val stuDocId = studentDocIdByLongId[snapshot.studentId]?.first ?: return
    val markDocId = OrgAcademicRepository.makeMarkDocId(stuDocId, snapshot.subjectName, snapshot.componentKey)
    val exists = markDocId in existingMarkDocIds
    val currentVal = uiState.value.marksMapForStudent(student.id)[snapshot.subjectName to snapshot.componentKey].orEmpty()
    val nowMs = System.currentTimeMillis()

    offlinePrefs.upsertPendingMarkEdit(
        uid = currentUserId,
        edit = LocalPendingMarkEdit(
            orgId = orgId,
            schoolDocId = rec.docId,
            markDocId = markDocId,
            studentDocId = stuDocId,
            studentName = snapshot.studentName,
            className = student.className,
            subjectName = snapshot.subjectName,
            componentKey = snapshot.componentKey,
            localValue = snapshot.previousRawValue,
            clientEditedAtMs = nowMs
        )
    )

    academicRepo.saveMark(
        orgId = orgId,
        schoolDocId = rec.docId,
        studentDocId = stuDocId,
        studentName = snapshot.studentName,
        className = student.className,
        subjectName = snapshot.subjectName,
        componentKey = snapshot.componentKey,
        oldValue = currentVal,
        normalizedValue = snapshot.previousRawValue,
        existingMarkExists = exists,
        clientEditedAtMs = nowMs
    ).onSuccess {
        _lastUndo.value = null
        val restoredMark = MarkEntity(
            studentId = student.id,
            subjectName = snapshot.subjectName,
            componentKey = snapshot.componentKey,
            rawValue = snapshot.previousRawValue
        )
        val patchedState = uiState.value.copy(
            allMarks = uiState.value.allMarks.filterNot {
                it.studentId == student.id &&
                    it.subjectName.equals(snapshot.subjectName, ignoreCase = true) &&
                    it.componentKey == snapshot.componentKey
            } + restoredMark
        )
        scheduleChildSummarySyncForStudent(
            student = student,
            studentDocId = stuDocId,
            schoolDocId = rec.docId,
            trigger = com.example.domain.ChildSummaryTrigger.RESULTS,
            stateOverride = patchedState
        )
        emitMessage("Undid mark edit for ${snapshot.studentName} (${snapshot.subjectName})")
    }.onFailure { err ->
        emitMessage(friendlyFirestoreErrorMessage(err, "Unable to undo mark edit."))
    }
}

// -------------------------------------------------------------------------
// STANDARDIZED MARKS CSV TEMPLATE EXPORT & IMPORT
// -------------------------------------------------------------------------
fun SchoolViewModel.exportMarksCsvTemplateToUri(destinationUri: Uri) {
    val state = uiState.value
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            val students = state.filteredStudents
            val subjects = state.subjectsForClass(state.effectiveClassName)
            val existingByStudent = students.associate { st ->
                st.id to state.marksMapForStudent(st.id)
            }
            val csv = BackupAndCsvManager.generateMarksCsvTemplate(
                session = state.filter.session,
                className = state.effectiveClassName,
                section = state.filter.section,
                students = students,
                subjects = subjects,
                existingMarksByStudent = existingByStudent
            )
            PdfExportHelper.writeTextToUri(appContext, csv, destinationUri)
        }
        emitMessage(
            if (ok) "Saved marks CSV template for ${state.activeSchool.name} Class ${state.effectiveClassName}-${state.filter.section}"
            else "Could not save marks CSV template"
        )
    }
}

fun SchoolViewModel.prepareMarksCsvImportFromUri(uri: Uri) {
    val state = uiState.value
    viewModelScope.launch {
        val preview = withContext(Dispatchers.IO) {
            val csvText = PdfExportHelper.readTextFromUri(appContext, uri)
                ?: return@withContext null
            val subjectsByGroupId = state.activeSchoolGroups.associate { grp ->
                val configured = state.subjectsForGroupId(grp.id).map { it.name }
                grp.id to configured.ifEmpty { DefaultSubjects.forTemplateKey(grp.templateKey) }
            }
            val parsed = BackupAndCsvManager.parseMarksCsv(
                csvText = csvText,
                students = state.allStudents.filter { it.schoolId == state.activeSchool.id && !com.example.domain.StudentLifecycle.isArchived(it) },
                schoolClasses = state.activeSchoolClasses,
                subjectsByGroupId = subjectsByGroupId,
                defaultSession = state.filter.session,
                defaultClass = state.effectiveClassName,
                defaultSection = state.filter.section
            )
            MarksCsvImportPreview(
                validMarks = parsed.validMarks,
                matchedStudentCount = parsed.matchedStudentIds.size,
                processedRowCount = parsed.processedRowCount,
                skippedEmptyCells = parsed.skippedEmptyCells,
                issues = parsed.issues
            )
        }
        if (preview == null) emitMessage("Could not read marks CSV file.")
        else _pendingMarksCsvImport.value = preview
    }
}

fun SchoolViewModel.cancelPendingMarksCsvImport() {
    _pendingMarksCsvImport.value = null
}

fun SchoolViewModel.confirmMarksCsvImport() {
    val preview = _pendingMarksCsvImport.value ?: return
    _pendingMarksCsvImport.value = null
    if (preview.validMarks.isEmpty()) {
        emitMessage("No valid marks to import.")
        return
    }
    val state = uiState.value
    val rec = activeSchoolRecord() ?: return
    val lockActive = AcademicDepthFlags.isExamPublishLockEnabled()
    val publishedLocks = if (lockActive) {
        offlinePrefs.loadExamPublishLocks(orgId, rec.docId, state.filter.session)
    } else {
        emptyList()
    }
    val allowedEntries = preview.validMarks.filter { mark ->
        val stu = studentDocIdByLongId[mark.studentId]?.second ?: return@filter false
        val permitted = state.canEditMarkFor(stu, mark.subjectName, mark.componentKey)
        val unlocked = !lockActive || !ExamPublishLockEngine.isComponentLocked(
            publishedLocks,
            mark.componentKey,
            stu.className,
            stu.section
        )
        permitted && unlocked
    }
    val skippedForAccess = preview.validMarks.size - allowedEntries.size
    if (allowedEntries.isEmpty()) {
        emitMessage("No imported marks are within your assigned class-section-subjects and open exams.")
        return
    }
    val infoMap = studentDocIdByLongId.mapValues {
        Triple(it.value.first, it.value.second.className, it.value.second.name)
    }
    viewModelScope.launch {
        val res = academicRepo.saveMarksBatch(
            orgId = orgId,
            schoolDocId = rec.docId,
            entries = allowedEntries,
            studentInfoByLongId = infoMap,
            existingMarksByDocId = existingMarkValuesByDocId,
            onBatchItemEnqueued = { markDocId, stuDocId, stuName, clsName, subName, compKey, newVal, editedAtMs ->
                offlinePrefs.upsertPendingMarkEdit(
                    uid = currentUserId,
                    edit = LocalPendingMarkEdit(
                        orgId = orgId,
                        schoolDocId = rec.docId,
                        markDocId = markDocId,
                        studentDocId = stuDocId,
                        studentName = stuName,
                        className = clsName,
                        subjectName = subName,
                        componentKey = compKey,
                        localValue = newVal,
                        clientEditedAtMs = editedAtMs
                    )
                )
            }
        )
        res.onSuccess { count ->
            if (count > 0) {
                didSaveMarksInCurrentVisit = true
                val importedKeys = allowedEntries.mapTo(HashSet(allowedEntries.size)) {
                    Triple(it.studentId, it.subjectName.lowercase(), it.componentKey)
                }
                val patchedMarks = uiState.value.allMarks.filterNot {
                    Triple(it.studentId, it.subjectName.lowercase(), it.componentKey) in importedKeys
                } + allowedEntries
                val patchedState = uiState.value.copy(allMarks = patchedMarks)
                val affectedStudents = allowedEntries
                    .mapNotNull { studentDocIdByLongId[it.studentId]?.second }
                    .distinctBy { it.id }
                scheduleChildSummarySyncForStudents(
                    students = affectedStudents,
                    schoolDocId = rec.docId,
                    trigger = com.example.domain.ChildSummaryTrigger.RESULTS,
                    stateOverride = patchedState
                )
            }
            val issueSuffix = if (preview.issues.isNotEmpty()) " (${preview.issues.size} warning(s) skipped)" else ""
            val accessSuffix = if (skippedForAccess > 0) " ($skippedForAccess outside your assigned scope skipped)" else ""
            emitMessage("Imported $count mark(s)$issueSuffix$accessSuffix")
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Marks CSV import failed."))
        }
    }
}

// -------------------------------------------------------------------------
// CO-SCHOLASTIC & ATTENDANCE
// -------------------------------------------------------------------------
fun SchoolViewModel.saveCoScholasticGrade(studentId: Long, termNo: Int, areaCode: String, grade: String) {
    val (stuDocId, student) = studentDocIdByLongId[studentId] ?: return
    if (!uiState.value.canEditCoScholasticFor(student)) {
        emitMessage("Only the Class Teacher of ${student.className}-${student.section} (or the Owner) can edit co-scholastic grades.")
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: return
    val docId = OrgAcademicRepository.makeCoDocId(stuDocId, termNo, areaCode)
    viewModelScope.launch {
        academicRepo.saveCoScholastic(
            orgId = orgId,
            schoolDocId = rec.docId,
            studentDocId = stuDocId,
            termNo = termNo,
            areaCode = areaCode,
            grade = grade,
            exists = docId in existingCoDocIds
        ).onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to save co-scholastic grade."))
        }
    }
}

fun SchoolViewModel.saveTermInfo(info: TermInfoEntity, onSaved: () -> Unit = {}) {
    val (stuDocId, student) = studentDocIdByLongId[info.studentId] ?: return
    if (!uiState.value.canEditCoScholasticFor(student)) {
        emitMessage("Only the Class Teacher of ${student.className}-${student.section} (or the Owner) can edit attendance, remarks, and promotion.")
        return
    }
    val err = ReportCalculations.validateAttendance(info.daysPresent, info.workingDays)
    if (err != null) {
        emitMessage(err)
        return
    }
    val rec = activeSchoolRecord(student.schoolId) ?: return
    val docId = OrgAcademicRepository.makeTermInfoDocId(stuDocId, info.termNo)
    // Phase 8: Protect manually typed attendance values when auto-fill switch is ON
    val existingEffective = uiState.value.effectiveTermAttendanceForStudent(info.studentId, info.termNo)
    val attendanceChangedOrManual = existingEffective.isManual ||
        info.daysPresent != existingEffective.daysPresent ||
        info.workingDays != existingEffective.workingDays
    val manualFlagToWrite: Boolean? = if (rec.autoFillReportAttendance) {
        attendanceChangedOrManual
    } else {
        null
    }
    viewModelScope.launch {
        academicRepo.saveTermInfo(
            orgId = orgId,
            schoolDocId = rec.docId,
            studentDocId = stuDocId,
            info = info,
            exists = docId in existingTermInfoDocIds,
            attendanceManualOverride = manualFlagToWrite
        ).onSuccess {
            emitMessage("Saved Term-${info.termNo} attendance & remarks")
            onSaved()
        }.onFailure { ex ->
            emitMessage(friendlyFirestoreErrorMessage(ex, "Unable to save attendance & remarks."))
        }
    }
}

// -------------------------------------------------------------------------
// GLOBAL ORGANISATION SETTINGS & SAMPLE DATA
// -------------------------------------------------------------------------
fun SchoolViewModel.updateSettings(updated: SchoolSettingsEntity, message: String = "Settings saved") {
    if (!uiState.value.canEdit(AppModule.SETTINGS)) {
        emitMessage("You do not have permission to edit settings.")
        return
    }
    viewModelScope.launch {
        academicRepo.updateOrgSettings(orgId, updated)
            .onSuccess { emitMessage(message) }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Unable to save settings.")) }
    }
}

fun SchoolViewModel.addSession(sessionName: String) {
    val trimmed = sessionName.trim()
    if (trimmed.isEmpty()) return
    val cur = uiState.value.settings
    val list = (cur.sessionsList() + trimmed).distinct()
    val updated = cur.copy(currentSession = trimmed, sessionsCsv = list.joinToString(","))
    _filter.value = _filter.value.copy(session = trimmed, selectedStudentId = null)
    updateSettings(updated, "Switched to session $trimmed")
}

fun SchoolViewModel.clearSampleData() {
    val rec = activeSchoolRecord() ?: return
    val sampleStudents = uiState.value.allStudents.filter { it.schoolId == rec.stableId && it.isSample }
    if (sampleStudents.isEmpty()) {
        emitMessage("No sample data remaining")
        return
    }
    viewModelScope.launch {
        var removed = 0
        sampleStudents.forEach { st ->
            val docId = studentDocIdByLongId[st.id]?.first ?: return@forEach
            if (academicRepo.deleteStudent(orgId, rec.docId, docId, st.name).isSuccess) removed++
        }
        emitMessage("Cleared $removed sample student(s)")
    }
}

fun SchoolViewModel.restoreSampleData() {
    if (!com.example.BuildConfig.DEBUG) {
        emitMessage("Sample data loader is disabled in release builds.")
        return
    }
    val state = uiState.value
    if (state.allStudents.any { !it.isSample }) {
        emitMessage("Cannot load sample data when real students exist in this school.")
        return
    }
    val rec = activeSchoolRecord(state.activeSchool.id) ?: return
    if (!state.canEdit(AppModule.STUDENTS)) {
        emitMessage("You do not have permission to add students.")
        return
    }
    val sampleList = listOf(
        Triple("Nursery", "SAMP-01", "Aarav Sharma"),
        Triple("2nd", "SAMP-02", "Ananya Verma"),
        Triple("6th", "SAMP-03", "Rohan Gupta")
    )
    val limitCheck = checkCanAddNewStudentsForPlan(sampleList.size)
    if (!limitCheck.allowed) {
        notifyStudentLimitBlocked(limitCheck)
        return
    }
    viewModelScope.launch {
        var added = 0
        sampleList.forEachIndexed { index, (cls, adm, name) ->
            val matchedCls = rec.classes.firstOrNull { it.name.equals(cls, ignoreCase = true) }
                ?: rec.classes.firstOrNull()
                ?: return@forEachIndexed
            val student = StudentEntity(
                id = 0L,
                schoolId = rec.stableId,
                classId = StableDocId.toLong("${rec.docId}_cls_${matchedCls.id}"),
                session = state.filter.session,
                admNo = adm,
                name = name,
                fatherName = "Sample Father",
                motherName = "Sample Mother",
                dob = "10-05-2017",
                mobile = "900000000${index + 1}",
                address = rec.address.ifBlank { "Sample Address" },
                className = matchedCls.name,
                section = "A",
                rollNo = index + 1,
                isSample = true
            )
            if (academicRepo.saveStudent(orgId, rec.docId, null, student, matchedCls.id).isSuccess) added++
        }
        emitMessage("Loaded $added sample student(s) into ${rec.name}")
    }
}

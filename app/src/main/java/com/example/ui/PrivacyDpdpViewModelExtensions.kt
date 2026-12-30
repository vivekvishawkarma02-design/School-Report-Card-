package com.example.ui
import com.example.domain.i18n.suiteUiStr

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.AppModule
import com.example.domain.BulkConsentUndoSnapshot
import com.example.domain.ChildSummaryTrigger
import com.example.domain.ConsentChannel
import com.example.domain.ConsentEntry
import com.example.domain.ConsentPurposeDefinition
import com.example.domain.ConsentPurposeQuickStart
import com.example.domain.ConsentRegisterEngine
import com.example.domain.ConsentStatus
import com.example.domain.DataPrincipalRequestRecord
import com.example.domain.DataRequestEngine
import com.example.domain.FeeAccessEvaluator
import com.example.domain.IncidentLogRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OrgAccessEvaluator
import com.example.domain.SchoolPrivacyProfile
import com.example.domain.SchoolRetentionSettings
import com.example.domain.StudentConsentRecord
import com.example.domain.StudentDataCopyBuilder
import com.example.domain.StudentDataCopyInput
import com.example.domain.StudentDataCopyOptions
import com.example.domain.StudentErasureExecutionResult
import com.example.domain.StudentErasureExecutor
import com.example.domain.StudentErasureOptions
import com.example.domain.StudentErasurePlan
import com.example.domain.StudentErasurePlanner
import com.example.util.PrivacyDpdpExportGenerator
import com.example.util.friendlyFirestoreErrorMessage
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// =============================================================================
// TASK M6 — PRIVACY & DPDP READINESS VIEWMODEL EXTENSIONS
// On-demand reads only (zero persistent listeners, 0 Home launch reads).
// =============================================================================

fun SchoolViewModel.loadPrivacyProfileForSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    forceRefresh: Boolean = false
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    if (!forceRefresh && _privacyProfileBySchool.value.containsKey(schoolDocId)) return
    viewModelScope.launch {
        privacyDpdpRepo.getPrivacyProfile(orgId, schoolDocId).onSuccess { profile ->
            _privacyProfileBySchool.value = _privacyProfileBySchool.value + (schoolDocId to profile)
        }
    }
}

fun SchoolViewModel.loadPrivacyHubDataForActiveSchool(forceRefresh: Boolean = false) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    viewModelScope.launch {
        _isLoadingPrivacyHub.value = true
        try {
            privacyDpdpRepo.getPrivacyProfile(orgId, schoolDocId).onSuccess { profile ->
                _privacyProfileBySchool.value = _privacyProfileBySchool.value + (schoolDocId to profile)
            }
            if (state.canEdit(AppModule.SETTINGS) || state.isOwner) {
                privacyDpdpRepo.getRetentionSettings(orgId, schoolDocId).onSuccess { ret ->
                    _retentionSettingsBySchool.value = _retentionSettingsBySchool.value + (schoolDocId to ret)
                }
                privacyDpdpRepo.fetchDataRequests(orgId, schoolDocId).onSuccess { reqs ->
                    _dataRequestsBySchool.value = _dataRequestsBySchool.value + (schoolDocId to reqs)
                }
                privacyDpdpRepo.fetchIncidentLogs(orgId, schoolDocId).onSuccess { logs ->
                    _incidentLogsBySchool.value = _incidentLogsBySchool.value + (schoolDocId to logs)
                }
            }
            if (forceRefresh || schoolDocId !in _consentRecordsLoadedSchools.value) {
                loadAllConsentRecordsForActiveSchool(forceRefresh = forceRefresh)
            }
        } finally {
            _isLoadingPrivacyHub.value = false
        }
    }
}

fun SchoolViewModel.saveSchoolPrivacyProfile(
    profile: SchoolPrivacyProfile,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = profile.schoolId.ifBlank { state.activeSchoolDocId }
    if (!state.isOwner && !state.canEdit(AppModule.SETTINGS)) {
        val msg = if (state.phase10HindiLabels) "गोपनीयता प्रोफ़ाइल बदलने की अनुमति केवल स्वामी या व्यवस्थापक को है।" else "Only Owner or Settings Admin can edit the School Privacy Profile."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        privacyDpdpRepo.savePrivacyProfile(orgId, profile.copy(schoolId = schoolDocId))
            .onSuccess { saved ->
                _privacyProfileBySchool.value = _privacyProfileBySchool.value + (schoolDocId to saved)
                emitMessage(if (state.phase10HindiLabels) "गोपनीयता प्रोफ़ाइल सहेजी गई।" else "Privacy profile saved.")
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Unable to save privacy profile.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.applyConsentPurposeQuickStart(
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val current = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
    val existingKeys = current.consentPurposes.map { it.key }.toSet()
    val toAdd = ConsentPurposeQuickStart.starterPurposes().filter { it.key !in existingKeys }
    if (toAdd.isEmpty()) {
        emitMessage(if (state.phase10HindiLabels) "सभी प्रारंभिक उद्देश्य पहले से मौजूद हैं।" else "Starter consent purposes are already present.")
        onResult(true, null)
        return
    }
    val merged = current.copy(consentPurposes = current.consentPurposes + toAdd)
    saveSchoolPrivacyProfile(merged, onResult)
}

fun SchoolViewModel.saveRetentionSettingsForActiveSchool(
    settings: SchoolRetentionSettings,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = settings.schoolId.ifBlank { state.activeSchoolDocId }
    if (!state.isOwner && !state.canEdit(AppModule.SETTINGS)) {
        val msg = "Only Owner or Settings Admin can edit retention settings."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        privacyDpdpRepo.saveRetentionSettings(orgId, settings.copy(schoolId = schoolDocId))
            .onSuccess { saved ->
                _retentionSettingsBySchool.value = _retentionSettingsBySchool.value + (schoolDocId to saved)
                emitMessage(if (state.phase10HindiLabels) "डेटा प्रतिधारण नियम सहेजे गए।" else "Retention settings saved.")
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Unable to save retention settings.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

// =============================================================================
// PART 2 — CONSENT REGISTER & WITHDRAWAL HOOKS
// =============================================================================

fun SchoolViewModel.loadStudentConsentRecord(
    studentDocId: String,
    schoolDocId: String = uiState.value.activeSchoolDocId,
    forceRefresh: Boolean = false
) {
    if (orgId.isBlank() || studentDocId.isBlank() || schoolDocId.isBlank()) return
    loadPrivacyProfileForSchool(schoolDocId)
    if (!forceRefresh && _consentRecordsByStudentId.value.containsKey(studentDocId)) return
    viewModelScope.launch {
        privacyDpdpRepo.getStudentConsentRecord(orgId, studentDocId).onSuccess { rec ->
            if (rec != null) {
                _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + (studentDocId to rec)
            }
        }
    }
}

fun SchoolViewModel.loadAllConsentRecordsForActiveSchool(forceRefresh: Boolean = false) {
    val schoolDocId = uiState.value.activeSchoolDocId
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    if (!forceRefresh && schoolDocId in _consentRecordsLoadedSchools.value) return
    viewModelScope.launch {
        privacyDpdpRepo.getPrivacyProfile(orgId, schoolDocId).onSuccess { profile ->
            _privacyProfileBySchool.value = _privacyProfileBySchool.value + (schoolDocId to profile)
        }
        val collected = LinkedHashMap<String, StudentConsentRecord>()
        var cursor: DocumentSnapshot? = null
        var pages = 0
        while (pages < 40) {
            val page = privacyDpdpRepo.fetchConsentRecordsPage(orgId, schoolDocId, cursor).getOrNull() ?: break
            page.records.forEach { collected[it.studentId] = it }
            if (!page.hasMore || page.lastSnapshot == null) break
            cursor = page.lastSnapshot
            pages++
        }
        _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + collected
        _consentRecordsLoadedSchools.value = _consentRecordsLoadedSchools.value + schoolDocId
    }
}

fun SchoolViewModel.updateStudentConsentEntry(
    student: StudentEntity,
    studentDocId: String,
    entry: ConsentEntry,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val allowed = state.isOwner || state.canEdit(AppModule.SETTINGS) ||
        FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)
    if (!allowed) {
        val msg = "You do not have permission to update consent records."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val validation = ConsentRegisterEngine.validateConsentEntry(entry)
    if (!validation.isValid) {
        val msg = if (state.phase10HindiLabels) validation.errorHi else validation.errorEn
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existing = _consentRecordsByStudentId.value[studentDocId]
    val profile = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
    viewModelScope.launch {
        privacyDpdpRepo.saveConsentEntry(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentId = studentDocId,
            existingRecord = existing,
            entry = entry
        ).onSuccess { saved ->
            _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + (studentDocId to saved)
            if (entry.status == ConsentStatus.WITHDRAWN) {
                applyConsentWithdrawalEffects(
                    student = student,
                    studentDocId = studentDocId,
                    schoolDocId = schoolDocId,
                    purposes = profile.consentPurposes,
                    withdrawnPurposeKey = entry.purposeKey
                )
            }
            emitMessage(if (state.phase10HindiLabels) "सहमति स्थिति सहेजी गई।" else "Consent status saved.")
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Unable to save consent entry.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

private suspend fun SchoolViewModel.applyConsentWithdrawalEffects(
    student: StudentEntity,
    studentDocId: String,
    schoolDocId: String,
    purposes: List<ConsentPurposeDefinition>,
    withdrawnPurposeKey: String
) {
    val effect = ConsentRegisterEngine.planWithdrawalEffect(purposes, withdrawnPurposeKey)
    if (effect.revokeParentAppAccess) {
        // Revoke all active link codes and unlink all guardians on childSummaries/{childKey}
        parentLinkRepo.revokeAllCodesForChild(orgId, studentDocId)
        val linkState = parentLinkRepo.fetchChildLinkState(orgId, studentDocId, canListCodes = false).getOrNull()
        linkState?.guardianUids?.forEach { uid ->
            parentLinkRepo.removeGuardian(orgId, studentDocId, uid)
        }
        val prev = _childLinkStates.value[studentDocId]
        if (prev != null) {
            _childLinkStates.value = _childLinkStates.value + (studentDocId to prev.copy(guardianUids = emptyList(), activeCodes = emptyList()))
        }
        orgRepo.logAuditNonBlocking(
            orgId = orgId,
            action = "CONSENT_WITHDRAWAL_PARENT_REVOKED",
            targetType = "consentRecord",
            targetId = studentDocId,
            summary = "Parent app link codes revoked & guardians removed after consent withdrawal",
            schoolId = schoolDocId
        )
    }
    if (effect.hideStudentPhoto) {
        // Republish childSummary with suppressPhoto=true so photoUrl is deleted from Firestore
        scheduleChildSummarySyncForStudent(
            student = student,
            studentDocId = studentDocId,
            schoolDocId = schoolDocId,
            trigger = ChildSummaryTrigger.STUDENT_PROFILE,
            forceWrite = true
        )
    }
}

fun SchoolViewModel.saveInitialAdmissionConsents(
    studentDocId: String,
    schoolDocId: String,
    givenPurposeKeys: Set<String>,
    guardianName: String,
    guardianRelation: String,
    channel: ConsentChannel = ConsentChannel.PAPER_FORM
) {
    if (studentDocId.isBlank() || schoolDocId.isBlank() || givenPurposeKeys.isEmpty()) return
    val profile = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
    val today = LeaveSubDateUtils.todayIso()
    val entries = givenPurposeKeys.associateWith { key ->
        ConsentEntry(
            purposeKey = key,
            status = ConsentStatus.GIVEN,
            givenByName = guardianName.ifBlank { "Parent / Guardian" },
            givenByRelation = guardianRelation.ifBlank { "Guardian" },
            consentDateIso = today,
            channel = channel,
            noticeVersionAccepted = profile.noticeVersion
        )
    }
    val existing = _consentRecordsByStudentId.value[studentDocId]
    val rec = StudentConsentRecord(
        studentId = studentDocId,
        schoolId = schoolDocId,
        entries = (existing?.entries.orEmpty()) + entries
    )
    viewModelScope.launch {
        privacyDpdpRepo.saveStudentConsentRecordFull(orgId, rec, existsInCloud = existing != null).onSuccess { saved ->
            _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + (studentDocId to saved)
        }
    }
}

fun SchoolViewModel.bulkMarkConsentGivenForStudents(
    students: List<StudentEntity>,
    purpose: ConsentPurposeDefinition,
    channel: ConsentChannel = ConsentChannel.PAPER_FORM,
    consentDateIso: String = LeaveSubDateUtils.todayIso(),
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!state.isOwner && !state.canEdit(AppModule.SETTINGS) && !FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)) {
        val msg = "You do not have permission for bulk consent updates."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (students.isEmpty()) {
        onResult(false, "No students selected.")
        return
    }
    val profile = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
    val prevSnapshotMap = LinkedHashMap<String, StudentConsentRecord?>()
    val updates = LinkedHashMap<String, Pair<StudentConsentRecord?, ConsentEntry>>()
    students.forEach { st ->
        val sid = state.studentDocIdFor(st.id)
        if (sid.isBlank()) return@forEach
        val prev = _consentRecordsByStudentId.value[sid]
        prevSnapshotMap[sid] = prev
        val guardianName = st.fatherName.ifBlank { st.motherName }.ifBlank { "Parent / Guardian" }
        val relation = when {
            st.fatherName.isNotBlank() -> "Father"
            st.motherName.isNotBlank() -> "Mother"
            else -> "Guardian"
        }
        updates[sid] = prev to ConsentEntry(
            purposeKey = purpose.key,
            status = ConsentStatus.GIVEN,
            givenByName = guardianName,
            givenByRelation = relation,
            consentDateIso = consentDateIso,
            channel = channel,
            noticeVersionAccepted = profile.noticeVersion
        )
    }
    viewModelScope.launch {
        val res = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) "${updates.size} छात्रों की सहमति सहेजी जा रही है…" else "Marking consent for ${updates.size} students…"
        ) {
            privacyDpdpRepo.bulkSaveConsentEntries(orgId, schoolDocId, updates)
        }
        res.onSuccess { savedMap ->
            _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + savedMap
            _lastBulkConsentUndo.value = BulkConsentUndoSnapshot(
                purposeKey = purpose.key,
                purposeLabel = purpose.displayName(state.phase10HindiLabels),
                previousRecordsByStudentId = prevSnapshotMap,
                affectedStudentIds = savedMap.keys.toList()
            )
            emitMessage(if (state.phase10HindiLabels) "${savedMap.size} छात्रों की सहमति दर्ज की गई।" else "Marked consent received for ${savedMap.size} student(s).")
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Unable to bulk-update consents.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.undoLastBulkConsentUpdate(onResult: (Boolean) -> Unit = {}) {
    val snapshot = _lastBulkConsentUndo.value ?: return
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    viewModelScope.launch {
        val res = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) "पिछला बल्क अपडेट वापस किया जा रहा है…" else "Undoing bulk consent update…"
        ) {
            privacyDpdpRepo.restoreConsentRecordsBatch(orgId, schoolDocId, snapshot.previousRecordsByStudentId)
        }
        res.onSuccess { restored ->
            _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + restored
            _lastBulkConsentUndo.value = null
            emitMessage(if (state.phase10HindiLabels) "बल्क सहमति अपडेट वापस लिया गया।" else "Bulk consent update undone.")
            onResult(true)
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to undo bulk consent update."))
            onResult(false)
        }
    }
}

// =============================================================================
// PART 3 — DATA-PRINCIPAL REQUESTS & PER-STUDENT DATA COPY EXPORT
// =============================================================================

fun SchoolViewModel.saveDataPrincipalRequest(
    record: DataPrincipalRequestRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = record.schoolId.ifBlank { state.activeSchoolDocId }
    if (!state.isOwner && !state.canEdit(AppModule.SETTINGS)) {
        val msg = "Only Owner or Settings Admin can manage data-principal requests."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existingList = _dataRequestsBySchool.value[schoolDocId].orEmpty()
    val exists = record.id.isNotBlank() && existingList.any { it.id == record.id }
    val profile = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
    val computedDue = record.dueDateIso.ifBlank {
        DataRequestEngine.computeDueDateIso(record.receivedDateIso, profile.responseTimePromiseDays)
    }
    val prepared = record.copy(
        schoolId = schoolDocId,
        dueDateIso = computedDue,
        closedDateIso = if (record.status.isClosed) record.closedDateIso.ifBlank { LeaveSubDateUtils.todayIso() } else ""
    )
    viewModelScope.launch {
        privacyDpdpRepo.saveDataRequest(orgId, prepared, existsInCloud = exists)
            .onSuccess { saved ->
                val merged = (existingList.filterNot { it.id == saved.id } + saved)
                    .sortedWith(compareByDescending<DataPrincipalRequestRecord> { it.receivedDateIso }.thenByDescending { it.updatedAtMs })
                _dataRequestsBySchool.value = _dataRequestsBySchool.value + (schoolDocId to merged)
                emitMessage(if (state.phase10HindiLabels) "डेटा अनुरोध सहेजा गया।" else "Data-principal request saved.")
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Unable to save data request.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.exportStudentDataCopy(
    student: StudentEntity,
    includePhoto: Boolean = false,
    onReady: (pdfFile: File?, jsonFile: File?) -> Unit
): Job {
    val state = uiState.value
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id)
    val isHi = state.phase10HindiLabels
    lateinit var jobRef: Job
    jobRef = viewModelScope.launch {
        feedbackController.showLoading(
            message = suiteUiStr(isHi, "छात्र डेटा-प्रति तैयार हो रही है…", "Preparing Student Data Copy…"),
            progress = 0f,
            progressLabel = "0 / 8",
            onCancel = { jobRef.cancel() }
        )
        try {
            // Ensure single-student extended records are loaded on demand
            if (studentDocId.isNotBlank() && orgId.isNotBlank()) {
                if (studentDocId !in _studentInfoByDocId.value) {
                    studentInfoRepo.getStudentInfo(orgId, studentDocId).onSuccess { rec ->
                        if (rec != null) _studentInfoByDocId.value = _studentInfoByDocId.value + (studentDocId to rec)
                    }
                }
                if (studentDocId !in _studentDocumentsByDocId.value) {
                    studentDocRepo.getStudentDocuments(orgId, studentDocId).onSuccess { rec ->
                        if (rec != null) _studentDocumentsByDocId.value = _studentDocumentsByDocId.value + (studentDocId to rec)
                    }
                }
                if (studentDocId !in _consentRecordsByStudentId.value) {
                    privacyDpdpRepo.getStudentConsentRecord(orgId, studentDocId).onSuccess { rec ->
                        if (rec != null) _consentRecordsByStudentId.value = _consentRecordsByStudentId.value + (studentDocId to rec)
                    }
                }
            }
            val latestState = uiState.value
            val siblingNamesOnly = if (student.siblingGroupId.isNotBlank()) {
                latestState.allStudents
                    .filter { it.id != student.id && it.schoolId == student.schoolId && it.siblingGroupId.equals(student.siblingGroupId, ignoreCase = true) }
                    .map { it.name }
            } else emptyList()

            val studentLibraryLoans = if (studentDocId.isNotBlank() && orgId.isNotBlank()) {
                val cached = _libraryLoansBySchool.value[schoolDocId].orEmpty()
                    .filter { it.borrowerId == studentDocId }
                if (schoolDocId in _libraryLoadedSchools.value) cached
                else libraryRepo.fetchLoansForBorrower(orgId, studentDocId).getOrNull() ?: cached
            } else emptyList()

            val feeAcc = runCatching { latestState.computeStudentFeeAccount(student) }.getOrNull()
            val profile = _privacyProfileBySchool.value[schoolDocId] ?: SchoolPrivacyProfile(schoolId = schoolDocId)
            val input = StudentDataCopyInput(
                school = latestState.schoolById(student.schoolId) ?: latestState.activeSchool,
                schoolDocId = schoolDocId,
                student = student,
                studentDocId = studentDocId,
                generatedDateIso = LeaveSubDateUtils.todayIso(),
                siblingNamesOnly = siblingNamesOnly,
                promotionHistory = latestState.promotionRecords,
                attendanceSheets = latestState.studentAttendanceSheets,
                marks = latestState.allMarks,
                feeAccountSummary = feeAcc,
                feeReceipts = latestState.feeReceipts,
                documentTypes = latestState.documentTypesBySchool[schoolDocId].orEmpty(),
                documentsRecord = _studentDocumentsByDocId.value[studentDocId],
                consentPurposes = profile.consentPurposes,
                consentRecord = _consentRecordsByStudentId.value[studentDocId],
                studentInfo = _studentInfoByDocId.value[studentDocId],
                privacyProfile = profile,
                libraryLoans = studentLibraryLoans,
                options = StudentDataCopyOptions(includePhoto = includePhoto)
            )
            val doc = withContext(Dispatchers.Default) {
                StudentDataCopyBuilder.build(input) { step, total ->
                    feedbackController.updateLoadingProgress(
                        progress = step.toFloat() / total.toFloat(),
                        progressLabel = "$step / $total"
                    )
                }
            }
            val (pdfFile, jsonFile) = withContext(Dispatchers.IO) {
                PrivacyDpdpExportGenerator.generateStudentDataCopyFiles(appContext, doc)
            }
            if (orgId.isNotBlank()) {
                orgRepo.logAuditNonBlocking(
                    orgId = orgId,
                    action = "STUDENT_DATA_COPY_EXPORTED",
                    targetType = "dataRequest",
                    targetId = studentDocId.ifBlank { schoolDocId },
                    summary = "Exported student data copy (PDF+JSON, includePhoto=${doc.includedPhoto})",
                    schoolId = schoolDocId
                )
            }
            feedbackController.hideLoading(immediate = true)
            onReady(pdfFile, jsonFile)
        } catch (_: CancellationException) {
            feedbackController.hideLoading(immediate = true)
            emitMessage(suiteUiStr(isHi, "डेटा-प्रति निर्माण रद्द किया गया।", "Data copy export cancelled."))
            onReady(null, null)
        } catch (t: Throwable) {
            feedbackController.hideLoading(immediate = true)
            emitMessage(friendlyFirestoreErrorMessage(t, "Unable to generate student data copy."))
            onReady(null, null)
        }
    }
    return jobRef
}

// =============================================================================
// PART 4 — OWNER-ONLY ERASURE PREVIEW & EXECUTION
// =============================================================================

fun SchoolViewModel.prepareStudentErasurePlan(
    student: StudentEntity,
    options: StudentErasureOptions,
    onReady: (StudentErasurePlan?, String?) -> Unit
) {
    val state = uiState.value
    if (!OrgAccessEvaluator.isOwner(state.accessProfile)) {
        val msg = "Only the Organisation Owner can preview or run student erasure."
        emitMessage(msg)
        onReady(null, msg)
        return
    }
    val schoolDocId = activeSchoolRecord(student.schoolId)?.docId ?: state.activeSchoolDocId
    val studentDocId = state.studentDocIdFor(student.id)
    viewModelScope.launch {
        val res = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) "छात्र रिकॉर्ड की जाँच हो रही है…" else "Inspecting student records for erasure preview…"
        ) {
            privacyDpdpRepo.inspectStudentErasureInventory(
                orgId = orgId,
                schoolDocId = schoolDocId,
                studentDocId = studentDocId,
                hasPhotoInMemory = student.photoBase64.isNotBlank()
            )
        }
        res.onSuccess { inv ->
            val plan = StudentErasurePlanner.buildPlan(
                orgId = orgId,
                inventory = inv,
                admNo = student.admNo,
                options = options
            )
            onReady(plan, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Unable to inspect student records.")
            emitMessage(msg)
            onReady(null, msg)
        }
    }
}

fun SchoolViewModel.executeStudentErasurePlan(
    plan: StudentErasurePlan,
    resumeFromStepIndex: Int = 0,
    onFinished: (StudentErasureExecutionResult?, String?) -> Unit
): Job {
    val state = uiState.value
    val isHi = state.phase10HindiLabels
    if (!OrgAccessEvaluator.isOwner(state.accessProfile)) {
        val msg = "Only the Organisation Owner can execute student erasure."
        emitMessage(msg)
        onFinished(null, msg)
        return viewModelScope.launch {}
    }
    var cancelRequested = false
    lateinit var jobRef: Job
    jobRef = viewModelScope.launch {
        feedbackController.showLoading(
            message = if (plan.options.dryRun) {
                suiteUiStr(isHi, "ड्राई-रन पूर्वावलोकन चल रहा है…", "Running dry-run preview…")
            } else {
                suiteUiStr(isHi, "छात्र डेटा अनामीकरण/विलोपन चल रहा है…", "Executing student erasure…")
            },
            progress = 0f,
            progressLabel = "0 / ${plan.actions.size}",
            onCancel = { cancelRequested = true }
        )
        try {
            val store = privacyDpdpRepo.createErasureStore()
            val result = StudentErasureExecutor.execute(
                plan = plan,
                store = store,
                resumeFromStepIndex = resumeFromStepIndex,
                isCancelled = { cancelRequested },
                onProgress = { done, total, _ ->
                    val frac = if (total > 0) done.toFloat() / total.toFloat() else 1f
                    feedbackController.updateLoadingProgress(frac, "$done / $total")
                }
            )
            feedbackController.hideLoading(immediate = true)
            if (result.completed && !result.dryRun) {
                // Evict local caches for this student and immediately revoke busViewers access
                val erasedStudent = uiState.value.allStudents.firstOrNull {
                    uiState.value.studentDocIdFor(it.id) == plan.studentDocId
                }
                busViewerPublisher.clearChildGuardianCache(plan.studentDocId)
                if (erasedStudent != null && erasedStudent.usesTransport) {
                    val patched = uiState.value.copy(
                        allStudents = uiState.value.allStudents.filterNot { it.id == erasedStudent.id }
                    )
                    val targetSchoolId = plan.schoolDocId.ifBlank { uiState.value.activeSchoolDocId }
                    publishBusSummaryImmediateForStudentChange(
                        schoolDocId = targetSchoolId,
                        affectedStudents = listOf(erasedStudent),
                        trigger = com.example.domain.BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE,
                        stateOverride = patched
                    )
                    publishBusViewersImmediateForStudentChange(
                        schoolDocId = targetSchoolId,
                        affectedStudents = listOf(erasedStudent),
                        trigger = com.example.domain.BusViewerTrigger.STUDENT_ERASED,
                        stateOverride = patched
                    )
                }
                _studentInfoByDocId.value = _studentInfoByDocId.value - plan.studentDocId
                _studentDocumentsByDocId.value = _studentDocumentsByDocId.value - plan.studentDocId
                _childLinkStates.value = _childLinkStates.value - plan.studentDocId
                emitMessage(suiteUiStr(isHi, "छात्र डेटा अनामीकरण पूर्ण हुआ।", "Student erasure completed (audit counts logged)."))
            } else if (result.cancelled) {
                emitMessage(
                    com.example.domain.i18n.suiteUiFmt(
                        isHi,
                        "प्रक्रिया रोकी गई — आप चरण {0} से बाद में जारी रख सकते हैं।",
                        "Erasure paused — you can resume from step {0}.",
                        result.nextResumeStepIndex + 1
                    )
                )
            }
            onFinished(result, null)
        } catch (t: Throwable) {
            feedbackController.hideLoading(immediate = true)
            val msg = friendlyFirestoreErrorMessage(t, "Erasure execution stopped with an error.")
            emitMessage(msg)
            onFinished(null, msg)
        }
    }
    return jobRef
}

// =============================================================================
// PART 5 — INCIDENT / BREACH LOG & EXPORTS
// =============================================================================

fun SchoolViewModel.saveIncidentLogRecord(
    record: IncidentLogRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = record.schoolId.ifBlank { state.activeSchoolDocId }
    if (!state.isOwner && !state.canEdit(AppModule.SETTINGS)) {
        val msg = "Only Owner or Settings Admin can edit the incident log."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existingList = _incidentLogsBySchool.value[schoolDocId].orEmpty()
    val exists = record.id.isNotBlank() && existingList.any { it.id == record.id }
    viewModelScope.launch {
        privacyDpdpRepo.saveIncidentLog(orgId, record.copy(schoolId = schoolDocId), existsInCloud = exists)
            .onSuccess { saved ->
                val merged = (existingList.filterNot { it.id == saved.id } + saved)
                    .sortedWith(compareByDescending<IncidentLogRecord> { it.discoveredDateIso }.thenByDescending { it.updatedAtMs })
                _incidentLogsBySchool.value = _incidentLogsBySchool.value + (schoolDocId to merged)
                emitMessage(if (state.phase10HindiLabels) "घटना लॉग सहेजा गया।" else "Incident log saved.")
                onResult(true, null)
            }
            .onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Unable to save incident log.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.exportPrivacyNoticeFiles(
    isHtml: Boolean,
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val profile = state.privacyProfileForSchool(schoolDocId)
    val retention = state.retentionSettingsForSchool(schoolDocId)
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                if (isHtml) {
                    PrivacyDpdpExportGenerator.generatePrivacyNoticeHtmlFile(
                        appContext, state.activeSchool, profile, retention, state.phase10HindiLabels
                    )
                } else {
                    PrivacyDpdpExportGenerator.generatePrivacyNoticePdf(
                        appContext, state.activeSchool, profile, retention, state.phase10HindiLabels
                    )
                }
            }.getOrNull()
        }
        if (file == null) emitMessage("Unable to generate Privacy Notice.")
        onReady(file)
    }
}

fun SchoolViewModel.exportConsentFormsPdf(
    students: List<StudentEntity>,
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val profile = state.privacyProfileForSchool(schoolDocId)
    viewModelScope.launch {
        val file = feedbackController.withLoading(
            message = if (state.phase10HindiLabels) "सहमति फ़ॉर्म PDF बन रही है…" else "Generating Consent Form PDF…"
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    PrivacyDpdpExportGenerator.generateConsentFormsPdf(
                        context = appContext,
                        school = state.activeSchool,
                        profile = profile,
                        students = students,
                        purposes = profile.activePurposes(),
                        generatedDateIso = LeaveSubDateUtils.todayIso(),
                        isHindi = state.phase10HindiLabels
                    )
                }.getOrNull()
            }
        }
        if (file == null) emitMessage("Unable to generate Consent Form PDF.")
        onReady(file)
    }
}

fun SchoolViewModel.exportPendingConsentReport(
    classFilter: String = "",
    asCsv: Boolean = false,
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val profile = state.privacyProfileForSchool(schoolDocId)
    val activeSchoolStudents = state.allStudents.filter {
        it.schoolId == state.activeSchool.id && it.session == state.filter.session && com.example.domain.StudentLifecycle.isActive(it)
    }
    val rows = ConsentRegisterEngine.buildClassPendingReport(
        students = activeSchoolStudents,
        studentDocIdByLongId = state.studentDocIdByLongId,
        purposes = profile.activePurposes(),
        recordsByStudentId = state.consentRecordsByStudentId,
        classFilter = classFilter
    )
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                if (asCsv) {
                    val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                    val f = File(dir, "pending_consent_${today.replace("-", "")}.csv")
                    f.writeText(ConsentRegisterEngine.buildClassPendingCsv(rows), Charsets.UTF_8)
                    f
                } else {
                    PrivacyDpdpExportGenerator.generatePendingConsentReportPdf(
                        context = appContext,
                        school = state.activeSchool,
                        classFilterLabel = classFilter.ifBlank { "All Classes" },
                        rows = rows,
                        generatedDateIso = today
                    )
                }
            }.getOrNull()
        }
        if (file == null) emitMessage("Unable to generate pending consent report.")
        onReady(file)
    }
}

fun SchoolViewModel.exportIncidentLogPdf(onReady: (File?) -> Unit) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    val profile = state.privacyProfileForSchool(schoolDocId)
    val logs = state.incidentLogsForSchool(schoolDocId)
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                PrivacyDpdpExportGenerator.generateIncidentLogPdf(
                    context = appContext,
                    school = state.activeSchool,
                    profile = profile,
                    incidents = logs,
                    generatedDateIso = LeaveSubDateUtils.todayIso()
                )
            }.getOrNull()
        }
        if (file == null) emitMessage("Unable to export incident log PDF.")
        onReady(file)
    }
}

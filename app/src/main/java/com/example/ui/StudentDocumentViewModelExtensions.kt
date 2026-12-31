package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.domain.DocumentTypeConfig
import com.example.domain.FeeAccessEvaluator
import com.example.domain.LeaveSubDateUtils
import com.example.domain.StudentDocumentEngine
import com.example.domain.StudentDocumentEntry
import com.example.domain.StudentDocumentStatus
import com.example.domain.StudentDocumentsRecord
import com.example.util.StockAndDocumentPdfGenerator
import com.example.util.friendlyFirestoreErrorMessage
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ============================================================================
// STUDENT DOCUMENT TRACKER (M10) VIEWMODEL ACTIONS
// Zero persistent listeners — on-demand reads only. Never touches childSummaries.
// ============================================================================

fun SchoolViewModel.loadDocumentTypesForSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    forceRefresh: Boolean = false
) {
    if (schoolDocId.isBlank() || orgId.isBlank()) return
    if (!forceRefresh && _documentTypesBySchool.value.containsKey(schoolDocId)) return
    viewModelScope.launch {
        studentDocRepo.fetchDocumentTypes(orgId, schoolDocId).onSuccess { types ->
            _documentTypesBySchool.value = _documentTypesBySchool.value + (schoolDocId to types)
        }
    }
}

fun SchoolViewModel.loadStudentDocumentsForStudent(
    studentDocId: String,
    schoolDocId: String = uiState.value.activeSchoolDocId,
    forceRefresh: Boolean = false
) {
    if (studentDocId.isBlank() || schoolDocId.isBlank() || orgId.isBlank()) return
    loadDocumentTypesForSchool(schoolDocId)
    if (!forceRefresh && _studentDocumentsByDocId.value.containsKey(studentDocId)) return
    viewModelScope.launch {
        studentDocRepo.getStudentDocuments(orgId, studentDocId).onSuccess { rec ->
            if (rec != null) {
                _studentDocumentsByDocId.value = _studentDocumentsByDocId.value + (studentDocId to rec)
            }
        }
    }
}

fun SchoolViewModel.loadAllStudentDocumentsForActiveSchool(
    forceRefresh: Boolean = false
) {
    val schoolDocId = uiState.value.activeSchoolDocId
    if (schoolDocId.isBlank() || orgId.isBlank()) return
    if (!forceRefresh && schoolDocId in _studentDocumentsLoadedSchools.value) return
    if (_isLoadingStudentDocuments.value) return

    viewModelScope.launch {
        _isLoadingStudentDocuments.value = true
        try {
            studentDocRepo.fetchDocumentTypes(orgId, schoolDocId).onSuccess { types ->
                _documentTypesBySchool.value = _documentTypesBySchool.value + (schoolDocId to types)
            }
            val collected = LinkedHashMap<String, StudentDocumentsRecord>()
            var cursor: DocumentSnapshot? = null
            var pages = 0
            while (pages < 40) { // safety cap = 2,000 students per school
                val pageRes = studentDocRepo.fetchStudentDocumentsPage(orgId, schoolDocId, cursor)
                val page = pageRes.getOrNull() ?: break
                page.records.forEach { collected[it.studentId] = it }
                if (!page.hasMore || page.lastSnapshot == null) break
                cursor = page.lastSnapshot
                pages++
            }
            _studentDocumentsByDocId.value = _studentDocumentsByDocId.value + collected
            _studentDocumentsLoadedSchools.value = _studentDocumentsLoadedSchools.value + schoolDocId
        } finally {
            _isLoadingStudentDocuments.value = false
        }
    }
}

fun SchoolViewModel.saveDocumentType(
    config: DocumentTypeConfig,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = config.schoolId.ifBlank { state.activeSchoolDocId }
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "दस्तावेज़ प्रकार संपादित करने की अनुमति नहीं है।", "You do not have permission to edit document types.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    if (config.name.trim().isEmpty()) {
        onResult(false, p10Label(hi, "कृपया दस्तावेज़ का नाम दर्ज करें।", "Please enter a document name."))
        return
    }
    val existingList = _documentTypesBySchool.value[schoolDocId].orEmpty()
    val exists = config.id.isNotBlank() && existingList.any { it.id == config.id }
    viewModelScope.launch {
        val res = studentDocRepo.saveDocumentType(orgId, config.copy(schoolId = schoolDocId), exists)
        res.onSuccess { saved ->
            val updated = (existingList.filterNot { it.id == saved.id } + saved)
                .sortedWith(compareBy<DocumentTypeConfig> { it.sortOrder }.thenBy { it.name.lowercase() })
            _documentTypesBySchool.value = _documentTypesBySchool.value + (schoolDocId to updated)
            emitMessage(if (exists) p10Label(hi, "दस्तावेज़ प्रकार अपडेट हो गया।", "Document type updated.") else p10Label(hi, "दस्तावेज़ प्रकार जोड़ा गया।", "Document type added."))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "दस्तावेज़ प्रकार सेव नहीं हो सका।", "Unable to save document type."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.applyDocumentQuickStartTypes(
    selectedKeys: Set<String>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "दस्तावेज़ प्रकार संपादित करने की अनुमति नहीं है।", "You do not have permission to edit document types.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existing = _documentTypesBySchool.value[schoolDocId].orEmpty()
    val existingNames = existing.map { it.name.trim().lowercase() }.toSet()
    val startOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val toAdd = StudentDocumentEngine.quickStartOptions
        .filter { it.key in selectedKeys && it.nameEn.lowercase() !in existingNames }
        .mapIndexed { idx, opt ->
            DocumentTypeConfig(
                schoolId = schoolDocId,
                name = opt.nameEn,
                required = opt.defaultRequired,
                hasExpiry = opt.defaultHasExpiry,
                sortOrder = startOrder + idx,
                active = true
            )
        }
    if (toAdd.isEmpty()) {
        emitMessage(p10Label(hi, "चुने गए दस्तावेज़ प्रकार पहले से मौजूद हैं।", "Selected document types already exist."))
        onResult(true, null)
        return
    }
    viewModelScope.launch {
        val res = studentDocRepo.createDocumentTypesBatch(orgId, schoolDocId, toAdd)
        res.onSuccess { added ->
            val merged = (existing + added)
                .sortedWith(compareBy<DocumentTypeConfig> { it.sortOrder }.thenBy { it.name.lowercase() })
            _documentTypesBySchool.value = _documentTypesBySchool.value + (schoolDocId to merged)
            emitMessage(p10Fmt(hi, "{0} दस्तावेज़ प्रकार जोड़े गए।", "Added {0} document types.", added.size))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "दस्तावेज़ प्रकार जोड़े नहीं जा सके।", "Unable to add document types."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.updateStudentDocumentEntry(
    studentDocId: String,
    docTypeId: String,
    entry: StudentDocumentEntry,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "छात्र दस्तावेज़ अपडेट करने की अनुमति नहीं है।", "You do not have permission to update student documents.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val noteValidation = StudentDocumentEngine.validateNoteShort(entry.noteShort)
    if (!noteValidation.isValid) {
        val msg = p10Label(hi, noteValidation.errorHi, noteValidation.errorEn)
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existing = _studentDocumentsByDocId.value[studentDocId]
    viewModelScope.launch {
        val res = studentDocRepo.saveStudentDocumentEntry(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentId = studentDocId,
            existingRecord = existing,
            docTypeId = docTypeId,
            entry = entry.copy(noteShort = noteValidation.sanitizedNote)
        )
        res.onSuccess { updated ->
            _studentDocumentsByDocId.value = _studentDocumentsByDocId.value + (studentDocId to updated)
            emitMessage(p10Label(hi, "दस्तावेज़ स्थिति सेव हो गई।", "Document status saved."))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "दस्तावेज़ स्थिति सेव नहीं हो सकी।", "Unable to save document status."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.bulkMarkStudentDocuments(
    studentDocIds: List<String>,
    docTypeId: String,
    status: StudentDocumentStatus,
    receivedDateIso: String = LeaveSubDateUtils.todayIso(),
    originalHeld: Boolean = false,
    noteShort: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!FeeAccessEvaluator.canEditStudentRegister(state.accessProfile, schoolDocId)) {
        val msg = p10Label(hi, "बल्क छात्र दस्तावेज़ अपडेट करने की अनुमति नहीं है।", "You do not have permission to bulk-update student documents.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val noteValidation = StudentDocumentEngine.validateNoteShort(noteShort)
    if (!noteValidation.isValid) {
        val msg = p10Label(hi, noteValidation.errorHi, noteValidation.errorEn)
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        val res = feedbackController.withLoading(
            message = p10Fmt(hi, "{0} छात्रों के दस्तावेज़ अपडेट हो रहे हैं…", "Updating {0} students…", studentDocIds.size)
        ) {
            studentDocRepo.bulkUpdateStudentDocuments(
                orgId = orgId,
                schoolDocId = schoolDocId,
                studentIds = studentDocIds,
                existingRecordsByStudentId = _studentDocumentsByDocId.value,
                docTypeId = docTypeId,
                status = status,
                receivedDateIso = receivedDateIso,
                originalHeld = originalHeld,
                noteShort = noteValidation.sanitizedNote
            )
        }
        res.onSuccess { updatedMap ->
            _studentDocumentsByDocId.value = _studentDocumentsByDocId.value + updatedMap
            emitMessage(p10Fmt(hi, "{0} छात्रों की दस्तावेज़ स्थिति अपडेट हुई।", "Updated document status for {0} students.", updatedMap.size))
            onResult(true, null)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, p10Label(hi, "बल्क दस्तावेज़ अपडेट नहीं हो सके।", "Unable to bulk-update documents."))
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.generatePendingDocumentsPdf(
    classFilter: String = "",
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val rows = state.pendingDocumentRowsForActiveSchool(classFilter = classFilter, pendingOnly = true)
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = feedbackController.withLoading(
            message = p10Label(hi, "लंबित दस्तावेज़ PDF बन रही है…", "Generating Pending Documents PDF…")
        ) {
            withContext(Dispatchers.IO) {
                runCatching {
                    StockAndDocumentPdfGenerator.generateStudentDocumentsPendingPdf(
                        context = appContext,
                        school = state.activeSchool,
                        session = state.filter.session,
                        generatedDateIso = today,
                        classFilterLabel = classFilter.ifBlank { "All Classes" },
                        rows = rows
                    )
                }.getOrNull()
            }
        }
        if (file == null) emitMessage(p10Label(hi, "लंबित दस्तावेज़ PDF नहीं बन सकी।", "Unable to generate pending documents PDF."))
        onReady(file)
    }
}

fun SchoolViewModel.exportPendingDocumentsCsv(
    classFilter: String = "",
    onReady: (File?) -> Unit
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val rows = state.pendingDocumentRowsForActiveSchool(classFilter = classFilter, pendingOnly = true)
    val today = LeaveSubDateUtils.todayIso()
    viewModelScope.launch {
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val csv = StudentDocumentEngine.buildPendingDocumentsCsv(rows)
                val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                val f = File(dir, "pending_documents_${today.replace("-", "")}.csv")
                f.writeText(csv)
                f
            }.getOrNull()
        }
        if (file == null) emitMessage(p10Label(hi, "लंबित दस्तावेज़ CSV एक्सपोर्ट नहीं हो सकी।", "Unable to export pending documents CSV."))
        onReady(file)
    }
}

package com.example.ui

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.FullBackupData
import com.example.data.LegacyImportTarget
import com.example.data.StudentEntity
import com.example.data.cloud.AcademicDepthFlags
import com.example.domain.AppModule
import com.example.domain.LeaveSubDateUtils
import com.example.domain.ReportCalculations
import com.example.domain.ReportType
import com.example.domain.SignatureDocumentType
import com.example.domain.SlipLayoutMode
import com.example.domain.SuiteHardeningRuntime
import com.example.util.BackupAndCsvManager
import com.example.util.ParsedBackupResult
import com.example.util.PdfExportHelper
import com.example.util.PdfReportGenerator
import com.example.util.StudentReportBundle
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.withSafeOperationTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// -------------------------------------------------------------------------
// PDF & BATCH ZIP GENERATION (100% UNCHANGED PHASE 1 REPORT LAYOUTS!)
// -------------------------------------------------------------------------
private fun SchoolViewModel.buildBundles(
    state: SchoolUiState,
    targets: List<StudentEntity>
): List<StudentReportBundle> {
    val school = state.activeSchool
    val activeClassName = state.effectiveClassName
    val subjects = state.subjectsForClass(activeClassName, school.id)
    val gradingConfig = if (AcademicDepthFlags.isGradingStructureEnabled()) {
        offlinePrefs.loadAcademicGradingStructure(state.activeOrgId, state.activeSchoolDocId).takeIf { it.enabled }
    } else null
    val perfMap = state.performanceWithRanksForClass(
        schoolId = school.id,
        session = state.filter.session,
        className = activeClassName,
        section = state.filter.section,
        gradingConfig = gradingConfig
    )
    return targets.map { st ->
        val stSchool = state.schoolById(st.schoolId) ?: school
        val stSubjects = state.subjectsForClass(st.className, stSchool.id).ifEmpty { subjects }
        val marks = state.marksMapForStudent(st.id)
        val schDocId = state.schoolDocIdByLongId[stSchool.id].orEmpty()
        val stGradingConfig = if (AcademicDepthFlags.isGradingStructureEnabled()) {
            offlinePrefs.loadAcademicGradingStructure(state.activeOrgId, schDocId).takeIf { it.enabled }
        } else null
        val stGroupKey = state.classGroupKeyForClass(st.className, stSchool.id)
        val perf = perfMap[st.id] ?: ReportCalculations.calculateStudentPerformance(
            studentId = st.id,
            subjects = stSubjects,
            marksBySubjectAndKey = marks,
            passPercent = state.settings.passPercent,
            gradingConfig = stGradingConfig,
            classGroupKey = stGroupKey
        )
        val schCloudRec = state.schoolRecordsByDocId[schDocId]
        val ctNameForPrint = if (schCloudRec?.printClassTeacherNameOnReports == true) {
            state.classTeacherNameForSection(schDocId, st.className, st.section)
        } else {
            ""
        }
        StudentReportBundle(
            student = st,
            school = stSchool,
            subjects = stSubjects,
            marksBySubjectAndKey = marks,
            performance = perf,
            attendance = state.attendanceForStudent(st.id),
            coScholasticT1 = state.coScholasticMapForStudent(st.id, 1),
            coScholasticT2 = state.coScholasticMapForStudent(st.id, 2),
            term1Info = state.termInfoForStudent(st.id, 1),
            term2Info = state.termInfoForStudent(st.id, 2),
            classTeacherName = ctNameForPrint,
            signatures = state.resolveDocumentSignaturesForPrint(
                documentType = SignatureDocumentType.REPORT_CARD,
                documentDateIso = LeaveSubDateUtils.todayIso(),
                schoolDocId = schDocId,
                className = st.className,
                section = st.section,
                printEnabledOverride = _reportPrintSignaturesOverride.value,
                decodeBitmaps = true
            ),
            gradingConfig = stGradingConfig,
            classGroupKey = stGroupKey
        )
    }
}

fun SchoolViewModel.generatePdfReport(
    reportType: ReportType,
    batchWholeClass: Boolean,
    slipLayoutMode: SlipLayoutMode
) {
    val state = uiState.value
    val targets = if (batchWholeClass) state.filteredStudents else listOfNotNull(state.selectedStudent)
    if (targets.isEmpty()) {
        emitMessage("No students in Class ${state.effectiveClassName}-${state.filter.section}")
        return
    }
    val actionKey = "pdf_${reportType.name}_${if (batchWholeClass) "batch" else "single"}"
    val useGuard = com.example.data.cloud.SuiteHardeningFlags.isEnabled()
    if (useGuard && !SuiteHardeningRuntime.actionGuard.tryAcquire(actionKey)) {
        return
    }

    viewModelScope.launch {
        _pdfState.value = PdfPreviewState(
            isGenerating = true,
            statusLabel = "Generating ${reportType.label} PDF…",
            progressCurrent = 0,
            progressTotal = targets.size,
            reportType = reportType,
            batchScope = batchWholeClass
        )
        feedbackController.showLoading("Generating ${reportType.label} PDF…")
        try {
            val result = withSafeOperationTimeout("pdf_${reportType.name.lowercase()}", timeoutMs = 45_000L) {
                withModuleDemandAndReady(ModuleKey.SIGNATURE, ModuleKey.CO_SCHOLASTIC_TERM) {
                    awaitFullSessionStudentAttendanceLoaded(uiState.value.filter.session)
                    val freshState = uiState.value
                    withContext(Dispatchers.IO) {
                        val bundles = buildBundles(freshState, targets)
                        val pdfFile = PdfReportGenerator.generateReportPdf(
                            context = appContext,
                            settings = freshState.settings,
                            reportType = reportType,
                            bundles = bundles,
                            slipLayoutMode = slipLayoutMode,
                            onProgress = { cur, tot ->
                                _pdfState.value = _pdfState.value.copy(
                                    progressCurrent = cur,
                                    progressTotal = tot
                                )
                            }
                        )
                        val totalPages = PdfExportHelper.countPdfPages(pdfFile)
                        val bitmaps = PdfExportHelper.renderPdfPages(pdfFile, maxPagesToPreview = 15)
                        Triple(pdfFile, totalPages, bitmaps)
                    }
                }
            }.getOrThrow()

            val oldPages = _pdfState.value.previewPages
            _pdfState.value = PdfPreviewState(
                isGenerating = false,
                progressCurrent = targets.size,
                progressTotal = targets.size,
                generatedFile = result.first,
                generatedZipFile = null,
                totalPages = result.second,
                previewPages = result.third,
                reportType = reportType,
                batchScope = batchWholeClass
            )
            oldPages.forEach { if (!it.isRecycled) it.recycle() }
            if (useGuard) SuiteHardeningRuntime.actionGuard.markFinished(actionKey)
            emitMessage("Generated ${result.second} A4 page(s) for ${state.activeSchool.name}")
        } catch (e: Exception) {
            if (useGuard) SuiteHardeningRuntime.actionGuard.releaseImmediately(actionKey)
            _pdfState.value = _pdfState.value.copy(
                isGenerating = false,
                error = e.message ?: "Failed to generate PDF"
            )
            emitMessage("PDF error: ${e.message}")
        } finally {
            feedbackController.hideLoading()
        }
    }
}

fun SchoolViewModel.generateBatchClassZip(
    reportType: ReportType,
    slipLayoutMode: SlipLayoutMode,
    onReady: (File) -> Unit
) {
    val state = uiState.value
    val targets = state.filteredStudents
    if (targets.isEmpty()) {
        emitMessage("No students in Class ${state.effectiveClassName}-${state.filter.section}")
        return
    }

    viewModelScope.launch {
        _pdfState.value = _pdfState.value.copy(
            isGenerating = true,
            statusLabel = "Packing Class ZIP (1 PDF per student)…",
            progressCurrent = 0,
            progressTotal = targets.size
        )
        feedbackController.showLoading("Packing Class ZIP (1 PDF per student)…")
        try {
            val zipFile = withModuleDemandAndReady(ModuleKey.SIGNATURE, ModuleKey.CO_SCHOLASTIC_TERM) {
                awaitFullSessionStudentAttendanceLoaded(uiState.value.filter.session)
                val freshState = uiState.value
                withContext(Dispatchers.IO) {
                    val bundles = buildBundles(freshState, targets)
                    PdfReportGenerator.generateBatchClassZip(
                        context = appContext,
                        settings = freshState.settings,
                        reportType = reportType,
                        bundles = bundles,
                        slipLayoutMode = slipLayoutMode,
                        onProgress = { cur, tot ->
                            _pdfState.value = _pdfState.value.copy(
                                progressCurrent = cur,
                                progressTotal = tot
                            )
                        }
                    )
                }
            }
            _pdfState.value = _pdfState.value.copy(
                isGenerating = false,
                generatedZipFile = zipFile
            )
            emitMessage("Packed ${targets.size} individual PDF(s) into ZIP")
            onReady(zipFile)
        } catch (e: Exception) {
            _pdfState.value = _pdfState.value.copy(isGenerating = false)
            emitMessage("ZIP error: ${e.message}")
        } finally {
            feedbackController.hideLoading()
        }
    }
}

fun SchoolViewModel.saveGeneratedPdfToUri(destinationUri: Uri) {
    val file = _pdfState.value.generatedFile ?: return
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            PdfExportHelper.copyFileToUri(appContext, file, destinationUri)
        }
        emitMessage(if (ok) "PDF saved successfully" else "Could not save PDF")
    }
}

fun SchoolViewModel.saveGeneratedZipToUri(destinationUri: Uri) {
    val file = _pdfState.value.generatedZipFile ?: return
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            PdfExportHelper.copyFileToUri(appContext, file, destinationUri)
        }
        emitMessage(if (ok) "Class ZIP saved successfully" else "Could not save ZIP")
    }
}

// -------------------------------------------------------------------------
// JSON BACKUP & RESTORE (Exports cloud data + imports into current cloud org)
// -------------------------------------------------------------------------
fun SchoolViewModel.suggestedBackupFileName(allSchools: Boolean): String {
    val state = uiState.value
    val orgSlug = state.activeOrg?.code?.ifBlank { "Org" } ?: "Org"
    val scopeSlug = if (allSchools) {
        "${orgSlug}_All_Schools"
    } else {
        state.activeSchool.name.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').ifEmpty { "School" }
    }
    return "SchoolReportCard_${scopeSlug}_${state.filter.session}.json"
}

private fun SchoolViewModel.buildCurrentCloudBackupSnapshot(allSchools: Boolean): FullBackupData {
    val state = uiState.value
    val schools = if (allSchools) state.schools else listOf(state.activeSchool)
    val schoolIds = schools.map { it.id }.toSet()
    val students = state.allStudents.filter { it.schoolId in schoolIds }
    val studentIds = students.map { it.id }.toSet()
    return FullBackupData(
        settings = state.settings,
        schools = schools,
        classGroups = state.classGroups.filter { it.schoolId in schoolIds },
        schoolClasses = state.schoolClasses.filter { it.schoolId in schoolIds },
        subjects = state.subjects.filter { it.schoolId in schoolIds },
        students = students,
        marks = state.allMarks.filter { it.studentId in studentIds },
        coScholastic = state.allCoScholastic.filter { it.studentId in studentIds },
        termInfos = state.allTermInfos.filter { it.studentId in studentIds }
    )
}

fun SchoolViewModel.exportBackupToUri(destinationUri: Uri, allSchools: Boolean = true) {
    val state = uiState.value
    viewModelScope.launch {
        feedbackController.withLoading("Preparing backup…") {
            val ok = withModuleDemandAndReady(ModuleKey.CO_SCHOLASTIC_TERM) {
                withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentCloudBackupSnapshot(allSchools)
                    val json = BackupAndCsvManager.serializeBackupToJson(snapshot)
                    PdfExportHelper.writeTextToUri(appContext, json, destinationUri)
                }
            }
            if (ok) {
                _deleteOrgBackupExported.value = true
                if (state.canEdit(AppModule.SETTINGS)) {
                    academicRepo.updateOrgSettings(
                        orgId,
                        state.settings.copy(lastBackupEpochMs = System.currentTimeMillis())
                    )
                }
            }
            val scopeText = if (allSchools) "All schools" else state.activeSchool.name
            emitMessage(if (ok) "JSON backup saved ($scopeText)" else "Failed to export backup")
        }
    }
}

fun SchoolViewModel.createShareableBackupFile(allSchools: Boolean = true, onReady: (File) -> Unit) {
    val state = uiState.value
    viewModelScope.launch {
        val file = feedbackController.withLoading("Preparing backup…") {
            withModuleDemandAndReady(ModuleKey.CO_SCHOLASTIC_TERM) {
                withContext(Dispatchers.IO) {
                    val snapshot = buildCurrentCloudBackupSnapshot(allSchools)
                    val json = BackupAndCsvManager.serializeBackupToJson(snapshot)
                    val dir = File(appContext.cacheDir, "backups").apply { mkdirs() }
                    val out = File(dir, suggestedBackupFileName(allSchools))
                    out.writeText(json, Charsets.UTF_8)
                    out
                }
            }
        }
        _deleteOrgBackupExported.value = true
        if (state.canEdit(AppModule.SETTINGS)) {
            academicRepo.updateOrgSettings(
                orgId,
                state.settings.copy(lastBackupEpochMs = System.currentTimeMillis())
            )
        }
        onReady(file)
    }
}

fun SchoolViewModel.prepareBackupImportFromUri(uri: Uri) {
    if (!uiState.value.canEdit(AppModule.SETTINGS)) {
        emitMessage("You do not have permission to restore backups.")
        return
    }
    viewModelScope.launch {
        val parsed = feedbackController.withLoading("Reading backup file…") {
            withContext(Dispatchers.IO) {
                val text = PdfExportHelper.readTextFromUri(appContext, uri)
                    ?: return@withContext Result.failure<ParsedBackupResult>(IllegalArgumentException("Could not read file"))
                BackupAndCsvManager.deserializeBackupJson(text)
            }
        }
        parsed.onSuccess { result ->
            when (result) {
                is ParsedBackupResult.ModernBackup -> _pendingImportBackup.value = result.data
                is ParsedBackupResult.LegacyBackup -> _pendingLegacyBackup.value = result.payload
            }
        }.onFailure { err ->
            emitMessage(err.message ?: "Invalid backup JSON file")
        }
    }
}

fun SchoolViewModel.cancelPendingBackupImport() {
    _pendingImportBackup.value = null
}

fun SchoolViewModel.confirmBackupImport(@Suppress("UNUSED_PARAMETER") replaceAll: Boolean) {
    val data = _pendingImportBackup.value ?: return
    _pendingImportBackup.value = null
    viewModelScope.launch {
        val res = feedbackController.withLoading("Restoring backup…") {
            academicRepo.uploadLocalBackupToOrganisation(
                orgId = orgId,
                snapshot = data,
                existingSchoolDocIds = schoolRecordsByLongId.values.map { it.docId }.toSet(),
                existingStudentDocIds = studentDocIdByLongId.values.map { it.first }.toSet(),
                existingMarkDocIds = existingMarkDocIds,
                existingCoDocIds = existingCoDocIds,
                existingTermInfoDocIds = existingTermInfoDocIds,
                onProgress = { _, _, _ -> }
            )
        }
        res.onSuccess { summary ->
            emitMessage(summary)
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Backup restore failed."))
        }
    }
}

fun SchoolViewModel.cancelPendingLegacyBackupImport() {
    _pendingLegacyBackup.value = null
}

fun SchoolViewModel.confirmLegacyBackupImport(target: LegacyImportTarget) {
    val payload = _pendingLegacyBackup.value ?: return
    _pendingLegacyBackup.value = null
    viewModelScope.launch {
        feedbackController.withLoading("Importing legacy backup…") {
            // Stage legacy backup through local Room converter and enqueue cleanly to Firestore cache
            val converted = withContext(Dispatchers.IO) {
                val targetSchoolId = localRepo.importLegacyBackup(payload, target).getOrNull() ?: return@withContext null
                localRepo.getFullBackupSnapshot(schoolIdFilter = targetSchoolId)
            }
            if (converted == null) {
                emitMessage("Could not parse legacy backup.")
                return@withLoading
            }
            academicRepo.uploadLocalBackupToOrganisation(
                orgId = orgId,
                snapshot = converted,
                existingSchoolDocIds = schoolRecordsByLongId.values.map { it.docId }.toSet(),
                existingStudentDocIds = studentDocIdByLongId.values.map { it.first }.toSet(),
                existingMarkDocIds = existingMarkDocIds,
                existingCoDocIds = existingCoDocIds,
                existingTermInfoDocIds = existingTermInfoDocIds
            ) { _, _, _ -> }
                .onSuccess { emitMessage("Imported legacy backup (${payload.students.size} student(s))") }
                .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Legacy backup import failed.")) }
        }
    }
}

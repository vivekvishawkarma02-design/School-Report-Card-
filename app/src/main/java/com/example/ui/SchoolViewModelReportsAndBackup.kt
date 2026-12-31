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
    val hi = state.phase10HindiLabels
    val targets = if (batchWholeClass) state.filteredStudents else listOfNotNull(state.selectedStudent)
    if (targets.isEmpty()) {
        emitMessage(p10Fmt(hi, "कक्षा {0}-{1} में कोई छात्र नहीं है।", "No students in Class {0}-{1}", state.effectiveClassName, state.filter.section))
        return
    }
    val actionKey = "pdf_${reportType.name}_${if (batchWholeClass) "batch" else "single"}"
    val useGuard = com.example.data.cloud.SuiteHardeningFlags.isEnabled()
    if (useGuard && !SuiteHardeningRuntime.actionGuard.tryAcquire(actionKey)) {
        return
    }

    viewModelScope.launch {
        val reportTypeLabel = when (reportType) {
            ReportType.UT1 -> p10Label(hi, "UT1 पर्ची", reportType.label)
            ReportType.UT2 -> p10Label(hi, "UT2 पर्ची", reportType.label)
            ReportType.HALF_YEARLY -> p10Label(hi, "अर्धवार्षिक पर्ची", reportType.label)
            ReportType.ANNUAL -> p10Label(hi, "वार्षिक रिपोर्ट कार्ड", reportType.label)
        }
        val genLabel = p10Fmt(hi, "{0} PDF बन रही है…", "Generating {0} PDF…", reportTypeLabel)
        _pdfState.value = PdfPreviewState(
            isGenerating = true,
            statusLabel = genLabel,
            progressCurrent = 0,
            progressTotal = targets.size,
            reportType = reportType,
            batchScope = batchWholeClass
        )
        feedbackController.showLoading(genLabel)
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
            emitMessage(p10Fmt(hi, "{1} के लिए {0} A4 पृष्ठ तैयार हुए।", "Generated {0} A4 page(s) for {1}", result.second, state.activeSchool.name))
        } catch (e: Exception) {
            if (useGuard) SuiteHardeningRuntime.actionGuard.releaseImmediately(actionKey)
            _pdfState.value = _pdfState.value.copy(
                isGenerating = false,
                error = e.message ?: p10Label(hi, "PDF नहीं बन सकी।", "Failed to generate PDF")
            )
            emitMessage(p10Fmt(hi, "PDF त्रुटि: {0}", "PDF error: {0}", e.message.orEmpty()))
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
    val hi = state.phase10HindiLabels
    val targets = state.filteredStudents
    if (targets.isEmpty()) {
        emitMessage(p10Fmt(hi, "कक्षा {0}-{1} में कोई छात्र नहीं है।", "No students in Class {0}-{1}", state.effectiveClassName, state.filter.section))
        return
    }

    viewModelScope.launch {
        val zipLabel = p10Label(hi, "कक्षा ZIP पैक हो रही है (प्रति छात्र 1 PDF)…", "Packing Class ZIP (1 PDF per student)…")
        _pdfState.value = _pdfState.value.copy(
            isGenerating = true,
            statusLabel = zipLabel,
            progressCurrent = 0,
            progressTotal = targets.size
        )
        feedbackController.showLoading(zipLabel)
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
            emitMessage(p10Fmt(hi, "{0} अलग-अलग PDF फाइलें ZIP में पैक हुईं।", "Packed {0} individual PDF(s) into ZIP", targets.size))
            onReady(zipFile)
        } catch (e: Exception) {
            _pdfState.value = _pdfState.value.copy(isGenerating = false)
            emitMessage(p10Fmt(hi, "ZIP त्रुटि: {0}", "ZIP error: {0}", e.message.orEmpty()))
        } finally {
            feedbackController.hideLoading()
        }
    }
}

fun SchoolViewModel.saveGeneratedPdfToUri(destinationUri: Uri) {
    val file = _pdfState.value.generatedFile ?: return
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            PdfExportHelper.copyFileToUri(appContext, file, destinationUri)
        }
        emitMessage(
            if (ok) p10Label(hi, "PDF सुरक्षित सहेजी गई।", "PDF saved successfully")
            else p10Label(hi, "PDF सहेजी नहीं जा सकी।", "Could not save PDF")
        )
    }
}

fun SchoolViewModel.saveGeneratedZipToUri(destinationUri: Uri) {
    val file = _pdfState.value.generatedZipFile ?: return
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val ok = withContext(Dispatchers.IO) {
            PdfExportHelper.copyFileToUri(appContext, file, destinationUri)
        }
        emitMessage(
            if (ok) p10Label(hi, "कक्षा ZIP सुरक्षित सहेजी गई।", "Class ZIP saved successfully")
            else p10Label(hi, "ZIP सहेजी नहीं जा सकी।", "Could not save ZIP")
        )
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
    val hi = state.phase10HindiLabels
    viewModelScope.launch {
        feedbackController.withLoading(p10Label(hi, "बैकअप तैयार हो रहा है…", "Preparing backup…")) {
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
            val scopeText = if (allSchools) p10Label(hi, "सभी स्कूल", "All schools") else state.activeSchool.name
            emitMessage(
                if (ok) p10Fmt(hi, "JSON बैकअप सुरक्षित सहेजा गया ({0})।", "JSON backup saved ({0})", scopeText)
                else p10Label(hi, "बैकअप एक्सपोर्ट विफल रहा।", "Failed to export backup")
            )
        }
    }
}

fun SchoolViewModel.createShareableBackupFile(allSchools: Boolean = true, onReady: (File) -> Unit) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    viewModelScope.launch {
        val file = feedbackController.withLoading(p10Label(hi, "बैकअप तैयार हो रहा है…", "Preparing backup…")) {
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
    val hi = uiState.value.phase10HindiLabels
    if (!uiState.value.canEdit(AppModule.SETTINGS)) {
        emitMessage(p10Label(hi, "बैकअप बहाल करने की अनुमति नहीं है।", "You do not have permission to restore backups."))
        return
    }
    viewModelScope.launch {
        val parsed = feedbackController.withLoading(p10Label(hi, "बैकअप फ़ाइल पढ़ी जा रही है…", "Reading backup file…")) {
            withContext(Dispatchers.IO) {
                val text = PdfExportHelper.readTextFromUri(appContext, uri)
                    ?: return@withContext Result.failure<ParsedBackupResult>(IllegalArgumentException(p10Label(hi, "फ़ाइल पढ़ी नहीं जा सकी।", "Could not read file")))
                BackupAndCsvManager.deserializeBackupJson(text)
            }
        }
        parsed.onSuccess { result ->
            when (result) {
                is ParsedBackupResult.ModernBackup -> _pendingImportBackup.value = result.data
                is ParsedBackupResult.LegacyBackup -> _pendingLegacyBackup.value = result.payload
            }
        }.onFailure { err ->
            emitMessage(err.message ?: p10Label(hi, "अमान्य बैकअप JSON फ़ाइल।", "Invalid backup JSON file"))
        }
    }
}

fun SchoolViewModel.cancelPendingBackupImport() {
    _pendingImportBackup.value = null
}

fun SchoolViewModel.confirmBackupImport(@Suppress("UNUSED_PARAMETER") replaceAll: Boolean) {
    val data = _pendingImportBackup.value ?: return
    _pendingImportBackup.value = null
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        val res = feedbackController.withLoading(p10Label(hi, "बैकअप बहाल हो रहा है…", "Restoring backup…")) {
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
            emitMessage(friendlyFirestoreErrorMessage(err, p10Label(hi, "बैकअप बहाली विफल रही।", "Backup restore failed.")))
        }
    }
}

fun SchoolViewModel.cancelPendingLegacyBackupImport() {
    _pendingLegacyBackup.value = null
}

fun SchoolViewModel.confirmLegacyBackupImport(target: LegacyImportTarget) {
    val payload = _pendingLegacyBackup.value ?: return
    _pendingLegacyBackup.value = null
    val hi = uiState.value.phase10HindiLabels
    viewModelScope.launch {
        feedbackController.withLoading(p10Label(hi, "पुराना बैकअप आयात हो रहा है…", "Importing legacy backup…")) {
            // Stage legacy backup through local Room converter and enqueue cleanly to Firestore cache
            val converted = withContext(Dispatchers.IO) {
                val targetSchoolId = localRepo.importLegacyBackup(payload, target).getOrNull() ?: return@withContext null
                localRepo.getFullBackupSnapshot(schoolIdFilter = targetSchoolId)
            }
            if (converted == null) {
                emitMessage(p10Label(hi, "पुराना बैकअप पढ़ा नहीं जा सका।", "Could not parse legacy backup."))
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
                .onSuccess { emitMessage(p10Fmt(hi, "पुराना बैकअप आयात हुआ ({0} छात्र)।", "Imported legacy backup ({0} student(s))", payload.students.size)) }
                .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, p10Label(hi, "पुराना बैकअप आयात विफल रहा।", "Legacy backup import failed."))) }
        }
    }
}

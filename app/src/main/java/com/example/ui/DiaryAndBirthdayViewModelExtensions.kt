package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.BirthdayOccurrenceItem
import com.example.domain.ClassDiaryEntryRecord
import com.example.domain.DiaryAndBirthdayEngine
import com.example.domain.DiaryBirthdayAccessEvaluator
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgRole
import com.example.domain.SchoolBirthdayConfig
import com.example.domain.WeeklyClassDiaryBundle
import com.example.util.BirthdayCardRenderBundle
import com.example.util.DiaryAndBirthdayPdfGenerator
import com.example.util.PdfExportHelper
import com.example.util.WeeklyDiaryPdfRequest
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================================
// CLASS DIARY & BIRTHDAYS VIEWMODEL EXTENSIONS:
// CLASS DIARY (Author-Only Edit/Delete, Admin Override, History Kept, Weekly PDF)
// & BIRTHDAYS (Today & 7-Day Window, 29 Feb, WhatsApp Template, Wished Mark, Card)
// =============================================================================

private fun SchoolUiState.effectiveActorProfile(fallbackUid: String, schoolDocId: String): MemberAccessProfile {
    return accessProfile ?: MemberAccessProfile(
        uid = fallbackUid.ifBlank { "local_owner" },
        role = OrgRole.OWNER,
        status = MemberStatus.ACTIVE,
        allSchools = true,
        allowedSchoolIds = listOf(schoolDocId),
        permissions = MemberPermissions.presetFor(OrgRole.OWNER)
    )
}

fun SchoolViewModel.availableDiarySubjectsForClassSection(
    schoolDocId: String,
    className: String,
    section: String
): List<String> {
    val state = uiState.value
    val schLongId = state.schoolRecordsByDocId[schoolDocId]?.stableId ?: state.activeSchool.id
    val classSubjects = state.subjectsForClass(className, schLongId)
    return DiaryAndBirthdayEngine.availableSubjectsForDiary(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section,
        classSubjects = classSubjects,
        classAssignments = state.classAssignments
    )
}

fun SchoolViewModel.canWriteDiaryForSubject(
    schoolDocId: String,
    className: String,
    section: String,
    subjectName: String
): Boolean {
    val state = uiState.value
    if (state.activeOrg == null) return true
    return DiaryBirthdayAccessEvaluator.canWriteDiaryEntryFor(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        schoolId = schoolDocId,
        className = className,
        section = section,
        subjectName = subjectName
    )
}

fun SchoolViewModel.canEditOrDeleteDiaryEntry(entry: ClassDiaryEntryRecord): Boolean {
    val state = uiState.value
    if (state.activeOrg == null) return true
    return DiaryBirthdayAccessEvaluator.canEditOrDeleteDiaryEntry(
        member = state.accessProfile,
        teacherScope = state.effectiveOwnTeacherScope,
        entry = entry
    )
}

fun SchoolViewModel.saveClassDiaryEntry(
    schoolDocId: String,
    session: String,
    dateIso: String,
    className: String,
    section: String,
    subjectName: String,
    classwork: String,
    homework: String,
    note: String,
    photoBase64: String,
    existingEntryId: String? = null,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    if (schoolDocId.isBlank()) {
        val msg = p10Label(isHindi, "कृपया पहले कोई स्कूल चुनें।", "Please select a school first.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveActorProfile(actorUid, schoolDocId)

    val targetId = existingEntryId?.takeIf { it.isNotBlank() }
        ?: ClassDiaryEntryRecord.buildId(
            schoolId = schoolDocId,
            session = session,
            dateIso = dateIso,
            className = className,
            section = section,
            subjectName = subjectName
        )

    val existing = state.classDiaryEntries.firstOrNull { it.id == targetId }

    diaryBirthdaysRepo.saveDiaryEntry(
        orgId = orgId,
        schoolId = schoolDocId,
        session = session,
        dateIso = dateIso,
        className = className,
        section = section,
        subjectName = subjectName,
        classwork = classwork,
        homework = homework,
        note = note,
        photoBase64 = photoBase64,
        existingEntry = existing,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess { entry ->
        val patchedState = uiState.value.copy(
            classDiaryEntries = uiState.value.classDiaryEntries.filterNot { it.id == entry.id } + entry
        )
        scheduleChildSummarySyncForClass(
            schoolDocId = schoolDocId,
            session = session,
            className = className,
            section = section,
            trigger = com.example.domain.ChildSummaryTrigger.DIARY,
            stateOverride = patchedState
        )
        val feedback = if (existing == null) {
            p10Fmt(isHindi, "{0} ({1}-{2}) की डायरी सेव हो गई।", "Saved diary entry for {0} ({1}-{2}).", entry.subjectName, entry.className, entry.section)
        } else {
            p10Fmt(isHindi, "{0} ({1}-{2}) की डायरी अपडेट हो गई।", "Updated diary entry for {0} ({1}-{2}).", entry.subjectName, entry.className, entry.section)
        }
        emitMessage(feedback)
        onResult(true, feedback)
    }.onFailure { err ->
        val raw = err.message.orEmpty()
        val msg = when {
            raw.equals("Please enter classwork or homework.", ignoreCase = true) ->
                p10Label(isHindi, "कृपया कक्षा कार्य या गृहकार्य दर्ज करें।", raw)
            raw.isNotBlank() -> raw
            else -> p10Label(isHindi, "डायरी एंट्री सेव नहीं हो सकी।", "Could not save diary entry.")
        }
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.deleteClassDiaryEntry(
    entry: ClassDiaryEntryRecord,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Teacher" } ?: "Teacher"
    val actorProfile = state.effectiveActorProfile(actorUid, entry.schoolId)

    diaryBirthdaysRepo.deleteDiaryEntry(
        orgId = orgId,
        existingEntry = entry,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        val patchedState = uiState.value.copy(
            classDiaryEntries = uiState.value.classDiaryEntries.filterNot { it.id == entry.id }
        )
        scheduleChildSummarySyncForClass(
            schoolDocId = entry.schoolId,
            session = entry.session,
            className = entry.className,
            section = entry.section,
            trigger = com.example.domain.ChildSummaryTrigger.DIARY,
            stateOverride = patchedState
        )
        val msg = "Deleted ${entry.subjectName} diary entry (history preserved)."
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: "You can only delete diary entries written by you."
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.buildWeeklyDiaryBundle(
    schoolDocId: String,
    session: String,
    className: String,
    section: String,
    anyDateInWeekIso: String
): WeeklyClassDiaryBundle {
    val state = uiState.value
    val schName = state.schoolRecordsByDocId[schoolDocId]?.name ?: state.activeSchool.name
    val subjOrder = availableDiarySubjectsForClassSection(schoolDocId, className, section)
    return DiaryAndBirthdayEngine.buildWeeklyDiaryBundle(
        schoolId = schoolDocId,
        schoolName = schName,
        session = session,
        className = className,
        section = section,
        anchorDateIso = anyDateInWeekIso,
        allDiaryEntries = state.classDiaryEntries,
        subjectOrder = subjOrder
    )
}

fun SchoolViewModel.previewWeeklyClassDiaryPdf(
    schoolDocId: String,
    session: String,
    className: String,
    section: String,
    anyDateInWeekIso: String
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val bundle = buildWeeklyDiaryBundle(schoolDocId, session, className, section, anyDateInWeekIso)
    val actorName = state.currentMember?.name.orEmpty()
    val request = WeeklyDiaryPdfRequest(
        school = school,
        weeklyBundle = bundle,
        generatedByName = actorName
    )
    val title = "Weekly Diary • $className-${section.trim().uppercase().ifBlank { "A" }} (${bundle.weekStartIso} to ${bundle.weekEndIso})"
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating A4 Portrait Weekly Diary PDF…",
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = DiaryAndBirthdayPdfGenerator.generateWeeklyDiaryPdf(
                    context = appContext,
                    request = request
                )
                val rendered = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 10)
                val preview = rendered.ifEmpty {
                    DiaryAndBirthdayPdfGenerator.renderWeeklyDiaryPreviewBitmaps(request)
                }
                val totalPages = PdfExportHelper.countPdfPages(file).takeIf { it > 0 } ?: preview.size.coerceAtLeast(1)
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page(s), A4 Portrait)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Weekly Diary PDF"
            )
        }
    }
}

// =============================================================================
// BIRTHDAYS ACTIONS
// =============================================================================

fun SchoolViewModel.saveSchoolBirthdayConfig(
    config: SchoolBirthdayConfig,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (config.schoolId.isBlank()) {
        val msg = "Please select a school first."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }
    val actorName = state.currentMember?.name?.ifBlank { "Owner" } ?: "Owner"
    val actorProfile = state.effectiveActorProfile(actorUid, config.schoolId)

    diaryBirthdaysRepo.saveSchoolBirthdayConfig(
        orgId = orgId,
        config = config,
        actor = actorProfile,
        actorName = actorName
    ).onSuccess {
        val msg = "Birthday settings saved."
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: "Could not save birthday settings."
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.toggleStudentBirthdayExclusion(
    student: StudentEntity,
    exclude: Boolean,
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    val state = uiState.value
    val current = state.birthdayConfigForSchool(schoolDocId)
    val key = DiaryAndBirthdayEngine.studentExclusionKey(student)
    val altKey = if (student.id > 0L) "id:${student.id}" else key
    val updatedSet = current.excludedStudentKeys.toMutableSet()
    if (exclude) {
        updatedSet.add(key)
        updatedSet.add(altKey)
    } else {
        updatedSet.remove(key)
        updatedSet.remove(altKey)
        if (student.admNo.isNotBlank()) {
            updatedSet.remove("adm:${student.admNo.trim().uppercase()}")
            updatedSet.remove(student.admNo.trim())
        }
    }
    saveSchoolBirthdayConfig(current.copy(excludedStudentKeys = updatedSet.toList().sorted()))
}

fun SchoolViewModel.toggleTeacherBirthdayExclusion(
    teacherId: String,
    exclude: Boolean,
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    val state = uiState.value
    val current = state.birthdayConfigForSchool(schoolDocId)
    val updatedSet = current.excludedTeacherIds.toMutableSet()
    if (exclude) {
        updatedSet.add(teacherId)
    } else {
        updatedSet.remove(teacherId)
    }
    saveSchoolBirthdayConfig(current.copy(excludedTeacherIds = updatedSet.toList().sorted()))
}

fun SchoolViewModel.setTeacherBirthdayDob(
    teacherId: String,
    dobIso: String,
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    val state = uiState.value
    val current = state.birthdayConfigForSchool(schoolDocId)
    val updatedMap = current.staffDobByTeacherId.toMutableMap()
    if (dobIso.isBlank()) {
        updatedMap.remove(teacherId)
    } else {
        updatedMap[teacherId] = dobIso.trim()
    }
    saveSchoolBirthdayConfig(current.copy(staffDobByTeacherId = updatedMap))
}

fun SchoolViewModel.markBirthdayPersonWished(
    item: BirthdayOccurrenceItem,
    channel: String,
    schoolDocId: String = uiState.value.activeSchoolDocId,
    onResult: (Boolean, String) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कोई स्कूल चयनित नहीं है", "No school selected"))
        return
    }
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorName = state.currentMember?.name?.ifBlank {
        state.resolveOwnLinkedTeacher()?.name.orEmpty()
    }?.ifBlank { "Staff" } ?: "Staff"
    val actorProfile = state.effectiveActorProfile(actorUid, schoolDocId)

    diaryBirthdaysRepo.markPersonWished(
        orgId = orgId,
        schoolId = schoolDocId,
        item = item,
        channel = channel,
        actor = actorProfile,
        actorName = actorName,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        val msg = "Marked ${item.name} as wished."
        emitMessage(msg)
        onResult(true, msg)
    }.onFailure { err ->
        val msg = err.message ?: "Could not mark as wished."
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.unmarkBirthdayPersonWished(
    item: BirthdayOccurrenceItem,
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    val state = uiState.value
    val actorUid = currentUserId.ifBlank { state.currentMember?.uid.orEmpty() }.ifBlank { "local_user" }
    val actorProfile = state.effectiveActorProfile(actorUid, schoolDocId)
    val wishId = item.wishRecord?.id ?: DiaryAndBirthdayEngine.makeBirthdayWishDocId(
        schoolId = schoolDocId,
        personType = item.personType,
        personId = item.personId,
        celebrationDateIso = item.celebrationDateIso
    )
    diaryBirthdaysRepo.unmarkPersonWished(
        orgId = orgId,
        schoolId = schoolDocId,
        wishId = wishId,
        actor = actorProfile,
        teacherScope = state.effectiveOwnTeacherScope
    ).onSuccess {
        emitMessage(p10Fmt(state.phase10HindiLabels, "{0} के लिए शुभकामना चिह्न हटाया गया।", "Cleared wished mark for {0}.", item.name))
    }.onFailure { err ->
        emitMessage(err.message ?: p10Label(state.phase10HindiLabels, "शुभकामना चिह्न हटाया नहीं जा सका।", "Could not clear wished mark."))
    }
}

fun SchoolViewModel.previewBirthdayCardPdf(
    item: BirthdayOccurrenceItem,
    wishMessage: String,
    schoolDocId: String = uiState.value.activeSchoolDocId
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val bundle = BirthdayCardRenderBundle(
        school = school,
        item = item,
        wishMessage = wishMessage,
        hindiLabels = state.phase10HindiLabels
    )
    val title = "Birthday Card • ${item.name} (${item.classGroupLabel})"
    _timetablePdfState.value = TimetablePdfPreviewState(
        isGenerating = true,
        title = title,
        statusLabel = "Generating Birthday Card A4 PDF…",
        isLandscape = false
    )
    viewModelScope.launch {
        runCatching {
            withContext(Dispatchers.IO) {
                val file = DiaryAndBirthdayPdfGenerator.generateBirthdayCardPdf(appContext, bundle)
                val rendered = PdfExportHelper.renderPdfPages(file, maxPagesToPreview = 2)
                val preview = rendered.ifEmpty {
                    listOf(DiaryAndBirthdayPdfGenerator.renderBirthdayCardBitmap(bundle))
                }
                val totalPages = PdfExportHelper.countPdfPages(file).takeIf { it > 0 } ?: 1
                Triple(file, totalPages, preview)
            }
        }.onSuccess { (file, totalPages, preview) ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                statusLabel = "Ready ($totalPages page, A4 Portrait)",
                generatedFile = file,
                totalPages = totalPages,
                previewPages = preview
            )
        }.onFailure { err ->
            _timetablePdfState.value = _timetablePdfState.value.copy(
                isGenerating = false,
                error = err.message ?: "Failed to generate Birthday Card PDF"
            )
        }
    }
}

fun SchoolViewModel.shareBirthdayCardPng(
    item: BirthdayOccurrenceItem,
    wishMessage: String,
    schoolDocId: String = uiState.value.activeSchoolDocId,
    onReady: (File) -> Unit = {}
) {
    val state = uiState.value
    val school = state.schoolRecordsByDocId[schoolDocId]?.toSchoolEntity() ?: state.activeSchool
    val bundle = BirthdayCardRenderBundle(
        school = school,
        item = item,
        wishMessage = wishMessage,
        hindiLabels = state.phase10HindiLabels
    )
    viewModelScope.launch {
        runCatching {
            feedbackController.withLoading("Preparing Birthday Card…") {
                withContext(Dispatchers.IO) {
                    DiaryAndBirthdayPdfGenerator.generateBirthdayCardPng(appContext, bundle)
                }
            }
        }.onSuccess { pngFile ->
            onReady(pngFile)
        }.onFailure { err ->
            emitMessage(err.message ?: "Could not generate Birthday Card image.")
        }
    }
}

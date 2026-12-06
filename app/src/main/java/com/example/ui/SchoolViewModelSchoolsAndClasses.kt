package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.ClassGroupEntity
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.SchoolTemplateSource
import com.example.data.StudentEntity
import com.example.data.SubjectEntity
import com.example.data.cloud.CloudClassGroupItem
import com.example.data.cloud.CloudSchoolClassItem
import com.example.data.cloud.StableDocId
import com.example.domain.AppModule
import com.example.domain.DefaultSubjects
import com.example.domain.NameAliasResolver
import com.example.domain.RenameTargetType
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch
import java.util.UUID

// -------------------------------------------------------------------------
// SCHOOL SWITCHER & FILTER ACTIONS
// -------------------------------------------------------------------------
fun SchoolViewModel.selectSchool(schoolId: Long) {
    val state = uiState.value
    val targetSchool = state.schools.firstOrNull { it.id == schoolId } ?: return
    val targetClasses = state.classesForSchool(schoolId)
    val matchingClass = targetClasses.firstOrNull {
        it.name.equals(state.effectiveClassName, ignoreCase = true)
    }?.name ?: targetClasses.firstOrNull()?.name ?: ""

    _filter.value = _filter.value.copy(
        schoolId = targetSchool.id,
        className = matchingClass,
        selectedStudentId = null
    )
    val schoolDocId = state.schoolDocIdByLongId[targetSchool.id]
        ?: schoolRecordsByLongId[targetSchool.id]?.docId
    if (!schoolDocId.isNullOrBlank()) {
        offlinePrefs.setLastSelectedSchoolDocId(currentUserId, orgId, schoolDocId)
    }
    clearPdfPreview()
}

fun SchoolViewModel.selectSession(session: String) {
    _filter.value = _filter.value.copy(session = session, selectedStudentId = null)
    if (session.isNotBlank()) {
        offlinePrefs.setLastSelectedSession(currentUserId, orgId, session)
    }
}

fun SchoolViewModel.selectClass(className: String) {
    _filter.value = _filter.value.copy(className = className, selectedStudentId = null)
}

fun SchoolViewModel.selectSection(section: String) {
    _filter.value = _filter.value.copy(section = section, selectedStudentId = null)
}

fun SchoolViewModel.selectStudent(studentId: Long?) {
    _filter.value = _filter.value.copy(selectedStudentId = studentId)
}

fun SchoolViewModel.focusStudent(student: StudentEntity) {
    _filter.value = FilterSelection(
        schoolId = student.schoolId,
        session = student.session,
        className = student.className,
        section = student.section.uppercase().ifEmpty { "A" },
        selectedStudentId = student.id
    )
}

internal fun SchoolViewModel.clearPdfPreview() {
    val oldPages = _pdfState.value.previewPages
    _pdfState.value = PdfPreviewState()
    oldPages.forEach { if (!it.isRecycled) it.recycle() }
}

// -------------------------------------------------------------------------
// SCHOOLS CRUD (Cloud Firestore)
// -------------------------------------------------------------------------
fun SchoolViewModel.createSchool(
    name: String,
    address: String,
    mobile: String,
    email: String,
    logoBase64: String,
    active: Boolean,
    templateSource: SchoolTemplateSource,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (!uiState.value.canEdit(AppModule.SETTINGS)) {
        onResult(false, "You do not have permission to create schools.")
        return
    }
    viewModelScope.launch {
        val res = academicRepo.createSchool(
            orgId = orgId,
            name = name,
            address = address,
            mobile = mobile,
            email = email,
            logoBase64 = logoBase64,
            active = active,
            templateSource = templateSource,
            existingSchools = _schoolsSnapshot.value.schools
        )
        res.onSuccess { newDocId ->
            if (active) {
                _filter.value = _filter.value.copy(
                    schoolId = StableDocId.toLong(newDocId),
                    selectedStudentId = null
                )
                clearPdfPreview()
            }
            emitMessage("Created school '${name.trim()}'")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to create school."))
        }
    }
}

fun SchoolViewModel.updateSchool(
    school: SchoolEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val rec = activeSchoolRecord(school.id) ?: run {
        onResult(false, "School not found.")
        return
    }
    viewModelScope.launch {
        val updated = rec.copy(
            name = school.name.trim(),
            address = school.address.trim(),
            mobile = school.mobile.trim(),
            email = school.email.trim(),
            logoBase64 = school.logoBase64,
            active = school.active
        )
        val res = academicRepo.updateSchoolRecord(orgId, updated)
        res.onSuccess {
            emitMessage("Updated '${school.name.trim()}'")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to update school."))
        }
    }
}

fun SchoolViewModel.setSchoolActive(school: SchoolEntity, active: Boolean) {
    val rec = activeSchoolRecord(school.id) ?: return
    viewModelScope.launch {
        val res = academicRepo.updateSchoolRecord(orgId, rec.copy(active = active))
        res.onSuccess {
            emitMessage(if (active) "Activated '${school.name}'" else "Deactivated '${school.name}'")
            if (!active && _filter.value.schoolId == school.id) {
                val fallback = uiState.value.schools.firstOrNull { it.id != school.id && it.active }
                if (fallback != null) selectSchool(fallback.id)
            }
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to update school status."))
        }
    }
}

fun SchoolViewModel.deleteSchool(school: SchoolEntity) {
    val rec = activeSchoolRecord(school.id) ?: return
    val count = uiState.value.studentCountForSchool(school.id)
    viewModelScope.launch {
        val res = academicRepo.deleteSchool(orgId, rec, count)
        res.onSuccess {
            emitMessage("Deleted school '${school.name}'")
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Unable to delete school."))
        }
    }
}

// -------------------------------------------------------------------------
// PER-SCHOOL CLASS GROUPS, CLASSES & SUBJECTS CRUD
// -------------------------------------------------------------------------
fun SchoolViewModel.addClassGroup(
    schoolId: Long,
    name: String,
    shortLabel: String,
    initialSubjects: List<String>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val rec = activeSchoolRecord(schoolId) ?: run {
        onResult(false, "School not found.")
        return
    }
    val cleanName = name.trim()
    if (cleanName.isEmpty()) {
        onResult(false, "Class group name is required.")
        return
    }
    val nextOrder = (rec.classGroups.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val newItem = CloudClassGroupItem(
        id = "grp_${UUID.randomUUID().toString().take(8)}",
        name = cleanName,
        shortLabel = shortLabel.trim().ifBlank { cleanName },
        sortOrder = nextOrder,
        templateKey = "",
        subjects = initialSubjects.map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct()
    )
    viewModelScope.launch {
        val res = academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = rec.classGroups + newItem))
        res.onSuccess {
            emitMessage("Added class group '$cleanName'")
            onResult(true, null)
        }.onFailure { err ->
            onResult(false, friendlyFirestoreErrorMessage(err, "Unable to add class group."))
        }
    }
}

fun SchoolViewModel.renameClassGroup(group: ClassGroupEntity, newName: String, newShortLabel: String) {
    val rec = activeSchoolRecord(group.schoolId) ?: return
    val cleanName = newName.trim()
    if (cleanName.isEmpty()) return
    val updatedGroups = rec.classGroups.map { item ->
        if (StableDocId.toLong("${rec.docId}_grp_${item.id}") == group.id) {
            item.copy(name = cleanName, shortLabel = newShortLabel.trim().ifBlank { cleanName })
        } else item
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = updatedGroups))
            .onSuccess { emitMessage("Updated class group '$cleanName'") }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Unable to rename class group.")) }
    }
}

fun SchoolViewModel.deleteClassGroup(group: ClassGroupEntity) {
    val rec = activeSchoolRecord(group.schoolId) ?: return
    val target = rec.classGroups.firstOrNull { StableDocId.toLong("${rec.docId}_grp_${it.id}") == group.id } ?: return
    if (rec.classes.any { it.classGroupId == target.id }) {
        emitMessage("Reassign or remove classes in '${group.name}' first.")
        return
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = rec.classGroups.filterNot { it.id == target.id }))
            .onSuccess { emitMessage("Deleted class group '${group.name}'") }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Unable to delete class group.")) }
    }
}

fun SchoolViewModel.addSchoolClass(
    schoolId: Long,
    classGroupId: Long,
    name: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val rec = activeSchoolRecord(schoolId) ?: run {
        onResult(false, "School not found.")
        return
    }
    val cleanName = name.trim()
    if (cleanName.isEmpty()) {
        onResult(false, "Class name is required.")
        return
    }
    if (rec.classes.any { it.name.equals(cleanName, ignoreCase = true) }) {
        onResult(false, "Class '$cleanName' already exists in ${rec.name}.")
        return
    }
    val groupDocId = rec.classGroups.firstOrNull {
        StableDocId.toLong("${rec.docId}_grp_${it.id}") == classGroupId
    }?.id ?: rec.classGroups.firstOrNull()?.id ?: ""
    val nextOrder = (rec.classes.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val newClass = CloudSchoolClassItem(
        id = "cls_${StableDocId.sanitizeSegment(cleanName).lowercase()}_${UUID.randomUUID().toString().take(4)}",
        classGroupId = groupDocId,
        name = cleanName,
        sortOrder = nextOrder
    )
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classes = rec.classes + newClass))
            .onSuccess {
                emitMessage("Added class '$cleanName'")
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, "Unable to add class."))
            }
    }
}

fun SchoolViewModel.updateSchoolClass(
    schoolClass: SchoolClassEntity,
    newName: String,
    newClassGroupId: Long,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val rec = activeSchoolRecord(schoolClass.schoolId) ?: return
    val cleanName = newName.trim()
    if (cleanName.isEmpty()) {
        onResult(false, "Class name is required.")
        return
    }
    if (cleanName != schoolClass.name.trim()) {
        renameClassWithAlias(
            schoolClass = schoolClass,
            newName = cleanName,
            newClassGroupId = newClassGroupId,
            onResult = { ok, err, _ -> onResult(ok, err) }
        )
        return
    }
    val groupDocId = rec.classGroups.firstOrNull {
        StableDocId.toLong("${rec.docId}_grp_${it.id}") == newClassGroupId
    }?.id ?: rec.classGroups.firstOrNull()?.id ?: ""
    val updatedClasses = rec.classes.map { item ->
        if (StableDocId.toLong("${rec.docId}_cls_${item.id}") == schoolClass.id) {
            item.copy(name = cleanName, classGroupId = groupDocId)
        } else item
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classes = updatedClasses))
            .onSuccess {
                emitMessage("Updated class '$cleanName'")
                onResult(true, null)
            }
            .onFailure { err ->
                onResult(false, friendlyFirestoreErrorMessage(err, "Unable to update class."))
            }
    }
}

fun SchoolViewModel.moveSchoolClass(schoolId: Long, classId: Long, moveUp: Boolean) {
    val rec = activeSchoolRecord(schoolId) ?: return
    val sorted = rec.classes.sortedBy { it.sortOrder }.toMutableList()
    val idx = sorted.indexOfFirst { StableDocId.toLong("${rec.docId}_cls_${it.id}") == classId }
    if (idx < 0) return
    val swapIdx = if (moveUp) idx - 1 else idx + 1
    if (swapIdx !in sorted.indices) return
    val tmp = sorted[idx]
    sorted[idx] = sorted[swapIdx]
    sorted[swapIdx] = tmp
    val reindexed = sorted.mapIndexed { i, item -> item.copy(sortOrder = i) }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classes = reindexed))
    }
}

fun SchoolViewModel.deleteSchoolClass(schoolClass: SchoolClassEntity) {
    confirmDeleteSchoolClass(schoolClass)
}

fun SchoolViewModel.addSubject(schoolId: Long, classGroupId: Long, name: String) {
    val rec = activeSchoolRecord(schoolId) ?: return
    val clean = name.trim().uppercase()
    if (clean.isEmpty()) return
    val aliases = uiState.value.aliasSetForSchool(rec.docId)
    val groupSubjects = rec.classGroups
        .firstOrNull { StableDocId.toLong("${rec.docId}_grp_${it.id}") == classGroupId }
        ?.subjects
        .orEmpty()
    val validation = NameAliasResolver.validateNameOrRename(
        targetType = RenameTargetType.SUBJECT,
        oldName = null,
        newName = clean,
        existingCurrentNames = groupSubjects,
        aliasSet = aliases
    )
    if (!validation.isAllowed) {
        emitMessage(validation.blockingReason ?: "Subject '$clean' cannot be used.")
        return
    }
    val updatedGroups = rec.classGroups.map { grp ->
        if (StableDocId.toLong("${rec.docId}_grp_${grp.id}") == classGroupId) {
            if (grp.subjects.any { it.equals(clean, ignoreCase = true) }) grp
            else grp.copy(subjects = grp.subjects + clean)
        } else grp
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = updatedGroups))
            .onSuccess { emitMessage("Added subject $clean") }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Unable to add subject.")) }
    }
}

fun SchoolViewModel.renameSubject(subject: SubjectEntity, newName: String) {
    renameSubjectWithAlias(subject, newName)
}

fun SchoolViewModel.moveSubject(classGroupId: Long, subjectId: Long, moveUp: Boolean) {
    val state = uiState.value
    val rec = activeSchoolRecord(state.activeSchool.id) ?: return
    val subEntity = state.subjects.firstOrNull { it.id == subjectId } ?: return
    val updatedGroups = rec.classGroups.map { grp ->
        if (StableDocId.toLong("${rec.docId}_grp_${grp.id}") == classGroupId) {
            val list = grp.subjects.toMutableList()
            val idx = list.indexOf(subEntity.name)
            val swapIdx = if (moveUp) idx - 1 else idx + 1
            if (idx >= 0 && swapIdx in list.indices) {
                val tmp = list[idx]
                list[idx] = list[swapIdx]
                list[swapIdx] = tmp
            }
            grp.copy(subjects = list)
        } else grp
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = updatedGroups))
    }
}

fun SchoolViewModel.deleteSubject(subject: SubjectEntity) {
    confirmDeleteSubject(subject)
}

fun SchoolViewModel.resetGroupSubjects(group: ClassGroupEntity) {
    val rec = activeSchoolRecord(group.schoolId) ?: return
    if (group.templateKey.isBlank()) {
        emitMessage("No default template for this custom group.")
        return
    }
    val defaults = DefaultSubjects.forTemplateKey(group.templateKey)
    val updatedGroups = rec.classGroups.map { grp ->
        if (StableDocId.toLong("${rec.docId}_grp_${grp.id}") == group.id) {
            grp.copy(subjects = defaults)
        } else grp
    }
    viewModelScope.launch {
        academicRepo.updateSchoolRecord(orgId, rec.copy(classGroups = updatedGroups))
            .onSuccess { emitMessage("Reset ${group.name} subjects to default") }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Unable to reset subjects.")) }
    }
}

fun SchoolViewModel.deleteLegacyMarksData() {
    emitMessage("Cloud records enforce the unified 10 / 30 / 60 structure automatically.")
}

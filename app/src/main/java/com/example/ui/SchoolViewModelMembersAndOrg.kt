package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudSavedRole
import com.example.data.cloud.MigrationProgress
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.domain.AppModule
import com.example.domain.ClassSectionAssignment
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgRole
import com.example.domain.TeacherSetupValidator
import com.example.domain.SchoolPeriodStructure
import com.example.domain.SubjectRule
import com.example.domain.TeacherProfile
import com.example.util.OperationType
import com.example.util.buildMembersActionErrorDialogState
import com.example.util.buildSyncErrorDetails
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

// -------------------------------------------------------------------------
// PHASE 2: MEMBERS, JOIN REQUESTS, INVITE CODES, TEACHER PROFILE & ORG LIFECYCLE
// -------------------------------------------------------------------------
fun SchoolViewModel.approveJoinRequest(
    request: CloudJoinRequest,
    assignedRole: OrgRole,
    allSchools: Boolean,
    allowedSchoolIds: List<String>,
    permissions: MemberPermissions,
    customRoleName: String = "",
    savedRoleId: String = "",
    saveAsReusableRoleName: String? = null,
    linkTeacherProfileId: String? = null,
    createTeacherDirectoryEntry: Boolean = false,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val roleGuard = OrgAccessEvaluator.canAssignRole(state.accessProfile, assignedRole)
    if (roleGuard != null) {
        emitMessage(roleGuard)
        onResult(false, roleGuard)
        return
    }
    val safePerms = com.example.domain.SavedRoleValidator.sanitizePermissions(permissions, state.isOwner)
    viewModelScope.launch {
        var effectiveSavedRoleId = savedRoleId.trim()
        var effectiveCustomName = customRoleName.trim()
        if (!saveAsReusableRoleName.isNullOrBlank() && state.isAdmin) {
            val nameErr = com.example.domain.SavedRoleValidator.validateName(
                rawName = saveAsReusableRoleName,
                existingNames = state.savedRoles.map { it.name }
            )
            if (nameErr != null) {
                emitMessage(nameErr)
                onResult(false, nameErr)
                return@launch
            }
            val savedRes = orgRepo.saveSavedRole(
                orgId = orgId,
                roleId = null,
                name = saveAsReusableRoleName.trim(),
                permissions = safePerms
            )
            savedRes.onSuccess { newId ->
                effectiveSavedRoleId = newId
                effectiveCustomName = saveAsReusableRoleName.trim()
            }.onFailure { err ->
                val dialogState = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not approve join request",
                    actionTitleHi = "जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी",
                    fallbackActionMessage = "Could not save custom role.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 3,
                    defaultStepLabelEn = "saving custom role",
                    defaultStepLabelHi = "कस्टम रोल सेव करना",
                    defaultPath = "organisations/$orgId/savedRoles",
                    defaultOperation = OperationType.CREATE
                )
                _membersActionErrorDialog.value = dialogState
                val msg = friendlyFirestoreErrorMessage(err, "Could not save custom role.")
                emitMessage(msg)
                onResult(false, msg)
                return@launch
            }
        }
        orgRepo.approveJoinRequest(
            orgId = orgId,
            request = request,
            assignedRole = assignedRole,
            allSchools = allSchools,
            allowedSchoolIds = allowedSchoolIds,
            permissions = safePerms,
            customRoleName = effectiveCustomName,
            savedRoleId = effectiveSavedRoleId
        ).onSuccess {
            val roleLabel = com.example.domain.OrgMemberRoleDisplay.resolveBadgeLabel(assignedRole, effectiveCustomName)
            if (assignedRole == OrgRole.TEACHER && state.canEdit(AppModule.TEACHERS)) {
                val schoolIds = if (allSchools) {
                    state.schoolDocIdByLongId.values.toList()
                } else {
                    allowedSchoolIds
                }
                val existingToLink = linkTeacherProfileId?.let { tid ->
                    state.teachers.firstOrNull { it.id == tid }
                }
                if (existingToLink != null) {
                    val updated = existingToLink.copy(
                        linkedMemberUid = request.uid,
                        email = existingToLink.email.ifBlank { request.email },
                        mobile = existingToLink.mobile.ifBlank { request.phone },
                        schoolIds = (existingToLink.schoolIds + schoolIds).distinct()
                    )
                    saveTeacher(updated, isUpdate = true)
                } else if (createTeacherDirectoryEntry) {
                    val docId = TeachersAndSetupRepository.makeMemberTeacherDocId(request.uid)
                    val exists = state.teachers.any { it.id == docId }
                    val profile = TeacherProfile(
                        id = docId,
                        name = request.name.ifBlank { request.email.substringBefore("@") },
                        mobile = request.phone,
                        email = request.email,
                        photoBase64 = "",
                        subjects = emptyList(),
                        schoolIds = schoolIds,
                        maxPeriodsPerDay = TeacherSetupValidator.DEFAULT_MAX_PERIODS_PER_DAY,
                        maxConsecutivePeriods = TeacherSetupValidator.DEFAULT_MAX_CONSECUTIVE_PERIODS,
                        weeklyOffDays = emptyList(),
                        active = true,
                        linkedMemberUid = request.uid
                    )
                    saveTeacher(profile, isUpdate = exists)
                }
            }
            emitMessage("Approved ${request.name} as $roleLabel")
            onResult(true, null)
        }.onFailure { err ->
            val targetUid = request.uid.trim().ifBlank { request.id.trim() }
            val dialogState = buildMembersActionErrorDialogState(
                error = err,
                actionTitleEn = "Could not approve join request",
                actionTitleHi = "जॉइन रिक्वेस्ट स्वीकृत नहीं हो सकी",
                fallbackActionMessage = "Could not approve join request.",
                defaultStepIndex = 2,
                defaultTotalSteps = 3,
                defaultStepLabelEn = "saving member",
                defaultStepLabelHi = "सदस्य सेव करना",
                defaultPath = "organisations/$orgId/members/$targetUid",
                defaultOperation = OperationType.WRITE
            )
            _membersActionErrorDialog.value = dialogState
            val msg = friendlyFirestoreErrorMessage(err, "Could not approve join request.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.rejectJoinRequest(request: CloudJoinRequest, reason: String = "") {
    viewModelScope.launch {
        orgRepo.rejectJoinRequest(orgId, request, reason)
            .onSuccess { emitMessage("Rejected join request from ${request.name}") }
            .onFailure { err ->
                val reqDocId = request.id.trim().ifBlank { request.uid.trim() }
                _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not reject join request",
                    actionTitleHi = "जॉइन रिक्वेस्ट अस्वीकार नहीं हो सकी",
                    fallbackActionMessage = "Could not reject request.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 1,
                    defaultStepLabelEn = "rejecting join request",
                    defaultStepLabelHi = "जॉइन रिक्वेस्ट अस्वीकार करना",
                    defaultPath = "organisations/$orgId/joinRequests/$reqDocId",
                    defaultOperation = OperationType.UPDATE
                )
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not reject request."))
            }
    }
}

fun SchoolViewModel.updateMemberAccess(
    targetMember: CloudMember,
    newRole: OrgRole,
    allSchools: Boolean,
    allowedSchoolIds: List<String>,
    permissions: MemberPermissions,
    assignedClassSubjects: List<String> = targetMember.assignedClassSubjects,
    customRoleName: String = targetMember.customRoleName,
    savedRoleId: String = targetMember.savedRoleId,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val guardError = OrgAccessEvaluator.canDemoteRole(
        actor = state.accessProfile,
        target = targetMember.toAccessProfile(),
        newRole = newRole,
        allActiveMembers = state.orgMembers.map { it.toAccessProfile() }
    )
    if (guardError != null) {
        onResult(false, guardError)
        emitMessage(guardError)
        return
    }
    val safePerms = com.example.domain.SavedRoleValidator.sanitizePermissions(
        permissions = permissions,
        actorIsOwner = state.isOwner
    ).let { sanitized ->
        if (state.isOwner) sanitized else sanitized.copy(salary = targetMember.parsedPermissions.salary)
    }
    val diff = com.example.domain.MemberAccessChangeDiff.compute(
        oldRole = targetMember.orgRole,
        newRole = newRole,
        oldCustomRoleName = targetMember.customRoleName,
        newCustomRoleName = customRoleName,
        oldAllSchools = targetMember.allSchools,
        newAllSchools = allSchools,
        oldSchoolIds = targetMember.schools,
        newSchoolIds = if (allSchools) emptyList() else allowedSchoolIds,
        oldPermissions = targetMember.parsedPermissions,
        newPermissions = safePerms
    )
    viewModelScope.launch {
        orgRepo.updateMemberAccess(
            orgId = orgId,
            targetMember = targetMember,
            newRole = newRole,
            allSchools = allSchools,
            allowedSchoolIds = allowedSchoolIds,
            permissions = safePerms,
            assignedClassSubjects = assignedClassSubjects,
            customRoleName = customRoleName,
            savedRoleId = savedRoleId,
            auditSummaryOverride = diff.auditSummary(targetMember.name, customRoleName)
        ).onSuccess {
            emitMessage("Updated access for ${targetMember.name}")
            onResult(true, null)
        }.onFailure { err ->
            val targetUid = targetMember.uid.trim().ifBlank { targetMember.id.trim() }
            _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                error = err,
                actionTitleEn = "Could not update member permissions",
                actionTitleHi = "सदस्य अनुमतियां अपडेट नहीं हो सकीं",
                fallbackActionMessage = "Could not update member access.",
                defaultStepIndex = 1,
                defaultTotalSteps = 1,
                defaultStepLabelEn = "updating member permissions",
                defaultStepLabelHi = "सदस्य अनुमतियां अपडेट करना",
                defaultPath = "organisations/$orgId/members/$targetUid",
                defaultOperation = OperationType.UPDATE
            )
            val msg = friendlyFirestoreErrorMessage(err, "Could not update member access.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.saveSavedRole(
    roleId: String?,
    name: String,
    permissions: MemberPermissions,
    applyToExistingMembers: Boolean = false,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.isOwner) {
        val msg = "Only the Owner can manage saved roles."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val existingRole = roleId?.let { id -> state.savedRoles.firstOrNull { it.id == id } }
    val nameErr = com.example.domain.SavedRoleValidator.validateName(
        rawName = name,
        existingNames = state.savedRoles.map { it.name },
        ignoreCurrentName = existingRole?.name
    )
    if (nameErr != null) {
        emitMessage(nameErr)
        onResult(false, nameErr)
        return
    }
    val safePerms = com.example.domain.SavedRoleValidator.sanitizePermissions(permissions, state.isOwner)
    viewModelScope.launch {
        orgRepo.saveSavedRole(
            orgId = orgId,
            roleId = roleId,
            name = name.trim(),
            permissions = safePerms
        ).onSuccess { savedId ->
            if (!roleId.isNullOrBlank() && applyToExistingMembers) {
                val assigned = state.orgMembers.filter {
                    it.status == MemberStatus.ACTIVE.wireValue && it.savedRoleId == savedId
                }
                orgRepo.applySavedRoleToMembers(
                    orgId = orgId,
                    roleId = savedId,
                    newName = name.trim(),
                    permissions = safePerms,
                    targetMembers = assigned
                ).onSuccess { updatedCount ->
                    emitMessage("Saved role '${name.trim()}' updated and applied to $updatedCount member(s)")
                }.onFailure { err ->
                    _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                        error = err,
                        actionTitleEn = "Could not apply saved role to members",
                        actionTitleHi = "सदस्यों पर सेव किया गया रोल लागू नहीं हो सका",
                        fallbackActionMessage = "Saved role updated, but applying to some members failed.",
                        defaultStepIndex = 2,
                        defaultTotalSteps = 2,
                        defaultStepLabelEn = "applying saved role to members",
                        defaultStepLabelHi = "सदस्यों पर सेव किया गया रोल लागू करना",
                        defaultPath = "organisations/$orgId/members",
                        defaultOperation = OperationType.UPDATE
                    )
                    emitMessage(friendlyFirestoreErrorMessage(err, "Saved role updated, but applying to some members failed."))
                }
            } else {
                emitMessage(
                    if (roleId.isNullOrBlank()) "Created saved role '${name.trim()}'"
                    else "Updated saved role '${name.trim()}'"
                )
            }
            onResult(true, null)
        }.onFailure { err ->
            _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                error = err,
                actionTitleEn = "Could not save custom role",
                actionTitleHi = "कस्टम रोल सेव नहीं हो सका",
                fallbackActionMessage = "Could not save custom role.",
                defaultStepIndex = 1,
                defaultTotalSteps = 1,
                defaultStepLabelEn = "saving custom role",
                defaultStepLabelHi = "कस्टम रोल सेव करना",
                defaultPath = "organisations/$orgId/savedRoles/${roleId ?: "new"}",
                defaultOperation = if (roleId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            )
            val msg = friendlyFirestoreErrorMessage(err, "Could not save custom role.")
            emitMessage(msg)
            onResult(false, msg)
        }
    }
}

fun SchoolViewModel.deleteSavedRole(
    role: CloudSavedRole,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.isOwner) {
        val msg = "Only the Owner can delete saved roles."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val activeUsers = state.orgMembers.count {
        it.status == MemberStatus.ACTIVE.wireValue && it.savedRoleId == role.id
    }
    val guardError = com.example.domain.SavedRoleValidator.canDeleteSavedRole(activeUsers)
    if (guardError != null) {
        emitMessage(guardError)
        onResult(false, guardError)
        return
    }
    viewModelScope.launch {
        orgRepo.deleteSavedRole(orgId, role)
            .onSuccess {
                emitMessage("Deleted saved role '${role.name}'")
                onResult(true, null)
            }
            .onFailure { err ->
                _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not delete saved role",
                    actionTitleHi = "सेव किया गया रोल हटाया नहीं जा सका",
                    fallbackActionMessage = "Could not delete saved role.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 1,
                    defaultStepLabelEn = "deleting saved role",
                    defaultStepLabelHi = "सेव किया गया रोल हटाना",
                    defaultPath = "organisations/$orgId/savedRoles/${role.id}",
                    defaultOperation = OperationType.DELETE
                )
                val msg = friendlyFirestoreErrorMessage(err, "Could not delete saved role.")
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

fun SchoolViewModel.removeMember(targetMember: CloudMember) {
    val state = uiState.value
    val guardError = OrgAccessEvaluator.canRemoveMember(
        actor = state.accessProfile,
        target = targetMember.toAccessProfile(),
        allActiveMembers = state.orgMembers.map { it.toAccessProfile() }
    )
    if (guardError != null) {
        emitMessage(guardError)
        return
    }
    viewModelScope.launch {
        orgRepo.removeMember(orgId, targetMember)
            .onSuccess { emitMessage("Removed ${targetMember.name} from organisation") }
            .onFailure { err ->
                val targetUid = targetMember.uid.trim().ifBlank { targetMember.id.trim() }
                _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not remove member",
                    actionTitleHi = "सदस्य को हटाया नहीं जा सका",
                    fallbackActionMessage = "Could not remove member.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 1,
                    defaultStepLabelEn = "removing member",
                    defaultStepLabelHi = "सदस्य को हटाना",
                    defaultPath = "organisations/$orgId/members/$targetUid",
                    defaultOperation = OperationType.DELETE
                )
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not remove member."))
            }
    }
}

fun SchoolViewModel.createInviteCode(
    presetRole: OrgRole,
    allSchools: Boolean,
    schoolIds: List<String>,
    permissions: MemberPermissions,
    expiresInHours: Int,
    onCreated: (CloudInviteCode) -> Unit = {}
) {
    val state = uiState.value
    val orgName = state.activeOrg?.name ?: return
    val roleGuard = OrgAccessEvaluator.canAssignRole(state.accessProfile, presetRole)
    if (roleGuard != null) {
        emitMessage(roleGuard)
        return
    }
    val safePerms = com.example.domain.SavedRoleValidator.sanitizePermissions(permissions, state.isOwner)
    viewModelScope.launch {
        orgRepo.createInviteCode(
            orgId = orgId,
            orgName = orgName,
            presetRole = presetRole,
            allSchools = allSchools,
            schoolIds = schoolIds,
            permissions = safePerms,
            expiresInHours = expiresInHours
        ).onSuccess { created ->
            emitMessage("Created one-time invite code: ${created.code}")
            onCreated(created)
        }.onFailure { err ->
            _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                error = err,
                actionTitleEn = "Could not create invite code",
                actionTitleHi = "आमंत्रण कोड नहीं बनाया जा सका",
                fallbackActionMessage = "Could not create invite code.",
                defaultStepIndex = 1,
                defaultTotalSteps = 1,
                defaultStepLabelEn = "creating invite code",
                defaultStepLabelHi = "आमंत्रण कोड बनाना",
                defaultPath = "organisations/$orgId/inviteCodes",
                defaultOperation = OperationType.CREATE
            )
            emitMessage(friendlyFirestoreErrorMessage(err, "Could not create invite code."))
        }
    }
}

fun SchoolViewModel.deleteInviteCode(inviteCode: String) {
    viewModelScope.launch {
        orgRepo.deleteInviteCode(orgId, inviteCode)
            .onSuccess { emitMessage("Revoked invite code $inviteCode") }
            .onFailure { err ->
                _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not revoke invite code",
                    actionTitleHi = "आमंत्रण कोड रद्द नहीं किया जा सका",
                    fallbackActionMessage = "Could not revoke invite code.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 1,
                    defaultStepLabelEn = "revoking invite code",
                    defaultStepLabelHi = "आमंत्रण कोड रद्द करना",
                    defaultPath = "organisations/$orgId/inviteCodes/$inviteCode",
                    defaultOperation = OperationType.DELETE
                )
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not revoke invite code."))
            }
    }
}

fun SchoolViewModel.completeTeacherProfile(
    name: String,
    mobile: String,
    photoBase64: String,
    requestedSubjects: List<String>,
    requestedClasses: List<String>,
    onCompleted: () -> Unit = {}
) {
    val currentMember = uiState.value.currentMember
    val assignedSchoolIds = when {
        currentMember == null -> emptyList()
        currentMember.allSchools -> uiState.value.schoolDocIdByLongId.values.toList()
        else -> currentMember.schools
    }
    val wasAlreadyCompleted = currentMember?.teacherProfileCompleted == true
    viewModelScope.launch {
        orgRepo.completeTeacherProfile(
            orgId = orgId,
            name = name,
            mobile = mobile,
            photoBase64 = photoBase64,
            requestedSubjects = requestedSubjects,
            requestedClasses = requestedClasses,
            assignedSchoolIds = assignedSchoolIds,
            wasAlreadyCompleted = wasAlreadyCompleted
        ).onSuccess {
            emitMessage("Teacher profile saved")
            onCompleted()
        }.onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Could not save teacher profile."))
        }
    }
}

// -------------------------------------------------------------------------
// PHASE 4: TEACHERS, PERIOD STRUCTURE, ASSIGNMENTS & SUBJECT RULES
// -------------------------------------------------------------------------
fun SchoolViewModel.saveTeacher(
    teacher: TeacherProfile,
    isUpdate: Boolean,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (!uiState.value.canEdit(AppModule.TEACHERS)) {
        onResult(false, "You do not have edit access to Teachers and assignments.")
        return
    }
    val res = teachersSetupRepo.saveTeacher(orgId, teacher, isUpdate)
    res.onSuccess { savedId ->
        val updatedTeachers = uiState.value.teachers.filterNot { it.id == savedId } + teacher.copy(id = savedId)
        syncTeacherScopesAndClassTeachers(updatedTeachers, uiState.value.classAssignments)
        emitMessage(if (isUpdate) "Updated teacher '${teacher.name.trim()}'" else "Added teacher '${teacher.name.trim()}'")
        onResult(true, null)
    }.onFailure { err ->
        val msg = friendlyFirestoreErrorMessage(err, "Could not save teacher.")
        emitMessage(msg)
        onResult(false, msg)
    }
}

fun SchoolViewModel.syncTeacherMemberToDirectory(member: CloudMember) {
    if (!uiState.value.canEdit(AppModule.TEACHERS)) {
        emitMessage("You do not have edit access to Teachers and assignments.")
        return
    }
    val state = uiState.value
    val docId = TeachersAndSetupRepository.makeMemberTeacherDocId(member.uid)
    val exists = state.teachers.any { it.id == docId }
    val schoolIds = if (member.allSchools) {
        state.schoolDocIdByLongId.values.toList()
    } else {
        member.schools
    }
    val profile = TeacherProfile(
        id = docId,
        name = member.name.ifBlank { member.email.substringBefore("@") },
        mobile = member.mobile,
        email = member.email,
        photoBase64 = member.teacherPhotoBase64,
        subjects = member.requestedSubjects,
        schoolIds = schoolIds,
        maxPeriodsPerDay = TeacherSetupValidator.DEFAULT_MAX_PERIODS_PER_DAY,
        maxConsecutivePeriods = TeacherSetupValidator.DEFAULT_MAX_CONSECUTIVE_PERIODS,
        weeklyOffDays = emptyList(),
        active = true,
        linkedMemberUid = member.uid
    )
    saveTeacher(profile, isUpdate = exists)
}

fun SchoolViewModel.setTeacherActive(teacher: TeacherProfile, active: Boolean) {
    if (!uiState.value.canEdit(AppModule.TEACHERS)) {
        emitMessage("You do not have edit access to Teachers and assignments.")
        return
    }
    teachersSetupRepo.setTeacherActive(orgId, teacher.id, teacher.name, active)
        .onSuccess {
            emitMessage(if (active) "Activated ${teacher.name}" else "Deactivated ${teacher.name}")
        }
        .onFailure { err ->
            emitMessage(friendlyFirestoreErrorMessage(err, "Could not update teacher status."))
        }
}

fun SchoolViewModel.deleteTeacher(
    teacher: TeacherProfile,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    confirmHardDeleteTeacher(teacher, onResult)
}

fun SchoolViewModel.savePeriodStructure(
    structure: SchoolPeriodStructure,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TEACHERS)) {
        onResult(false, "You do not have edit access to Teachers and assignments.")
        return
    }
    val existsInCloud = structure.schoolId in state.periodStructuresBySchool
    teachersSetupRepo.savePeriodStructure(orgId, structure, existsInCloud)
        .onSuccess {
            val patchedStructures = state.periodStructuresBySchool + (structure.schoolId to structure)
            scheduleChildSummarySyncForSchool(
                schoolDocId = structure.schoolId,
                trigger = com.example.domain.ChildSummaryTrigger.TIMETABLE,
                stateOverride = state.copy(periodStructuresBySchool = patchedStructures)
            )
            val schoolName = state.schoolNameByDocId(structure.schoolId)
            emitMessage("Saved period structure for $schoolName (${structure.totalTeachingPeriodsPerWeek()} periods/week)")
            onResult(true, null)
        }
        .onFailure { err ->
            val msg = err.message ?: friendlyFirestoreErrorMessage(err, "Could not save period structure.")
            emitMessage(msg)
            onResult(false, msg)
        }
}

fun SchoolViewModel.saveClassAssignment(
    assignment: ClassSectionAssignment,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TEACHERS)) {
        onResult(false, "You do not have edit access to Teachers and assignments.")
        return
    }
    val docId = assignment.id.ifBlank {
        TeachersAndSetupRepository.makeAssignmentDocId(assignment.schoolId, assignment.className, assignment.section)
    }
    val existsInCloud = state.classAssignments.any { it.id == docId }
    val savedAssignment = assignment.copy(id = docId)
    teachersSetupRepo.saveClassAssignment(orgId, savedAssignment, existsInCloud)
        .onSuccess {
            val updatedAssignments = state.classAssignments.filterNot { it.id == docId } + savedAssignment
            syncTeacherScopesAndClassTeachers(state.teachers, updatedAssignments, onlySchoolId = assignment.schoolId)
            emitMessage("Saved assignments for ${assignment.classSectionLabel}")
            onResult(true, null)
        }
        .onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Could not save class assignments.")
            emitMessage(msg)
            onResult(false, msg)
        }
}

fun SchoolViewModel.saveSubjectRule(
    rule: SubjectRule,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.canEdit(AppModule.TEACHERS)) {
        onResult(false, "You do not have edit access to Teachers and assignments.")
        return
    }
    val docId = rule.id.ifBlank {
        TeachersAndSetupRepository.makeSubjectRuleDocId(rule.schoolId, rule.subjectName)
    }
    val existsInCloud = state.subjectRules.any { it.id == docId }
    teachersSetupRepo.saveSubjectRule(orgId, rule.copy(id = docId), existsInCloud)
        .onSuccess {
            emitMessage("Saved rule for ${rule.subjectName}")
            onResult(true, null)
        }
        .onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Could not save subject rule.")
            emitMessage(msg)
            onResult(false, msg)
        }
}

fun SchoolViewModel.leaveOrganisation(onLeft: () -> Unit) {
    val state = uiState.value
    val guardError = OrgAccessEvaluator.canLeaveOrganisation(
        member = state.accessProfile,
        allActiveMembers = state.orgMembers.map { it.toAccessProfile() }
    )
    if (guardError != null) {
        emitMessage(guardError)
        return
    }
    viewModelScope.launch {
        orgRepo.leaveOrganisation(orgId)
            .onSuccess {
                emitMessage("Left ${state.activeOrg?.name ?: "organisation"}")
                onLeft()
            }
            .onFailure { emitMessage(friendlyFirestoreErrorMessage(it, "Could not leave organisation.")) }
    }
}

fun SchoolViewModel.transferOwnership(
    targetMember: CloudMember,
    typedOrgCode: String = "",
    onTransferred: () -> Unit = {}
) {
    val state = uiState.value
    val org = state.activeOrg ?: return
    val effectiveTypedCode = typedOrgCode.ifBlank { org.code }
    val checklist = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
        actor = state.accessProfile,
        target = targetMember.toAccessProfile(),
        typedCode = effectiveTypedCode,
        expectedOrgCode = org.code
    )
    if (!checklist.canConfirmTransfer) {
        emitMessage(checklist.errorMessage ?: "Could not transfer ownership.")
        return
    }
    viewModelScope.launch {
        orgRepo.transferOwnership(org, targetMember, effectiveTypedCode)
            .onSuccess {
                emitMessage("Transferred ownership to ${targetMember.name}. You are now Former Owner.")
                onTransferred()
            }
            .onFailure { err ->
                _membersActionErrorDialog.value = buildMembersActionErrorDialogState(
                    error = err,
                    actionTitleEn = "Could not transfer school ownership",
                    actionTitleHi = "स्कूल स्वामित्व स्थानांतरित नहीं हो सका",
                    fallbackActionMessage = "Could not transfer ownership.",
                    defaultStepIndex = 1,
                    defaultTotalSteps = 1,
                    defaultStepLabelEn = "transferring school ownership",
                    defaultStepLabelHi = "स्कूल स्वामित्व स्थानांतरित करना",
                    defaultPath = "organisations/${org.id}",
                    defaultOperation = OperationType.UPDATE
                )
                emitMessage(friendlyFirestoreErrorMessage(err, "Could not transfer ownership."))
            }
    }
}

fun SchoolViewModel.resetDeleteOrgBackupFlag() {
    _deleteOrgBackupExported.value = false
    _deleteOrgState.value = DeleteOrgUiState()
}

fun SchoolViewModel.clearDeleteOrgError() {
    _deleteOrgState.value = _deleteOrgState.value.copy(errorMessage = null, technicalErrorLine = null)
}

fun SchoolViewModel.deleteOrganisation(typedCode: String, onDeleted: () -> Unit) {
    if (_deleteOrgState.value.isDeleting) return
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val org = state.activeOrg
    if (org == null) {
        val msg = suiteUiStr(isHindi, "सक्रिय संस्थान नहीं मिला।", "Active organisation not found.")
        _deleteOrgState.value = DeleteOrgUiState(errorMessage = msg)
        emitMessage(msg)
        return
    }
    val guardError = OrgAccessEvaluator.canDeleteOrganisation(
        actor = state.accessProfile,
        typedCode = typedCode,
        expectedOrgCode = org.code,
        backupExported = _deleteOrgBackupExported.value,
        isHindi = isHindi
    )
    if (guardError != null) {
        _deleteOrgState.value = DeleteOrgUiState(errorMessage = guardError)
        emitMessage(guardError)
        return
    }
    viewModelScope.launch {
        _deleteOrgState.value = DeleteOrgUiState(
            isDeleting = true,
            stepIndex = 1,
            totalSteps = 5,
            stepLabelEn = "Starting organisation deletion…",
            stepLabelHi = "संस्थान डिलीट प्रक्रिया शुरू हो रही है…"
        )
        orgRepo.deleteOrganisation(org) { progress ->
            _deleteOrgState.value = DeleteOrgUiState(
                isDeleting = true,
                stepIndex = progress.stepIndex,
                totalSteps = progress.totalSteps,
                stepLabelEn = progress.labelEn,
                stepLabelHi = progress.labelHi
            )
        }
            .onSuccess {
                _deleteOrgState.value = DeleteOrgUiState()
                emitMessage(
                    suiteUiFmt(isHindi, "संस्थान '{0}' हमेशा के लिए डिलीट हो गया।", "Deleted organisation '{0}'", org.name)
                )
                onDeleted()
            }
            .onFailure { err ->
                val details = buildSyncErrorDetails(
                    exception = err,
                    fallback = suiteUiStr(isHindi, "संस्थान डिलीट नहीं हो सका।", "Could not delete organisation."),
                    isHindi = isHindi
                )
                _deleteOrgState.value = DeleteOrgUiState(
                    isDeleting = false,
                    errorMessage = details.friendlyMessage,
                    technicalErrorLine = details.technicalLine.takeIf { it.isNotBlank() }
                )
                emitMessage(
                    friendlyFirestoreErrorMessage(
                        err,
                        suiteUiStr(isHindi, "संस्थान डिलीट नहीं हो सका।", "Could not delete organisation."),
                        isHindi = isHindi
                    )
                )
            }
    }
}

// -------------------------------------------------------------------------
// PHASE 2: IDEMPOTENT LOCAL ROOM -> CLOUD MIGRATION
// -------------------------------------------------------------------------
fun SchoolViewModel.uploadLocalRoomDataToCloud() {
    if (_migrationProgress.value.isRunning) return
    viewModelScope.launch {
        _migrationProgress.value = MigrationProgress(
            isRunning = true,
            completedSteps = 0,
            totalSteps = 1,
            statusText = "Reading this phone's local database…"
        )
        val snapshot = withContext(Dispatchers.IO) { localRepo.getFullBackupSnapshot() }
        if (snapshot.schools.isEmpty() && snapshot.students.isEmpty()) {
            _migrationProgress.value = MigrationProgress(
                isRunning = false,
                finished = true,
                statusText = "No local data found on this phone to upload."
            )
            return@launch
        }
        val result = academicRepo.uploadLocalBackupToOrganisation(
            orgId = orgId,
            snapshot = snapshot,
            existingSchoolDocIds = schoolRecordsByLongId.values.map { it.docId }.toSet(),
            existingStudentDocIds = studentDocIdByLongId.values.map { it.first }.toSet(),
            existingMarkDocIds = existingMarkDocIds,
            existingCoDocIds = existingCoDocIds,
            existingTermInfoDocIds = existingTermInfoDocIds,
            onProgress = { done, total, status ->
                _migrationProgress.value = MigrationProgress(
                    isRunning = done < total,
                    completedSteps = done,
                    totalSteps = total.coerceAtLeast(1),
                    statusText = status
                )
            }
        )
        result.onSuccess { summary ->
            _migrationProgress.value = MigrationProgress(
                isRunning = false,
                completedSteps = _migrationProgress.value.totalSteps.coerceAtLeast(1),
                totalSteps = _migrationProgress.value.totalSteps.coerceAtLeast(1),
                statusText = summary,
                finished = true
            )
            emitMessage(summary)
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(err, "Upload paused or failed. You can safely run it again.")
            _migrationProgress.value = _migrationProgress.value.copy(
                isRunning = false,
                error = msg
            )
            emitMessage(msg)
        }
    }
}

fun SchoolViewModel.resetMigrationProgress() {
    _migrationProgress.value = MigrationProgress()
}

fun SchoolViewModel.createOrgAliasCode(
    onDone: (Result<String>) -> Unit = {}
) {
    val state = uiState.value
    val isHindi = state.phase10HindiLabels
    val org = state.activeOrg
    if (org == null) {
        val err = IllegalStateException(suiteUiStr(isHindi, "सक्रिय संस्थान नहीं मिला।", "Active organisation not found."))
        onDone(Result.failure(err))
        return
    }
    viewModelScope.launch {
        val result = orgRepo.createOrgAliasCode(org)
        result.onSuccess { displayAlias ->
            emitMessage(
                suiteUiFmt(isHindi, "नया छोटा स्कूल कोड तैयार: {0}", "Short school code created: {0}", displayAlias)
            )
        }.onFailure { err ->
            val msg = friendlyFirestoreErrorMessage(
                err,
                suiteUiStr(isHindi, "छोटा स्कूल कोड नहीं बन सका। कृपया पुनः प्रयास करें।", "Could not create a short school code. Please try again.")
            )
            emitMessage(msg)
        }
        onDone(result)
    }
}


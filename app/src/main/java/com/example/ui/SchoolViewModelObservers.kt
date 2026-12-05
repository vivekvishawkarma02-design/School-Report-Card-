package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudInviteCode
import com.example.data.cloud.CloudJoinRequest
import com.example.data.cloud.CloudMarkRecord
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudCertificatesCashBookEnquirySnapshot
import com.example.data.cloud.CloudExamsStockTransportSnapshot
import com.example.data.cloud.CloudSalarySnapshot
import com.example.data.cloud.CloudSessionBackupSnapshot
import com.example.data.cloud.CloudDiaryBirthdaysSnapshot
import com.example.data.cloud.CloudRemarksPtmGateSnapshot
import com.example.data.cloud.CloudTeachersSetupSnapshot
import com.example.data.cloud.CloudLeavesSubsSnapshot
import com.example.data.cloud.CloudTeacherAttendanceSnapshot
import com.example.data.cloud.CloudStudentAttendanceSnapshot
import com.example.data.cloud.CloudFeesSnapshot
import com.example.data.cloud.CloudSavedRole
import com.example.data.cloud.CloudSchoolAcademicSnapshot
import com.example.data.cloud.CloudSchoolsSnapshot
import com.example.data.cloud.CloudSignaturesSnapshot
import com.example.data.cloud.CloudTimetableSnapshot
import com.example.data.cloud.FirestoreProvider
import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberStatus
import com.example.domain.OfflineSyncEngine
import com.example.domain.OrgAccessEvaluator
import com.example.domain.DiaryBirthdayAccessEvaluator
import com.example.domain.TeacherWorkloadAccessEvaluator
import com.example.domain.ServerMarkObservation
import com.example.domain.StudentAttendanceAccessEvaluator
import com.example.domain.SubstitutionEngine
import com.example.domain.TimetableEngine
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
internal fun SchoolViewModel.startObservers() {
    // 1. Connectivity (+ flush any offline-queued Play purchase verifications when back online)
    viewModelScope.launch {
        connectivityMonitor.isOnline.collect { online ->
            _isOnline.value = online
            if (online) {
                flushPendingSubscriptionVerifications()
            }
        }
    }

    // 2. Own member doc (detects revocation OR access reduction on reconnect & clears removed local cache)
    viewModelScope.launch {
        _observerRestartTick
            .flatMapLatest {
                orgRepo.observeOwnMemberWithMeta(orgId, currentUserId)
                    .catch { e ->
                        val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                        if (cause != null) {
                            handleFirestoreError(cause, OperationType.GET, "organisations/$orgId/members/$currentUserId")
                            if (cause.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                handleAccessRevokedAndWipeCache()
                            }
                            return@catch
                        }
                        if (e is CancellationException) throw e
                    }
            }
            .collect { meta ->
                val member = meta.member
                val newProfile = member?.toAccessProfile()
                _ownMember.value = member

                if (member != null) {
                    val merged = com.example.domain.RewardedLadderEngine.mergeMonotonic(
                        _localRewardedState.value,
                        member.toRewardedAdFreeState()
                    )
                    _localRewardedState.value = merged
                    offlinePrefs.saveCachedRewardedAdFreeState(currentUserId, orgId, merged)
                }

                if (member != null && member.memberStatus == MemberStatus.ACTIVE) {
                    if (!seenActiveMemberOnce) {
                        seenActiveMemberOnce = true
                        orgRepo.touchLastActive(orgId)
                    }
                    _isInitialized.value = true

                    if (!meta.isFromCache) {
                        val prev = previousConfirmedProfile
                        if (prev != null && OfflineSyncEngine.detectAccessReduction(prev, newProfile)) {
                            previousConfirmedProfile = newProfile
                            handleAccessReducedAndWipeCache()
                        } else {
                            previousConfirmedProfile = newProfile
                        }
                    } else if (previousConfirmedProfile == null) {
                        previousConfirmedProfile = newProfile
                    }
                } else if (
                    (!meta.isFromCache && seenActiveMemberOnce) ||
                    (member != null && member.memberStatus != MemberStatus.ACTIVE)
                ) {
                    handleAccessRevokedAndWipeCache()
                }
            }
    }

    // 3. Organisation doc
    viewModelScope.launch {
        _observerRestartTick
            .flatMapLatest {
                orgRepo.observeOrganisation(orgId)
                    .catch { e ->
                        val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                        if (cause != null) {
                            handleFirestoreError(cause, OperationType.GET, "organisations/$orgId")
                            if (cause.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                                handleAccessRevokedAndWipeCache()
                            }
                            return@catch
                        }
                        if (e is CancellationException) throw e
                    }
            }
            .collect { org ->
                _orgState.value = org
                if (org != null) {
                    val domainSub = org.subscription.toDomain()
                    offlinePrefs.setCachedOrgSubscription(orgId, domainSub)
                    if (domainSub.suppressesAllAds) {
                        com.example.ads.AdMobController.clearPreloadedAds()
                    }
                    if (!sessionInitializedFromOrg) {
                        sessionInitializedFromOrg = true
                        _filter.value = _filter.value.copy(session = org.settings.currentSession)
                    }
                }
            }
    }

    // 3b. Phase 16A: Remote ads config + server clock offset + live ad-free countdown tick
    viewModelScope.launch {
        orgRepo.observeRemoteAdsConfig().collect { cfg ->
            _remoteAdsConfig.value = cfg
        }
    }
    viewModelScope.launch {
        val offset = orgRepo.syncServerClockOffset(currentUserId)
        if (offset != null) {
            offlinePrefs.setLastKnownServerOffsetMs(offset)
            _serverClockOffsetMs.value = offset
            _adsClockTickMs.value = System.currentTimeMillis()
        }
    }
    viewModelScope.launch {
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            _adsClockTickMs.value = System.currentTimeMillis()
        }
    }

    // 4. Allowed schools (scoped strictly to current member's access profile)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudSchoolsSnapshot())
                } else {
                    academicRepo.observeAllowedSchools(orgId, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schools")
                                emit(CloudSchoolsSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                schoolRecordsByLongId = snap.schools.associateBy { it.stableId }
                _schoolsSnapshot.value = snap
                val currentId = _filter.value.schoolId
                if (snap.schools.isNotEmpty() && snap.schools.none { it.stableId == currentId }) {
                    val first = snap.schools.firstOrNull { it.active } ?: snap.schools.first()
                    _filter.value = _filter.value.copy(
                        schoolId = first.stableId,
                        className = first.classes.firstOrNull()?.name.orEmpty(),
                        selectedStudentId = null
                    )
                }
            }
    }

    // 5. Active school's academic subcollections (students, marks, markEditLogs, coScholastic, termInfo)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _schoolsSnapshot.map { it.schools },
            _filter.map { it.schoolId },
            _teacherAttendanceSnapshot.map {
                StudentAttendanceAccessEvaluator.hasAnyClassTeacherSection(it.ownTeacherScope) ||
                    DiaryBirthdayAccessEvaluator.hasAnyTeacherDiaryAssignment(it.ownTeacherScope)
            }
        ) { tick, profile, schools, selectedSchoolId, isCt ->
            val targetSchool = schools.firstOrNull { it.stableId == selectedSchoolId }
                ?: schools.firstOrNull { it.active }
                ?: schools.firstOrNull()
            AcademicObserverKey(tick, profile, targetSchool?.docId, isCt)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                val schoolDocId = key.schoolDocId
                if (profile == null || schoolDocId.isNullOrBlank() || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(null to CloudSchoolAcademicSnapshot())
                } else {
                    academicRepo.observeSchoolAcademicData(orgId, schoolDocId, profile, isClassTeacher = key.isClassTeacher)
                        .map { schoolDocId to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schools/$schoolDocId")
                                emit(schoolDocId to CloudSchoolAcademicSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (schoolDocId, snap) ->
                studentDocIdByLongId = snap.students.associate { it.entity.id to (it.docId to it.entity) }
                existingMarkValuesByDocId = snap.marks.associate { it.docId to it.entity.rawValue }
                existingMarkDocIds = existingMarkValuesByDocId.keys
                existingCoDocIds = snap.coScholastic.map { it.docId }.toSet()
                existingTermInfoDocIds = snap.termInfos.map { it.docId }.toSet()
                _academicSnapshot.value = snap

                if (!schoolDocId.isNullOrBlank()) {
                    evaluateMarkConflicts(schoolDocId, snap.marks)
                }
            }
    }

    // 6. Members, Join Requests, Invite Codes & Saved Roles (ONLY if allowed to view Members)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember) { tick, member ->
            val p = member?.toAccessProfile()
            tick to (p != null && (OrgAccessEvaluator.isOwner(p) || OrgAccessEvaluator.canViewModule(p, AppModule.MEMBERS)))
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, canViewMembers) ->
                if (!canViewMembers) {
                    flowOf(
                        Pair(
                            Triple(emptyList<CloudMember>(), emptyList<CloudJoinRequest>(), emptyList<CloudInviteCode>()),
                            emptyList<CloudSavedRole>()
                        )
                    )
                } else {
                    combine(
                        orgRepo.observeOrgMembers(orgId).catch { handleListenerError(it, "members"); emit(emptyList()) },
                        orgRepo.observeJoinRequests(orgId).catch { handleListenerError(it, "joinRequests"); emit(emptyList()) },
                        orgRepo.observeInviteCodes(orgId).catch { handleListenerError(it, "inviteCodes"); emit(emptyList()) },
                        orgRepo.observeSavedRoles(orgId).catch { handleListenerError(it, "savedRoles"); emit(emptyList()) }
                    ) { m, r, i, sr -> Pair(Triple(m, r, i), sr) }
                }
            }
            .collect { (core, roles) ->
                val loadedMembers = core.first
                _orgMembers.value = loadedMembers
                _joinRequests.value = core.second
                _inviteCodes.value = core.third
                _savedRoles.value = roles

                // One-time idempotent migration of legacy Firestore ADMIN member docs to OTHER ("Admin (old)")
                val ownProfile = _ownMember.value?.toAccessProfile()
                if (OrgAccessEvaluator.isOwner(ownProfile) &&
                    loadedMembers.any { it.role.trim().equals("ADMIN", ignoreCase = true) }
                ) {
                    viewModelScope.launch {
                        orgRepo.migrateLegacyAdminMembersIfNeeded(orgId, loadedMembers)
                    }
                }
            }
    }

    // 7. Audit Log (Owner ONLY)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember) { tick, member ->
            tick to OrgAccessEvaluator.isOwner(member?.toAccessProfile())
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, isOwner) ->
                if (!isOwner) flowOf(emptyList())
                else orgRepo.observeAuditLogs(orgId).catch { handleListenerError(it, "auditLog"); emit(emptyList()) }
            }
            .collect { _auditLogs.value = it }
    }

    // 7.5 Phase 15 Deleted Users tombstones (so preserved records render author as "deleted user")
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember) { tick, member ->
            tick to OrgAccessEvaluator.isActive(member?.toAccessProfile())
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, active) ->
                if (!active) flowOf(emptySet())
                else orgRepo.observeDeletedUserUids(orgId).catch { handleListenerError(it, "deletedUsers"); emit(emptySet()) }
            }
            .collect { _deletedUserUids.value = it }
    }

    // 8. Phase 4: Teachers, Period Structures, Class Assignments & Subject Rules
    // Active for AppModule.TEACHERS viewers/editors OR AppModule.TIMETABLE editors (for conflict checks)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                val canReadPhase4 = profile != null && (
                    OrgAccessEvaluator.canViewModule(profile, AppModule.TEACHERS) ||
                        OrgAccessEvaluator.canEditModule(profile, AppModule.TIMETABLE) ||
                        OrgAccessEvaluator.canViewModule(profile, AppModule.RESULT_ANALYSIS) ||
                        OrgAccessEvaluator.canViewModule(profile, AppModule.CLASS_DIARY)
                    )
                if (!canReadPhase4) {
                    flowOf(CloudTeachersSetupSnapshot())
                } else {
                    teachersSetupRepo.observeTeachersSetupData(orgId, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teachers")
                                emit(CloudTeachersSetupSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _teachersSetupSnapshot.value = snap
            }
    }

    // 9. Phase 5: Timetable Cells & Layout Mirror (strictly gated by AppModule.TIMETABLE)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.canViewModule(profile, AppModule.TIMETABLE)) {
                    flowOf(CloudTimetableSnapshot())
                } else {
                    timetableRepo.observeTimetable(orgId, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/timetableCells")
                                emit(CloudTimetableSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _timetableSnapshot.value = snap
                evaluateTimetableConflicts(snap)
            }
    }

    // 10. Phase 6: Teacher Leaves, Substitutions, Auto-Generate Undo Snapshots
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.canViewModule(profile, AppModule.TIMETABLE)) {
                    flowOf(CloudLeavesSubsSnapshot())
                } else {
                    leavesSubsRepo.observeLeavesAndSubsData(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teacherLeaves")
                                emit(CloudLeavesSubsSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _leavesSubsSnapshot.value = snap
                evaluateLeaveSubConflicts(snap)
            }
    }

    // 11. Phase 7: Teacher access scopes, own linked teacher profile, and teacher attendance
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudTeacherAttendanceSnapshot())
                } else {
                    teacherAttendanceRepo.observeTeacherAttendanceData(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teacherScopes")
                                emit(CloudTeacherAttendanceSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _teacherAttendanceSnapshot.value = snap
            }
    }

    // 12. Phase 7: Multi-school pending marks observer across all allowed schools
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _schoolsSnapshot.map { it.schools }
        ) { tick, profile, schools ->
            Triple(tick, profile, schools)
        }
            .distinctUntilChanged { a, b ->
                a.first == b.first && a.second == b.second && a.third.map { it.docId } == b.third.map { it.docId }
            }
            .flatMapLatest { (_, profile, schools) ->
                if (profile == null || schools.isEmpty() || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(emptyList())
                } else {
                    academicRepo.observeMultiSchoolPendingBundles(orgId, schools, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schools")
                                emit(emptyList())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { bundles ->
                _multiSchoolPendingBundles.value = bundles
            }
    }

    // 13. Phase 7: Auto-heal server-verified teacherScopes whenever Admin/Teachers-editor loads Phase 4 data
    viewModelScope.launch {
        combine(
            _ownMember.map { it?.toAccessProfile() },
            _teachersSetupSnapshot
        ) { profile, p4 -> profile to p4 }
            .collect { (profile, p4) ->
                if (profile == null) return@collect
                val canWriteScopes = OrgAccessEvaluator.isOwner(profile) ||
                    OrgAccessEvaluator.canEditModule(profile, AppModule.TEACHERS)
                if (!canWriteScopes || p4.teachers.isEmpty()) return@collect
                val derived = TeacherWorkloadAccessEvaluator.buildTeacherScopes(p4.teachers, p4.classAssignments)
                if (derived.isEmpty()) return@collect
                val sig = derived.entries.sortedBy { it.key }.joinToString("||") { (uid, s) ->
                    "$uid:${s.teacherId}:${s.assignedClassSectionSubjects.sorted().joinToString(",")}:${s.classTeacherSections.sorted().joinToString(",")}"
                }
                if (sig != lastSyncedScopeSignature) {
                    val existingScopes = _teacherAttendanceSnapshot.value.allTeacherScopes
                    val needsSync = derived.any { (uid, scope) ->
                        val ex = existingScopes[uid]
                        ex == null ||
                            ex.assignedClassSectionSubjects.toSet() != scope.assignedClassSectionSubjects.toSet() ||
                            ex.classTeacherSections.toSet() != scope.classTeacherSections.toSet()
                    }
                    if (needsSync) {
                        lastSyncedScopeSignature = sig
                        teacherAttendanceRepo.syncTeacherScopes(orgId, derived)
                    } else {
                        lastSyncedScopeSignature = sig
                    }
                }
            }
    }

    // 14. Phase 8: School calendars, daily student attendance sheets & edit logs
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }
        ) { tick, profile, scope ->
            Triple(tick, profile, scope)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, scope) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudStudentAttendanceSnapshot())
                } else {
                    studentAttendanceRepo.observeStudentAttendanceData(orgId, profile, scope, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/studentAttendance")
                                emit(CloudStudentAttendanceSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _studentAttendanceSnapshot.value = snap
            }
    }

    // 15. Phase 8: Latest-edit-wins student attendance conflict notices
    viewModelScope.launch {
        studentAttendanceRepo.conflictNotices.collect { notices ->
            _attendanceConflicts.value = notices
        }
    }

    // 16. Phase 9: Fee structures, overrides, receipts, sent logs, notices & audit logs
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }
        ) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudFeesSnapshot())
                } else {
                    phase9Repo.observeFeesData(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/feeReceipts")
                                emit(CloudFeesSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase9Snapshot.value = snap
            }
    }

    // 17. Phase 10: Certificates, Cash Book & Admission Enquiry
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }
        ) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudCertificatesCashBookEnquirySnapshot())
                } else {
                    phase10Repo.observeOfficeOpsData(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schoolCertificates")
                                emit(CloudCertificatesCashBookEnquirySnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase10Snapshot.value = snap
            }
    }

    // 18. Observe Phase 11 (Exams, Stock, Transport & teacher self-duties)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }
        ) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudExamsStockTransportSnapshot())
                } else {
                    phase11Repo.observeCampusOpsData(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/examSchedules")
                                emit(CloudExamsStockTransportSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase11Snapshot.value = snap
            }
    }

    // 13. Phase 12 Staff Salary (Owner-only by default; explicit grant for Admin; optional self-slips for Teachers)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudSalarySnapshot())
                } else {
                    phase12Repo.observeSalaryData(orgId, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/salaryMonthlyRecords")
                                emit(CloudSalarySnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase12Snapshot.value = snap
            }
    }

    // 14. Phase 14 New Session & Promotion, Bulk Import Logs, Backup Export Logs
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember.map { it?.toAccessProfile() }) { tick, profile ->
            tick to profile
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudSessionBackupSnapshot())
                } else {
                    phase14Repo.observeSessionBackupData(orgId, profile)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/sessionTransitions")
                                emit(CloudSessionBackupSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase14Snapshot.value = snap
            }
    }

    // 15. Phase 18 Class Diary & Birthdays
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }
        ) { tick, profile, scope ->
            Triple(tick, profile, scope)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, scope) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudDiaryBirthdaysSnapshot())
                } else {
                    phase18Repo.observeDiaryAndBirthdaysData(orgId, profile, scope)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/classDiaryEntries")
                                emit(CloudDiaryBirthdaysSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase18Snapshot.value = snap
            }
    }

    // 16. Phase 19: Student Remarks, Parent Meetings (PTM), Authorised Pickups, Gate Passes & Visitor Register
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }
        ) { tick, profile, scope ->
            Triple(tick, profile, scope)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, scope) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudRemarksPtmGateSnapshot())
                } else {
                    phase19Repo.observeRemarksPtmGateData(orgId, profile, scope)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/studentRemarks")
                                emit(CloudRemarksPtmGateSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _phase19Snapshot.value = snap
            }
    }

    // 19. Phase S1: Signatures and School Seal (cached in memory across all print actions)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() },
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }
        ) { tick, profile, scope ->
            Triple(tick, profile, scope)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, scope) ->
                if (profile == null || !OrgAccessEvaluator.isActive(profile)) {
                    flowOf(CloudSignaturesSnapshot())
                } else {
                    signatureRepo.observeSignatureData(orgId, profile, scope)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schoolSignatures")
                                emit(CloudSignaturesSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _signaturesSnapshot.value = snap
            }
    }
}

private fun SchoolViewModel.evaluateLeaveSubConflicts(snap: CloudLeavesSubsSnapshot) {
    val pendingEdits = offlinePrefs.loadPendingLeaveSubEdits(currentUserId, orgId)
    if (pendingEdits.isEmpty()) return
    val res = SubstitutionEngine.detectLeaveSubConflicts(
        pendingEdits = pendingEdits,
        confirmedLeaves = snap.leaves,
        confirmedSubstitutions = snap.substitutions,
        hasConfirmedServerSnapshot = snap.hasConfirmedServerSnapshot,
        currentUid = currentUserId
    )
    if (res.remainingPending.size != pendingEdits.size) {
        offlinePrefs.replacePendingLeaveSubEditsForOrg(currentUserId, orgId, res.remainingPending)
    }
    if (res.detectedConflicts.isNotEmpty()) {
        val merged = (_leaveSubConflicts.value + res.detectedConflicts)
            .distinctBy { "${it.kind}_${it.docId}_${it.winningSummary}_${it.yourSummary}" }
        _leaveSubConflicts.value = merged
    }
}

private fun SchoolViewModel.evaluateTimetableConflicts(snap: CloudTimetableSnapshot) {
    val pendingEdits = offlinePrefs.loadPendingTimetableEdits(currentUserId, orgId)
    if (pendingEdits.isEmpty()) return
    val res = TimetableEngine.detectTimetableCellConflicts(
        pendingEdits = pendingEdits,
        confirmedServerCells = snap.cells,
        hasAnyConfirmedSnapshot = snap.hasConfirmedServerSnapshot,
        currentUid = currentUserId
    )
    if (res.remainingPending.size != pendingEdits.size) {
        offlinePrefs.replacePendingTimetableEditsForOrg(currentUserId, orgId, res.remainingPending)
    }
    if (res.detectedConflicts.isNotEmpty()) {
        val merged = (_timetableConflicts.value + res.detectedConflicts)
            .distinctBy { "${it.cellId}_${it.winningSummary}_${it.yourSummary}" }
        _timetableConflicts.value = merged
    }
}

private fun SchoolViewModel.evaluateMarkConflicts(
    schoolDocId: String,
    cloudMarks: List<CloudMarkRecord>
) {
    val pendingEdits = offlinePrefs.loadPendingMarkEdits(currentUserId, orgId, schoolDocId)
    if (pendingEdits.isEmpty()) return
    val observations = cloudMarks.map { m ->
        ServerMarkObservation(
            markDocId = m.docId,
            studentDocId = m.studentDocId,
            rawValue = m.entity.rawValue,
            updatedByUid = m.updatedByUid,
            updatedByName = m.updatedByName,
            clientEditedAtMs = m.clientEditedAtMs,
            hasPendingWrites = m.hasPendingWrites,
            isFromCache = m.isFromCache
        )
    }
    val res = OfflineSyncEngine.detectMarkConflicts(
        pendingEdits = pendingEdits,
        serverMarks = observations,
        currentUid = currentUserId
    )
    if (res.remainingPending.size != pendingEdits.size) {
        offlinePrefs.replacePendingMarkEditsForSchool(currentUserId, orgId, schoolDocId, res.remainingPending)
    }
    if (res.detectedConflicts.isNotEmpty()) {
        val existing = _markConflicts.value
        val merged = (existing + res.detectedConflicts)
            .distinctBy { "${it.markDocId}_${it.winningValue}_${it.yourValue}" }
        _markConflicts.value = merged
    }
}

private fun SchoolViewModel.handleAccessRevokedAndWipeCache() {
    if (_membershipRevoked.value) return
    _membershipRevoked.value = true
    viewModelScope.launch(Dispatchers.IO) {
        offlinePrefs.clearPendingMarkEditsForOrg(currentUserId, orgId)
        offlinePrefs.clearPendingTimetableEditsForOrg(currentUserId, orgId)
        offlinePrefs.clearPendingLeaveSubEditsForOrg(currentUserId, orgId)
        offlinePrefs.setLastSelectedOrgId(currentUserId, null)
        FirestoreProvider.resetLocalCacheAndReinit(appContext)
    }
}

private fun SchoolViewModel.handleAccessReducedAndWipeCache() {
    if (isResettingCache) return
    isResettingCache = true
    viewModelScope.launch {
        withContext(Dispatchers.IO) {
            FirestoreProvider.resetLocalCacheAndReinit(appContext)
        }
        _schoolsSnapshot.value = CloudSchoolsSnapshot()
        _academicSnapshot.value = CloudSchoolAcademicSnapshot()
        _teachersSetupSnapshot.value = CloudTeachersSetupSnapshot()
        _timetableSnapshot.value = CloudTimetableSnapshot()
        _leavesSubsSnapshot.value = CloudLeavesSubsSnapshot()
        _teacherAttendanceSnapshot.value = CloudTeacherAttendanceSnapshot()
        _multiSchoolPendingBundles.value = emptyList()
        _observerRestartTick.value += 1
        isResettingCache = false
        emitMessage("Your access was updated by the Owner. Cached data for removed access has been cleared.")
    }
}

fun SchoolViewModel.dismissConflictBanner() {
    _markConflicts.value = emptyList()
}

fun SchoolViewModel.dismissTimetableConflictBanner() {
    _timetableConflicts.value = emptyList()
}

fun SchoolViewModel.dismissLeaveSubConflictBanner() {
    _leaveSubConflicts.value = emptyList()
}

fun SchoolViewModel.retrySync() {
    if (!connectivityMonitor.isCurrentlyOnline()) {
        emitMessage("Still offline — changes are safely saved on this phone and will sync once online.")
        return
    }
    val retriedPhase4 = teachersSetupRepo.retrySync()
    val retriedPhase5 = timetableRepo.retrySync()
    val retriedPhase6 = leavesSubsRepo.retrySync()
    val retriedTeacherAtt = teacherAttendanceRepo.retrySync()
    val retriedStudentAtt = studentAttendanceRepo.retrySync()
    val retriedPhase9 = phase9Repo.retrySync()
    val retriedPhase10 = phase10Repo.retrySync()
    val retriedPhase11 = phase11Repo.retrySync()
    val retriedPhase12 = phase12Repo.retrySync()
    val retriedPhase14 = phase14Repo.retrySync()
    val retriedPhase18 = phase18Repo.retrySync()
    val retriedPhase19 = phase19Repo.retrySync()
    val retriedSigs = signatureRepo.retrySync()
    academicRepo.retrySync { msg ->
        emitMessage(
            if (retriedPhase4 || retriedPhase5 || retriedPhase6 || retriedTeacherAtt || retriedStudentAtt || retriedPhase9 || retriedPhase10 || retriedPhase11 || retriedPhase12 || retriedPhase14 || retriedPhase18 || retriedPhase19 || retriedSigs) {
                "Retrying pending sync…"
            } else {
                msg
            }
        )
    }
}

fun SchoolViewModel.clearSyncError() {
    academicRepo.clearSyncError()
    teachersSetupRepo.clearSyncError()
    timetableRepo.clearSyncError()
    leavesSubsRepo.clearSyncError()
    teacherAttendanceRepo.clearSyncError()
    studentAttendanceRepo.clearSyncError()
    phase9Repo.clearSyncError()
    phase10Repo.clearSyncError()
    phase11Repo.clearSyncError()
    phase12Repo.clearSyncError()
    phase14Repo.clearSyncError()
    phase18Repo.clearSyncError()
    phase19Repo.clearSyncError()
    signatureRepo.clearSyncError()
}

private fun SchoolViewModel.handleListenerError(e: Throwable, sub: String) {
    val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
    if (cause != null) {
        handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/$sub")
        return
    }
    if (e is CancellationException) throw e
}

private data class AcademicObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val schoolDocId: String?,
    val isClassTeacher: Boolean
)

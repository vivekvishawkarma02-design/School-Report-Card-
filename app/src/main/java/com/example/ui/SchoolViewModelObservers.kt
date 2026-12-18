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
import kotlinx.coroutines.flow.emptyFlow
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
                    if (member.orgRole == com.example.domain.OrgRole.OWNER && !initialOwnerPlanFetched) {
                        initialOwnerPlanFetched = true
                        viewModelScope.launch {
                            refreshSchoolPlanAndActiveCount(forceRemoteCount = false, notifyFeedback = false)
                        }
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
                    offlinePrefs.setLastActiveOrgIdAnyUser(orgId)
                    offlinePrefs.setCachedOrgSubscription(orgId, domainSub)
                    if (domainSub.suppressesAllAds) {
                        com.example.ads.AdMobController.clearPreloadedAds()
                    }
                    if (!sessionInitializedFromOrg) {
                        sessionInitializedFromOrg = true
                        val savedSession = offlinePrefs.getLastSelectedSession(currentUserId, orgId)
                        val resolvedSession = savedSession?.takeIf { it.isNotBlank() } ?: org.settings.currentSession
                        _filter.value = _filter.value.copy(session = resolvedSession)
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
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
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
                    val savedSchoolDocId = offlinePrefs.getLastSelectedSchoolDocId(currentUserId, orgId)
                    val restored = savedSchoolDocId?.let { savedId ->
                        snap.schools.firstOrNull { it.docId == savedId }
                    }
                    val first = restored ?: snap.schools.firstOrNull { it.active } ?: snap.schools.first()
                    _filter.value = _filter.value.copy(
                        schoolId = first.stableId,
                        className = first.classes.firstOrNull()?.name.orEmpty(),
                        selectedStudentId = null
                    )
                }
                if (snap.schools.size > 1 &&
                    _ownMember.value?.orgRole == com.example.domain.OrgRole.OWNER &&
                    _otherSchoolsActiveCounts.value.isEmpty()
                ) {
                    viewModelScope.launch {
                        refreshSchoolPlanAndActiveCount(forceRemoteCount = true, notifyFeedback = false)
                    }
                }
            }
    }

    // 5. Active school's academic subcollections:
    // students & marks (Home eager) + coScholastic & termInfo (lazy: CO_SCHOLASTIC_TERM) + markEditLogs (lazy: MARK_EDIT_LOGS, bounded 50)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            combine(_schoolsSnapshot.map { it.schools }, _filter.map { it.schoolId }) { s, id -> s to id },
            _teacherAttendanceSnapshot.map {
                StudentAttendanceAccessEvaluator.hasAnyClassTeacherSection(it.ownTeacherScope) ||
                    DiaryBirthdayAccessEvaluator.hasAnyTeacherDiaryAssignment(it.ownTeacherScope)
            }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules
                .map { (ModuleKey.CO_SCHOLASTIC_TERM in it) to (ModuleKey.MARK_EDIT_LOGS in it) }
                .distinctUntilChanged()
        ) { tick, profile, (schools, selectedSchoolId), isCt, (incCoTerm, incMarkLogs) ->
            val targetSchool = schools.firstOrNull { it.stableId == selectedSchoolId }
                ?: schools.firstOrNull { it.active }
                ?: schools.firstOrNull()
            AcademicObserverKey(tick, profile, targetSchool?.docId, isCt, incCoTerm, incMarkLogs)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                val schoolDocId = key.schoolDocId
                if (profile == null || schoolDocId.isNullOrBlank() || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(AcademicObserverEmission(null, false, false, CloudSchoolAcademicSnapshot()))
                } else {
                    academicRepo.observeSchoolAcademicData(
                        orgId = orgId,
                        schoolDocId = schoolDocId,
                        member = profile,
                        isClassTeacher = key.isClassTeacher,
                        includeCoScholasticAndTermInfo = key.includeCoScholasticAndTermInfo,
                        includeMarkEditLogs = key.includeMarkEditLogs
                    )
                        .map {
                            AcademicObserverEmission(
                                schoolDocId = schoolDocId,
                                includeCoTerm = key.includeCoScholasticAndTermInfo,
                                includeMarkLogs = key.includeMarkEditLogs,
                                snapshot = it
                            )
                        }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schools/$schoolDocId")
                                emit(
                                    AcademicObserverEmission(
                                        schoolDocId = schoolDocId,
                                        includeCoTerm = key.includeCoScholasticAndTermInfo,
                                        includeMarkLogs = key.includeMarkEditLogs,
                                        snapshot = CloudSchoolAcademicSnapshot()
                                    )
                                )
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (schoolDocId, incCoTerm, incMarkLogs, snap) ->
                val prev = _academicSnapshot.value
                val sameSchool = !schoolDocId.isNullOrBlank() &&
                    prev.students.firstOrNull()?.schoolDocId.let { it == null || it == schoolDocId }
                val effectiveSnap = if (sameSchool) {
                    snap.copy(
                        coScholastic = if (incCoTerm) snap.coScholastic else prev.coScholastic,
                        termInfos = if (incCoTerm) snap.termInfos else prev.termInfos,
                        markEditLogs = if (incMarkLogs) snap.markEditLogs else prev.markEditLogs,
                        hasMoreMarkEditLogs = if (incMarkLogs) snap.hasMoreMarkEditLogs else prev.hasMoreMarkEditLogs
                    )
                } else {
                    snap
                }
                studentDocIdByLongId = effectiveSnap.students.associate { it.entity.id to (it.docId to it.entity) }
                existingMarkValuesByDocId = effectiveSnap.marks.associate { it.docId to it.entity.rawValue }
                existingMarkDocIds = existingMarkValuesByDocId.keys
                existingCoDocIds = effectiveSnap.coScholastic.map { it.docId }.toSet()
                existingTermInfoDocIds = effectiveSnap.termInfos.map { it.docId }.toSet()
                _academicSnapshot.value = effectiveSnap

                if (incCoTerm) markModulesLoaded(ModuleKey.CO_SCHOLASTIC_TERM)
                if (incMarkLogs) markModulesLoaded(ModuleKey.MARK_EDIT_LOGS)
                if (!schoolDocId.isNullOrBlank()) {
                    evaluateMarkConflicts(schoolDocId, effectiveSnap.marks)
                }
            }
    }

    // 6a. Members & Join Requests (eager when allowed to view Members — Manage badge + Home Needs Attention)
    viewModelScope.launch {
        combine(_observerRestartTick, _ownMember) { tick, member ->
            val p = member?.toAccessProfile()
            tick to (p != null && (OrgAccessEvaluator.isOwner(p) || OrgAccessEvaluator.canViewModule(p, AppModule.MEMBERS)))
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, canViewMembers) ->
                if (!canViewMembers) {
                    flowOf(emptyList<CloudMember>() to emptyList<CloudJoinRequest>())
                } else {
                    combine(
                        orgRepo.observeOrgMembers(orgId).catch { handleListenerError(it, "members"); emit(emptyList()) },
                        orgRepo.observeJoinRequests(orgId).catch { handleListenerError(it, "joinRequests"); emit(emptyList()) }
                    ) { m, r -> m to r }
                }
            }
            .collect { (loadedMembers, reqs) ->
                _orgMembers.value = loadedMembers
                _joinRequests.value = reqs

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

    // 6b. Invite Codes & Saved Roles (lazy on ModuleKey.MEMBERS_ADMIN — Members & Manage Roles screens only)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { member ->
                val p = member?.toAccessProfile()
                p != null && (OrgAccessEvaluator.isOwner(p) || OrgAccessEvaluator.canViewModule(p, AppModule.MEMBERS))
            }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.MEMBERS_ADMIN in it }.distinctUntilChanged()
        ) { tick, canViewMembers, demanded ->
            Triple(tick, canViewMembers, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, canViewMembers, demanded) ->
                if (!canViewMembers) {
                    flowOf(emptyList<CloudInviteCode>() to emptyList<CloudSavedRole>())
                } else if (!demanded) {
                    // Preserve last loaded invites/savedRoles in memory; detach upstream listeners after grace period
                    emptyFlow()
                } else {
                    combine(
                        orgRepo.observeInviteCodes(orgId).catch { handleListenerError(it, "inviteCodes"); emit(emptyList()) },
                        orgRepo.observeSavedRoles(orgId).catch { handleListenerError(it, "savedRoles"); emit(emptyList()) }
                    ) { invites, roles -> invites to roles }
                }
            }
            .collect { (invites, roles) ->
                _inviteCodes.value = invites
                _savedRoles.value = roles
                if (moduleDemandRegistry.isActive(ModuleKey.MEMBERS_ADMIN)) {
                    markModulesLoaded(ModuleKey.MEMBERS_ADMIN)
                }
            }
    }

    // 7. Audit Log (Owner ONLY, lazy on ModuleKey.AUDIT_LOG — Members screen only)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { OrgAccessEvaluator.isOwner(it?.toAccessProfile()) }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.AUDIT_LOG in it }.distinctUntilChanged()
        ) { tick, isOwner, demanded ->
            Triple(tick, isOwner, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, isOwner, demanded) ->
                if (!isOwner) {
                    flowOf(emptyList())
                } else if (!demanded) {
                    // Preserve last loaded audit log in memory; detach upstream listener after grace period
                    emptyFlow()
                } else {
                    orgRepo.observeAuditLogs(orgId).catch { handleListenerError(it, "auditLog"); emit(emptyList()) }
                }
            }
            .collect {
                _auditLogs.value = it
                if (moduleDemandRegistry.isActive(ModuleKey.AUDIT_LOG)) {
                    markModulesLoaded(ModuleKey.AUDIT_LOG)
                }
            }
    }

    // 7.5 Deleted Users tombstones (lazy on ModuleKey.DELETED_USERS — detail/audit screens only)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { OrgAccessEvaluator.canUseMainSchoolApp(it?.toAccessProfile()) }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.DELETED_USERS in it }.distinctUntilChanged()
        ) { tick, active, demanded ->
            Triple(tick, active, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, active, demanded) ->
                if (!active) {
                    flowOf(emptySet())
                } else if (!demanded) {
                    // Preserve last loaded tombstones in memory; detach upstream listener after grace period
                    emptyFlow()
                } else {
                    orgRepo.observeDeletedUserUids(orgId).catch { handleListenerError(it, "deletedUsers"); emit(emptySet()) }
                }
            }
            .collect {
                _deletedUserUids.value = it
                if (moduleDemandRegistry.isActive(ModuleKey.DELETED_USERS)) {
                    markModulesLoaded(ModuleKey.DELETED_USERS)
                }
            }
    }

    // 8. Teachers, Period Structures, Class Assignments (Home eager) + Subject Rules (lazy: TIMETABLE_ADMIN)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.TIMETABLE_ADMIN in it }.distinctUntilChanged()
        ) { tick, profile, includeRules ->
            Triple(tick, profile, includeRules)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeRules) ->
                val canReadPhase4 = profile != null && (
                    OrgAccessEvaluator.canViewModule(profile, AppModule.TEACHERS) ||
                        OrgAccessEvaluator.canEditModule(profile, AppModule.TIMETABLE) ||
                        OrgAccessEvaluator.canViewModule(profile, AppModule.RESULT_ANALYSIS) ||
                        OrgAccessEvaluator.canViewModule(profile, AppModule.CLASS_DIARY)
                    )
                if (!canReadPhase4) {
                    flowOf(false to CloudTeachersSetupSnapshot())
                } else {
                    teachersSetupRepo.observeTeachersSetupData(
                        orgId = orgId,
                        member = profile,
                        includeSubjectRules = includeRules
                    )
                        .map { includeRules to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teachers")
                                emit(includeRules to CloudTeachersSetupSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeRules, snap) ->
                val prev = _teachersSetupSnapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _teachersSetupSnapshot.value = if (!includeRules && isActiveProfile) {
                    snap.copy(subjectRules = prev.subjectRules)
                } else {
                    snap
                }
                if (includeRules) markModulesLoaded(ModuleKey.TIMETABLE_ADMIN)
            }
    }

    // 9. Timetable Cells (Home eager) + Layout Mirror (lazy for Owners/Admins who already read periodStructures)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.TIMETABLE_ADMIN in it }.distinctUntilChanged()
        ) { tick, profile, isTimetableAdminDemanded ->
            val canReadPeriodStructures = profile != null && (
                OrgAccessEvaluator.canViewModule(profile, AppModule.TEACHERS) ||
                    OrgAccessEvaluator.canEditModule(profile, AppModule.TIMETABLE)
                )
            val includeLayouts = !canReadPeriodStructures || isTimetableAdminDemanded
            Triple(tick, profile, includeLayouts)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeLayouts) ->
                if (profile == null || !OrgAccessEvaluator.canViewModule(profile, AppModule.TIMETABLE)) {
                    flowOf(false to CloudTimetableSnapshot())
                } else {
                    timetableRepo.observeTimetable(orgId, profile, includeLayouts = includeLayouts)
                        .map { includeLayouts to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/timetableCells")
                                emit(includeLayouts to CloudTimetableSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeLayouts, snap) ->
                val prev = _timetableSnapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _timetableSnapshot.value = if (!includeLayouts && isActiveProfile) {
                    snap.copy(layoutsBySchool = prev.layoutsBySchool)
                } else {
                    snap
                }
                evaluateTimetableConflicts(snap)
            }
    }

    // 10. Teacher Leaves & Substitutions (Home eager) + Auto-Generate Undo Snapshots (lazy: TIMETABLE_ADMIN)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.TIMETABLE_ADMIN in it }.distinctUntilChanged()
        ) { tick, profile, includeUndo ->
            Triple(tick, profile, includeUndo)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeUndo) ->
                if (profile == null || !OrgAccessEvaluator.canViewModule(profile, AppModule.TIMETABLE)) {
                    flowOf(false to CloudLeavesSubsSnapshot())
                } else {
                    leavesSubsRepo.observeLeavesAndSubsData(
                        orgId = orgId,
                        member = profile,
                        currentUid = currentUserId,
                        includeUndoSnapshots = includeUndo
                    )
                        .map { includeUndo to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teacherLeaves")
                                emit(includeUndo to CloudLeavesSubsSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeUndo, snap) ->
                val prev = _leavesSubsSnapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _leavesSubsSnapshot.value = if (!includeUndo && isActiveProfile) {
                    snap.copy(undoSnapshots = prev.undoSnapshots)
                } else {
                    snap
                }
                evaluateLeaveSubConflicts(snap)
            }
    }

    // 11. Teacher access scopes & own linked teacher (Home eager) + teacherAttendance (lazy: TEACHER_ATTENDANCE / SALARY, current month bounded)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules
                .map { (ModuleKey.TEACHER_ATTENDANCE in it) || (ModuleKey.SALARY in it) }
                .distinctUntilChanged()
        ) { tick, profile, includeTeacherAtt ->
            Triple(tick, profile, includeTeacherAtt)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeTeacherAtt) ->
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(false to CloudTeacherAttendanceSnapshot())
                } else {
                    teacherAttendanceRepo.observeTeacherAttendanceData(
                        orgId = orgId,
                        member = profile,
                        currentUid = currentUserId,
                        includeTeacherAttendance = includeTeacherAtt
                    )
                        .map { includeTeacherAtt to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/teacherScopes")
                                emit(includeTeacherAtt to CloudTeacherAttendanceSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeTeacherAtt, snap) ->
                val prev = _teacherAttendanceSnapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _teacherAttendanceSnapshot.value = if (!includeTeacherAtt && isActiveProfile) {
                    snap.copy(teacherAttendanceRecords = prev.teacherAttendanceRecords)
                } else {
                    snap
                }
                if (includeTeacherAtt) markModulesLoaded(ModuleKey.TEACHER_ATTENDANCE)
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
                if (profile == null || schools.isEmpty() || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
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
                    "$uid:${s.teacherId}:${s.assignedClassSectionSubjects.sorted().joinToString(",")}:${s.assignedClassSubjects.sorted().joinToString(",")}:${s.classTeacherSections.sorted().joinToString(",")}"
                }
                if (sig != lastSyncedScopeSignature) {
                    val existingScopes = _teacherAttendanceSnapshot.value.allTeacherScopes
                    val needsSync = derived.any { (uid, scope) ->
                        val ex = existingScopes[uid]
                        ex == null ||
                            ex.assignedClassSectionSubjects.toSet() != scope.assignedClassSectionSubjects.toSet() ||
                            ex.assignedClassSubjects.toSet() != scope.assignedClassSubjects.toSet() ||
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

    // 14. School calendars & current-month student attendance (Home eager) + edit logs (lazy: STUDENT_ATTENDANCE_LOGS, bounded 50)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.STUDENT_ATTENDANCE_LOGS in it }.distinctUntilChanged()
        ) { tick, profile, scope, includeEditLogs ->
            StudentAttendanceObserverKey(tick, profile, scope, includeEditLogs)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(false to CloudStudentAttendanceSnapshot())
                } else {
                    studentAttendanceRepo.observeStudentAttendanceData(
                        orgId = orgId,
                        member = profile,
                        teacherScope = key.scope,
                        currentUid = currentUserId,
                        includeEditLogs = key.includeEditLogs
                    )
                        .map { key.includeEditLogs to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/studentAttendance")
                                emit(key.includeEditLogs to CloudStudentAttendanceSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeEditLogs, snap) ->
                val prev = _studentAttendanceSnapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _studentAttendanceSnapshot.value = if (!includeEditLogs && isActiveProfile) {
                    snap.copy(
                        attendanceEditLogs = prev.attendanceEditLogs,
                        hasMoreEditLogs = prev.hasMoreEditLogs
                    )
                } else {
                    snap
                }
                if (includeEditLogs) markModulesLoaded(ModuleKey.STUDENT_ATTENDANCE_LOGS)
                if (isActiveProfile && snap.schoolCalendars.isNotEmpty()) {
                    maybeRunDailyCalendarRefreshOnAppOpen()
                }
            }
    }

    // 15. Phase 8: Latest-edit-wins student attendance conflict notices
    viewModelScope.launch {
        studentAttendanceRepo.conflictNotices.collect { notices ->
            _attendanceConflicts.value = notices
        }
    }

    // 16. Fees: structures, overrides, receipts, sent logs (Home eager, bounded 200) + notices & audit logs (lazy: FEES_DETAIL, bounded 50)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.FEES_DETAIL in it }.distinctUntilChanged()
        ) { tick, profile, includeDetail ->
            Triple(tick, profile, includeDetail)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeDetail) ->
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(Pair(false, CloudFeesSnapshot()))
                } else {
                    phase9Repo.observeFeesData(
                        orgId = orgId,
                        member = profile,
                        currentUid = currentUserId,
                        includeNoticesAndAuditLogs = includeDetail
                    )
                        .map { includeDetail to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/feeReceipts")
                                emit(includeDetail to CloudFeesSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeDetail, snap) ->
                val prev = _phase9Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase9Snapshot.value = if (!includeDetail && isActiveProfile) {
                    snap.copy(
                        schoolNotices = prev.schoolNotices,
                        feeAuditLogs = prev.feeAuditLogs,
                        hasMoreFeeAuditLogs = prev.hasMoreFeeAuditLogs
                    )
                } else {
                    snap
                }
                if (includeDetail) markModulesLoaded(ModuleKey.FEES_DETAIL)
            }
    }

    // 17. Office Ops: Cash Book & Enquiry (Home eager) + Certificates & Cash Book Audit Logs (lazy)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules
                .map { (ModuleKey.CERTIFICATES in it) to (ModuleKey.CASH_BOOK_AUDIT in it) }
                .distinctUntilChanged()
        ) { tick, profile, (incCerts, incCbAudit) ->
            OfficeOpsObserverKey(tick, profile, incCerts, incCbAudit)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(Triple(false, false, CloudCertificatesCashBookEnquirySnapshot()))
                } else {
                    phase10Repo.observeOfficeOpsData(
                        orgId = orgId,
                        member = profile,
                        currentUid = currentUserId,
                        includeCertificates = key.includeCertificates,
                        includeCashBookAuditLogs = key.includeCashBookAuditLogs
                    )
                        .map { Triple(key.includeCertificates, key.includeCashBookAuditLogs, it) }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/schoolCertificates")
                                emit(Triple(key.includeCertificates, key.includeCashBookAuditLogs, CloudCertificatesCashBookEnquirySnapshot()))
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (incCerts, incCbAudit, snap) ->
                val prev = _phase10Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase10Snapshot.value = if (isActiveProfile) {
                    snap.copy(
                        certificates = if (incCerts) snap.certificates else prev.certificates,
                        cashBookAuditLogs = if (incCbAudit) snap.cashBookAuditLogs else prev.cashBookAuditLogs,
                        hasMoreCashBookAuditLogs = if (incCbAudit) snap.hasMoreCashBookAuditLogs else prev.hasMoreCashBookAuditLogs
                    )
                } else {
                    snap
                }
                if (incCerts) markModulesLoaded(ModuleKey.CERTIFICATES)
                if (incCbAudit) markModulesLoaded(ModuleKey.CASH_BOOK_AUDIT)
            }
    }

    // 18. Campus Ops: Exam Schedules/Duties & Transport Routes/Docs (Home eager) + Exam Rooms/Seatings, Stock, Transport Settings/Audit (lazy)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules
                .map { active ->
                    CampusOpsDemandFlags(
                        includeExamsDetail = ModuleKey.EXAMS_DETAIL in active,
                        includeStock = ModuleKey.STOCK in active,
                        includeTransportDetail = ModuleKey.TRANSPORT_DETAIL in active,
                        includeCashBookAuditLogs = ModuleKey.CASH_BOOK_AUDIT in active
                    )
                }
                .distinctUntilChanged()
        ) { tick, profile, flags ->
            CampusOpsObserverKey(tick, profile, flags)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                val flags = key.flags
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(CampusOpsDemandFlags() to CloudExamsStockTransportSnapshot())
                } else {
                    phase11Repo.observeCampusOpsData(
                        orgId = orgId,
                        member = profile,
                        currentUid = currentUserId,
                        includeExamsDetail = flags.includeExamsDetail,
                        includeStock = flags.includeStock,
                        includeTransportDetail = flags.includeTransportDetail,
                        includeCashBookAuditLogs = flags.includeCashBookAuditLogs
                    )
                        .map { flags to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/examSchedules")
                                emit(flags to CloudExamsStockTransportSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (flags, snap) ->
                val prev = _phase11Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase11Snapshot.value = if (isActiveProfile) {
                    snap.copy(
                        examRooms = if (flags.includeExamsDetail) snap.examRooms else prev.examRooms,
                        examSeatings = if (flags.includeExamsDetail) snap.examSeatings else prev.examSeatings,
                        stockTransactions = if (flags.includeStock) snap.stockTransactions else prev.stockTransactions,
                        transportSettings = if (flags.includeTransportDetail) snap.transportSettings else prev.transportSettings,
                        transportCashBookAuditLogs = if (flags.includeTransportDetail || flags.includeCashBookAuditLogs) {
                            snap.transportCashBookAuditLogs
                        } else {
                            prev.transportCashBookAuditLogs
                        }
                    )
                } else {
                    snap
                }
                if (flags.includeExamsDetail) markModulesLoaded(ModuleKey.EXAMS_DETAIL)
                if (flags.includeStock) markModulesLoaded(ModuleKey.STOCK)
                if (flags.includeTransportDetail) markModulesLoaded(ModuleKey.TRANSPORT_DETAIL)
            }
    }

    // 18b. M14 Transport Plan (per-vehicle entitlements): owner + Transport/Settings view staff only (never DRIVER/HELPER)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged()
        ) { tick, profile -> tick to profile }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                val canViewPlan = profile != null &&
                    OrgAccessEvaluator.canUseMainSchoolApp(profile) &&
                    (OrgAccessEvaluator.isOwner(profile) ||
                        profile.permissions.transport != com.example.domain.AccessLevel.NONE ||
                        profile.permissions.settings != com.example.domain.AccessLevel.NONE)
                if (!canViewPlan) {
                    flowOf(null)
                } else {
                    transportPlanRepo.observeTransportPlan(orgId)
                }
            }
            .distinctUntilChanged()
            .collect { plan ->
                val changed = _transportPlan.value != plan
                _transportPlan.value = plan
                if (changed) {
                    scheduleBusSummarySyncForAllSchoolsOnPlanChange()
                }
            }
    }

    // 18c. M14 Transport Plan activation request (owner-only)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged()
        ) { tick, profile -> tick to profile }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile) ->
                val isActiveOwner = profile != null &&
                    OrgAccessEvaluator.canUseMainSchoolApp(profile) &&
                    OrgAccessEvaluator.isOwner(profile)
                if (!isActiveOwner) {
                    flowOf(null)
                } else {
                    transportPlanRepo.observeTransportPlanRequest(orgId)
                }
            }
            .distinctUntilChanged()
            .collect { req ->
                _transportPlanRequest.value = req
            }
    }

    // 19. Staff Salary: monthly records / teacher own slips (Home eager) + full salary setup/advances/locks/audit (lazy: SALARY)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.SALARY in it }.distinctUntilChanged()
        ) { tick, profile, includeFullSalary ->
            Triple(tick, profile, includeFullSalary)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, includeFullSalary) ->
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(false to CloudSalarySnapshot())
                } else {
                    phase12Repo.observeSalaryData(
                        orgId = orgId,
                        member = profile,
                        includeFullSalaryModule = includeFullSalary
                    )
                        .map { includeFullSalary to it }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/salaryMonthlyRecords")
                                emit(includeFullSalary to CloudSalarySnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (includeFullSalary, snap) ->
                val prev = _phase12Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase12Snapshot.value = if (!includeFullSalary && isActiveProfile) {
                    snap.copy(
                        salaryRuleConfigs = prev.salaryRuleConfigs,
                        staffSalaryProfiles = prev.staffSalaryProfiles,
                        staffSalaryAdvances = prev.staffSalaryAdvances,
                        salaryMonthLocks = prev.salaryMonthLocks,
                        salaryAuditLogs = prev.salaryAuditLogs,
                        sharedTeachers = prev.sharedTeachers,
                        sharedTeacherAttendance = prev.sharedTeacherAttendance,
                        sharedTeacherLeaves = prev.sharedTeacherLeaves
                    )
                } else {
                    snap
                }
                if (includeFullSalary) markModulesLoaded(ModuleKey.SALARY)
            }
    }

    // 20. Session Promotion, Bulk Import Logs & Backup Export Logs (100% lazy: SESSION_BACKUP)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.SESSION_BACKUP in it }.distinctUntilChanged()
        ) { tick, profile, demanded ->
            Triple(tick, profile, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { (_, profile, demanded) ->
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(CloudSessionBackupSnapshot())
                } else if (!demanded) {
                    // Preserve previous snapshot in memory so reopening never flashes empty
                    emptyFlow()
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
                if (moduleDemandRegistry.isActive(ModuleKey.SESSION_BACKUP)) {
                    markModulesLoaded(ModuleKey.SESSION_BACKUP)
                }
            }
    }

    // 21. Class Diary & Birthdays: Birthdays (Home eager) + Diary history & non-class-teacher diary entries (lazy: DIARY)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.DIARY in it }.distinctUntilChanged()
        ) { tick, profile, scope, isDiaryDemanded ->
            val needDiaryEntries = isDiaryDemanded || (scope?.classTeacherSections?.isNotEmpty() == true)
            DiaryObserverKey(tick, profile, scope, needDiaryEntries, isDiaryDemanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(Triple(false, false, CloudDiaryBirthdaysSnapshot()))
                } else {
                    phase18Repo.observeDiaryAndBirthdaysData(
                        orgId = orgId,
                        member = profile,
                        teacherScope = key.scope,
                        includeDiaryEntries = key.includeDiaryEntries,
                        includeDiaryHistory = key.includeDiaryHistory
                    )
                        .map { Triple(key.includeDiaryEntries, key.includeDiaryHistory, it) }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/classDiaryEntries")
                                emit(Triple(key.includeDiaryEntries, key.includeDiaryHistory, CloudDiaryBirthdaysSnapshot()))
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (incEntries, incHistory, snap) ->
                val prev = _phase18Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase18Snapshot.value = if (isActiveProfile) {
                    snap.copy(
                        diaryEntries = if (incEntries) snap.diaryEntries else prev.diaryEntries,
                        diaryHistory = if (incHistory) snap.diaryHistory else prev.diaryHistory,
                        hasMoreDiaryHistory = if (incHistory) snap.hasMoreDiaryHistory else prev.hasMoreDiaryHistory
                    )
                } else {
                    snap
                }
                if (incHistory) markModulesLoaded(ModuleKey.DIARY)
            }
    }

    // 22. Remarks, PTM, Gate & Visitors: PTM (Home eager) + Remarks/Categories (lazy: REMARKS_PTM) + Pickups/Gate/Visitors (lazy: GATE_VISITOR)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules
                .map { (ModuleKey.REMARKS_PTM in it) to (ModuleKey.GATE_VISITOR in it) }
                .distinctUntilChanged()
        ) { tick, profile, scope, (incRemarks, incGate) ->
            RemarksGateObserverKey(tick, profile, scope, incRemarks, incGate)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(Triple(false, false, CloudRemarksPtmGateSnapshot()))
                } else {
                    phase19Repo.observeRemarksPtmGateData(
                        orgId = orgId,
                        member = profile,
                        teacherScope = key.scope,
                        includeRemarks = key.includeRemarks,
                        includeGateAndPickups = key.includeGateAndPickups
                    )
                        .map { Triple(key.includeRemarks, key.includeGateAndPickups, it) }
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/studentRemarks")
                                emit(Triple(key.includeRemarks, key.includeGateAndPickups, CloudRemarksPtmGateSnapshot()))
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { (incRemarks, incGate, snap) ->
                val prev = _phase19Snapshot.value
                val isActiveProfile = _ownMember.value?.toAccessProfile()?.let { OrgAccessEvaluator.canUseMainSchoolApp(it) } == true
                _phase19Snapshot.value = if (isActiveProfile) {
                    snap.copy(
                        studentRemarks = if (incRemarks) snap.studentRemarks else prev.studentRemarks,
                        remarkCategoryConfigs = if (incRemarks) snap.remarkCategoryConfigs else prev.remarkCategoryConfigs,
                        authorizedPickups = if (incGate) snap.authorizedPickups else prev.authorizedPickups,
                        gatePasses = if (incGate) snap.gatePasses else prev.gatePasses,
                        visitorEntries = if (incGate) snap.visitorEntries else prev.visitorEntries
                    )
                } else {
                    snap
                }
                if (incRemarks) markModulesLoaded(ModuleKey.REMARKS_PTM)
                if (incGate) markModulesLoaded(ModuleKey.GATE_VISITOR)
            }
    }

    // 23. Signatures and School Seal (100% lazy: SIGNATURE — cached in memory across print actions & screens)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            _teacherAttendanceSnapshot.map { it.ownTeacherScope }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.SIGNATURE in it }.distinctUntilChanged()
        ) { tick, profile, scope, demanded ->
            SignatureObserverKey(tick, profile, scope, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !OrgAccessEvaluator.canUseMainSchoolApp(profile)) {
                    flowOf(CloudSignaturesSnapshot())
                } else if (!key.demanded) {
                    // Preserve last loaded signatures in memory; detach upstream listener after grace period
                    emptyFlow()
                } else {
                    signatureRepo.observeSignatureData(orgId, profile, key.scope)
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
                if (moduleDemandRegistry.isActive(ModuleKey.SIGNATURE)) {
                    markModulesLoaded(ModuleKey.SIGNATURE)
                }
            }
    }

    // 24. Task R2: Owner-only Marksheet Register (100% lazy: MARKSHEET_REGISTER, bounded page size 50)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.MARKSHEET_REGISTER in it }.distinctUntilChanged()
        ) { tick, profile, demanded ->
            MarksheetRegisterObserverKey(tick, profile, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !com.example.domain.MarksheetRegisterAccessEvaluator.canViewRegister(profile)) {
                    flowOf(com.example.data.cloud.CloudMarksheetRegisterSnapshot())
                } else if (!key.demanded) {
                    // Preserve last loaded marksheet register slice in memory; detach listener after grace period
                    emptyFlow()
                } else {
                    marksheetRepo.observeMarksheetRegister(orgId, profile, currentUserId)
                        .catch { e ->
                            val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                            if (cause != null) {
                                handleFirestoreError(cause, OperationType.LIST, "organisations/$orgId/marksheetRegisters")
                                emit(com.example.data.cloud.CloudMarksheetRegisterSnapshot())
                                return@catch
                            }
                            if (e is CancellationException) throw e
                        }
                }
            }
            .collect { snap ->
                _marksheetRegisterSnapshot.value = snap
                if (moduleDemandRegistry.isActive(ModuleKey.MARKSHEET_REGISTER)) {
                    markModulesLoaded(ModuleKey.MARKSHEET_REGISTER)
                }
            }
    }

    // 26. Universal Stock Catalog (lazy: strictly gated on ModuleKey.STOCK so Home cold-open attaches 0 extra listeners)
    viewModelScope.launch {
        combine(
            _observerRestartTick,
            _ownMember.map { it?.toAccessProfile() }.distinctUntilChanged(),
            moduleDemandRegistry.activeModules.map { ModuleKey.STOCK in it }.distinctUntilChanged()
        ) { tick, profile, demanded ->
            StockCatalogObserverKey(tick, profile, demanded)
        }
            .distinctUntilChanged()
            .flatMapLatest { key ->
                val profile = key.profile
                if (profile == null || !com.example.domain.CampusOpsAccessEvaluator.canViewStock(profile)) {
                    flowOf(com.example.data.cloud.CloudStockCatalogSnapshot())
                } else if (!key.demanded) {
                    emptyFlow()
                } else {
                    stockCatalogRepo.observeStockCatalogData(orgId, profile)
                        .catch { e ->
                            handleListenerError(e, "stockItems")
                            emit(com.example.data.cloud.CloudStockCatalogSnapshot())
                        }
                }
            }
            .collect { snap ->
                _stockCatalogSnapshot.value = snap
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
    initialOwnerPlanFetched = false
    _otherSchoolsActiveCounts.value = emptyMap()
    moduleDemandRegistry.clear()
    _loadedModules.value = emptySet()
    _studentInfoByDocId.value = emptyMap()
    _studentInfoLoadingDocIds.value = emptySet()
    _studentInfoLoadedSchools.value = emptySet()
    _isBulkLoadingStudentInfo.value = false
    _stockCatalogSnapshot.value = com.example.data.cloud.CloudStockCatalogSnapshot()
    _documentTypesBySchool.value = emptyMap()
    _studentDocumentsByDocId.value = emptyMap()
    _studentDocumentsLoadedSchools.value = emptySet()
    _isLoadingStudentDocuments.value = false
    _privacyProfileBySchool.value = emptyMap()
    _retentionSettingsBySchool.value = emptyMap()
    _consentRecordsByStudentId.value = emptyMap()
    _consentRecordsLoadedSchools.value = emptySet()
    _dataRequestsBySchool.value = emptyMap()
    _incidentLogsBySchool.value = emptyMap()
    _isLoadingPrivacyHub.value = false
    _lastBulkConsentUndo.value = null
    _curriculumPlansBySchool.value = emptyMap()
    _curriculumTemplatesBySchool.value = emptyMap()
    _curriculumSettingsBySchool.value = emptyMap()
    _curriculumLoadedSchools.value = emptySet()
    _isLoadingCurriculum.value = false
    _lastCurriculumUndo.value = null
    _libraryBooksBySchool.value = emptyMap()
    _libraryLoansBySchool.value = emptyMap()
    _librarySettingsBySchool.value = emptyMap()
    _libraryLoadedSchools.value = emptySet()
    _isLoadingLibrary.value = false
    resetPaginationAndHistoryCache()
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
    initialOwnerPlanFetched = false
    _otherSchoolsActiveCounts.value = emptyMap()
    moduleDemandRegistry.clear()
    _loadedModules.value = emptySet()
    resetPaginationAndHistoryCache()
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
        _studentAttendanceSnapshot.value = CloudStudentAttendanceSnapshot()
        _multiSchoolPendingBundles.value = emptyList()
        _inviteCodes.value = emptyList()
        _savedRoles.value = emptyList()
        _deletedUserUids.value = emptySet()
        _auditLogs.value = emptyList()
        _phase9Snapshot.value = CloudFeesSnapshot()
        _phase10Snapshot.value = CloudCertificatesCashBookEnquirySnapshot()
        _phase11Snapshot.value = CloudExamsStockTransportSnapshot()
        _phase12Snapshot.value = CloudSalarySnapshot()
        _phase14Snapshot.value = CloudSessionBackupSnapshot()
        _phase18Snapshot.value = CloudDiaryBirthdaysSnapshot()
        _phase19Snapshot.value = CloudRemarksPtmGateSnapshot()
        _signaturesSnapshot.value = CloudSignaturesSnapshot()
        _marksheetRegisterSnapshot.value = com.example.data.cloud.CloudMarksheetRegisterSnapshot()
        _studentInfoByDocId.value = emptyMap()
        _studentInfoLoadingDocIds.value = emptySet()
        _studentInfoLoadedSchools.value = emptySet()
        _isBulkLoadingStudentInfo.value = false
        _stockCatalogSnapshot.value = com.example.data.cloud.CloudStockCatalogSnapshot()
        _documentTypesBySchool.value = emptyMap()
        _studentDocumentsByDocId.value = emptyMap()
        _studentDocumentsLoadedSchools.value = emptySet()
        _isLoadingStudentDocuments.value = false
        _privacyProfileBySchool.value = emptyMap()
        _retentionSettingsBySchool.value = emptyMap()
        _consentRecordsByStudentId.value = emptyMap()
        _consentRecordsLoadedSchools.value = emptySet()
        _dataRequestsBySchool.value = emptyMap()
        _incidentLogsBySchool.value = emptyMap()
        _isLoadingPrivacyHub.value = false
        _lastBulkConsentUndo.value = null
        _curriculumPlansBySchool.value = emptyMap()
        _curriculumTemplatesBySchool.value = emptyMap()
        _curriculumSettingsBySchool.value = emptyMap()
        _curriculumLoadedSchools.value = emptySet()
        _isLoadingCurriculum.value = false
        _lastCurriculumUndo.value = null
        _libraryBooksBySchool.value = emptyMap()
        _libraryLoansBySchool.value = emptyMap()
        _librarySettingsBySchool.value = emptyMap()
        _libraryLoadedSchools.value = emptySet()
        _isLoadingLibrary.value = false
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
    val retriedMarksheet = marksheetRepo.retrySync()
    val retriedStockCatalog = stockCatalogRepo.retrySync()
    academicRepo.retrySync { msg ->
        emitMessage(
            if (retriedPhase4 || retriedPhase5 || retriedPhase6 || retriedTeacherAtt || retriedStudentAtt || retriedPhase9 || retriedPhase10 || retriedPhase11 || retriedPhase12 || retriedPhase14 || retriedPhase18 || retriedPhase19 || retriedSigs || retriedMarksheet || retriedStockCatalog) {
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
    marksheetRepo.clearSyncError()
    stockCatalogRepo.clearSyncError()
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
    val isClassTeacher: Boolean,
    val includeCoScholasticAndTermInfo: Boolean,
    val includeMarkEditLogs: Boolean
)

private data class AcademicObserverEmission(
    val schoolDocId: String?,
    val includeCoTerm: Boolean,
    val includeMarkLogs: Boolean,
    val snapshot: CloudSchoolAcademicSnapshot
)

private data class StudentAttendanceObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: com.example.domain.TeacherAccessScope?,
    val includeEditLogs: Boolean
)

private data class OfficeOpsObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val includeCertificates: Boolean,
    val includeCashBookAuditLogs: Boolean
)

private data class CampusOpsDemandFlags(
    val includeExamsDetail: Boolean = false,
    val includeStock: Boolean = false,
    val includeTransportDetail: Boolean = false,
    val includeCashBookAuditLogs: Boolean = false
)

private data class CampusOpsObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val flags: CampusOpsDemandFlags
)

private data class DiaryObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: com.example.domain.TeacherAccessScope?,
    val includeDiaryEntries: Boolean,
    val includeDiaryHistory: Boolean
)

private data class RemarksGateObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: com.example.domain.TeacherAccessScope?,
    val includeRemarks: Boolean,
    val includeGateAndPickups: Boolean
)

private data class SignatureObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val scope: com.example.domain.TeacherAccessScope?,
    val demanded: Boolean
)

private data class MarksheetRegisterObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val demanded: Boolean
)

private data class StockCatalogObserverKey(
    val tick: Int,
    val profile: MemberAccessProfile?,
    val demanded: Boolean
)

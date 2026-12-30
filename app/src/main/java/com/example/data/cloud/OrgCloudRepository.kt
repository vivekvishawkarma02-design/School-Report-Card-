package com.example.data.cloud

import com.example.domain.DefaultSchoolTemplate
import com.example.domain.MemberPermissions
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.BillingConstants
import com.example.domain.OrgPlanDocument
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.SchoolPlanState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom

data class MemberSnapshotWithMeta(
    val member: CloudMember?,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean
)

data class DeleteOrganisationProgress(
    val stepIndex: Int,
    val totalSteps: Int,
    val labelEn: String,
    val labelHi: String
)

class OrgCloudRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val isOnlineProvider: () -> Boolean = { true },
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(
        db: FirebaseFirestore,
        isOnlineProvider: () -> Boolean = { true },
        auth: FirebaseAuth = Firebase.auth
    ) : this({ db }, isOnlineProvider, auth)

    val db: FirebaseFirestore get() = dbProvider()

    private val authRepo = OrgAuthAndMembershipRepository(dbProvider, isOnlineProvider, auth)
    private val membersRepo = OrgMembersAndRolesRepository(dbProvider, isOnlineProvider, auth, authRepo)
    private val lifecycleRepo = OrgLifecycleAndTeardownRepository(dbProvider, auth, authRepo)

    fun isCurrentlyOnline(): Boolean = isOnlineProvider()

    fun currentEditorName(): String = currentUserName()

    fun currentUserName(): String = authRepo.currentUserName()

    // =========================================================================
    // 1. USER PROFILE & MEMBERSHIPS (users/{uid})
    // =========================================================================
    suspend fun ensureUserDocumentExists(): Result<CloudUserAccount> =
        authRepo.ensureUserDocumentExists()

    fun observeUserAccount(uid: String): Flow<CloudUserAccount> =
        authRepo.observeUserAccount(uid)

    // =========================================================================
    // 2. ORGANISATION CODE AVAILABILITY & EXACT LOOKUP (orgCodes/{code})
    // =========================================================================
    suspend fun lookupOrgCode(rawCode: String): Result<CloudOrgCodeLookup?> =
        authRepo.lookupOrgCode(rawCode)

    suspend fun createOrgAliasCode(org: CloudOrganisation): Result<String> =
        authRepo.createOrgAliasCode(org)

    // =========================================================================
    // 3. CREATE ORGANISATION
    // =========================================================================
    suspend fun createOrganisation(
        orgName: String,
        rawCode: String,
        contactMobile: String,
        contactEmail: String,
        firstSchoolName: String,
        firstSchoolAddress: String,
        firstSchoolMobile: String,
        firstSchoolEmail: String,
        firstSchoolLogoBase64: String,
        firstTemplateSource: com.example.data.SchoolTemplateSource = com.example.data.SchoolTemplateSource.DefaultTemplate
    ): Result<CloudMembershipEntry> = authRepo.createOrganisation(
        orgName = orgName,
        rawCode = rawCode,
        contactMobile = contactMobile,
        contactEmail = contactEmail,
        firstSchoolName = firstSchoolName,
        firstSchoolAddress = firstSchoolAddress,
        firstSchoolMobile = firstSchoolMobile,
        firstSchoolEmail = firstSchoolEmail,
        firstSchoolLogoBase64 = firstSchoolLogoBase64,
        firstTemplateSource = firstTemplateSource
    )

    // =========================================================================
    // 4. JOIN REQUESTS & ONE-TIME INVITE CODES
    // =========================================================================
    suspend fun submitJoinRequest(
        orgLookup: CloudOrgCodeLookup,
        displayName: String,
        message: String,
        requestedRole: OrgRole = OrgRole.OTHER,
        phone: String = ""
    ): Result<Unit> = authRepo.submitJoinRequest(orgLookup, displayName, message, requestedRole, phone)

    suspend fun cancelJoinRequest(orgId: String): Result<Unit> =
        authRepo.cancelJoinRequest(orgId)

    suspend fun syncUserMembershipsAndPendingStatus(): Result<CloudUserAccount> =
        authRepo.syncUserMembershipsAndPendingStatus()

    suspend fun createInviteCode(
        orgId: String,
        orgName: String,
        presetRole: OrgRole,
        allSchools: Boolean,
        schoolIds: List<String>,
        permissions: MemberPermissions,
        expiresInHours: Int
    ): Result<CloudInviteCode> = authRepo.createInviteCode(
        orgId = orgId,
        orgName = orgName,
        presetRole = presetRole,
        allSchools = allSchools,
        schoolIds = schoolIds,
        permissions = permissions,
        expiresInHours = expiresInHours
    )

    suspend fun deleteInviteCode(orgId: String, inviteCode: String): Result<Unit> =
        authRepo.deleteInviteCode(orgId, inviteCode)

    suspend fun redeemInviteCode(rawOrgCode: String, rawInviteCode: String): Result<CloudMembershipEntry> =
        authRepo.redeemInviteCode(rawOrgCode, rawInviteCode)

    // =========================================================================
    // 5. ORGANISATION, MEMBERS, REQUESTS, INVITES & AUDIT OBSERVATION
    // =========================================================================
    fun observeOrganisation(orgId: String): Flow<CloudOrganisation?> =
        authRepo.observeOrganisation(orgId)

    fun observeOwnMember(orgId: String, uid: String): Flow<CloudMember?> =
        authRepo.observeOwnMember(orgId, uid)

    fun observeOwnMemberWithMeta(orgId: String, uid: String): Flow<MemberSnapshotWithMeta> =
        authRepo.observeOwnMemberWithMeta(orgId, uid)

    fun observeOrgMembers(orgId: String): Flow<List<CloudMember>> =
        membersRepo.observeOrgMembers(orgId)

    fun observeJoinRequests(orgId: String): Flow<List<CloudJoinRequest>> =
        membersRepo.observeJoinRequests(orgId)

    fun observeSavedRoles(orgId: String): Flow<List<CloudSavedRole>> =
        membersRepo.observeSavedRoles(orgId)

    fun observeInviteCodes(orgId: String): Flow<List<CloudInviteCode>> =
        membersRepo.observeInviteCodes(orgId)

    fun observeAuditLogs(
        orgId: String,
        limit: Int = CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE
    ): Flow<List<CloudAuditLog>> =
        membersRepo.observeAuditLogs(orgId, limit)

    suspend fun fetchNextAuditLogsPage(
        orgId: String,
        limit: Int = CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<CloudAuditLog>> =
        membersRepo.fetchNextAuditLogsPage(orgId, limit)

    fun resetAuditLogPagination(orgId: String? = null) =
        membersRepo.resetAuditLogPagination(orgId)

    // =========================================================================
    // PHASE 16A: REMOTE ADS CONFIG, SERVER CLOCK OFFSET & REWARDED AD-FREE WRITE
    // =========================================================================
    fun observeRemoteAdsConfig(): Flow<RemoteAdsConfig> =
        authRepo.observeRemoteAdsConfig()

    suspend fun verifyPlaySubscriptionWithServer(
        orgId: String,
        purchaseToken: String,
        productId: String = BillingConstants.LEGACY_PRODUCT_AD_FREE,
        basePlanId: String = "",
        packageName: String = ""
    ): Result<OrgSubscription> =
        authRepo.verifyPlaySubscriptionWithServer(orgId, purchaseToken, productId, basePlanId, packageName)

    suspend fun requestRewardedAdSsvNonce(orgId: String): String? =
        authRepo.requestRewardedAdSsvNonce(orgId)

    suspend fun syncServerClockOffset(uid: String): Long? =
        authRepo.syncServerClockOffset(uid)

    suspend fun recordMemberRewardedAdCompletion(
        orgId: String,
        uid: String,
        updatedState: RewardedAdFreeState
    ): Result<Unit> = authRepo.recordMemberRewardedAdCompletion(orgId, uid, updatedState)

    // =========================================================================
    // 6. MEMBER MANAGEMENT, TEACHER PROFILE, OWNERSHIP TRANSFER & DELETION
    // =========================================================================
    suspend fun approveJoinRequest(
        orgId: String,
        request: CloudJoinRequest,
        assignedRole: OrgRole,
        allSchools: Boolean,
        allowedSchoolIds: List<String>,
        permissions: MemberPermissions,
        customRoleName: String = "",
        savedRoleId: String = ""
    ): Result<Unit> = membersRepo.approveJoinRequest(
        orgId = orgId,
        request = request,
        assignedRole = assignedRole,
        allSchools = allSchools,
        allowedSchoolIds = allowedSchoolIds,
        permissions = permissions,
        customRoleName = customRoleName,
        savedRoleId = savedRoleId
    )

    suspend fun rejectJoinRequest(
        orgId: String,
        request: CloudJoinRequest,
        reason: String = ""
    ): Result<Unit> = membersRepo.rejectJoinRequest(orgId, request, reason)

    suspend fun updateMemberAccess(
        orgId: String,
        targetMember: CloudMember,
        newRole: OrgRole,
        allSchools: Boolean,
        allowedSchoolIds: List<String>,
        permissions: MemberPermissions,
        assignedClassSubjects: List<String> = targetMember.assignedClassSubjects,
        customRoleName: String = targetMember.customRoleName,
        savedRoleId: String = targetMember.savedRoleId,
        auditSummaryOverride: String? = null
    ): Result<Unit> = membersRepo.updateMemberAccess(
        orgId = orgId,
        targetMember = targetMember,
        newRole = newRole,
        allSchools = allSchools,
        allowedSchoolIds = allowedSchoolIds,
        permissions = permissions,
        assignedClassSubjects = assignedClassSubjects,
        customRoleName = customRoleName,
        savedRoleId = savedRoleId,
        auditSummaryOverride = auditSummaryOverride
    )

    suspend fun saveSavedRole(
        orgId: String,
        roleId: String?,
        name: String,
        permissions: MemberPermissions
    ): Result<String> = membersRepo.saveSavedRole(orgId, roleId, name, permissions)

    suspend fun applySavedRoleToMembers(
        orgId: String,
        roleId: String,
        newName: String,
        permissions: MemberPermissions,
        targetMembers: List<CloudMember>
    ): Result<Int> = membersRepo.applySavedRoleToMembers(orgId, roleId, newName, permissions, targetMembers)

    suspend fun deleteSavedRole(orgId: String, role: CloudSavedRole): Result<Unit> =
        membersRepo.deleteSavedRole(orgId, role)

    suspend fun removeMember(orgId: String, targetMember: CloudMember): Result<Unit> =
        membersRepo.removeMember(orgId, targetMember)

    suspend fun leaveOrganisation(orgId: String): Result<Unit> =
        membersRepo.leaveOrganisation(orgId)

    suspend fun migrateLegacyAdminMembersIfNeeded(
        orgId: String,
        members: List<CloudMember>
    ): Result<Int> = membersRepo.migrateLegacyAdminMembersIfNeeded(orgId, members)

    suspend fun transferOwnership(
        org: CloudOrganisation,
        targetMember: CloudMember,
        typedOrgCode: String = org.code
    ): Result<Unit> = membersRepo.transferOwnership(org, targetMember, typedOrgCode)

    suspend fun deleteOrganisation(
        org: CloudOrganisation,
        onProgress: (DeleteOrganisationProgress) -> Unit = {}
    ): Result<Unit> = lifecycleRepo.deleteOrganisation(org, onProgress)

    suspend fun completeTeacherProfile(
        orgId: String,
        name: String,
        mobile: String,
        photoBase64: String,
        requestedSubjects: List<String>,
        requestedClasses: List<String>,
        assignedSchoolIds: List<String> = emptyList(),
        wasAlreadyCompleted: Boolean = false
    ): Result<Unit> = membersRepo.completeTeacherProfile(
        orgId = orgId,
        name = name,
        mobile = mobile,
        photoBase64 = photoBase64,
        requestedSubjects = requestedSubjects,
        requestedClasses = requestedClasses,
        assignedSchoolIds = assignedSchoolIds,
        wasAlreadyCompleted = wasAlreadyCompleted
    )

    fun touchLastActive(orgId: String) = membersRepo.touchLastActive(orgId)

    fun observeDeletedUserUids(orgId: String): Flow<Set<String>> =
        membersRepo.observeDeletedUserUids(orgId)

    suspend fun deleteOwnAccount(
        memberships: List<CloudMembershipEntry>,
        pendingRequests: List<CloudPendingRequestRef> = emptyList(),
        deleteOwnedOrgsConfirmed: Boolean = false
    ): Result<Unit> = lifecycleRepo.deleteOwnAccount(memberships, pendingRequests, deleteOwnedOrgsConfirmed)

    fun logAuditNonBlocking(
        orgId: String,
        action: String,
        targetType: String,
        targetId: String,
        summary: String,
        schoolId: String? = null
    ) = authRepo.logAuditNonBlocking(orgId, action, targetType, targetId, summary, schoolId)

    suspend fun logAudit(
        orgId: String,
        action: String,
        targetType: String,
        targetId: String,
        summary: String,
        schoolId: String? = null
    ) = logAuditNonBlocking(orgId, action, targetType, targetId, summary, schoolId)

    suspend fun fetchOrgPlanDocument(orgId: String): Result<OrgPlanDocument?> =
        authRepo.fetchOrgPlanDocument(orgId)

    suspend fun syncOrgPlanCacheOrInitialize(
        orgId: String,
        activeChildCount: Int,
        countedAtMs: Long,
        trialEndsAtMs: Long,
        initialState: SchoolPlanState
    ): Result<Unit> = authRepo.syncOrgPlanCacheOrInitialize(
        orgId = orgId,
        activeChildCount = activeChildCount,
        countedAtMs = countedAtMs,
        trialEndsAtMs = trialEndsAtMs,
        initialState = initialState
    )

    suspend fun countActiveStudentsForSchoolCountAggregate(
        orgId: String,
        schoolDocId: String,
        session: String
    ): Result<Int> = authRepo.countActiveStudentsForSchoolCountAggregate(orgId, schoolDocId, session)

    companion object {
        private val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val SECURE_RANDOM = SecureRandom()

        val SCHOOL_DELETE_SUBCOLLECTIONS: List<String> = listOf(
            "students",
            "marks",
            "markEditLogs",
            "coScholastic",
            "termInfo"
        )

        /**
         * Complete list of every organisation-level subcollection defined in firestore.rules
         * (besides `schools` and `members` which are deleted in dedicated ordered steps).
         */
        val ORG_DELETE_SUBCOLLECTIONS: List<String> = listOf(
            "joinRequests",
            "inviteCodes",
            "savedRoles",
            "auditLog",
            "deletedUsers",
            "teachers",
            "periodStructures",
            "classAssignments",
            "subjectRules",
            "timetableCells",
            "timetableLayouts",
            "teacherLeaves",
            "substitutions",
            "timetableUndoSnapshots",
            "teacherScopes",
            "teacherAttendance",
            "schoolCalendars",
            "studentAttendance",
            "studentAttendanceEditLogs",
            "feeStructures",
            "feePolicy",
            "studentFeeOverrides",
            "feeReceipts",
            "feeMessageSentLogs",
            "schoolNotices",
            "feeAuditLogs",
            "schoolCertificates",
            "cashBookSettings",
            "cashBookEntries",
            "cashBookDayClosings",
            "cashBookAuditLogs",
            "enquirySettings",
            "admissionEnquiries",
            "examSchedules",
            "examRooms",
            "examSeatings",
            "examInvigilatorDuties",
            "stockTransactions",
            "stockCategories",
            "stockItems",
            "stockSuppliers",
            "stockSettings",
            "stockTransfers",
            "documentTypes",
            "studentDocuments",
            "transportRoutes",
            "transportVehicleDocuments",
            "transportSettings",
            "salaryRuleConfigs",
            "staffSalaryProfiles",
            "salaryMonthlyRecords",
            "staffSalaryAdvances",
            "salaryMonthLocks",
            "salaryAuditLogs",
            "schoolClassOrders",
            "sessionTransitions",
            "promotionRecords",
            "bulkImportLogs",
            "backupExportLogs",
            "classDiaryEntries",
            "classDiaryHistory",
            "schoolBirthdayConfigs",
            "birthdayWishes",
            "studentRemarks",
            "studentRemarkCategories",
            "parentMeetings",
            "studentAuthorizedPickups",
            "gatePasses",
            "visitorEntries",
            "schoolSignatures",
            "schoolSignaturePrintConfigs",
            "marksheetRegisters",
            "marksheetCounters",
            "studentInfo",
            "privacyProfile",
            "retentionSettings",
            "consentRecords",
            "dataRequests",
            "incidentLog",
            "curriculumPlans",
            "curriculumTemplates",
            "curriculumSettings",
            "libraryBooks",
            "libraryLoans",
            "librarySettings",
            "childSummaries",
            "parentLinkCodes",
            "busSummaries",
            "busViewers",
            "busRoutes",
            "busLive",
            "childBusStatus",
            "busTrips",
            "driverLinkCodes",
            "transportPlan",
            "transportPlanRequests",
            "guardianLinks",
            "suitePolicies",
            "communityPosts",
            "feePaymentIntents",
            "videoRooms",
            "studyResources",
            "subscription"
        )

        fun generateShortInviteCode(length: Int = 8): String =
            (1..length).map { INVITE_ALPHABET[SECURE_RANDOM.nextInt(INVITE_ALPHABET.length)] }.joinToString("")

        fun buildDefaultTemplateStructures(): Pair<List<CloudClassGroupItem>, List<CloudSchoolClassItem>> =
            buildTemplateStructures(DefaultSchoolTemplate.groups)

        fun buildK12TemplateStructures(): Pair<List<CloudClassGroupItem>, List<CloudSchoolClassItem>> =
            buildTemplateStructures(com.example.domain.K12Template.allNurseryTo12Groups)

        fun buildCoachingTemplateStructures(): Pair<List<CloudClassGroupItem>, List<CloudSchoolClassItem>> =
            buildTemplateStructures(com.example.domain.CoachingTemplate.allCoachingBatchGroups)

        fun buildAcademyTemplateStructures(): Pair<List<CloudClassGroupItem>, List<CloudSchoolClassItem>> =
            buildTemplateStructures(com.example.domain.AcademyTemplate.allAcademyGroups)

        private fun buildTemplateStructures(
            templateGroups: List<com.example.domain.DefaultGroupTemplate>
        ): Pair<List<CloudClassGroupItem>, List<CloudSchoolClassItem>> {
            val groups = templateGroups.mapIndexed { idx, spec ->
                CloudClassGroupItem(
                    id = "grp_${spec.key}",
                    name = spec.name,
                    shortLabel = spec.shortLabel,
                    sortOrder = idx + 1,
                    templateKey = spec.key,
                    subjects = spec.defaultSubjects
                )
            }
            var classOrder = 1
            val classes = templateGroups.flatMap { spec ->
                spec.defaultClasses.map { clsName ->
                    CloudSchoolClassItem(
                        id = "cls_${StableDocId.sanitizeSegment(clsName).lowercase()}",
                        classGroupId = "grp_${spec.key}",
                        name = clsName,
                        sortOrder = classOrder++
                    )
                }
            }
            return groups to classes
        }
    }
}

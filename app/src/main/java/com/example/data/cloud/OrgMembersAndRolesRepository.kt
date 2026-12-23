package com.example.data.cloud

import com.example.domain.AccessLevel
import com.example.domain.MemberAccessProfile
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgMemberRoleDisplay
import com.example.domain.OrgRole
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.ConcurrentHashMap

internal class OrgMembersAndRolesRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val isOnlineProvider: () -> Boolean,
    private val auth: FirebaseAuth,
    private val authHelper: OrgAuthAndMembershipRepository
) {
    private val db: FirebaseFirestore get() = dbProvider()
    private val auditLiveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val auditPagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()

    fun observeOrgMembers(orgId: String): Flow<List<CloudMember>> =
        SharedCollectionListeners.observeOrgCollection(db, orgId, "members")
            .map { snap -> snap.documents.map { parseCloudMember(it) }.sortedBy { it.name.lowercase() } }

    fun observeJoinRequests(orgId: String): Flow<List<CloudJoinRequest>> =
        SharedCollectionListeners.observeOrgCollection(db, orgId, "joinRequests", includeMetadataChanges = false)
            .map { snap ->
                snap.documents.map { doc ->
                    CloudJoinRequest(
                        id = doc.id,
                        uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
                        name = doc.getString("name").orEmpty(),
                        email = doc.getString("email").orEmpty(),
                        phone = doc.getString("phone").orEmpty(),
                        message = doc.getString("message").orEmpty(),
                        requestedRole = doc.getString("requestedRole").orEmpty().ifBlank { OrgRole.OTHER.name },
                        status = doc.getString("status").orEmpty().ifBlank { "pending" },
                        reviewedByUid = doc.getString("reviewedByUid"),
                        rejectionReason = doc.getString("rejectionReason").orEmpty(),
                        createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    )
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeSavedRoles(orgId: String): Flow<List<CloudSavedRole>> =
        SharedCollectionListeners.observeOrgCollection(db, orgId, "savedRoles", includeMetadataChanges = false)
            .map { snap ->
                snap.documents.map { doc ->
                    CloudSavedRole(
                        id = doc.id,
                        name = doc.getString("name").orEmpty(),
                        permissions = MemberPermissions.fromMap(doc.get("permissions") as? Map<*, *>).toFirestoreMap(),
                        createdByUid = doc.getString("createdByUid").orEmpty(),
                        updatedByUid = doc.getString("updatedByUid").orEmpty(),
                        createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    )
                }.sortedBy { it.name.lowercase() }
            }

    fun observeInviteCodes(orgId: String): Flow<List<CloudInviteCode>> =
        SharedCollectionListeners.observeOrgCollection(db, orgId, "inviteCodes", includeMetadataChanges = false)
            .map { snap ->
                snap.documents.map { doc ->
                    CloudInviteCode(
                        id = doc.id,
                        code = doc.getString("code").orEmpty().ifBlank { doc.id },
                        orgId = doc.getString("orgId").orEmpty(),
                        orgName = doc.getString("orgName").orEmpty(),
                        presetRole = doc.getString("presetRole").orEmpty(),
                        allSchools = doc.getBoolean("allSchools") ?: false,
                        schools = (doc.get("schools") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
                        permissions = MemberPermissions.fromMap(doc.get("permissions") as? Map<*, *>).toFirestoreMap(),
                        createdByUid = doc.getString("createdByUid").orEmpty(),
                        expiresAt = doc.getTimestamp("expiresAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        usedByUid = doc.getString("usedByUid").orEmpty(),
                        usedAt = doc.getTimestamp("usedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                        createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    )
                }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeAuditLogs(
        orgId: String,
        limit: Int = CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE
    ): Flow<List<CloudAuditLog>> =
        SharedCollectionListeners.observeQuery(
            orgId = orgId,
            collectionPath = "organisations/$orgId/auditLog",
            queryKey = "latest_$limit",
            includeMetadataChanges = false
        ) {
            db.collection("organisations").document(orgId)
                .collection("auditLog")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit.toLong())
        }.map { snap ->
            val lastDoc = snap.documents.lastOrNull()
            if (lastDoc != null) {
                auditLiveTailByOrg[orgId] = lastDoc
            } else {
                auditLiveTailByOrg.remove(orgId)
            }
            snap.documents.map { parseAuditLog(it) }
        }

    suspend fun fetchNextAuditLogsPage(
        orgId: String,
        limit: Int = CollectionQueryLimits.AUDIT_LOG_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<CloudAuditLog>> {
        val cursor = auditPagedCursorByOrg[orgId] ?: auditLiveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/auditLog"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("auditLog")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size())
            val docs = snap.documents
            docs.lastOrNull()?.let { auditPagedCursorByOrg[orgId] = it }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = docs.map { parseAuditLog(it) },
                    hasMore = docs.size >= limit
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun resetAuditLogPagination(orgId: String? = null) {
        if (orgId.isNullOrBlank()) {
            auditLiveTailByOrg.clear()
            auditPagedCursorByOrg.clear()
        } else {
            auditLiveTailByOrg.remove(orgId)
            auditPagedCursorByOrg.remove(orgId)
        }
    }

    private fun parseAuditLog(doc: DocumentSnapshot): CloudAuditLog =
        CloudAuditLog(
            id = doc.id,
            actorUid = doc.getString("actorUid").orEmpty(),
            actorName = doc.getString("actorName").orEmpty(),
            action = doc.getString("action").orEmpty(),
            targetType = doc.getString("targetType").orEmpty(),
            targetId = doc.getString("targetId").orEmpty(),
            summary = doc.getString("summary").orEmpty(),
            schoolId = doc.getString("schoolId"),
            createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )

    suspend fun approveJoinRequest(
        orgId: String,
        request: CloudJoinRequest,
        assignedRole: OrgRole,
        allSchools: Boolean,
        allowedSchoolIds: List<String>,
        permissions: MemberPermissions,
        customRoleName: String = "",
        savedRoleId: String = ""
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeRole = if (assignedRole == OrgRole.OWNER) OrgRole.OTHER else assignedRole
        val isTransportOnly = safeRole.isTransportOnly
        val cleanCustomRole = if (isTransportOnly) "" else customRoleName.trim().take(60)
        val cleanSavedRoleId = if (isTransportOnly) "" else savedRoleId.trim().take(128)
        val effectivePermissions = if (isTransportOnly) MemberPermissions() else permissions
        val roleDisplay = OrgMemberRoleDisplay.resolveBadgeLabel(safeRole, cleanCustomRole)
        val targetUid = request.uid.trim().ifBlank { request.id.trim() }
        val reqDocId = request.id.trim().ifBlank { targetUid }
        val totalSteps = 3
        var currentStepIndex = 1
        var currentStepLabelEn = "checking existing member"
        var currentStepLabelHi = "मौजूदा सदस्य की जांच करना"
        var currentPath = "organisations/$orgId/members/$targetUid"
        var currentOp = OperationType.GET
        return try {
            authHelper.requireOnline("approve a join request")
            val orgRef = db.collection("organisations").document(orgId)
            val memberRef = orgRef.collection("members").document(targetUid)
            val existingMemberSnap = memberRef.get().await()
            val resolvedAllSchools = if (isTransportOnly) false else allSchools
            val resolvedSchools = if (isTransportOnly || resolvedAllSchools) emptyList<String>() else allowedSchoolIds.take(50)

            currentStepIndex = 2
            currentStepLabelEn = "saving member"
            currentStepLabelHi = "सदस्य सेव करना"
            currentPath = "organisations/$orgId/members/$targetUid"
            if (existingMemberSnap.exists()) {
                currentOp = OperationType.UPDATE
                val existingRole = (existingMemberSnap.getString("role") ?: "").uppercase()
                if (existingRole == OrgRole.OWNER.name) {
                    return Result.failure(IllegalStateException("Cannot overwrite organisation owner membership"))
                }
                val updatePayload = linkedMapOf<String, Any>(
                    "role" to safeRole.name,
                    "status" to MemberStatus.ACTIVE.wireValue,
                    "allSchools" to resolvedAllSchools,
                    "schools" to resolvedSchools,
                    "permissions" to effectivePermissions.toFirestoreMap(),
                    "assignedClassSubjects" to emptyList<String>(),
                    "customRoleName" to cleanCustomRole,
                    "savedRoleId" to cleanSavedRoleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (existingMemberSnap.getString("uid").isNullOrBlank()) {
                    updatePayload["uid"] = targetUid
                }
                if (existingMemberSnap.getString("name").isNullOrBlank() && request.name.isNotBlank()) {
                    updatePayload["name"] = request.name.trim().take(120)
                }
                if (existingMemberSnap.getString("email") == null) {
                    updatePayload["email"] = request.email.trim().take(160)
                }
                if (existingMemberSnap.getString("mobile") == null) {
                    updatePayload["mobile"] = request.phone.trim().take(40)
                }
                memberRef.update(updatePayload).await()
            } else {
                currentOp = OperationType.CREATE
                val memberData = linkedMapOf<String, Any>(
                    "uid" to targetUid,
                    "name" to request.name.ifBlank { "Member" }.take(120),
                    "email" to request.email.take(160),
                    "mobile" to request.phone.trim().take(40),
                    "role" to safeRole.name,
                    "status" to MemberStatus.ACTIVE.wireValue,
                    "allSchools" to resolvedAllSchools,
                    "schools" to resolvedSchools,
                    "permissions" to effectivePermissions.toFirestoreMap(),
                    "teacherProfileCompleted" to (safeRole != OrgRole.TEACHER),
                    "teacherPhotoBase64" to "",
                    "requestedSubjects" to emptyList<String>(),
                    "requestedClasses" to emptyList<String>(),
                    "assignedClassSubjects" to emptyList<String>(),
                    "customRoleName" to cleanCustomRole,
                    "savedRoleId" to cleanSavedRoleId,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                memberRef.set(memberData).await()
            }

            currentStepIndex = 3
            currentStepLabelEn = "updating join request"
            currentStepLabelHi = "जॉइन रिक्वेस्ट अपडेट करना"
            currentPath = "organisations/$orgId/joinRequests/$reqDocId"
            currentOp = OperationType.UPDATE
            orgRef.collection("joinRequests").document(reqDocId)
                .update(
                    mapOf(
                        "status" to "approved",
                        "reviewedByUid" to actorUid,
                        "rejectionReason" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "MEMBER_APPROVED",
                targetType = "member",
                targetId = targetUid,
                summary = "Approved ${request.name} as $roleDisplay".take(290)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = currentOp,
                    path = currentPath,
                    stepIndex = currentStepIndex,
                    totalSteps = totalSteps,
                    stepLabelEn = currentStepLabelEn,
                    stepLabelHi = currentStepLabelHi
                )
            )
        }
    }

    suspend fun rejectJoinRequest(
        orgId: String,
        request: CloudJoinRequest,
        reason: String = ""
    ): Result<Unit> {
        val actorUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanReason = reason.trim().take(300)
        val reqDocId = request.id.trim().ifBlank { request.uid.trim() }
        val path = "organisations/$orgId/joinRequests/$reqDocId"
        return try {
            authHelper.requireOnline("reject a join request")
            db.collection("organisations").document(orgId)
                .collection("joinRequests").document(reqDocId)
                .update(
                    mapOf(
                        "status" to "rejected",
                        "reviewedByUid" to actorUid,
                        "rejectionReason" to cleanReason,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            val summary = if (cleanReason.isNotBlank()) {
                "Rejected join request from ${request.name}: $cleanReason"
            } else {
                "Rejected join request from ${request.name}"
            }
            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "REQUEST_REJECTED",
                targetType = "member",
                targetId = reqDocId,
                summary = summary.take(290)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.UPDATE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "rejecting join request",
                    stepLabelHi = "जॉइन रिक्वेस्ट अस्वीकार करना"
                )
            )
        }
    }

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
    ): Result<Unit> {
        val targetUid = targetMember.uid.trim().ifBlank { targetMember.id.trim() }
        val path = "organisations/$orgId/members/$targetUid"
        return try {
            authHelper.requireUid()
            authHelper.requireOnline("update member access")
            val safeRole = if (newRole == OrgRole.OWNER) OrgRole.OTHER else newRole
            val isTransportOnly = safeRole.isTransportOnly
            val effectiveAllSchools = if (isTransportOnly) false else allSchools
            val effectiveSchools = if (isTransportOnly || effectiveAllSchools) emptyList<String>() else allowedSchoolIds.take(50)
            val effectivePermissions = if (isTransportOnly) MemberPermissions() else permissions
            val cleanCustomRole = if (isTransportOnly) "" else customRoleName.trim().take(60)
            val cleanSavedRoleId = if (isTransportOnly) "" else savedRoleId.trim().take(128)
            val roleDisplay = OrgMemberRoleDisplay.resolveBadgeLabel(safeRole, cleanCustomRole)
            db.collection("organisations").document(orgId)
                .collection("members").document(targetUid)
                .update(
                    mapOf(
                        "role" to safeRole.name,
                        "allSchools" to effectiveAllSchools,
                        "schools" to effectiveSchools,
                        "permissions" to effectivePermissions.toFirestoreMap(),
                        "assignedClassSubjects" to if (isTransportOnly) emptyList() else assignedClassSubjects.take(100),
                        "customRoleName" to cleanCustomRole,
                        "savedRoleId" to cleanSavedRoleId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            val summary = (auditSummaryOverride?.takeIf { it.isNotBlank() }
                ?: "Updated ${targetMember.name} to $roleDisplay (schools: ${if (isTransportOnly) "Transport App Only" else if (effectiveAllSchools) "All" else effectiveSchools.size})")
                .take(290)
            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "ACCESS_UPDATED",
                targetType = "access",
                targetId = targetUid,
                summary = summary
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.UPDATE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "updating member permissions",
                    stepLabelHi = "सदस्य अनुमतियां अपडेट करना"
                )
            )
        }
    }

    suspend fun saveSavedRole(
        orgId: String,
        roleId: String?,
        name: String,
        permissions: MemberPermissions
    ): Result<String> {
        val actorUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim().take(60)
        val colRef = db.collection("organisations").document(orgId).collection("savedRoles")
        val isCreate = roleId.isNullOrBlank()
        val docRef = if (isCreate) colRef.document() else colRef.document(roleId!!)
        val path = "organisations/$orgId/savedRoles/${docRef.id}"
        return try {
            authHelper.requireOnline("save a custom role")
            if (isCreate) {
                docRef.set(
                    mapOf(
                        "name" to cleanName,
                        "permissions" to permissions.toFirestoreMap(),
                        "createdByUid" to actorUid,
                        "updatedByUid" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                authHelper.logAuditNonBlocking(
                    orgId = orgId,
                    action = "SAVED_ROLE_CREATED",
                    targetType = "savedRole",
                    targetId = docRef.id,
                    summary = "Created saved role '$cleanName'".take(290)
                )
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "permissions" to permissions.toFirestoreMap(),
                        "updatedByUid" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                authHelper.logAuditNonBlocking(
                    orgId = orgId,
                    action = "SAVED_ROLE_UPDATED",
                    targetType = "savedRole",
                    targetId = docRef.id,
                    summary = "Updated saved role '$cleanName'".take(290)
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (isCreate) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = op,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "saving custom role",
                    stepLabelHi = "कस्टम रोल सेव करना"
                )
            )
        }
    }

    suspend fun applySavedRoleToMembers(
        orgId: String,
        roleId: String,
        newName: String,
        permissions: MemberPermissions,
        targetMembers: List<CloudMember>
    ): Result<Int> {
        val eligible = targetMembers.filter {
            it.status == MemberStatus.ACTIVE.wireValue &&
                it.orgRole != OrgRole.OWNER &&
                it.savedRoleId == roleId
        }
        if (eligible.isEmpty()) return Result.success(0)
        val cleanName = newName.trim().take(60)
        val path = "organisations/$orgId/members"
        return try {
            authHelper.requireUid()
            authHelper.requireOnline("apply saved role changes to members")
            val membersCol = db.collection("organisations").document(orgId).collection("members")
            val permMap = permissions.toFirestoreMap()
            eligible.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { member ->
                    val mUid = member.uid.trim().ifBlank { member.id.trim() }
                    batch.update(
                        membersCol.document(mUid),
                        mapOf(
                            "customRoleName" to cleanName,
                            "permissions" to permMap,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "SAVED_ROLE_APPLIED",
                targetType = "savedRole",
                targetId = roleId,
                summary = "Applied saved role '$cleanName' changes to ${eligible.size} member(s)".take(290)
            )
            Result.success(eligible.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.UPDATE,
                    path = path,
                    stepIndex = 2,
                    totalSteps = 2,
                    stepLabelEn = "applying saved role to members",
                    stepLabelHi = "सदस्यों पर सेव किया गया रोल लागू करना"
                )
            )
        }
    }

    suspend fun deleteSavedRole(orgId: String, role: CloudSavedRole): Result<Unit> {
        val path = "organisations/$orgId/savedRoles/${role.id}"
        return try {
            authHelper.requireUid()
            authHelper.requireOnline("delete a saved role")
            db.collection("organisations").document(orgId)
                .collection("savedRoles").document(role.id)
                .delete().await()
            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "SAVED_ROLE_DELETED",
                targetType = "savedRole",
                targetId = role.id,
                summary = "Deleted saved role '${role.name}'".take(290)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.DELETE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "deleting saved role",
                    stepLabelHi = "सेव किया गया रोल हटाना"
                )
            )
        }
    }

    suspend fun removeMember(orgId: String, targetMember: CloudMember): Result<Unit> {
        val targetUid = targetMember.uid.trim().ifBlank { targetMember.id.trim() }
        val path = "organisations/$orgId/members/$targetUid"
        return try {
            authHelper.requireUid()
            authHelper.requireOnline("remove a member")
            db.collection("organisations").document(orgId)
                .collection("members").document(targetUid)
                .delete().await()
            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "MEMBER_REMOVED",
                targetType = "member",
                targetId = targetUid,
                summary = "Removed ${targetMember.name} (${targetMember.orgRole.label}) from organisation"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.DELETE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "removing member",
                    stepLabelHi = "सदस्य को हटाना"
                )
            )
        }
    }

    suspend fun leaveOrganisation(orgId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "organisations/$orgId/members/$uid"
        return try {
            authHelper.requireOnline("leave an organisation")
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val updatedMemberships = (userSnap.get("memberships") as? List<*>)
                ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
                .orEmpty()
                .filterNot { it.orgId == orgId }

            val batch = db.batch()
            batch.delete(db.collection("organisations").document(orgId).collection("members").document(uid))
            batch.update(
                userRef,
                mapOf(
                    "memberships" to updatedMemberships.map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.DELETE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "leaving organisation",
                    stepLabelHi = "संस्था छोड़ना"
                )
            )
        }
    }

    suspend fun migrateLegacyAdminMembersIfNeeded(
        orgId: String,
        members: List<CloudMember>
    ): Result<Int> {
        val actorUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val candidates = members.map { m ->
            OrgAccessEvaluator.LegacyAdminCandidate(
                uid = m.uid.ifBlank { m.id },
                name = m.name,
                rawRole = m.role,
                customRoleName = m.customRoleName,
                permissions = m.parsedPermissions,
                allSchools = m.allSchools,
                schoolIds = m.schools
            )
        }
        val plan = OrgAccessEvaluator.planLegacyAdminMigrations(candidates)
        if (plan.isEmpty()) return Result.success(0)

        val path = "organisations/$orgId/members"
        return try {
            if (!isOnlineProvider()) return Result.success(0)
            val orgRef = db.collection("organisations").document(orgId)
            val batch = db.batch()
            for (item in plan) {
                val memberRef = orgRef.collection("members").document(item.uid)
                batch.update(
                    memberRef,
                    mapOf(
                        "role" to item.newRole.name,
                        "customRoleName" to item.newCustomRoleName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val auditRef = orgRef.collection("auditLog").document()
                batch.set(
                    auditRef,
                    mapOf(
                        "actorUid" to actorUid,
                        "actorName" to authHelper.currentUserName().take(120),
                        "action" to "LEGACY_ADMIN_MIGRATED",
                        "targetType" to "member",
                        "targetId" to item.uid,
                        "summary" to item.auditSummary.take(290),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(plan.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.UPDATE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "migrating legacy Admin member",
                    stepLabelHi = "पुराने एडमिन सदस्य को अपडेट करना"
                )
            )
        }
    }

    suspend fun transferOwnership(
        org: CloudOrganisation,
        targetMember: CloudMember,
        typedOrgCode: String = org.code
    ): Result<Unit> {
        val currentOwnerUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "organisations/${org.id}"
        return try {
            authHelper.requireOnline("transfer ownership")
            val actorProfile = MemberAccessProfile(
                uid = currentOwnerUid,
                role = OrgRole.OWNER,
                status = MemberStatus.ACTIVE,
                allSchools = true,
                allowedSchoolIds = emptyList(),
                permissions = MemberPermissions.presetFor(OrgRole.OWNER)
            )
            val checklist = OrgAccessEvaluator.validateOwnershipTransferConfirmation(
                actor = actorProfile,
                target = targetMember.toAccessProfile(),
                typedCode = typedOrgCode,
                expectedOrgCode = org.code
            )
            if (!checklist.canConfirmTransfer) {
                return Result.failure(IllegalArgumentException(checklist.errorMessage ?: "Ownership transfer validation failed."))
            }

            val orgRef = db.collection("organisations").document(org.id)
            val orgCodesCol = db.collection("orgCodes")
            val codeRef = orgCodesCol.document(org.code)
            val aliasCodeClean = org.aliasCode.trim()
            val aliasRef = if (aliasCodeClean.isNotEmpty()) orgCodesCol.document(aliasCodeClean) else null
            val targetRef = orgRef.collection("members").document(targetMember.uid)
            val selfRef = orgRef.collection("members").document(currentOwnerUid)
            val userRef = db.collection("users").document(currentOwnerUid)
            val auditRef = orgRef.collection("auditLog").document()

            val formerOwnerPerms = MemberPermissions.presetFor(OrgRole.OFFICE_OPERATOR).copy(
                members = AccessLevel.NONE,
                settings = AccessLevel.NONE,
                salary = AccessLevel.NONE
            )

            val userSnap = userRef.get().await()
            val updatedMemberships = (userSnap.get("memberships") as? List<*>)
                ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
                .orEmpty()
                .map { entry ->
                    if (entry.orgId == org.id) entry.copy(role = OrgRole.OTHER.name) else entry
                }

            val batch = db.batch()
            batch.update(
                orgRef,
                mapOf(
                    "ownerUid" to targetMember.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(codeRef, mapOf("ownerUid" to targetMember.uid))
            if (aliasRef != null) {
                batch.update(aliasRef, mapOf("ownerUid" to targetMember.uid))
            }
            batch.update(
                targetRef,
                mapOf(
                    "role" to OrgRole.OWNER.name,
                    "allSchools" to true,
                    "permissions" to MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap(),
                    "customRoleName" to "",
                    "savedRoleId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                selfRef,
                mapOf(
                    "role" to OrgRole.OTHER.name,
                    "allSchools" to true,
                    "permissions" to formerOwnerPerms.toFirestoreMap(),
                    "customRoleName" to OrgAccessEvaluator.FORMER_OWNER_CUSTOM_ROLE_NAME,
                    "savedRoleId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (userSnap.exists()) {
                batch.update(
                    userRef,
                    mapOf(
                        "memberships" to updatedMemberships.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                auditRef,
                mapOf(
                    "actorUid" to currentOwnerUid,
                    "actorName" to authHelper.currentUserName().take(120),
                    "action" to "OWNERSHIP_TRANSFERRED",
                    "targetType" to "organisation",
                    "targetId" to targetMember.uid,
                    "summary" to "Transferred ownership of '${org.name}' to ${targetMember.name}".take(290),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.UPDATE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "transferring school ownership",
                    stepLabelHi = "स्कूल स्वामित्व स्थानांतरित करना"
                )
            )
        }
    }

    suspend fun completeTeacherProfile(
        orgId: String,
        name: String,
        mobile: String,
        photoBase64: String,
        requestedSubjects: List<String>,
        requestedClasses: List<String>,
        assignedSchoolIds: List<String> = emptyList(),
        wasAlreadyCompleted: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "organisations/$orgId/members/$uid"
        val cleanName = name.trim().ifBlank { authHelper.currentUserName() }.take(120)
        val cleanMobile = mobile.trim().take(40)
        val cleanPhoto = photoBase64.take(215_000)
        val cleanSubjects = requestedSubjects.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(30)
        val cleanClasses = requestedClasses.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(30)
        return try {
            db.collection("organisations").document(orgId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "mobile" to cleanMobile,
                        "teacherPhotoBase64" to cleanPhoto,
                        "requestedSubjects" to cleanSubjects,
                        "requestedClasses" to cleanClasses,
                        "teacherProfileCompleted" to true,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnFailureListener { e -> handleFirestoreError(e, OperationType.UPDATE, path) }

            val teacherDocId = TeachersAndSetupRepository.makeMemberTeacherDocId(uid)
            val teacherRef = db.collection("organisations").document(orgId)
                .collection("teachers").document(teacherDocId)
            val fullTeacherPayload = mapOf(
                "name" to cleanName,
                "mobile" to cleanMobile,
                "email" to authHelper.currentUserEmail().take(160),
                "photoBase64" to cleanPhoto,
                "subjects" to cleanSubjects,
                "schoolIds" to assignedSchoolIds.distinct().take(50),
                "maxPeriodsPerDay" to 7L,
                "maxConsecutivePeriods" to 3L,
                "weeklyOffDays" to emptyList<String>(),
                "active" to true,
                "linkedMemberUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (wasAlreadyCompleted) {
                teacherRef.update(
                    mapOf(
                        "name" to cleanName,
                        "mobile" to cleanMobile,
                        "photoBase64" to cleanPhoto,
                        "subjects" to cleanSubjects,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).addOnFailureListener {
                    teacherRef.set(fullTeacherPayload)
                        .addOnFailureListener { e2 ->
                            handleFirestoreError(e2, OperationType.CREATE, "organisations/$orgId/teachers/$teacherDocId")
                        }
                }
            } else {
                teacherRef.set(fullTeacherPayload)
                    .addOnFailureListener { e ->
                        handleFirestoreError(e, OperationType.CREATE, "organisations/$orgId/teachers/$teacherDocId")
                    }
            }

            authHelper.logAuditNonBlocking(
                orgId = orgId,
                action = "TEACHER_PROFILE_UPDATED",
                targetType = "member",
                targetId = uid,
                summary = "Completed teacher profile for $cleanName (${cleanSubjects.size} subject(s), ${cleanClasses.size} class(es))"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun touchLastActive(orgId: String) {
        val uid = auth.currentUser?.uid ?: return
        val path = "organisations/$orgId/members/$uid"
        try {
            db.collection("organisations").document(orgId)
                .collection("members").document(uid)
                .update(
                    mapOf(
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnFailureListener { e -> handleFirestoreError(e, OperationType.UPDATE, path) }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    fun observeDeletedUserUids(orgId: String): Flow<Set<String>> =
        SharedCollectionListeners.observeOrgCollection(db, orgId, "deletedUsers", includeMetadataChanges = false)
            .map { snap -> snap.documents.map { it.id }.toSet() }
}

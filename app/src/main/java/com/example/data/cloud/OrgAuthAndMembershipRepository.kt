package com.example.data.cloud

import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgAccessEvaluator
import com.example.domain.OrgCodeAliasEligibility
import com.example.domain.OrgCodeAliasPlanner
import com.example.domain.OrgCodeReservationResult
import com.example.domain.OrgCodeValidation
import com.example.domain.OrgRole
import com.example.domain.OrgSubscription
import com.example.domain.OrgSubscriptionStatus
import com.example.domain.BillingConstants
import com.example.domain.OrgPlanDocument
import com.example.domain.RemoteAdsConfig
import com.example.domain.RewardedAdFreeState
import com.example.domain.SchoolPlanCatalog
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

internal class OrgAuthAndMembershipRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val isOnlineProvider: () -> Boolean,
    private val auth: FirebaseAuth
) {
    private val db: FirebaseFirestore get() = dbProvider()

    internal fun requireOnline(actionLabel: String) {
        if (!isOnlineProvider()) {
            throw IllegalStateException("Internet connection is required to $actionLabel. Please reconnect and try again.")
        }
    }

    internal fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")

    internal fun currentUserName(): String =
        auth.currentUser?.displayName?.trim()?.ifEmpty { null }
            ?: auth.currentUser?.email?.substringBefore("@")?.ifEmpty { null }
            ?: "User"

    internal fun currentUserEmail(): String =
        auth.currentUser?.email.orEmpty()

    internal fun logAuditNonBlocking(
        orgId: String,
        action: String,
        targetType: String,
        targetId: String,
        summary: String,
        schoolId: String? = null
    ) {
        val uid = auth.currentUser?.uid ?: return
        val entryId = "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val path = "organisations/$orgId/auditLog/$entryId"
        try {
            val payload = mutableMapOf<String, Any>(
                "actorUid" to uid,
                "actorName" to currentUserName().take(120),
                "action" to action.take(80),
                "targetType" to targetType,
                "targetId" to targetId.take(128),
                "summary" to summary.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!schoolId.isNullOrBlank()) {
                payload["schoolId"] = schoolId.take(128)
            }
            db.collection("organisations").document(orgId)
                .collection("auditLog").document(entryId)
                .set(payload)
                .addOnFailureListener { e -> handleFirestoreError(e, OperationType.CREATE, path) }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    // =========================================================================
    // 1. USER PROFILE & MEMBERSHIPS (users/{uid})
    // =========================================================================
    suspend fun ensureUserDocumentExists(): Result<CloudUserAccount> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val ref = db.collection("users").document(uid)
            val snap = if (isOnlineProvider()) {
                ref.get().await()
            } else {
                try {
                    ref.get(Source.CACHE).await()
                } catch (_: Exception) {
                    return Result.success(
                        CloudUserAccount(id = uid, uid = uid, name = currentUserName(), email = currentUserEmail())
                    )
                }
            }
            if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "name" to currentUserName(),
                    "email" to currentUserEmail(),
                    "memberships" to emptyList<Map<String, Any>>(),
                    "pendingRequests" to emptyList<Map<String, Any>>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                val created = ref.get().await()
                Result.success(parseUserAccount(created, uid))
            } else {
                Result.success(parseUserAccount(snap, uid))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserAccount(uid: String): Flow<CloudUserAccount> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap -> parseUserAccount(snap, uid) }

    private fun parseUserAccount(snap: DocumentSnapshot, uid: String): CloudUserAccount {
        if (!snap.exists()) {
            return CloudUserAccount(
                id = uid,
                uid = uid,
                name = currentUserName(),
                email = currentUserEmail()
            )
        }
        val rawMemberships = (snap.get("memberships") as? List<*>)
            ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
            ?: emptyList()
        val rawPending = (snap.get("pendingRequests") as? List<*>)
            ?.mapNotNull { CloudPendingRequestRef.fromMap(it as? Map<*, *>) }
            ?: emptyList()
        return CloudUserAccount(
            id = snap.id,
            uid = snap.getString("uid").orEmpty().ifBlank { uid },
            name = snap.getString("name").orEmpty().ifBlank { currentUserName() },
            email = snap.getString("email").orEmpty().ifBlank { currentUserEmail() },
            memberships = rawMemberships,
            pendingRequests = rawPending,
            createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
            updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        )
    }

    // =========================================================================
    // 2. ORGANISATION CODE AVAILABILITY & EXACT LOOKUP (orgCodes/{code})
    // =========================================================================
    suspend fun lookupOrgCode(rawCode: String): Result<CloudOrgCodeLookup?> {
        val validation = OrgAccessEvaluator.validateOrgCode(rawCode)
        if (validation is OrgCodeValidation.Invalid) {
            return Result.failure(IllegalArgumentException(validation.reason))
        }
        val code = (validation as OrgCodeValidation.Valid).normalized
        val path = "orgCodes/$code"
        return try {
            requireUid()
            requireOnline("check or look up an Organisation Code")
            val snap = db.collection("orgCodes").document(code).get().await()
            if (!snap.exists()) {
                Result.success(null)
            } else {
                Result.success(
                    CloudOrgCodeLookup(
                        code = snap.id,
                        orgId = snap.getString("orgId").orEmpty(),
                        name = snap.getString("name").orEmpty(),
                        ownerUid = snap.getString("ownerUid").orEmpty(),
                        createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * ORG-CODE-2 — Reserves a unique 8-character alias code (up to 5 attempts via [lookupOrgCode])
     * and commits `organisations/{orgId}.aliasCode` + `orgCodes/{aliasCode}` atomically in one batch.
     * Returns the uppercase display alias code on success.
     */
    suspend fun createOrgAliasCode(org: CloudOrganisation): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isOwner = uid == org.ownerUid
        val initialEligibility = OrgCodeAliasPlanner.evaluateEligibility(
            featureEnabled = OrgCodeAliasFlags.isAliasCodeEnabled(),
            isOwner = isOwner,
            primaryCode = org.code,
            existingAliasCode = org.aliasCode
        )
        if (initialEligibility != OrgCodeAliasEligibility.Eligible) {
            return Result.failure(IllegalStateException("ALIAS_INELIGIBLE:${initialEligibility::class.simpleName}"))
        }
        var currentPath = "organisations/${org.id}"
        return try {
            requireOnline("create a short school code")
            var lastError: Throwable? = null
            repeat(OrgCodeAliasPlanner.MAX_RESERVATION_ATTEMPTS) {
                val reserved = OrgCodeAliasPlanner.reserveAliasCode(
                    featureEnabled = OrgCodeAliasFlags.isAliasCodeEnabled(),
                    isOwner = isOwner,
                    primaryCode = org.code,
                    existingAliasCode = org.aliasCode,
                    maxAttempts = OrgCodeAliasPlanner.MAX_RESERVATION_ATTEMPTS,
                    isAvailable = { candidateStorageId ->
                        lookupOrgCode(candidateStorageId).map { it == null }
                    }
                )
                val available = when (reserved) {
                    is OrgCodeReservationResult.Available -> reserved
                    OrgCodeReservationResult.Exhausted -> {
                        return Result.failure(IllegalStateException("Could not reserve a unique short school code. Please try again."))
                    }
                    is OrgCodeReservationResult.Error -> return Result.failure(reserved.cause)
                }

                currentPath = "orgCodes/${available.storageId}"
                val orgRef = db.collection("organisations").document(org.id)
                val aliasRef = db.collection("orgCodes").document(available.storageId)
                val batch = db.batch()
                batch.set(
                    aliasRef,
                    OrgCodeAliasPlanner.buildOrgCodeDocFields(
                        orgId = org.id,
                        orgName = org.name,
                        ownerUid = uid,
                        createdAtValue = FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    orgRef,
                    OrgCodeAliasPlanner.buildOrgAliasUpdateFields(
                        aliasStorageId = available.storageId,
                        updatedAtValue = FieldValue.serverTimestamp()
                    )
                )
                try {
                    batch.commit().await()
                    return Result.success(available.displayCode)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                    val msg = e.message.orEmpty().lowercase()
                    val isCollision = msg.contains("already") || msg.contains("exists")
                    if (!isCollision) {
                        handleFirestoreError(e, OperationType.WRITE, currentPath)
                        return Result.failure(e)
                    }
                }
            }
            Result.failure(lastError ?: IllegalStateException("Could not reserve a unique short school code. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. CREATE ORGANISATION (Atomic Transaction: org + code + first school + OWNER)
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
    ): Result<CloudMembershipEntry> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Please sign in first."))
        val cleanOrgName = orgName.trim()
        val cleanSchoolName = firstSchoolName.trim()
        if (cleanOrgName.length < 2) return Result.failure(IllegalArgumentException("Organisation name must be at least 2 characters."))
        if (cleanSchoolName.isEmpty()) return Result.failure(IllegalArgumentException("First school name is required."))
        val codeVal = OrgAccessEvaluator.validateOrgCode(rawCode)
        if (codeVal is OrgCodeValidation.Invalid) return Result.failure(IllegalArgumentException(codeVal.reason))
        val code = (codeVal as OrgCodeValidation.Valid).normalized

        val orgId = "org_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val firstSchoolId = "sch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "organisations/$orgId"

        return try {
            requireOnline("create an organisation and reserve its code")
            ensureUserDocumentExists()

            val orgCodeRef = db.collection("orgCodes").document(code)
            val orgRef = db.collection("organisations").document(orgId)
            val memberRef = orgRef.collection("members").document(uid)
            val schoolRef = orgRef.collection("schools").document(firstSchoolId)
            val userRef = db.collection("users").document(uid)
            val auditRef = orgRef.collection("auditLog").document("audit_org_created")

            val (defaultGroups, defaultClasses) = when (firstTemplateSource) {
                com.example.data.SchoolTemplateSource.CoachingTemplate -> OrgCloudRepository.buildCoachingTemplateStructures()
                com.example.data.SchoolTemplateSource.AcademyTemplate -> OrgCloudRepository.buildAcademyTemplateStructures()
                com.example.data.SchoolTemplateSource.K12Template -> OrgCloudRepository.buildK12TemplateStructures()
                else -> OrgCloudRepository.buildDefaultTemplateStructures()
            }
            val ownerEntry = CloudMembershipEntry(
                orgId = orgId,
                orgName = cleanOrgName,
                orgCode = code,
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue
            )

            db.runTransaction { tx ->
                val existingCode = tx.get(orgCodeRef)
                if (existingCode.exists()) {
                    throw IllegalStateException("Organisation code '$code' is already taken.")
                }
                val userSnap = tx.get(userRef)
                val existingMemberships = (userSnap.get("memberships") as? List<*>)
                    ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
                    .orEmpty()
                    .filterNot { it.orgId == orgId }
                val updatedMemberships = (existingMemberships + ownerEntry).map { it.toMap() }

                tx.set(
                    orgCodeRef,
                    mapOf(
                        "orgId" to orgId,
                        "name" to cleanOrgName,
                        "ownerUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    orgRef,
                    mapOf(
                        "name" to cleanOrgName,
                        "code" to code,
                        "ownerUid" to uid,
                        "contactMobile" to contactMobile.trim().take(40),
                        "contactEmail" to contactEmail.trim().take(160),
                        "settings" to CloudOrgSettings().toMap(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    memberRef,
                    mapOf(
                        "uid" to uid,
                        "name" to currentUserName().take(120),
                        "email" to currentUserEmail().take(160),
                        "mobile" to contactMobile.trim().take(40),
                        "role" to OrgRole.OWNER.name,
                        "status" to MemberStatus.ACTIVE.wireValue,
                        "allSchools" to true,
                        "schools" to emptyList<String>(),
                        "permissions" to MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap(),
                        "teacherProfileCompleted" to true,
                        "teacherPhotoBase64" to "",
                        "requestedSubjects" to emptyList<String>(),
                        "requestedClasses" to emptyList<String>(),
                        "assignedClassSubjects" to emptyList<String>(),
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val initialEnv = when (firstTemplateSource) {
                    com.example.data.SchoolTemplateSource.CoachingTemplate,
                    com.example.data.SchoolTemplateSource.AcademyTemplate -> "coaching"
                    else -> "school"
                }
                tx.set(
                    schoolRef,
                    mapOf(
                        "schoolKey" to firstSchoolId,
                        "name" to cleanSchoolName.take(120),
                        "address" to firstSchoolAddress.trim().take(300),
                        "mobile" to firstSchoolMobile.trim().take(40),
                        "email" to firstSchoolEmail.trim().take(160),
                        "logoBase64" to firstSchoolLogoBase64.take(215_000),
                        "active" to true,
                        "classGroups" to defaultGroups.map { it.toMap() },
                        "classes" to defaultClasses.map { it.toMap() },
                        "institutionEnvironment" to initialEnv,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "memberships" to updatedMemberships,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    mapOf(
                        "actorUid" to uid,
                        "actorName" to currentUserName().take(120),
                        "action" to "ORG_CREATED",
                        "targetType" to "organisation",
                        "targetId" to orgId,
                        "summary" to "Created organisation '$cleanOrgName' ($code) with first school '$cleanSchoolName'",
                        "schoolId" to firstSchoolId,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(ownerEntry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 4. JOIN REQUESTS & ONE-TIME INVITE CODES
    // =========================================================================
    suspend fun submitJoinRequest(
        orgLookup: CloudOrgCodeLookup,
        displayName: String,
        message: String,
        requestedRole: OrgRole = OrgRole.OTHER,
        phone: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeRole = if (requestedRole in OrgRole.joinRequestRoles) requestedRole else OrgRole.OTHER
        val cleanPhone = phone.trim().take(40)
        val cleanMessage = message.trim().take(400)
        val reqPath = "organisations/${orgLookup.orgId}/joinRequests/$uid"
        return try {
            requireOnline("send a join request")
            ensureUserDocumentExists()
            val reqRef = db.collection("organisations").document(orgLookup.orgId)
                .collection("joinRequests").document(uid)
            val userRef = db.collection("users").document(uid)

            val pendingEntry = CloudPendingRequestRef(
                orgId = orgLookup.orgId,
                orgName = orgLookup.name,
                orgCode = orgLookup.code,
                requestedRole = safeRole.name,
                status = "pending",
                phone = cleanPhone,
                message = cleanMessage,
                rejectionReason = ""
            )

            val existingReq = reqRef.get().await()
            val batch = db.batch()
            if (existingReq.exists()) {
                batch.update(
                    reqRef,
                    mapOf(
                        "name" to displayName.trim().ifBlank { currentUserName() }.take(120),
                        "phone" to cleanPhone,
                        "message" to cleanMessage,
                        "requestedRole" to safeRole.name,
                        "status" to "pending",
                        "rejectionReason" to "",
                        "reviewedByUid" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.set(
                    reqRef,
                    mapOf(
                        "uid" to uid,
                        "name" to displayName.trim().ifBlank { currentUserName() }.take(120),
                        "email" to currentUserEmail().take(160),
                        "phone" to cleanPhone,
                        "message" to cleanMessage,
                        "requestedRole" to safeRole.name,
                        "status" to "pending",
                        "rejectionReason" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val userSnap = userRef.get().await()
            val existingPending = (userSnap.get("pendingRequests") as? List<*>)
                ?.mapNotNull { CloudPendingRequestRef.fromMap(it as? Map<*, *>) }
                .orEmpty()
                .filterNot { it.orgId == orgLookup.orgId }
            batch.update(
                userRef,
                mapOf(
                    "pendingRequests" to (existingPending + pendingEntry).map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, reqPath)
            Result.failure(e)
        }
    }

    suspend fun cancelJoinRequest(orgId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqPath = "organisations/$orgId/joinRequests/$uid"
        return try {
            requireOnline("cancel a join request")
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val updatedPending = (userSnap.get("pendingRequests") as? List<*>)
                ?.mapNotNull { CloudPendingRequestRef.fromMap(it as? Map<*, *>) }
                .orEmpty()
                .filterNot { it.orgId == orgId }

            val batch = db.batch()
            batch.delete(db.collection("organisations").document(orgId).collection("joinRequests").document(uid))
            batch.update(
                userRef,
                mapOf(
                    "pendingRequests" to updatedPending.map { it.toMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, reqPath)
            Result.failure(e)
        }
    }

    suspend fun syncUserMembershipsAndPendingStatus(): Result<CloudUserAccount> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val account = ensureUserDocumentExists().getOrThrow()
            if (!isOnlineProvider()) {
                return Result.success(account)
            }
            var changed = false
            val newMemberships = mutableListOf<CloudMembershipEntry>()
            val newPending = mutableListOf<CloudPendingRequestRef>()

            for (entry in account.memberships) {
                val mSnap = try {
                    db.collection("organisations").document(entry.orgId)
                        .collection("members").document(uid).get().await()
                } catch (_: Exception) {
                    null
                }
                if (mSnap == null || !mSnap.exists()) {
                    changed = true
                    continue
                }
                val status = mSnap.getString("status").orEmpty()
                if (status != MemberStatus.ACTIVE.wireValue) {
                    changed = true
                    continue
                }
                val liveRole = mSnap.getString("role").orEmpty().ifBlank { entry.role }
                if (liveRole != entry.role) changed = true
                newMemberships.add(entry.copy(role = liveRole, status = MemberStatus.ACTIVE.wireValue))
            }

            for (req in account.pendingRequests) {
                val mSnap = try {
                    db.collection("organisations").document(req.orgId)
                        .collection("members").document(uid).get().await()
                } catch (_: Exception) {
                    null
                }
                if (mSnap != null && mSnap.exists() && mSnap.getString("status") == MemberStatus.ACTIVE.wireValue) {
                    val approvedRole = mSnap.getString("role").orEmpty().ifBlank { req.requestedRole }
                    if (newMemberships.none { it.orgId == req.orgId }) {
                        newMemberships.add(
                            CloudMembershipEntry(
                                orgId = req.orgId,
                                orgName = req.orgName,
                                orgCode = req.orgCode,
                                role = approvedRole,
                                status = MemberStatus.ACTIVE.wireValue
                            )
                        )
                    }
                    changed = true
                    continue
                }
                val reqSnap = try {
                    db.collection("organisations").document(req.orgId)
                        .collection("joinRequests").document(uid).get().await()
                } catch (_: Exception) {
                    null
                }
                if (reqSnap == null || !reqSnap.exists()) {
                    changed = true
                    continue
                }
                val liveStatus = reqSnap.getString("status").orEmpty().ifBlank { "pending" }
                val liveReason = reqSnap.getString("rejectionReason").orEmpty()
                val livePhone = reqSnap.getString("phone").orEmpty()
                val liveMessage = reqSnap.getString("message").orEmpty()
                if (liveStatus != req.status || liveReason != req.rejectionReason || livePhone != req.phone || liveMessage != req.message) {
                    changed = true
                }
                newPending.add(
                    req.copy(
                        status = liveStatus,
                        rejectionReason = liveReason,
                        phone = livePhone,
                        message = liveMessage
                    )
                )
            }

            if (changed) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "memberships" to newMemberships.map { it.toMap() },
                        "pendingRequests" to newPending.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(account.copy(memberships = newMemberships, pendingRequests = newPending))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createInviteCode(
        orgId: String,
        orgName: String,
        presetRole: OrgRole,
        allSchools: Boolean,
        schoolIds: List<String>,
        permissions: MemberPermissions,
        expiresInHours: Int
    ): Result<CloudInviteCode> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeRole = if (presetRole == OrgRole.OWNER) OrgRole.OTHER else presetRole
        val effectiveAllSchools = if (safeRole.isTransportOnly) false else allSchools
        val effectiveSchools = if (safeRole.isTransportOnly || effectiveAllSchools) emptyList() else schoolIds.take(50)
        val effectivePermissions = if (safeRole.isTransportOnly) MemberPermissions() else permissions
        val code = OrgCloudRepository.generateShortInviteCode()
        val path = "organisations/$orgId/inviteCodes/$code"
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + expiresInHours.coerceIn(1, 720) * 3600_000L))
        return try {
            requireOnline("create an invite code")
            val payload = mapOf(
                "code" to code,
                "orgId" to orgId,
                "orgName" to orgName.take(120),
                "presetRole" to safeRole.name,
                "allSchools" to effectiveAllSchools,
                "schools" to effectiveSchools,
                "permissions" to effectivePermissions.toFirestoreMap(),
                "createdByUid" to uid,
                "expiresAt" to expiresAt,
                "usedByUid" to "",
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("organisations").document(orgId)
                .collection("inviteCodes").document(code)
                .set(payload).await()
            logAuditNonBlocking(
                orgId = orgId,
                action = "INVITE_CREATED",
                targetType = "invite",
                targetId = code,
                summary = "Created one-time ${safeRole.label} invite code $code (expires in ${expiresInHours}h)"
            )
            Result.success(
                CloudInviteCode(
                    id = code,
                    code = code,
                    orgId = orgId,
                    orgName = orgName,
                    presetRole = safeRole.name,
                    allSchools = effectiveAllSchools,
                    schools = effectiveSchools,
                    permissions = effectivePermissions.toFirestoreMap(),
                    createdByUid = uid,
                    expiresAt = expiresAt,
                    usedByUid = ""
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(
                wrapFirestoreOperationError(
                    exception = e,
                    operationType = OperationType.CREATE,
                    path = path,
                    stepIndex = 1,
                    totalSteps = 1,
                    stepLabelEn = "creating invite code",
                    stepLabelHi = "इनवाइट कोड बनाना"
                )
            )
        }
    }

    suspend fun deleteInviteCode(orgId: String, inviteCode: String): Result<Unit> {
        val path = "organisations/$orgId/inviteCodes/$inviteCode"
        return try {
            requireUid()
            requireOnline("revoke an invite code")
            db.collection("organisations").document(orgId)
                .collection("inviteCodes").document(inviteCode)
                .delete().await()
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
                    stepLabelEn = "revoking invite code",
                    stepLabelHi = "इनवाइट कोड रद्द करना"
                )
            )
        }
    }

    suspend fun redeemInviteCode(rawOrgCode: String, rawInviteCode: String): Result<CloudMembershipEntry> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val lookup = lookupOrgCode(rawOrgCode).getOrElse { return Result.failure(it) }
            ?: return Result.failure(IllegalArgumentException("Organisation code not found."))
        val inviteCode = rawInviteCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (inviteCode.length < 6) {
            return Result.failure(IllegalArgumentException("Please enter a valid invite code."))
        }
        val path = "organisations/${lookup.orgId}/inviteCodes/$inviteCode"
        return try {
            requireOnline("redeem an invite code")
            ensureUserDocumentExists()
            val inviteRef = db.collection("organisations").document(lookup.orgId)
                .collection("inviteCodes").document(inviteCode)
            val memberRef = db.collection("organisations").document(lookup.orgId)
                .collection("members").document(uid)
            val userRef = db.collection("users").document(uid)

            val entry = db.runTransaction { tx ->
                val invSnap = tx.get(inviteRef)
                if (!invSnap.exists()) throw IllegalArgumentException("Invite code not found.")
                val usedBy = invSnap.getString("usedByUid").orEmpty()
                if (usedBy.isNotBlank()) throw IllegalStateException("This one-time invite code has already been used.")
                val exp = invSnap.getTimestamp("expiresAt")
                if (exp == null || exp.toDate().time <= System.currentTimeMillis()) {
                    throw IllegalStateException("This invite code has expired.")
                }

                val presetRole = invSnap.getString("presetRole").orEmpty().ifBlank { OrgRole.TEACHER.name }
                val allSchools = invSnap.getBoolean("allSchools") ?: false
                val schools = (invSnap.get("schools") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                val rawPerms = invSnap.get("permissions") as? Map<*, *>
                val perms = MemberPermissions.fromMap(rawPerms).toFirestoreMap()

                val userSnap = tx.get(userRef)
                val existingMemberships = (userSnap.get("memberships") as? List<*>)
                    ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
                    .orEmpty()
                    .filterNot { it.orgId == lookup.orgId }
                val membershipEntry = CloudMembershipEntry(
                    orgId = lookup.orgId,
                    orgName = lookup.name,
                    orgCode = lookup.code,
                    role = presetRole,
                    status = MemberStatus.ACTIVE.wireValue
                )

                tx.update(
                    inviteRef,
                    mapOf(
                        "usedByUid" to uid,
                        "usedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    memberRef,
                    mapOf(
                        "uid" to uid,
                        "name" to currentUserName().take(120),
                        "email" to currentUserEmail().take(160),
                        "mobile" to "",
                        "role" to presetRole,
                        "status" to MemberStatus.ACTIVE.wireValue,
                        "allSchools" to allSchools,
                        "schools" to schools,
                        "permissions" to perms,
                        "teacherProfileCompleted" to (presetRole != OrgRole.TEACHER.name),
                        "teacherPhotoBase64" to "",
                        "requestedSubjects" to emptyList<String>(),
                        "requestedClasses" to emptyList<String>(),
                        "assignedClassSubjects" to emptyList<String>(),
                        "inviteCodeUsed" to inviteCode,
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "memberships" to (existingMemberships + membershipEntry).map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                membershipEntry
            }.await()

            logAuditNonBlocking(
                orgId = lookup.orgId,
                action = "INVITE_REDEEMED",
                targetType = "member",
                targetId = uid,
                summary = "${currentUserName()} joined via one-time invite code $inviteCode as ${OrgRole.fromRaw(entry.role).label}"
            )
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 5. ORGANISATION & OWN MEMBER + ADS / BILLING OBSERVATION
    // =========================================================================
    fun observeOrganisation(orgId: String): Flow<CloudOrganisation?> =
        db.collection("organisations").document(orgId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else CloudOrganisation(
                    id = snap.id,
                    name = snap.getString("name").orEmpty(),
                    code = snap.getString("code").orEmpty(),
                    aliasCode = snap.getString("aliasCode").orEmpty(),
                    ownerUid = snap.getString("ownerUid").orEmpty(),
                    contactMobile = snap.getString("contactMobile").orEmpty(),
                    contactEmail = snap.getString("contactEmail").orEmpty(),
                    settings = CloudOrgSettings.fromMap(snap.get("settings") as? Map<*, *>),
                    subscription = CloudOrgSubscription.fromMap(snap.get("subscription") as? Map<*, *>),
                    createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                )
            }

    fun observeOwnMember(orgId: String, uid: String): Flow<CloudMember?> =
        observeOwnMemberWithMeta(orgId, uid).map { it.member }

    fun observeOwnMemberWithMeta(orgId: String, uid: String): Flow<MemberSnapshotWithMeta> =
        db.collection("organisations").document(orgId)
            .collection("members").document(uid)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                MemberSnapshotWithMeta(
                    member = if (snap.exists()) parseCloudMember(snap) else null,
                    isFromCache = snap.metadata.isFromCache(),
                    hasPendingWrites = snap.metadata.hasPendingWrites()
                )
            }

    fun observeRemoteAdsConfig(): Flow<RemoteAdsConfig> =
        db.collection("appConfig").document("adsConfig")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) {
                    RemoteAdsConfig()
                } else {
                    RemoteAdsConfig(
                        globalEnabled = snap.getBoolean("globalEnabled") ?: true,
                        todayBannerEnabled = snap.getBoolean("todayBannerEnabled") ?: true,
                        orgChooserBannerEnabled = snap.getBoolean("orgChooserBannerEnabled") ?: true,
                        schoolChooserBannerEnabled = snap.getBoolean("schoolChooserBannerEnabled") ?: true,
                        studentListBannerEnabled = snap.getBoolean("studentListBannerEnabled") ?: true,
                        teacherListBannerEnabled = snap.getBoolean("teacherListBannerEnabled") ?: true,
                        reportListBannerEnabled = snap.getBoolean("reportListBannerEnabled") ?: true,
                        timetableViewBannerEnabled = snap.getBoolean("timetableViewBannerEnabled") ?: true,
                        pdfCloseInterstitialEnabled = snap.getBoolean("pdfCloseInterstitialEnabled") ?: true,
                        rewardedAdFreeEnabled = snap.getBoolean("rewardedAdFreeEnabled") ?: true,
                        requireServerVerifiedRewards = snap.getBoolean("requireServerVerifiedRewards") ?: false,
                        planTrialDays = (snap.getLong("planTrialDays")?.toInt() ?: SchoolPlanCatalog.DEFAULT_TRIAL_DAYS).coerceIn(0, 365),
                        aseemInternalCap = (snap.getLong("aseemInternalCap")?.toInt() ?: SchoolPlanCatalog.DEFAULT_ASEEM_INTERNAL_CAP).coerceIn(1_001, 100_000),
                        adsInterstitialEnabled = snap.getBoolean("ads_interstitial_enabled")
                            ?: snap.getBoolean("pdfCloseInterstitialEnabled")
                            ?: true,
                        adsInterstitialMinGapSeconds = (snap.getLong("ads_interstitial_min_gap_seconds")?.toInt()
                            ?: com.example.domain.InterstitialCapPolicy.DEFAULT_MIN_GAP_SECONDS).coerceIn(
                            com.example.domain.InterstitialCapPolicy.MIN_GAP_CLAMP_SECONDS,
                            com.example.domain.InterstitialCapPolicy.MAX_GAP_CLAMP_SECONDS
                        ),
                        adsInterstitialMaxPerDay = (snap.getLong("ads_interstitial_max_per_day")?.toInt()
                            ?: 4).coerceIn(0, com.example.domain.InterstitialCapPolicy.SILENT_SAFETY_DAILY_CAP),
                        adsAppOpenEnabled = snap.getBoolean("ads_app_open_enabled") ?: true,
                        adsAppOpenMinGapMinutes = (snap.getLong("ads_app_open_min_gap_minutes")?.toInt()
                            ?: com.example.domain.AppOpenCapPolicy.DEFAULT_MIN_GAP_MINUTES).coerceIn(
                            com.example.domain.AppOpenCapPolicy.MIN_GAP_CLAMP_MINUTES,
                            com.example.domain.AppOpenCapPolicy.MAX_GAP_CLAMP_MINUTES
                        ),
                        adsBannerRefreshSeconds = (snap.getLong("ads_banner_refresh_seconds")?.toInt()
                            ?: com.example.domain.AdBannerRetryPolicy.DEFAULT_REFRESH_SECONDS).coerceIn(
                            com.example.domain.AdBannerRetryPolicy.MIN_REFRESH_SECONDS,
                            com.example.domain.AdBannerRetryPolicy.MAX_REFRESH_SECONDS
                        ),
                        adsNativeEnabled = snap.getBoolean("ads_native_enabled") ?: true,
                        rewardedQuickEnabled = snap.getBoolean("rewarded_quick_enabled") ?: true,
                        rewardedQuickMinutes = (snap.getLong("rewarded_quick_minutes")?.toInt()
                            ?: com.example.domain.RewardedLadderEngine.DEFAULT_QUICK_REWARD_MINUTES).coerceIn(
                            com.example.domain.RewardedLadderEngine.MIN_QUICK_REWARD_MINUTES,
                            com.example.domain.RewardedLadderEngine.MAX_QUICK_REWARD_MINUTES
                        ),
                        busSlotPriceRs = (snap.getLong("bus_slot_price_rs")?.toInt()
                            ?: com.example.domain.TransportPlanConstants.DEFAULT_BUS_SLOT_PRICE_RS).coerceIn(
                            com.example.domain.TransportPlanConstants.MIN_SLOT_PRICE_RS,
                            com.example.domain.TransportPlanConstants.MAX_SLOT_PRICE_RS
                        ),
                        vanSlotPriceRs = (snap.getLong("van_slot_price_rs")?.toInt()
                            ?: com.example.domain.TransportPlanConstants.DEFAULT_VAN_SLOT_PRICE_RS).coerceIn(
                            com.example.domain.TransportPlanConstants.MIN_SLOT_PRICE_RS,
                            com.example.domain.TransportPlanConstants.MAX_SLOT_PRICE_RS
                        )
                    )
                }
            }
            .catch { emit(RemoteAdsConfig()) }

    suspend fun fetchOrgPlanDocument(orgId: String): Result<OrgPlanDocument?> {
        if (auth.currentUser == null || orgId.isBlank()) {
            return Result.success(null)
        }
        val path = "organisations/$orgId/${SchoolPlanCatalog.PLAN_DOC_COLLECTION}/${SchoolPlanCatalog.PLAN_DOC_ID}"
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection(SchoolPlanCatalog.PLAN_DOC_COLLECTION)
                .document(SchoolPlanCatalog.PLAN_DOC_ID)
                .get()
                .await()
            ReadMeter.recordOneShotGet("organisations/$orgId/${SchoolPlanCatalog.PLAN_DOC_COLLECTION}", if (snap.exists()) 1 else 0)
            if (!snap.exists()) {
                Result.success(null)
            } else {
                val rawOverrides = snap.get("limitOverrides") as? Map<*, *>
                val parsedOverrides = buildMap<String, Int> {
                    rawOverrides?.forEach { (k, v) ->
                        val key = (k as? String)?.trim().orEmpty()
                        val value = (v as? Number)?.toInt() ?: 0
                        if (key.isNotEmpty() && value > 0) put(key, value)
                    }
                }
                val resolvedExpMs = snap.getLong("expiryTimeMs")?.takeIf { it > 0L }
                    ?: snap.getLong("expiresAtMs")?.takeIf { it > 0L }
                val doc = OrgPlanDocument(
                    planId = snap.getString("planId").orEmpty().ifBlank { SchoolPlanTier.AARAMBH.id },
                    state = SchoolPlanState.fromWire(snap.getString("state")) ?: SchoolPlanState.FREE,
                    activeChildCount = (snap.getLong("activeChildCount")?.toInt() ?: 0).coerceAtLeast(0),
                    countedAtMs = (snap.getLong("countedAtMs") ?: 0L).coerceAtLeast(0L),
                    trialEndsAtMs = (snap.getLong("trialEndsAtMs") ?: 0L).coerceAtLeast(0L),
                    expiresAtMs = resolvedExpMs,
                    limitOverrides = parsedOverrides,
                    updatedAtMs = snap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L,
                    productId = snap.getString("productId").orEmpty(),
                    basePlanId = snap.getString("basePlanId").orEmpty(),
                    autoRenewing = snap.getBoolean("autoRenewing") ?: false,
                    purchaseTokenHash = snap.getString("purchaseTokenHash").orEmpty(),
                    verifiedAtMs = (snap.getLong("verifiedAtMs") ?: 0L).coerceAtLeast(0L),
                    latestOrderId = snap.getString("latestOrderId").orEmpty(),
                    overLimit = snap.getBoolean("overLimit") ?: false
                )
                Result.success(doc)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun syncOrgPlanCacheOrInitialize(
        orgId: String,
        activeChildCount: Int,
        countedAtMs: Long,
        trialEndsAtMs: Long,
        initialState: SchoolPlanState
    ): Result<Unit> {
        if (auth.currentUser == null || orgId.isBlank()) {
            return Result.failure(IllegalStateException("Not signed in"))
        }
        if (!isOnlineProvider()) {
            return Result.success(Unit)
        }
        val path = "organisations/$orgId/${SchoolPlanCatalog.PLAN_DOC_COLLECTION}/${SchoolPlanCatalog.PLAN_DOC_ID}"
        return try {
            val docRef = db.collection("organisations").document(orgId)
                .collection(SchoolPlanCatalog.PLAN_DOC_COLLECTION)
                .document(SchoolPlanCatalog.PLAN_DOC_ID)
            val snap = docRef.get().await()
            ReadMeter.recordOneShotGet("organisations/$orgId/${SchoolPlanCatalog.PLAN_DOC_COLLECTION}", if (snap.exists()) 1 else 0)
            val safeCount = activeChildCount.coerceIn(0, 500_000).toLong()
            val safeCountedAt = countedAtMs.coerceAtLeast(0L)
            if (!snap.exists()) {
                val allowedInitState = if (initialState == SchoolPlanState.TRIAL_7D) {
                    SchoolPlanState.TRIAL_7D.wireValue
                } else {
                    SchoolPlanState.FREE.wireValue
                }
                val payload = mapOf(
                    "planId" to SchoolPlanTier.AARAMBH.id,
                    "state" to allowedInitState,
                    "activeChildCount" to safeCount,
                    "countedAtMs" to safeCountedAt,
                    "trialEndsAtMs" to trialEndsAtMs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                logAuditNonBlocking(
                    orgId = orgId,
                    action = "SCHOOL_PLAN_INITIALIZED",
                    targetType = "schoolPlan",
                    targetId = SchoolPlanCatalog.PLAN_DOC_ID,
                    summary = "Initialised school plan state ($allowedInitState) with $safeCount active child(ren)"
                )
            } else {
                docRef.update(
                    mapOf(
                        "activeChildCount" to safeCount,
                        "countedAtMs" to safeCountedAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun countActiveStudentsForSchoolCountAggregate(
        orgId: String,
        schoolDocId: String,
        session: String
    ): Result<Int> {
        if (auth.currentUser == null || orgId.isBlank() || schoolDocId.isBlank()) {
            return Result.failure(IllegalStateException("Missing parameters"))
        }
        val path = "organisations/$orgId/schools/$schoolDocId/students"
        return try {
            val baseCol = db.collection("organisations").document(orgId)
                .collection("schools").document(schoolDocId)
                .collection("students")
            val query = if (session.isNotBlank()) {
                baseCol.whereEqualTo("session", session.trim()).whereEqualTo("status", "ACTIVE")
            } else {
                baseCol.whereEqualTo("status", "ACTIVE")
            }
            val aggregate = query.count().get(AggregateSource.SERVER).await()
            ReadMeter.recordOneShotGet("$path#count", 1)
            Result.success(aggregate.count.toInt().coerceAtLeast(0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun verifyPlaySubscriptionWithServer(
        orgId: String,
        purchaseToken: String,
        productId: String = BillingConstants.LEGACY_PRODUCT_AD_FREE,
        basePlanId: String = "",
        packageName: String = ""
    ): Result<OrgSubscription> {
        if (auth.currentUser == null) {
            return Result.failure(IllegalStateException("Not signed in"))
        }
        if (!isOnlineProvider()) {
            return Result.failure(IllegalStateException("Offline"))
        }
        return try {
            val functions = FirebaseFunctions.getInstance(BillingConstants.FUNCTIONS_REGION)
            val payload = hashMapOf<String, Any>(
                "orgId" to orgId,
                "purchaseToken" to purchaseToken,
                "productId" to productId,
                "basePlanId" to basePlanId
            )
            if (packageName.isNotBlank()) {
                payload["packageName"] = packageName.trim()
            }
            val result = functions
                .getHttpsCallable(BillingConstants.FN_VERIFY_PURCHASE)
                .call(payload)
                .await()
            val dataMap = result.data as? Map<*, *>
            val subMap = (dataMap?.get("subscription") as? Map<*, *>) ?: dataMap
            val parsed = OrgSubscription(
                status = OrgSubscriptionStatus.fromWire(subMap?.get("status") as? String),
                plan = (subMap?.get("plan") as? String).orEmpty(),
                expiresAtMs = (subMap?.get("expiresAtMs") as? Number)?.toLong(),
                autoRenewing = (subMap?.get("autoRenewing") as? Boolean) ?: false,
                updatedAtMs = (subMap?.get("updatedAtMs") as? Number)?.toLong(),
                purchaseTokenHash = (subMap?.get("purchaseTokenHash") as? String).orEmpty()
            )
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun requestRewardedAdSsvNonce(orgId: String): String? {
        if (auth.currentUser == null || !isOnlineProvider() || orgId.isBlank()) return null
        return try {
            val functions = FirebaseFunctions.getInstance(BillingConstants.FUNCTIONS_REGION)
            val result = functions
                .getHttpsCallable(BillingConstants.FN_CREATE_REWARDED_NONCE)
                .call(hashMapOf("orgId" to orgId))
                .await()
            val dataMap = result.data as? Map<*, *>
            (dataMap?.get("nonce") as? String)?.trim()?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun syncServerClockOffset(uid: String): Long? {
        if (uid.isBlank() || !isOnlineProvider()) return null
        return try {
            val userRef = db.collection("users").document(uid)
            val beforeMs = System.currentTimeMillis()
            userRef.update("updatedAt", FieldValue.serverTimestamp()).await()
            val snap = userRef.get(Source.SERVER).await()
            val afterMs = System.currentTimeMillis()
            val serverTs = snap.getTimestamp("updatedAt")?.toDate()?.time ?: return null
            val midpointPhoneMs = beforeMs + (afterMs - beforeMs) / 2L
            serverTs - midpointPhoneMs
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun recordMemberRewardedAdCompletion(
        orgId: String,
        uid: String,
        updatedState: RewardedAdFreeState
    ): Result<Unit> {
        val currentUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (currentUid != uid) {
            return Result.failure(IllegalAccessException("Can only update your own ad-free state."))
        }
        val path = "organisations/$orgId/members/$uid"
        return try {
            val memberRef = db.collection("organisations").document(orgId)
                .collection("members").document(uid)
            val windowMap = mapOf(
                "windowStartAt" to Timestamp(Date(updatedState.window.windowStartAtMs)),
                "countInWindow" to updatedState.window.countInWindow.toLong(),
                "dailyDateKey" to updatedState.window.dailyDateKey,
                "dailyCount" to updatedState.window.dailyCount.toLong(),
                "totalCount" to updatedState.window.totalCount,
                "lastRewardedAt" to FieldValue.serverTimestamp()
            )
            memberRef.update(
                mapOf(
                    "adFreeUntil" to Timestamp(Date(updatedState.adFreeUntilMs)),
                    "adsWatchedWindow" to windowMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

internal fun parseCloudMember(doc: DocumentSnapshot): CloudMember {
    val rawRole = doc.getString("role").orEmpty().ifBlank { OrgRole.OTHER.name }
    val rawPermsMap = doc.get("permissions") as? Map<*, *>
    val hasExplicitPerms = rawPermsMap != null && rawPermsMap.isNotEmpty()
    val resolvedPerms = com.example.domain.OrgAccessEvaluator.resolveMemberPermissionsFromRaw(
        rawRole = rawRole,
        rawPermissionsMap = rawPermsMap
    )
    return CloudMember(
        id = doc.id,
        uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
        name = doc.getString("name").orEmpty(),
        email = doc.getString("email").orEmpty(),
        mobile = doc.getString("mobile").orEmpty(),
        role = rawRole,
        status = doc.getString("status").orEmpty().ifBlank { MemberStatus.ACTIVE.wireValue },
        allSchools = doc.getBoolean("allSchools") ?: false,
        schools = (doc.get("schools") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        permissions = resolvedPerms.toFirestoreMap(),
        teacherProfileCompleted = doc.getBoolean("teacherProfileCompleted") ?: false,
        teacherPhotoBase64 = doc.getString("teacherPhotoBase64").orEmpty(),
        requestedSubjects = (doc.get("requestedSubjects") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        requestedClasses = (doc.get("requestedClasses") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        assignedClassSubjects = (doc.get("assignedClassSubjects") as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
        customRoleName = doc.getString("customRoleName").orEmpty(),
        savedRoleId = doc.getString("savedRoleId").orEmpty(),
        inviteCodeUsed = doc.getString("inviteCodeUsed"),
        adFreeUntil = doc.getTimestamp("adFreeUntil", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        adsWatchedWindow = CloudAdsWatchedWindow.fromMap(doc.get("adsWatchedWindow") as? Map<*, *>),
        hasExplicitPermissionsMap = hasExplicitPerms,
        lastActiveAt = doc.getTimestamp("lastActiveAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    )
}

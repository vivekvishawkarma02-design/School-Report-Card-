package com.example.data.cloud

import com.example.domain.AuthorDisplayHelper
import com.example.domain.OrgAccessEvaluator
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.example.util.wrapFirestoreOperationError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

internal class OrgLifecycleAndTeardownRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val authHelper: OrgAuthAndMembershipRepository
) {
    private val db: FirebaseFirestore get() = dbProvider()

    suspend fun deleteOrganisation(
        org: CloudOrganisation,
        onProgress: (DeleteOrganisationProgress) -> Unit = {}
    ): Result<Unit> {
        val ownerUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        var currentPath = "organisations/${org.id}"
        var currentOp = OperationType.DELETE
        val totalSteps = 5
        return try {
            authHelper.requireOnline("delete an organisation")
            val orgRef = db.collection("organisations").document(org.id)
            val orgCodesCol = db.collection("orgCodes")
            val codeRef = orgCodesCol.document(org.code)
            val aliasCodeClean = org.aliasCode.trim()
            val aliasRef = if (aliasCodeClean.isNotEmpty()) orgCodesCol.document(aliasCodeClean) else null

            onProgress(
                DeleteOrganisationProgress(
                    stepIndex = 1,
                    totalSteps = totalSteps,
                    labelEn = "Releasing organisation code and starting teardown…",
                    labelHi = "संस्थान कोड हटाया जा रहा है और डिलीट प्रक्रिया शुरू हो रही है…"
                )
            )
            currentPath = "organisations/${org.id}"
            currentOp = OperationType.GET
            val orgSnap = orgRef.get().await()
            val codeExists = if (org.code.isNotBlank()) {
                currentPath = "orgCodes/${org.code}"
                currentOp = OperationType.GET
                codeRef.get().await().exists()
            } else {
                false
            }
            val aliasExists = if (aliasRef != null && aliasCodeClean != org.code.trim()) {
                currentPath = "orgCodes/$aliasCodeClean"
                currentOp = OperationType.GET
                aliasRef.get().await().exists()
            } else {
                false
            }
            if (orgSnap.exists() || codeExists || aliasExists) {
                val startBatch = db.batch()
                if (codeExists) {
                    currentPath = "orgCodes/${org.code}"
                    startBatch.delete(codeRef)
                }
                if (aliasExists && aliasRef != null) {
                    currentPath = "orgCodes/$aliasCodeClean"
                    startBatch.delete(aliasRef)
                }
                if (orgSnap.exists()) {
                    currentPath = "organisations/${org.id}"
                    startBatch.delete(orgRef)
                }
                currentOp = OperationType.DELETE
                startBatch.commit().await()
            }

            onProgress(
                DeleteOrganisationProgress(
                    stepIndex = 2,
                    totalSteps = totalSteps,
                    labelEn = "Deleting schools, students, marks, and report records…",
                    labelHi = "स्कूल, छात्र, अंक और रिपोर्ट कार्ड रिकॉर्ड हटाए जा रहे हैं…"
                )
            )
            currentPath = "organisations/${org.id}/schools"
            currentOp = OperationType.LIST
            val schoolsSnap = orgRef.collection("schools").get().await()
            for (schoolDoc in schoolsSnap.documents) {
                for (sub in OrgCloudRepository.SCHOOL_DELETE_SUBCOLLECTIONS) {
                    val subPath = "organisations/${org.id}/schools/${schoolDoc.id}/$sub"
                    deleteCollectionInChunks(schoolDoc.reference.collection(sub), subPath) { p, op ->
                        currentPath = p
                        currentOp = op
                    }
                }
                currentPath = "organisations/${org.id}/schools/${schoolDoc.id}"
                currentOp = OperationType.DELETE
                schoolDoc.reference.delete().await()
            }

            val totalOrgCols = OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS.size
            OrgCloudRepository.ORG_DELETE_SUBCOLLECTIONS.forEachIndexed { idx, sub ->
                if (idx == 0 || idx % 10 == 0) {
                    onProgress(
                        DeleteOrganisationProgress(
                            stepIndex = 3,
                            totalSteps = totalSteps,
                            labelEn = "Deleting fees, registers, signatures, and logs (${idx + 1}/$totalOrgCols)…",
                            labelHi = "फ़ीस, रजिस्टर, हस्ताक्षर और लॉग हटाए जा रहे हैं (${idx + 1}/$totalOrgCols)…"
                        )
                    )
                }
                val subPath = "organisations/${org.id}/$sub"
                if (sub == "subscription") {
                    currentPath = "$subPath/current"
                    currentOp = OperationType.GET
                    val subDocRef = orgRef.collection("subscription").document("current")
                    if (subDocRef.get().await().exists()) {
                        currentOp = OperationType.DELETE
                        subDocRef.delete().await()
                    }
                } else {
                    deleteCollectionInChunks(orgRef.collection(sub), subPath) { p, op ->
                        currentPath = p
                        currentOp = op
                    }
                }
            }

            onProgress(
                DeleteOrganisationProgress(
                    stepIndex = 4,
                    totalSteps = totalSteps,
                    labelEn = "Removing staff memberships…",
                    labelHi = "स्टाफ़ सदस्यताएं हटाई जा रही हैं…"
                )
            )
            currentPath = "organisations/${org.id}/members"
            currentOp = OperationType.LIST
            val membersSnap = orgRef.collection("members").get().await()
            for (mDoc in membersSnap.documents) {
                if (mDoc.id != ownerUid) {
                    currentPath = "organisations/${org.id}/members/${mDoc.id}"
                    currentOp = OperationType.DELETE
                    mDoc.reference.delete().await()
                }
            }

            onProgress(
                DeleteOrganisationProgress(
                    stepIndex = 5,
                    totalSteps = totalSteps,
                    labelEn = "Finishing cleanup and removing organisation from your account…",
                    labelHi = "अंतिम सफाई हो रही है और आपके खाते से संस्थान हटाया जा रहा है…"
                )
            )
            val userRef = db.collection("users").document(ownerUid)
            currentPath = "users/$ownerUid"
            currentOp = OperationType.GET
            val userSnap = userRef.get().await()
            val finalBatch = db.batch()
            currentPath = "organisations/${org.id}/members/$ownerUid"
            currentOp = OperationType.DELETE
            finalBatch.delete(orgRef.collection("members").document(ownerUid))
            if (userSnap.exists()) {
                val updatedMemberships = (userSnap.get("memberships") as? List<*>)
                    ?.mapNotNull { CloudMembershipEntry.fromMap(it as? Map<*, *>) }
                    .orEmpty()
                    .filterNot { it.orgId == org.id }
                finalBatch.update(
                    userRef,
                    mapOf(
                        "memberships" to updatedMemberships.map { it.toMap() },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(wrapFirestoreOperationError(e, currentOp, currentPath))
        }
    }

    private suspend fun deleteCollectionInChunks(
        colRef: CollectionReference,
        collectionPath: String,
        onStep: (path: String, op: OperationType) -> Unit
    ) {
        while (true) {
            onStep(collectionPath, OperationType.LIST)
            val snap = colRef.limit(200).get().await()
            if (snap.isEmpty) break
            onStep(collectionPath, OperationType.DELETE)
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    suspend fun deleteOwnAccount(
        memberships: List<CloudMembershipEntry>,
        pendingRequests: List<CloudPendingRequestRef> = emptyList(),
        deleteOwnedOrgsConfirmed: Boolean = false
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val domainMemberships = memberships.map { it.toDomain() }
        val ownedOrgs = OrgAccessEvaluator.ownedActiveOrganisations(domainMemberships)
        if (ownedOrgs.isNotEmpty() && !deleteOwnedOrgsConfirmed) {
            val guardError = OrgAccessEvaluator.canDeleteOwnAccount(domainMemberships)
                ?: "Transfer ownership or choose to delete your owned organisation(s) first."
            return Result.failure(IllegalStateException(guardError))
        }

        return try {
            authHelper.requireOnline("delete your account")

            for (owned in ownedOrgs) {
                val orgSnap = runCatching {
                    db.collection("organisations").document(owned.orgId).get().await()
                }.getOrNull()
                val resolvedCode = owned.orgCode.ifBlank { orgSnap?.getString("code").orEmpty() }
                val resolvedName = owned.orgName.ifBlank { orgSnap?.getString("name").orEmpty() }
                deleteOrganisation(
                    CloudOrganisation(
                        id = owned.orgId,
                        name = resolvedName,
                        code = resolvedCode,
                        aliasCode = orgSnap?.getString("aliasCode").orEmpty(),
                        ownerUid = uid
                    )
                ).getOrThrow()
            }

            val ownedOrgIds = ownedOrgs.map { it.orgId }.toSet()
            for (m in memberships.filterNot { it.orgId in ownedOrgIds }) {
                val orgRef = db.collection("organisations").document(m.orgId)
                try {
                    val batch = db.batch()
                    batch.set(
                        orgRef.collection("deletedUsers").document(uid),
                        mapOf(
                            "uid" to uid,
                            "deletedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        orgRef.collection("auditLog").document("audit_del_${uid.take(12)}_${System.currentTimeMillis()}"),
                        mapOf(
                            "actorUid" to uid,
                            "actorName" to AuthorDisplayHelper.DELETED_USER_LABEL,
                            "action" to "ACCOUNT_DELETED",
                            "targetType" to "member",
                            "targetId" to uid,
                            "summary" to "Member deleted their own account; school records retained as ${AuthorDisplayHelper.DELETED_USER_LABEL}",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.delete(orgRef.collection("members").document(uid))
                    batch.delete(orgRef.collection("teacherScopes").document(uid))
                    batch.commit().await()
                } catch (_: Exception) {
                    try {
                        orgRef.collection("members").document(uid).delete().await()
                    } catch (_: Exception) {
                        // Already removed
                    }
                }
            }

            for (req in pendingRequests) {
                if (req.orgId.isNotBlank() && req.orgId !in ownedOrgIds) {
                    try {
                        db.collection("organisations").document(req.orgId)
                            .collection("joinRequests").document(uid).delete().await()
                    } catch (_: Exception) {
                        // Best-effort cleanup
                    }
                }
            }

            try {
                db.collection("users").document(uid).delete().await()
            } catch (_: Exception) {
                // Ignore if already deleted
            }

            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}

package com.example.data.cloud

import com.example.domain.AppModule
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.SchoolSignaturePrintConfig
import com.example.domain.SchoolSignatureVersion
import com.example.domain.SignatureEngine
import com.example.domain.SignatureSlot
import com.example.domain.TeacherAccessScope
import com.example.util.OperationType
import com.example.util.formatTaggedSyncError
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.example.util.wrapFirestoreOperationError
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

data class CloudSignaturesSnapshot(
    val signatures: List<SchoolSignatureVersion> = emptyList(),
    val printConfigs: List<SchoolSignaturePrintConfig> = emptyList(),
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class SignatureSlice<T>(
    val value: T,
    val pendingCount: Int = 0,
    val isFromCache: Boolean = false
)

/**
 * TASK S1 Repository:
 * - `/organisations/{orgId}/schoolSignatures/{versionId}` (append-only signature and school seal versions)
 * - `/organisations/{orgId}/schoolSignaturePrintConfigs/{schoolId}` (per-school print rules per document type)
 * - `/organisations/{orgId}/auditLog/{entryId}` (records every upload, replace, deactivation, and print rule change)
 *
 * Uses Firestore offline-first snapshot listeners so reading is cached locally and PDF generation never triggers
 * extra network reads.
 */
class SignatureRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private fun orgDoc(orgId: String) = db.collection("organisations").document(orgId)

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in first.")

    private fun attachSyncListeners(
        task: Task<Void>,
        opType: OperationType,
        path: String,
        retryAction: (() -> Unit)? = null
    ) {
        task.addOnSuccessListener {
            if (_syncError.value != null) {
                _syncError.value = null
                lastRetryAction = null
            }
        }.addOnFailureListener { e ->
            handleFirestoreError(e, opType, path)
            _syncError.value = formatTaggedSyncError(e, "Failed to sync Signatures & Seal changes.", opType, path)
            if (retryAction != null) lastRetryAction = retryAction
        }
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun retrySync(): Boolean {
        val act = lastRetryAction ?: return false
        _syncError.value = null
        act.invoke()
        return true
    }

    private fun filterSchoolScopedDocs(
        docs: List<DocumentSnapshot>,
        member: MemberAccessProfile
    ): List<DocumentSnapshot> {
        if (OrgAccessEvaluator.isOwner(member) || member.allSchools) return docs
        val allowed = member.allowedSchoolIds.toSet()
        return docs.filter { doc ->
            val schoolId = doc.getString("schoolId").orEmpty().ifBlank { doc.id }
            schoolId.isEmpty() || schoolId in allowed
        }
    }

    fun canReadSignatures(
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?
    ): Boolean {
        if (member == null || !OrgAccessEvaluator.isActive(member)) return false
        return OrgAccessEvaluator.isOwner(member) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.FEES) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.REPORTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.CERTIFICATES) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.EXAMS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENTS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.STUDENT_REGISTER) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.SETTINGS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.MARKS) ||
            OrgAccessEvaluator.canViewModule(member, AppModule.SALARY) ||
            (teacherScope?.classTeacherSections?.isNotEmpty() == true)
    }

    fun observeSignatureData(
        orgId: String,
        member: MemberAccessProfile?,
        teacherScope: TeacherAccessScope?
    ): Flow<CloudSignaturesSnapshot> {
        if (orgId.isBlank() || !canReadSignatures(member, teacherScope) || member == null) {
            return flowOf(CloudSignaturesSnapshot())
        }

        val signaturesFlow: Flow<SignatureSlice<List<SchoolSignatureVersion>>> =
            orgDoc(orgId).collection("schoolSignatures")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SignatureSlice(
                        value = docs.mapNotNull { d -> parseSignatureDoc(d) }
                            .sortedWith(
                                compareByDescending<SchoolSignatureVersion> { it.effectiveFrom }
                                    .thenByDescending { it.createdAtMs }
                            ),
                        pendingCount = docs.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { e ->
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/schoolSignatures")
                    emit(SignatureSlice(emptyList()))
                }

        val configsFlow: Flow<SignatureSlice<List<SchoolSignaturePrintConfig>>> =
            orgDoc(orgId).collection("schoolSignaturePrintConfigs")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val docs = filterSchoolScopedDocs(snap.documents, member)
                    SignatureSlice(
                        value = docs.mapNotNull { d -> parsePrintConfigDoc(d) },
                        pendingCount = docs.count { it.metadata.hasPendingWrites() },
                        isFromCache = snap.metadata.isFromCache
                    )
                }
                .catch { e ->
                    handleFirestoreError(e, OperationType.LIST, "organisations/$orgId/schoolSignaturePrintConfigs")
                    emit(SignatureSlice(emptyList()))
                }

        return combine(signaturesFlow, configsFlow) { sigs, cfgs ->
            CloudSignaturesSnapshot(
                signatures = sigs.value,
                printConfigs = cfgs.value,
                pendingWriteCount = sigs.pendingCount + cfgs.pendingCount,
                isFromCache = sigs.isFromCache || cfgs.isFromCache
            )
        }
    }

    private fun parseSignatureDoc(doc: DocumentSnapshot): SchoolSignatureVersion? {
        val data = doc.data ?: return null
        val schoolId = (data["schoolId"] as? String).orEmpty()
        if (schoolId.isBlank()) return null
        val slot = SignatureSlot.fromId(data["slot"] as? String)
        val label = (data["label"] as? String).orEmpty().ifBlank { slot.defaultPrintLabelEn }
        val teacherId = (data["teacherId"] as? String).orEmpty()
        val imageBase64 = (data["imageBase64"] as? String).orEmpty()
        if (imageBase64.isBlank()) return null
        val widthPx = (data["widthPx"] as? Number)?.toInt() ?: 0
        val heightPx = (data["heightPx"] as? Number)?.toInt() ?: 0
        val effectiveFrom = (data["effectiveFrom"] as? String).orEmpty().ifBlank { "2026-04-01" }
        val active = (data["active"] as? Boolean) ?: true
        val createdBy = (data["createdBy"] as? String).orEmpty()
        val ts = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: (data["createdAt"] as? Timestamp)
        val createdAtMs = ts?.toDate()?.time ?: 0L
        return SchoolSignatureVersion(
            id = doc.id,
            schoolId = schoolId,
            slot = slot,
            label = label,
            teacherId = teacherId,
            imageBase64 = imageBase64,
            widthPx = widthPx,
            heightPx = heightPx,
            effectiveFrom = effectiveFrom,
            active = active,
            createdBy = createdBy,
            createdAtMs = createdAtMs
        )
    }

    private fun parsePrintConfigDoc(doc: DocumentSnapshot): SchoolSignaturePrintConfig? {
        val data = doc.data ?: return null
        val schoolId = (data["schoolId"] as? String).orEmpty().ifBlank { doc.id }
        if (schoolId.isBlank()) return null
        val configJson = (data["configJson"] as? String).orEmpty()
        val updatedBy = (data["updatedBy"] as? String).orEmpty()
        val ts = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: (data["updatedAt"] as? Timestamp)
        val updatedAtMs = ts?.toDate()?.time ?: 0L
        return SchoolSignaturePrintConfig.fromJsonString(
            schoolId = schoolId,
            rawJson = configJson,
            updatedBy = updatedBy,
            updatedAtMs = updatedAtMs
        )
    }

    /**
     * Uploads a new or replacement signature/seal version for a slot.
     * - Only `OWNER` and `ADMIN` can call this.
     * - Any existing active version for the same `(schoolId, slot, teacherId, customLabel)` is marked `active = false`.
     * - Creates an append-only new document in `schoolSignatures` with `active = true`.
     * - Writes an entry in `auditLog` recording who, when, and which slot was uploaded/replaced.
     */
    fun uploadOrReplaceSignature(
        orgId: String,
        schoolId: String,
        slot: SignatureSlot,
        label: String,
        teacherId: String = "",
        imageBase64: String,
        widthPx: Int,
        heightPx: Int,
        effectiveFromIso: String,
        existingVersions: List<SchoolSignatureVersion>,
        actor: MemberAccessProfile,
        actorName: String
    ): Result<SchoolSignatureVersion> {
        return try {
            val uid = requireUid()
            if (!OrgAccessEvaluator.isOwner(actor) || !OrgAccessEvaluator.canAccessSchool(actor, schoolId)) {
                return Result.failure(IllegalAccessException("Only the Owner can upload or replace signatures and seals."))
            }
            val cleanSchoolId = schoolId.trim()
            val cleanTeacherId = if (slot == SignatureSlot.CLASS_TEACHER) teacherId.trim() else ""
            if (slot == SignatureSlot.CLASS_TEACHER && cleanTeacherId.isBlank()) {
                return Result.failure(IllegalArgumentException("Please select a class teacher profile."))
            }
            val cleanLabel = label.trim().ifBlank { slot.defaultPrintLabelEn }.take(80)
            val normDate = SignatureEngine.normalizeIsoDate(effectiveFromIso)

            val maxW = if (slot.isSeal) SignatureEngine.MAX_SEAL_WIDTH_PX else SignatureEngine.MAX_SIGNATURE_WIDTH_PX
            val maxH = if (slot.isSeal) SignatureEngine.MAX_SEAL_HEIGHT_PX else SignatureEngine.MAX_SIGNATURE_HEIGHT_PX
            if (widthPx !in 1..maxW || heightPx !in 1..maxH) {
                return Result.failure(IllegalArgumentException("Image dimensions ${widthPx}x${heightPx} px exceed the ${maxW}x${maxH} px limit."))
            }
            if (imageBase64.length < 16 || imageBase64.length > SignatureEngine.MAX_BASE64_CHARS) {
                return Result.failure(IllegalArgumentException("Image exceeds the 80 KB maximum size limit."))
            }

            // Find previous active versions for the same slot
            val previousActive = existingVersions.filter { v ->
                v.schoolId == cleanSchoolId &&
                    v.slot == slot &&
                    v.active &&
                    when (slot) {
                        SignatureSlot.CLASS_TEACHER -> v.teacherId == cleanTeacherId
                        SignatureSlot.CUSTOM -> v.label.equals(cleanLabel, ignoreCase = true)
                        else -> true
                    }
            }

            val nowMs = System.currentTimeMillis()
            val shortRand = UUID.randomUUID().toString().replace("-", "").take(8)
            val newDocId = "sig_${cleanSchoolId}_${slot.id.lowercase()}_${nowMs}_$shortRand".take(96)

            val newVersion = SchoolSignatureVersion(
                id = newDocId,
                schoolId = cleanSchoolId,
                slot = slot,
                label = cleanLabel,
                teacherId = cleanTeacherId,
                imageBase64 = imageBase64,
                widthPx = widthPx,
                heightPx = heightPx,
                effectiveFrom = normDate,
                active = true,
                createdBy = uid,
                createdAtMs = nowMs
            )

            val batch = db.batch()
            val sigCol = orgDoc(orgId).collection("schoolSignatures")

            previousActive.forEach { oldVer ->
                batch.update(sigCol.document(oldVer.id), mapOf("active" to false))
            }

            val ts = FieldValue.serverTimestamp()
            val createPayload = mapOf(
                "schoolId" to cleanSchoolId,
                "slot" to slot.id,
                "label" to cleanLabel,
                "teacherId" to cleanTeacherId,
                "imageBase64" to imageBase64,
                "widthPx" to widthPx,
                "heightPx" to heightPx,
                "effectiveFrom" to normDate,
                "active" to true,
                "createdBy" to uid,
                "createdAt" to ts
            )
            batch.set(sigCol.document(newDocId), createPayload)

            val actionType = if (previousActive.isEmpty()) "SIGNATURE_UPLOADED" else "SIGNATURE_REPLACED"
            val auditId = "audit_sig_${nowMs}_$shortRand"
            val auditRef = orgDoc(orgId).collection("auditLog").document(auditId)
            val teacherSuffix = if (cleanTeacherId.isNotBlank()) " (teacherId=$cleanTeacherId)" else ""
            val summaryText = "${if (previousActive.isEmpty()) "Uploaded" else "Replaced"} ${slot.labelEn} '$cleanLabel'$teacherSuffix effective from $normDate (${widthPx}x${heightPx} px)"
            batch.set(
                auditRef,
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName.trim().ifBlank { "Owner" }.take(120),
                    "action" to actionType,
                    "targetType" to "schoolSignature",
                    "targetId" to newDocId,
                    "summary" to summaryText.take(300),
                    "schoolId" to cleanSchoolId,
                    "createdAt" to ts
                )
            )

            val path = "organisations/$orgId/schoolSignatures/$newDocId"
            attachSyncListeners(batch.commit(), OperationType.WRITE, path)
            Result.success(newVersion)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(wrapFirestoreOperationError(e, OperationType.WRITE, "organisations/$orgId/schoolSignatures"))
        }
    }

    /**
     * Deactivates an active signature/seal version (`active = false`) without deleting it,
     * and writes an auditLog entry.
     */
    fun deactivateSignatureVersion(
        orgId: String,
        version: SchoolSignatureVersion,
        actor: MemberAccessProfile,
        actorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUid()
            if (!OrgAccessEvaluator.isOwner(actor) || !OrgAccessEvaluator.canAccessSchool(actor, version.schoolId)) {
                return Result.failure(IllegalAccessException("Only the Owner can deactivate signatures and seals."))
            }
            if (!version.active) {
                return Result.success(Unit)
            }
            val nowMs = System.currentTimeMillis()
            val shortRand = UUID.randomUUID().toString().replace("-", "").take(8)
            val batch = db.batch()
            val sigRef = orgDoc(orgId).collection("schoolSignatures").document(version.id)
            batch.update(sigRef, mapOf("active" to false))

            val auditRef = orgDoc(orgId).collection("auditLog").document("audit_sig_deact_${nowMs}_$shortRand")
            val summaryText = "Deactivated ${version.slot.labelEn} '${version.label}' (effective ${version.effectiveFrom})"
            batch.set(
                auditRef,
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName.trim().ifBlank { "Owner" }.take(120),
                    "action" to "SIGNATURE_DEACTIVATED",
                    "targetType" to "schoolSignature",
                    "targetId" to version.id,
                    "summary" to summaryText.take(300),
                    "schoolId" to version.schoolId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val path = "organisations/$orgId/schoolSignatures/${version.id}"
            attachSyncListeners(batch.commit(), OperationType.UPDATE, path)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(wrapFirestoreOperationError(e, OperationType.UPDATE, "organisations/$orgId/schoolSignatures/${version.id}"))
        }
    }

    /**
     * Saves the per-school print rules table (`schoolSignaturePrintConfigs/{schoolId}`) and writes an auditLog entry.
     */
    fun saveSchoolSignaturePrintConfig(
        orgId: String,
        config: SchoolSignaturePrintConfig,
        actor: MemberAccessProfile,
        actorName: String
    ): Result<SchoolSignaturePrintConfig> {
        return try {
            val uid = requireUid()
            if (!OrgAccessEvaluator.isOwner(actor) || !OrgAccessEvaluator.canAccessSchool(actor, config.schoolId)) {
                return Result.failure(IllegalAccessException("Only the Owner can modify signature print rules."))
            }
            val nowMs = System.currentTimeMillis()
            val shortRand = UUID.randomUUID().toString().replace("-", "").take(8)
            val updated = config.copy(updatedBy = uid, updatedAtMs = nowMs)
            val json = updated.toJsonString()
            val ts = FieldValue.serverTimestamp()

            val batch = db.batch()
            val cfgRef = orgDoc(orgId).collection("schoolSignaturePrintConfigs").document(config.schoolId)
            batch.set(
                cfgRef,
                mapOf(
                    "schoolId" to config.schoolId,
                    "configJson" to json,
                    "updatedBy" to uid,
                    "updatedAt" to ts
                )
            )

            val auditRef = orgDoc(orgId).collection("auditLog").document("audit_sig_cfg_${nowMs}_$shortRand")
            batch.set(
                auditRef,
                mapOf(
                    "actorUid" to uid,
                    "actorName" to actorName.trim().ifBlank { "Owner" }.take(120),
                    "action" to "SIGNATURE_PRINT_RULES_UPDATED",
                    "targetType" to "schoolSignaturePrintConfig",
                    "targetId" to config.schoolId,
                    "summary" to "Updated signature & seal document print rules for school ${config.schoolId}",
                    "schoolId" to config.schoolId,
                    "createdAt" to ts
                )
            )

            val path = "organisations/$orgId/schoolSignaturePrintConfigs/${config.schoolId}"
            attachSyncListeners(batch.commit(), OperationType.WRITE, path)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(wrapFirestoreOperationError(e, OperationType.WRITE, "organisations/$orgId/schoolSignaturePrintConfigs/${config.schoolId}"))
        }
    }
}

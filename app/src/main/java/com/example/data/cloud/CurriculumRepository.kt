package com.example.data.cloud

import com.example.domain.CurriculumPlanRecord
import com.example.domain.CurriculumTemplateRecord
import com.example.domain.CurriculumThresholdSettings
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * On-demand cloud repository for TASK M4 — Universal Curriculum / Syllabus Tracker:
 * - `organisations/{orgId}/curriculumPlans/{planId}` (1 doc per school+session+class+subject)
 * - `organisations/{orgId}/curriculumTemplates/{templateId}`
 * - `organisations/{orgId}/curriculumSettings/{schoolId}`
 *
 * Strictly zero persistent listeners (zero cold-launch read cost).
 * Strictly zero personal student data stored.
 */
class CurriculumRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in before accessing curriculum plans.")

    /**
     * Staff/Principal/Owner/View-Only fetch: single equality filter on `schoolId` (zero composite indexes needed).
     */
    suspend fun fetchPlansForSchool(
        orgId: String,
        schoolId: String
    ): Result<List<CurriculumPlanRecord>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/curriculumPlans"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("curriculumPlans")
                .whereEqualTo("schoolId", schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val parsed = snap.documents.mapNotNull { doc ->
                CurriculumPlanRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    /**
     * Teacher-scoped fetch: reads ONLY the teacher's assigned `(schoolId, session, className, subjectName)`
     * plan docs by deterministic docId (zero `list` queries, strict server-enforced isolation).
     */
    suspend fun fetchPlansForTeacher(
        orgId: String,
        schoolId: String,
        session: String,
        assignedClassSubjects: List<Pair<String, String>>
    ): Result<List<CurriculumPlanRecord>> {
        if (orgId.isBlank() || schoolId.isBlank() || session.isBlank() || assignedClassSubjects.isEmpty()) {
            return Result.success(emptyList())
        }
        val colPath = "organisations/$orgId/curriculumPlans"
        return try {
            requireUid()
            val col = db.collection("organisations").document(orgId).collection("curriculumPlans")
            val uniqueDocIds = assignedClassSubjects
                .map { (cls, subj) -> CurriculumPlanRecord.makeDocId(schoolId, session, cls, subj) }
                .distinct()
            val out = mutableListOf<CurriculumPlanRecord>()
            for (docId in uniqueDocIds) {
                val snap = col.document(docId).get().await()
                ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
                if (snap.exists()) {
                    CurriculumPlanRecord.fromMap(snap.id, snap.data, snap.metadata.hasPendingWrites())
                        ?.let { out.add(it) }
                }
            }
            Result.success(out)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, colPath)
            Result.failure(e)
        }
    }

    /**
     * Manager full create/update of a curriculum plan (structure + progress).
     */
    suspend fun savePlan(
        orgId: String,
        plan: CurriculumPlanRecord,
        existsInCloud: Boolean,
        actorName: String? = null
    ): Result<CurriculumPlanRecord> {
        val schoolId = plan.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank() || plan.session.isBlank() || plan.className.isBlank() || plan.subjectName.isBlank()) {
            return Result.failure(IllegalArgumentException("School, session, class, and subject are required."))
        }
        val docId = plan.id.ifBlank {
            CurriculumPlanRecord.makeDocId(schoolId, plan.session, plan.className, plan.subjectName)
        }
        val path = "organisations/$orgId/curriculumPlans/$docId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("curriculumPlans").document(docId)
            val cleanPlan = plan.copy(
                id = docId,
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )

            // Verify existence only when caller isn't sure so we preserve createdAt on update
            val reallyExists = if (existsInCloud) true else {
                val check = runCatching { ref.get().await().exists() }.getOrDefault(false)
                check
            }

            if (reallyExists) {
                val updatePayload = cleanPlan.toFirestoreMap(
                    actorUid = uid,
                    actorName = editorName,
                    clientEditedAtMs = nowMs,
                    updatedAtValue = FieldValue.serverTimestamp(),
                    createdAtValue = null
                )
                ref.update(updatePayload).await()
            } else {
                val createPayload = cleanPlan.toFirestoreMap(
                    actorUid = uid,
                    actorName = editorName,
                    clientEditedAtMs = nowMs,
                    updatedAtValue = FieldValue.serverTimestamp(),
                    createdAtValue = FieldValue.serverTimestamp()
                )
                ref.set(createPayload).await()
            }

            WriteMeter.recordWrite("curriculumPlans", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (reallyExists) "CURRICULUM_PLAN_UPDATED" else "CURRICULUM_PLAN_CREATED",
                targetType = "curriculumPlan",
                targetId = docId,
                summary = "Curriculum ${cleanPlan.className} ${cleanPlan.subjectName} (${cleanPlan.session}): ${cleanPlan.chapters.size} chapter(s)",
                schoolId = schoolId
            )
            Result.success(cleanPlan)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumPlans", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Teacher / Manager progress-only update touching strictly `progressByChapterId` + editor audit fields.
     * Matches Firestore Rules `k1(['progressByChapterId'])` for assigned teachers and is offline-queue safe.
     */
    suspend fun updateChapterProgress(
        orgId: String,
        plan: CurriculumPlanRecord,
        actorName: String? = null
    ): Result<CurriculumPlanRecord> {
        if (orgId.isBlank() || plan.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Plan ID is required."))
        }
        val path = "organisations/$orgId/curriculumPlans/${plan.id}"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("curriculumPlans").document(plan.id)
            val payload = plan.toProgressOnlyUpdateMap(
                actorUid = uid,
                actorName = editorName,
                clientEditedAtMs = nowMs,
                updatedAtValue = FieldValue.serverTimestamp()
            )
            ref.update(payload).await()
            WriteMeter.recordWrite("curriculumPlans", 1)
            Result.success(
                plan.copy(
                    updatedByUid = uid,
                    updatedByName = editorName,
                    clientEditedAtMs = nowMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumPlans", 1)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlan(
        orgId: String,
        schoolId: String,
        planId: String,
        label: String
    ): Result<Unit> {
        if (orgId.isBlank() || planId.isBlank()) {
            return Result.failure(IllegalArgumentException("Plan ID is required."))
        }
        val path = "organisations/$orgId/curriculumPlans/$planId"
        return try {
            requireUid()
            db.collection("organisations").document(orgId)
                .collection("curriculumPlans").document(planId)
                .delete()
                .await()
            WriteMeter.recordWrite("curriculumPlans", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CURRICULUM_PLAN_DELETED",
                targetType = "curriculumPlan",
                targetId = planId,
                summary = "Deleted curriculum plan: $label",
                schoolId = schoolId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumPlans", 1)
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // SCHOOL TEMPLATES
    // =========================================================================

    suspend fun fetchTemplatesForSchool(
        orgId: String,
        schoolId: String
    ): Result<List<CurriculumTemplateRecord>> {
        if (orgId.isBlank() || schoolId.isBlank()) return Result.success(emptyList())
        val colPath = "organisations/$orgId/curriculumTemplates"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("curriculumTemplates")
                .whereEqualTo("schoolId", schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, snap.size())
            val parsed = snap.documents.mapNotNull { doc ->
                CurriculumTemplateRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }.sortedBy { it.name.lowercase() }
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, colPath)
            Result.failure(e)
        }
    }

    suspend fun saveTemplate(
        orgId: String,
        template: CurriculumTemplateRecord,
        existsInCloud: Boolean,
        actorName: String? = null
    ): Result<CurriculumTemplateRecord> {
        val schoolId = template.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank() || template.name.isBlank()) {
            return Result.failure(IllegalArgumentException("Template name and school are required."))
        }
        val docId = template.id.ifBlank { CurriculumTemplateRecord.makeDocId(schoolId, template.name) }
        val path = "organisations/$orgId/curriculumTemplates/$docId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val clean = template.copy(
                id = docId,
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            val ref = db.collection("organisations").document(orgId)
                .collection("curriculumTemplates").document(docId)
            if (existsInCloud) {
                ref.update(clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), null)).await()
            } else {
                ref.set(clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp(), FieldValue.serverTimestamp())).await()
            }
            WriteMeter.recordWrite("curriculumTemplates", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CURRICULUM_TEMPLATE_SAVED",
                targetType = "curriculumTemplate",
                targetId = docId,
                summary = "Saved school template '${clean.name}' (${clean.chapters.size} chapters)",
                schoolId = schoolId
            )
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumTemplates", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTemplate(
        orgId: String,
        schoolId: String,
        templateId: String,
        templateName: String
    ): Result<Unit> {
        if (orgId.isBlank() || templateId.isBlank()) {
            return Result.failure(IllegalArgumentException("Template ID is required."))
        }
        val path = "organisations/$orgId/curriculumTemplates/$templateId"
        return try {
            requireUid()
            db.collection("organisations").document(orgId)
                .collection("curriculumTemplates").document(templateId)
                .delete()
                .await()
            WriteMeter.recordWrite("curriculumTemplates", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CURRICULUM_TEMPLATE_DELETED",
                targetType = "curriculumTemplate",
                targetId = templateId,
                summary = "Deleted school template '$templateName'",
                schoolId = schoolId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumTemplates", 1)
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // PACE THRESHOLD SETTINGS
    // =========================================================================

    suspend fun getThresholdSettings(
        orgId: String,
        schoolId: String
    ): Result<CurriculumThresholdSettings> {
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.success(CurriculumThresholdSettings(schoolId = schoolId))
        }
        val colPath = "organisations/$orgId/curriculumSettings"
        return try {
            requireUid()
            val snap = db.collection("organisations").document(orgId)
                .collection("curriculumSettings").document(schoolId)
                .get()
                .await()
            ReadMeter.recordOneShotGet(colPath, if (snap.exists()) 1 else 0)
            Result.success(
                if (snap.exists()) CurriculumThresholdSettings.fromMap(snap.id, snap.data)
                else CurriculumThresholdSettings(schoolId = schoolId)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "$colPath/$schoolId")
            Result.failure(e)
        }
    }

    suspend fun saveThresholdSettings(
        orgId: String,
        settings: CurriculumThresholdSettings,
        actorName: String? = null
    ): Result<CurriculumThresholdSettings> {
        val schoolId = settings.schoolId.trim()
        if (orgId.isBlank() || schoolId.isBlank()) {
            return Result.failure(IllegalArgumentException("School is required."))
        }
        val path = "organisations/$orgId/curriculumSettings/$schoolId"
        return try {
            val uid = requireUid()
            val editorName = (actorName?.takeIf { it.isNotBlank() } ?: orgRepo.currentEditorName()).take(120)
            val nowMs = System.currentTimeMillis()
            val clean = settings.sanitized().copy(
                schoolId = schoolId,
                updatedByUid = uid,
                updatedByName = editorName,
                clientEditedAtMs = nowMs
            )
            db.collection("organisations").document(orgId)
                .collection("curriculumSettings").document(schoolId)
                .set(clean.toFirestoreMap(uid, editorName, nowMs, FieldValue.serverTimestamp()))
                .await()
            WriteMeter.recordWrite("curriculumSettings", 1)
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "CURRICULUM_SETTINGS_UPDATED",
                targetType = "curriculumSettings",
                targetId = schoolId,
                summary = "Updated curriculum pace thresholds (slightly behind ${clean.slightlyBehindPct}%, behind ${clean.behindPct}%)",
                schoolId = schoolId
            )
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WriteMeter.recordFailure("curriculumSettings", 1)
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}

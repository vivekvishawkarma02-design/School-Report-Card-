package com.example.data.cloud

import android.util.Log
import com.example.BuildConfig
import com.example.domain.AuthorizedPickupPerson
import com.example.domain.GatePassRecord
import com.example.domain.HookExecutionResult
import com.example.domain.LeavingSideEffects
import com.example.domain.StudentLeavingEngine
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

/**
 * Abstraction over batched write execution so [StudentLeavingRepository] can execute against
 * real Firestore [com.google.firebase.firestore.WriteBatch] in production and an in-memory
 * transactional fake in JVM unit tests (verifying atomicity, chunking, and rollback).
 */
interface PlannedBatchCommitter {
    suspend fun commitChunk(ops: List<StudentLeavingEngine.PlannedWriteOp>)
}

class FirestorePlannedBatchCommitter(
    private val dbProvider: () -> FirebaseFirestore
) : PlannedBatchCommitter {

    override suspend fun commitChunk(ops: List<StudentLeavingEngine.PlannedWriteOp>) {
        if (ops.isEmpty()) return
        val db = dbProvider()
        val batch = db.batch()
        ops.forEach { op ->
            val docRef = db.collection(op.collectionPath).document(op.docId)
            val materialized = LinkedHashMap<String, Any>(op.fields.size + 2)
            op.fields.forEach { (k, v) ->
                materialized[k] = if (v == SERVER_TS_SENTINEL) FieldValue.serverTimestamp() else v
            }
            if (op.isSetCreate) {
                if (!materialized.containsKey("createdAt")) {
                    materialized["createdAt"] = FieldValue.serverTimestamp()
                }
                batch.set(docRef, materialized)
            } else {
                materialized["updatedAt"] = FieldValue.serverTimestamp()
                batch.update(docRef, materialized)
            }
        }
        batch.commit().await()
    }

    companion object {
        const val SERVER_TS_SENTINEL = "__SERVER_TS__"
    }
}

data class LeaveSchoolExecutionResult(
    val plan: StudentLeavingEngine.LeaveSchoolPlan,
    val hookResults: List<HookExecutionResult>
) {
    val failedHooks: List<HookExecutionResult>
        get() = hookResults.filter { !it.succeeded }
}

/**
 * Atomic Firestore executor for the student leaving lifecycle:
 * - Leave School (with or without TC) in ONE WriteBatch (or deterministic <=450-op chunks with resume marker)
 * - Owner-only TC Cancellation + Student Restoration in ONE WriteBatch
 * - Owner-only Re-admission in ONE WriteBatch
 * - Executes post-commit [LeavingSideEffects] hooks without ever rolling back a committed leave
 */
class StudentLeavingRepository(
    private val orgRepo: OrgCloudRepository? = null,
    private val committer: PlannedBatchCommitter = FirestorePlannedBatchCommitter {
        requireNotNull(orgRepo) { "OrgCloudRepository is required for Firestore batch execution." }.db
    },
    private val sideEffects: LeavingSideEffects = LeavingSideEffects.DEFAULT
) {

    /**
     * One-shot single-field-index query (no composite index, no listener) to load a leaving
     * student's authorized pickups and gate passes when the Gate module hasn't been opened yet.
     */
    suspend fun fetchStudentLinkedGateRecords(
        orgId: String,
        schoolDocId: String,
        studentDocId: String
    ): Pair<List<AuthorizedPickupPerson>, List<GatePassRecord>> {
        val db = orgRepo?.db ?: return emptyList<AuthorizedPickupPerson>() to emptyList()
        if (orgId.isBlank() || schoolDocId.isBlank() || studentDocId.isBlank()) {
            return emptyList<AuthorizedPickupPerson>() to emptyList()
        }
        val orgDoc = db.collection("organisations").document(orgId)
        val pickups = runCatching {
            orgDoc.collection("studentAuthorizedPickups")
                .whereEqualTo("studentId", studentDocId)
                .get()
                .await()
                .documents
                .mapNotNull { doc -> AuthorizedPickupPerson.fromMap(doc.id, doc.data) }
                .filter { it.schoolId == schoolDocId }
        }.getOrElse { err ->
            if (BuildConfig.DEBUG) Log.w(TAG, "Unable to query student pickups before leaving: ${err.message}")
            emptyList()
        }
        val gatePasses = runCatching {
            orgDoc.collection("gatePasses")
                .whereEqualTo("studentId", studentDocId)
                .get()
                .await()
                .documents
                .mapNotNull { doc -> GatePassRecord.fromMap(doc.id, doc.data) }
                .filter { it.schoolId == schoolDocId }
        }.getOrElse { err ->
            if (BuildConfig.DEBUG) Log.w(TAG, "Unable to query student gate passes before leaving: ${err.message}")
            emptyList()
        }
        return pickups to gatePasses
    }

    /**
     * Commits [plan] atomically (per chunk, <=450 writes/chunk). If a chunk commit fails,
     * returns [Result.failure] and does NOT invoke post-commit hooks.
     * After commit succeeds, executes [LeavingSideEffects] hooks; hook errors are logged
     * and reported in [LeaveSchoolExecutionResult.hookResults] without rolling back the leave.
     */
    suspend fun executeLeaveSchoolPlan(
        plan: StudentLeavingEngine.LeaveSchoolPlan
    ): Result<LeaveSchoolExecutionResult> {
        return try {
            for (chunk in plan.chunks) {
                committer.commitChunk(chunk)
            }
            val hookResults = sideEffects.executeAll(plan.hookContext)
            hookResults.filter { !it.succeeded }.forEach { failed ->
                if (BuildConfig.DEBUG) {
                    Log.w(
                        TAG,
                        "Post-leave hook '${failed.hookName}' failed (leave already committed): ${failed.errorMessage}"
                    )
                }
            }
            Result.success(
                LeaveSchoolExecutionResult(
                    plan = plan,
                    hookResults = hookResults
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Atomically cancels a TC, restores the student to ACTIVE (without silently restoring
     * transport or pickups), and writes an audit entry.
     */
    suspend fun executeCancelTcPlan(
        plan: StudentLeavingEngine.TcCancelPlan
    ): Result<StudentLeavingEngine.TcCancelPlan> {
        return try {
            committer.commitChunk(plan.ops)
            Result.success(plan)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Atomically re-admits a Left student into the chosen session/class/section and writes
     * an audit entry.
     */
    suspend fun executeReadmitPlan(
        plan: StudentLeavingEngine.ReadmitPlan
    ): Result<StudentLeavingEngine.ReadmitPlan> {
        return try {
            committer.commitChunk(plan.ops)
            Result.success(plan)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    companion object {
        private const val TAG = "StudentLeavingRepo"
    }
}

package com.example.data.cloud

import com.example.domain.TransportPlanConstants
import com.example.domain.TransportPlanDocument
import com.example.domain.TransportPlanRequestDocument
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * TASK M14 — Firestore repository for per-vehicle Transport Plans and activation requests.
 *
 * Paths:
 * - `organisations/{orgId}/transportPlan/current` (read-only for owner + Transport/Settings view staff; written ONLY via Firebase Console/Admin SDK)
 * - `organisations/{orgId}/transportPlanRequests/current` (owner-only get/create/update/delete)
 */
class TransportPlanRepository(
    private val orgRepo: OrgCloudRepository
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    fun observeTransportPlan(orgId: String): Flow<TransportPlanDocument?> {
        if (orgId.isBlank()) return flowOf(null)
        val path = "organisations/$orgId/transportPlan/${TransportPlanConstants.DOC_ID_CURRENT}"
        return db.collection("organisations").document(orgId)
            .collection("transportPlan").document(TransportPlanConstants.DOC_ID_CURRENT)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null else TransportPlanDocument.fromMap(snap.data)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                if (cause != null) {
                    handleFirestoreError(cause, OperationType.GET, path)
                }
                emit(null)
            }
    }

    fun observeTransportPlanRequest(orgId: String): Flow<TransportPlanRequestDocument?> {
        if (orgId.isBlank()) return flowOf(null)
        val path = "organisations/$orgId/transportPlanRequests/${TransportPlanConstants.DOC_ID_CURRENT}"
        return db.collection("organisations").document(orgId)
            .collection("transportPlanRequests").document(TransportPlanConstants.DOC_ID_CURRENT)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null else TransportPlanRequestDocument.fromMap(snap.data)
            }
            .catch { e ->
                if (e is CancellationException) throw e
                val cause = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
                if (cause != null) {
                    handleFirestoreError(cause, OperationType.GET, path)
                }
                emit(null)
            }
    }

    suspend fun submitTransportPlanRequest(
        orgId: String,
        request: TransportPlanRequestDocument
    ): Result<Unit> {
        if (orgId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organisation not found."))
        }
        val errors = TransportPlanRequestDocument.validateForWrite(request)
        if (errors.isNotEmpty()) {
            return Result.failure(IllegalArgumentException(errors.first()))
        }
        val path = "organisations/$orgId/transportPlanRequests/${TransportPlanConstants.DOC_ID_CURRENT}"
        return try {
            db.collection("organisations").document(orgId)
                .collection("transportPlanRequests").document(TransportPlanConstants.DOC_ID_CURRENT)
                .set(request.toFirestoreMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelTransportPlanRequest(orgId: String): Result<Unit> {
        if (orgId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organisation not found."))
        }
        val path = "organisations/$orgId/transportPlanRequests/${TransportPlanConstants.DOC_ID_CURRENT}"
        return try {
            db.collection("organisations").document(orgId)
                .collection("transportPlanRequests").document(TransportPlanConstants.DOC_ID_CURRENT)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

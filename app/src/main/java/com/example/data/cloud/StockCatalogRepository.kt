package com.example.data.cloud

import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.FeeAuditLogRecord
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeReceiptStatus
import com.example.domain.MemberAccessProfile
import com.example.domain.OrgAccessEvaluator
import com.example.domain.StockCategory
import com.example.domain.StockFeeChargeMode
import com.example.domain.StockItem
import com.example.domain.StockMoneyFormat
import com.example.domain.StockSettings
import com.example.domain.StockSupplier
import com.example.domain.StockTransactionRecord
import com.example.domain.StockTransactionType
import com.example.domain.StockTransferRecord
import com.example.domain.StockTransferStatus
import com.example.domain.StudentFeeOverride
import com.example.domain.StudentStockDueCharge
import com.example.util.OperationType
import com.example.util.formatTaggedSyncError
import com.example.util.friendlyFirestoreErrorMessage
import com.example.util.handleFirestoreError
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class CloudStockCatalogSnapshot(
    val categories: List<StockCategory> = emptyList(),
    val items: List<StockItem> = emptyList(),
    val suppliers: List<StockSupplier> = emptyList(),
    val settings: List<StockSettings> = emptyList(),
    val transfers: List<StockTransferRecord> = emptyList(),
    val hasMoreTransfers: Boolean = false,
    val pendingWriteCount: Int = 0,
    val isFromCache: Boolean = false
)

private data class StockSlice<T>(
    val value: T,
    val pendingCount: Int = 0,
    val isFromCache: Boolean = false,
    val hasMore: Boolean = false
)

/**
 * Offline-first repository for the Universal Stock system:
 * - `stockCategories`
 * - `stockItems`
 * - `stockSuppliers`
 * - `stockSettings`
 * - `stockTransfers` (Owner-only inter-school transfers)
 * - Multi-line `stockTransactions` (Stock-In, Issue/Sell, Return, Damage/Loss, Stock-Take, Transfers)
 *
 * Uses [SharedCollectionListeners] exclusively and is attached lazily via [com.example.ui.ModuleKey.STOCK].
 */
class StockCatalogRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    @Volatile
    private var lastRetryAction: (() -> Unit)? = null

    private val stockTransfersLiveTailByOrg = ConcurrentHashMap<String, DocumentSnapshot>()
    private val stockTransfersPagedCursorByOrg = ConcurrentHashMap<String, DocumentSnapshot>()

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
            _syncError.value = formatTaggedSyncError(e, "Failed to sync Stock changes.", opType, path)
            if (retryAction != null) lastRetryAction = retryAction
        }
    }

    fun clearSyncError() {
        _syncError.value = null
        lastRetryAction = null
    }

    fun retrySync(): Boolean {
        val retry = lastRetryAction ?: return false
        _syncError.value = null
        lastRetryAction = null
        return try {
            retry()
            true
        } catch (e: Exception) {
            _syncError.value = friendlyFirestoreErrorMessage(e, "Retry failed.")
            false
        }
    }

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Must be signed in to perform this action.")

    private fun handleFlowError(e: Throwable, path: String) {
        if (e is CancellationException) throw e
        val ffe = (e as? FirebaseFirestoreException) ?: (e.cause as? FirebaseFirestoreException)
        if (ffe != null) {
            handleFirestoreError(ffe, OperationType.LIST, path)
        }
    }

    // =========================================================================
    // 1. REAL-TIME OBSERVERS (SharedCollectionListeners, strictly permission-gated)
    // =========================================================================
    fun observeStockCatalogData(
        orgId: String,
        member: MemberAccessProfile
    ): Flow<CloudStockCatalogSnapshot> {
        if (!OrgAccessEvaluator.isActive(member) || !CampusOpsAccessEvaluator.canViewStock(member)) {
            return flowOf(CloudStockCatalogSnapshot())
        }
        val isOwner = OrgAccessEvaluator.isOwner(member)

        val categoriesFlow: Flow<StockSlice<List<StockCategory>>> =
            SharedCollectionListeners.observeOrgCollection(db, orgId, "stockCategories")
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        StockCategory.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.filter { OrgAccessEvaluator.canAccessSchool(member, it.schoolId) }
                        .sortedWith(compareBy<StockCategory> { it.sortOrder }.thenBy { it.name.lowercase() })
                    StockSlice(items, if (hasPending) pCount.coerceAtLeast(1) else 0, snap.metadata.isFromCache())
                }
                .catch { e ->
                    handleFlowError(e, "organisations/$orgId/stockCategories")
                    emit(StockSlice(emptyList()))
                }

        val itemsFlow: Flow<StockSlice<List<StockItem>>> =
            SharedCollectionListeners.observeOrgCollection(db, orgId, "stockItems")
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        StockItem.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.filter { OrgAccessEvaluator.canAccessSchool(member, it.schoolId) }
                        .sortedBy { it.name.lowercase() }
                    StockSlice(items, if (hasPending) pCount.coerceAtLeast(1) else 0, snap.metadata.isFromCache())
                }
                .catch { e ->
                    handleFlowError(e, "organisations/$orgId/stockItems")
                    emit(StockSlice(emptyList()))
                }

        val suppliersFlow: Flow<StockSlice<List<StockSupplier>>> =
            SharedCollectionListeners.observeOrgCollection(db, orgId, "stockSuppliers")
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        StockSupplier.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.filter { OrgAccessEvaluator.canAccessSchool(member, it.schoolId) }
                        .sortedBy { it.name.lowercase() }
                    StockSlice(items, if (hasPending) pCount.coerceAtLeast(1) else 0, snap.metadata.isFromCache())
                }
                .catch { e ->
                    handleFlowError(e, "organisations/$orgId/stockSuppliers")
                    emit(StockSlice(emptyList()))
                }

        val settingsFlow: Flow<StockSlice<List<StockSettings>>> =
            SharedCollectionListeners.observeOrgCollection(db, orgId, "stockSettings")
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val items = snap.documents.mapNotNull { doc ->
                        StockSettings.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.filter { OrgAccessEvaluator.canAccessSchool(member, it.schoolId) }
                    StockSlice(items, if (hasPending) pCount.coerceAtLeast(1) else 0, snap.metadata.isFromCache())
                }
                .catch { e ->
                    handleFlowError(e, "organisations/$orgId/stockSettings")
                    emit(StockSlice(emptyList()))
                }

        val transfersSpec = CollectionQueryLimits.STOCK_TRANSFER_SPEC
        val transfersFlow: Flow<StockSlice<List<StockTransferRecord>>> = if (isOwner) {
            SharedCollectionListeners.observeQuery(
                orgId = orgId,
                collectionPath = "organisations/$orgId/stockTransfers",
                queryKey = transfersSpec.queryKey,
                includeMetadataChanges = true
            ) {
                db.collection("organisations").document(orgId)
                    .collection("stockTransfers")
                    .orderBy(transfersSpec.orderByField, Query.Direction.DESCENDING)
                    .limit(transfersSpec.limit.toLong())
            }
                .map { snap ->
                    val pCount = snap.documents.count { it.metadata.hasPendingWrites() }
                    val hasPending = snap.metadata.hasPendingWrites() || pCount > 0
                    val lastDoc = snap.documents.lastOrNull()
                    if (lastDoc != null) {
                        stockTransfersLiveTailByOrg[orgId] = lastDoc
                    } else {
                        stockTransfersLiveTailByOrg.remove(orgId)
                    }
                    val items = snap.documents.mapNotNull { doc ->
                        StockTransferRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
                    }.sortedByDescending { it.createdAtMs }
                    StockSlice(
                        value = items,
                        pendingCount = if (hasPending) pCount.coerceAtLeast(1) else 0,
                        isFromCache = snap.metadata.isFromCache(),
                        hasMore = snap.documents.size >= transfersSpec.limit
                    )
                }
                .catch { e ->
                    handleFlowError(e, "organisations/$orgId/stockTransfers")
                    emit(StockSlice(emptyList()))
                }
        } else {
            flowOf(StockSlice(emptyList()))
        }

        return combine(
            categoriesFlow,
            itemsFlow,
            suppliersFlow,
            settingsFlow,
            transfersFlow
        ) { cats, items, sups, sets, xfers ->
            CloudStockCatalogSnapshot(
                categories = cats.value,
                items = items.value,
                suppliers = sups.value,
                settings = sets.value,
                transfers = xfers.value,
                hasMoreTransfers = isOwner && xfers.hasMore,
                pendingWriteCount = cats.pendingCount + items.pendingCount + sups.pendingCount +
                    sets.pendingCount + xfers.pendingCount,
                isFromCache = cats.isFromCache || items.isFromCache
            )
        }
    }

    suspend fun fetchNextStockTransfersPage(
        orgId: String,
        member: MemberAccessProfile,
        limit: Int = CollectionQueryLimits.STOCK_TRANSFER_PAGE_SIZE
    ): Result<CollectionQueryLimits.CursorPageResult<StockTransferRecord>> {
        if (!OrgAccessEvaluator.isOwner(member)) {
            return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        }
        val cursor = stockTransfersPagedCursorByOrg[orgId] ?: stockTransfersLiveTailByOrg[orgId]
            ?: return Result.success(CollectionQueryLimits.CursorPageResult(emptyList(), hasMore = false))
        val path = "organisations/$orgId/stockTransfers"
        val spec = CollectionQueryLimits.STOCK_TRANSFER_SPEC
        return try {
            val snap = db.collection("organisations").document(orgId)
                .collection("stockTransfers")
                .orderBy(spec.orderByField, Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(limit.toLong())
                .get()
                .await()
            ReadMeter.recordOneShotGet(path, snap.size(), spec.queryKey)
            val docs = snap.documents
            docs.lastOrNull()?.let { stockTransfersPagedCursorByOrg[orgId] = it }
            val items = docs.mapNotNull { doc ->
                StockTransferRecord.fromMap(doc.id, doc.data, doc.metadata.hasPendingWrites())
            }.sortedByDescending { it.createdAtMs }
            Result.success(
                CollectionQueryLimits.CursorPageResult(
                    items = items,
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

    fun resetStockTransfersPagination(orgId: String? = null) {
        if (orgId.isNullOrBlank()) {
            stockTransfersLiveTailByOrg.clear()
            stockTransfersPagedCursorByOrg.clear()
        } else {
            stockTransfersLiveTailByOrg.remove(orgId)
            stockTransfersPagedCursorByOrg.remove(orgId)
        }
    }

    // =========================================================================
    // 2. CATEGORIES, ITEMS, SUPPLIERS & SETTINGS CRUD
    // =========================================================================

    fun saveStockCategory(
        orgId: String,
        category: StockCategory,
        existsInCloud: Boolean
    ): Result<String> {
        val docId = category.id.ifBlank {
            StockCategory.makeDocId(category.schoolId, "${category.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
        }
        val path = "organisations/$orgId/stockCategories/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("stockCategories").document(docId)
            val payload = category.toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val runWrite = { if (existsInCloud) ref.update(payload) else ref.set(payload) }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "STOCK_CATEGORY_UPDATED" else "STOCK_CATEGORY_CREATED",
                targetType = "stockTransaction",
                targetId = docId,
                summary = "Stock category: ${category.name}".take(300),
                schoolId = category.schoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun createStockCategoriesBatch(
        orgId: String,
        schoolId: String,
        categories: List<StockCategory>
    ): Result<Int> {
        if (categories.isEmpty()) return Result.success(0)
        val path = "organisations/$orgId/stockCategories"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("stockCategories")
            val runWrite = {
                val batch = db.batch()
                categories.take(30).forEach { cat ->
                    val docId = cat.id.ifBlank {
                        StockCategory.makeDocId(schoolId, "${cat.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
                    }
                    val payload = cat.copy(schoolId = schoolId).toFirestoreMap(uid, editorName, nowMs) + mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(colRef.document(docId), payload)
                }
                batch.commit()
            }
            val task = runWrite()
            attachSyncListeners(task, OperationType.CREATE, path) { runWrite() }
            Result.success(categories.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun saveStockItem(
        orgId: String,
        item: StockItem,
        existsInCloud: Boolean,
        openingStockQty: Int = 0,
        session: String = "",
        dateIso: String = ""
    ): Result<String> {
        val docId = item.id.ifBlank {
            StockItem.makeDocId(item.schoolId, "${item.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
        }
        val path = "organisations/$orgId/stockItems/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)
            val ref = orgRef.collection("stockItems").document(docId)
            val payload = item.copy(id = docId).toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val runWrite = {
                val batch = db.batch()
                if (existsInCloud) {
                    batch.update(ref, payload)
                } else {
                    batch.set(ref, payload)
                }
                if (!existsInCloud && openingStockQty > 0 && dateIso.isNotBlank()) {
                    val txId = "stx_${nowMs}_${UUID.randomUUID().toString().take(8)}"
                    val unitCostRs = StockMoneyFormat.paiseToWholeRupees(item.defaultCostPaise)
                    val totalCostPaise = item.defaultCostPaise * openingStockQty.toLong()
                    val openingTx = StockTransactionRecord(
                        id = txId,
                        schoolId = item.schoolId,
                        session = session.ifBlank { "2026-2027" },
                        itemId = docId,
                        itemName = item.name,
                        txType = StockTransactionType.OPENING_BALANCE,
                        dateIso = dateIso,
                        quantityDelta = openingStockQty,
                        unitCostRs = unitCostRs,
                        totalCostRs = StockMoneyFormat.paiseToWholeRupees(totalCostPaise),
                        reason = "Opening stock balance",
                        createdByUid = uid,
                        createdByName = editorName,
                        createdAtMs = nowMs,
                        unitCostPaise = item.defaultCostPaise,
                        totalCostPaise = totalCostPaise
                    )
                    val txPayload = openingTx.toFirestoreMap() + mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(orgRef.collection("stockTransactions").document(txId), txPayload)
                }
                batch.commit()
            }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (existsInCloud) "STOCK_ITEM_UPDATED" else "STOCK_ITEM_CREATED",
                targetType = "stockTransaction",
                targetId = docId,
                summary = "Stock item: ${item.name} (${item.unit}, ${StockMoneyFormat.formatCurrency(item.sellingPricePaise)})".take(300),
                schoolId = item.schoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun saveStockSupplier(
        orgId: String,
        supplier: StockSupplier,
        existsInCloud: Boolean
    ): Result<String> {
        val docId = supplier.id.ifBlank {
            StockSupplier.makeDocId(supplier.schoolId, "${supplier.name.take(24)}_${UUID.randomUUID().toString().take(6)}")
        }
        val path = "organisations/$orgId/stockSuppliers/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("stockSuppliers").document(docId)
            val payload = supplier.copy(id = docId).toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val runWrite = { if (existsInCloud) ref.update(payload) else ref.set(payload) }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun saveStockSettings(
        orgId: String,
        settings: StockSettings,
        existsInCloud: Boolean
    ): Result<String> {
        val docId = settings.schoolId
        val path = "organisations/$orgId/stockSettings/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("stockSettings").document(docId)
            val payload = settings.copy(id = docId).toFirestoreMap(uid, editorName, nowMs) + buildMap {
                if (!existsInCloud) put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val runWrite = { if (existsInCloud) ref.update(payload) else ref.set(payload) }
            val task = runWrite()
            attachSyncListeners(task, OperationType.WRITE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "STOCK_SETTINGS_UPDATED",
                targetType = "stockTransaction",
                targetId = docId,
                summary = "Stock settings: allowNegativeStock=${settings.allowNegativeStock}, defaultThreshold=${settings.defaultLowStockThreshold}".take(300),
                schoolId = docId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 3. MULTI-LINE TRANSACTIONS (STOCK-IN, ISSUE/SELL, RETURN, DAMAGE, STOCK-TAKE)
    // =========================================================================

    fun recordTransactionsBatch(
        orgId: String,
        transactions: List<StockTransactionRecord>,
        auditAction: String,
        auditSummary: String
    ): Result<List<String>> {
        if (transactions.isEmpty()) return Result.success(emptyList())
        val firstSchoolId = transactions.first().schoolId
        val path = "organisations/$orgId/stockTransactions"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val colRef = db.collection("organisations").document(orgId).collection("stockTransactions")

            val finalized = transactions.mapIndexed { idx, tx ->
                val docId = tx.id.ifBlank { "stx_${nowMs}_${idx}_${UUID.randomUUID().toString().take(6)}" }
                tx.copy(
                    id = docId,
                    createdByUid = uid,
                    createdByName = editorName,
                    createdAtMs = if (tx.createdAtMs > 0L) tx.createdAtMs else nowMs + idx
                )
            }

            // Chunk into <= 400 writes per batch (strictly below Firestore's 500-op ceiling)
            finalized.chunked(400).forEach { chunk ->
                val runWrite = {
                    val batch = db.batch()
                    chunk.forEach { tx ->
                        val payload = tx.toFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(colRef.document(tx.id), payload)
                    }
                    batch.commit()
                }
                val task = runWrite()
                attachSyncListeners(task, OperationType.CREATE, path) { runWrite() }
            }

            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = auditAction,
                targetType = "stockTransaction",
                targetId = finalized.first().id,
                summary = auditSummary.take(300),
                schoolId = firstSchoolId
            )
            Result.success(finalized.map { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically issues/sells stock to a student with optional fee linkage:
     * - [StockFeeChargeMode.FREE]: writes stockTransactions only.
     * - [StockFeeChargeMode.ADD_TO_FEE_DUES]: writes stockTransactions + appends [StudentStockDueCharge]
     *   to `studentFeeOverrides` in the SAME WriteBatch.
     * - [StockFeeChargeMode.COLLECT_NOW]: writes stockTransactions (linked via `receiptId`) +
     *   `feeReceipts` + `feeAuditLogs` in the SAME WriteBatch (Cash Book automatically includes the receipt).
     */
    fun recordStudentStockIssueWithFeeLink(
        orgId: String,
        transactions: List<StockTransactionRecord>,
        feeChargeMode: StockFeeChargeMode,
        updatedOverride: StudentFeeOverride? = null,
        overrideExistsInCloud: Boolean = false,
        receiptToIssue: FeeReceiptRecord? = null,
        auditSummary: String
    ): Result<Pair<List<String>, FeeReceiptRecord?>> {
        if (transactions.isEmpty()) return Result.success(emptyList<String>() to null)
        val first = transactions.first()
        val path = "organisations/$orgId/stockTransactions"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)

            val finalizedReceipt = if (feeChargeMode == StockFeeChargeMode.COLLECT_NOW && receiptToIssue != null) {
                val receiptDocId = receiptToIssue.id.ifBlank {
                    FeeReceiptRecord.makeDocId(receiptToIssue.schoolId, receiptToIssue.session, receiptToIssue.receiptNumber)
                }
                receiptToIssue.copy(
                    id = receiptDocId,
                    receivedByUid = uid,
                    receivedByName = editorName,
                    status = FeeReceiptStatus.ISSUED,
                    issuedAtMs = nowMs
                )
            } else null

            val finalizedTxs = transactions.mapIndexed { idx, tx ->
                val docId = tx.id.ifBlank { "stx_${nowMs}_${idx}_${UUID.randomUUID().toString().take(6)}" }
                tx.copy(
                    id = docId,
                    receiptId = finalizedReceipt?.id ?: tx.receiptId,
                    createdByUid = uid,
                    createdByName = editorName,
                    createdAtMs = nowMs + idx
                )
            }

            val runWrite = {
                val batch = db.batch()
                finalizedTxs.forEach { tx ->
                    val payload = tx.toFirestoreMap() + mapOf(
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(orgRef.collection("stockTransactions").document(tx.id), payload)
                }

                if (feeChargeMode == StockFeeChargeMode.ADD_TO_FEE_DUES && updatedOverride != null) {
                    val ovrId = updatedOverride.id.ifBlank {
                        StudentFeeOverride.makeDocId(
                            updatedOverride.schoolId,
                            updatedOverride.session,
                            updatedOverride.studentId
                        )
                    }
                    val ovrRef = orgRef.collection("studentFeeOverrides").document(ovrId)
                    val ovrMap = updatedOverride.toFirestoreMap(uid, editorName, nowMs)
                    if (overrideExistsInCloud) {
                        batch.update(ovrRef, ovrMap + ("updatedAt" to FieldValue.serverTimestamp()))
                    } else {
                        batch.set(
                            ovrRef,
                            ovrMap + mapOf(
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (finalizedReceipt != null) {
                    val recRef = orgRef.collection("feeReceipts").document(finalizedReceipt.id)
                    batch.set(
                        recRef,
                        finalizedReceipt.toCreateFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val feeAuditId = "faud_${nowMs}_${UUID.randomUUID().toString().take(6)}"
                    val feeAudit = FeeAuditLogRecord(
                        id = feeAuditId,
                        schoolId = finalizedReceipt.schoolId,
                        session = finalizedReceipt.session,
                        action = "RECEIPT_ISSUED",
                        targetId = finalizedReceipt.id,
                        studentId = finalizedReceipt.studentId,
                        studentName = finalizedReceipt.studentName,
                        summary = "Stock sale receipt ${finalizedReceipt.receiptNumber}: ₹${finalizedReceipt.amountPaid} (${finalizedReceipt.paymentMode.label})".take(350),
                        actorUid = uid,
                        actorName = editorName,
                        clientCreatedAtMs = nowMs
                    )
                    batch.set(
                        orgRef.collection("feeAuditLogs").document(feeAuditId),
                        feeAudit.toFirestoreMap() + ("createdAt" to FieldValue.serverTimestamp())
                    )
                }

                batch.commit()
            }

            val task = runWrite()
            attachSyncListeners(task, OperationType.CREATE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "STOCK_ISSUE_${feeChargeMode.wireValue.ifBlank { "FREE" }}",
                targetType = "stockTransaction",
                targetId = finalizedTxs.first().id,
                summary = auditSummary.take(300),
                schoolId = first.schoolId
            )
            Result.success(finalizedTxs.map { it.id } to finalizedReceipt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 4. INTER-SCHOOL TRANSFERS (OWNER-ONLY, TWO-STEP, NET-0 CONSERVATION)
    // =========================================================================

    fun createStockTransfer(
        orgId: String,
        transfer: StockTransferRecord
    ): Result<String> {
        val docId = transfer.id.ifBlank {
            "sxfr_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        }
        val path = "organisations/$orgId/stockTransfers/$docId"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val ref = db.collection("organisations").document(orgId)
                .collection("stockTransfers").document(docId)
            val payload = transfer.toCreateFirestoreMap(uid, editorName, nowMs) + mapOf(
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val runWrite = { ref.set(payload) }
            val task = runWrite()
            attachSyncListeners(task, OperationType.CREATE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = "STOCK_TRANSFER_CREATED",
                targetType = "stockTransaction",
                targetId = docId,
                summary = "Transfer initiated: ${transfer.itemName} x${transfer.quantity} (${transfer.fromSchoolId} -> ${transfer.toSchoolId})".take(300),
                schoolId = transfer.fromSchoolId
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun resolveStockTransfer(
        orgId: String,
        transfer: StockTransferRecord,
        accept: Boolean,
        outTx: StockTransactionRecord? = null,
        inTx: StockTransactionRecord? = null,
        destinationItemToCreate: StockItem? = null
    ): Result<Unit> {
        val path = "organisations/$orgId/stockTransfers/${transfer.id}"
        return try {
            val uid = requireUid()
            val editorName = orgRepo.currentEditorName().take(120)
            val nowMs = System.currentTimeMillis()
            val orgRef = db.collection("organisations").document(orgId)
            val xferRef = orgRef.collection("stockTransfers").document(transfer.id)
            val newStatus = if (accept) StockTransferStatus.ACCEPTED else StockTransferStatus.CANCELLED

            val runWrite = {
                val batch = db.batch()
                batch.update(
                    xferRef,
                    mapOf(
                        "status" to newStatus.wireValue,
                        "resolvedByUid" to uid,
                        "resolvedByName" to editorName,
                        "resolvedAtMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (accept && outTx != null && inTx != null) {
                    if (destinationItemToCreate != null) {
                        val destItemPayload = destinationItemToCreate.toFirestoreMap(uid, editorName, nowMs) + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(orgRef.collection("stockItems").document(destinationItemToCreate.id), destItemPayload)
                    }
                    val outFinal = outTx.copy(createdByUid = uid, createdByName = editorName, createdAtMs = nowMs)
                    val inFinal = inTx.copy(createdByUid = uid, createdByName = editorName, createdAtMs = nowMs + 1)
                    batch.set(
                        orgRef.collection("stockTransactions").document(outFinal.id),
                        outFinal.toFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    batch.set(
                        orgRef.collection("stockTransactions").document(inFinal.id),
                        inFinal.toFirestoreMap() + mapOf(
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit()
            }
            val task = runWrite()
            attachSyncListeners(task, OperationType.UPDATE, path) { runWrite() }
            orgRepo.logAuditNonBlocking(
                orgId = orgId,
                action = if (accept) "STOCK_TRANSFER_ACCEPTED" else "STOCK_TRANSFER_CANCELLED",
                targetType = "stockTransaction",
                targetId = transfer.id,
                summary = "Transfer ${newStatus.wireValue}: ${transfer.itemName} x${transfer.quantity}".take(300),
                schoolId = transfer.fromSchoolId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

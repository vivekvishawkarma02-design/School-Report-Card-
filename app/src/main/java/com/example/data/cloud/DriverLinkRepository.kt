package com.example.data.cloud

import com.example.domain.BuiltBusSummary
import com.example.domain.BusDriverLinkState
import com.example.domain.BusLiveSnapshot
import com.example.domain.BusSummaryContract
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryLocalSchemaValidator
import com.example.domain.BusSummaryTrigger
import com.example.domain.DriverLinkBackupRecord
import com.example.domain.DriverLinkCodeEngine
import com.example.domain.DriverLinkCodeRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Cloud repository for the M10 Driver-App Bridge (Main App side):
 * - `organisations/{orgId}/busSummaries/{busKey}`
 * - `organisations/{orgId}/driverLinkCodes/{CODE}`
 *
 * Uses targeted single-bus queries (zero real-time listeners on whole collections).
 * Never stores phones, addresses, driver licences, or vehicle document numbers.
 */
class DriverLinkRepository(
    private val orgRepo: OrgCloudRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val db: FirebaseFirestore get() = orgRepo.db

    private fun busSummariesCol(orgId: String) =
        db.collection("organisations").document(orgId).collection("busSummaries")

    private fun busViewersCol(orgId: String) =
        db.collection("organisations").document(orgId).collection("busViewers")

    private fun busLiveCol(orgId: String) =
        db.collection("organisations").document(orgId).collection("busLive")

    private fun childSummariesCol(orgId: String) =
        db.collection("organisations").document(orgId).collection("childSummaries")

    private fun driverLinkCodesCol(orgId: String) =
        db.collection("organisations").document(orgId).collection("driverLinkCodes")

    /**
     * Loads a single bus's Driver-app link status (`driverUids`, summary metadata, and active codes).
     */
    suspend fun fetchBusLinkState(
        orgId: String,
        busKey: String,
        canListCodes: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): Result<BusDriverLinkState> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) {
            return@runCatching BusDriverLinkState(busKey = busKey)
        }
        val summarySnap = busSummariesCol(orgId).document(busKey).get().await()
        val summaryData = summarySnap.data
        val driverUids = (summaryData?.get("driverUids") as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            ?.distinct()
            ?: emptyList()
        val schoolId = (summaryData?.get("schoolId") as? String)?.trim().orEmpty()
        val status = (summaryData?.get("status") as? String)?.trim()?.ifBlank { BusSummaryContract.STATUS_ACTIVE }
            ?: BusSummaryContract.STATUS_ACTIVE
        val updatedAtMs = (summaryData?.get("updatedAtMs") as? Number)?.toLong() ?: 0L
        val publishedAtMs = (summaryData?.get("publishedAtMs") as? Number)?.toLong() ?: updatedAtMs
        val truncated = (summaryData?.get("truncated") as? Boolean) ?: false
        val estimatedBytes = if (summaryData != null) {
            @Suppress("UNCHECKED_CAST")
            BusSummaryEngine.estimateUtf8Bytes(summaryData.filterValues { it != null } as Map<String, Any>)
        } else {
            0
        }

        val activeCodes = if (canListCodes) {
            runCatching {
                val codesSnap = driverLinkCodesCol(orgId)
                    .whereEqualTo("busKey", busKey)
                    .get()
                    .await()
                codesSnap.documents
                    .mapNotNull { doc -> DriverLinkCodeRecord.fromMap(doc.id, doc.data) }
                    .filter { it.isUsable(nowMs) }
                    .sortedByDescending { it.createdAtMs }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        BusDriverLinkState(
            busKey = busKey,
            schoolId = schoolId,
            driverUids = driverUids,
            activeCodes = activeCodes,
            summaryExists = summarySnap.exists(),
            summaryStatus = status,
            updatedAtMs = updatedAtMs,
            publishedAtMs = publishedAtMs,
            estimatedBytes = estimatedBytes,
            truncated = truncated
        )
    }

    /**
     * Fetches driver link metadata for a school (used by Owner ZIP backup export for `driver_links.csv`).
     */
    suspend fun fetchBackupRecordsForSchool(
        orgId: String,
        schoolId: String
    ): Result<List<DriverLinkBackupRecord>> = runCatching {
        if (orgId.isBlank() || schoolId.isBlank()) return@runCatching emptyList()
        val snap = busSummariesCol(orgId)
            .whereEqualTo("schoolId", schoolId)
            .get()
            .await()
        snap.documents.mapNotNull { doc ->
            val data = doc.data ?: return@mapNotNull null
            val busKey = (data["busKey"] as? String)?.trim()?.ifBlank { doc.id } ?: doc.id
            val busName = (data["busName"] as? String)?.trim().orEmpty()
            val busNumber = (data["busNumber"] as? String)?.trim().orEmpty()
            val status = (data["status"] as? String)?.trim()?.ifBlank { BusSummaryContract.STATUS_ACTIVE }
                ?: BusSummaryContract.STATUS_ACTIVE
            val uids = (data["driverUids"] as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                ?.distinct()
                ?.take(BusSummaryContract.MAX_DRIVERS_PER_BUS)
                ?: emptyList()
            val updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L
            DriverLinkBackupRecord(
                schoolId = schoolId,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                status = status,
                driverUids = uids,
                updatedAtMs = updatedAtMs
            )
        }
    }

    /**
     * Ensures `busSummaries/{busKey}` exists (creating it if missing with `driverUids = []`),
     * verifies the bus is ACTIVE and has `< 2` linked drivers, then writes a single-use 7-day
     * code into `organisations/{orgId}/driverLinkCodes/{CODE}`.
     */
    suspend fun createDriverLinkCode(
        orgId: String,
        schoolId: String,
        busKey: String,
        bootstrapSummary: BuiltBusSummary,
        publisher: BusSummaryPublisher? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Result<DriverLinkCodeRecord> = runCatching {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in before creating a driver link code.")
        require(orgId.isNotBlank() && schoolId.isNotBlank() && busKey.isNotBlank()) {
            "orgId, schoolId, and busKey are required"
        }
        require(bootstrapSummary.status == BusSummaryContract.STATUS_ACTIVE) {
            "Cannot issue a driver link code for an inactive bus route."
        }
        val localValidation = BusSummaryLocalSchemaValidator.validate(orgId, busKey, bootstrapSummary.payload)
        require(localValidation.valid) { localValidation.failureReasonEn }

        val summaryRef = busSummariesCol(orgId).document(busKey)
        val existingSnap = summaryRef.get().await()
        if (!existingSnap.exists()) {
            val createMap = LinkedHashMap<String, Any>(bootstrapSummary.payload).apply {
                put("driverUids", emptyList<String>())
            }
            summaryRef.set(createMap).await()
            publisher?.markLocalHash(orgId, busKey, bootstrapSummary.summaryHash)
            publisher?.recordExternalTrigger(
                busKey = busKey,
                trigger = BusSummaryTrigger.DRIVER_LINK_OR_REVOKE,
                outcome = "BOOTSTRAP_CREATED",
                publishedAtMs = nowMs,
                documentBytes = bootstrapSummary.estimatedBytes,
                truncated = bootstrapSummary.truncated,
                linkedDriverCount = 0,
                timestampMs = nowMs
            )
        } else {
            val existingDrivers = (existingSnap.get("driverUids") as? List<*>)
                ?.mapNotNull { it as? String }
                .orEmpty()
            val existingStatus = (existingSnap.getString("status") ?: BusSummaryContract.STATUS_ACTIVE)
            if (existingStatus != BusSummaryContract.STATUS_ACTIVE) {
                throw IllegalStateException("Bus summary is INACTIVE. Activate the route before generating a code.")
            }
            if (existingDrivers.size >= BusSummaryContract.MAX_DRIVERS_PER_BUS) {
                throw IllegalStateException(
                    "Maximum ${BusSummaryContract.MAX_DRIVERS_PER_BUS} drivers are already linked to this bus. Remove one before creating a new code."
                )
            }
        }

        // Generate a collision-free Crockford 8-char code (up to 4 retries)
        var lastError: Throwable? = null
        repeat(4) {
            val record = DriverLinkCodeEngine.createCodeRecord(
                orgId = orgId,
                schoolId = schoolId,
                busKey = busKey,
                createdByUid = uid,
                nowMs = nowMs
            )
            val codeRef = driverLinkCodesCol(orgId).document(record.code)
            val snap = runCatching { codeRef.get().await() }.getOrNull()
            if (snap != null && snap.exists()) {
                return@repeat
            }
            try {
                codeRef.set(record.toFirestoreMap()).await()
                return@runCatching record
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Could not create driver link code. Please try again.")
    }

    /**
     * Revokes one active driver link code (`revoked = true, usesLeft = 0`).
     */
    suspend fun revokeDriverLinkCode(
        orgId: String,
        code: String
    ): Result<Unit> = runCatching {
        val cleanCode = DriverLinkCodeEngine.normalizeCode(code)
        require(orgId.isNotBlank() && cleanCode.isNotBlank()) { "orgId and code are required" }
        driverLinkCodesCol(orgId)
            .document(cleanCode)
            .update(mapOf("revoked" to true, "usesLeft" to 0))
            .await()
    }

    /**
     * Revokes all active codes for a bus (used when deleting or deactivating a bus route).
     */
    suspend fun revokeAllCodesForBus(
        orgId: String,
        busKey: String
    ): Result<Int> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) return@runCatching 0
        val snap = driverLinkCodesCol(orgId)
            .whereEqualTo("busKey", busKey)
            .whereEqualTo("revoked", false)
            .get()
            .await()
        if (snap.isEmpty) return@runCatching 0
        val batch = db.batch()
        var count = 0
        snap.documents.forEach { doc ->
            batch.update(doc.reference, mapOf("revoked" to true, "usesLeft" to 0))
            count++
        }
        if (count > 0) batch.commit().await()
        count
    }

    /**
     * Removes a linked driver UID from `busSummaries/{busKey}` using atomic `arrayRemove`.
     */
    suspend fun removeLinkedDriver(
        orgId: String,
        busKey: String,
        driverUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> = runCatching {
        require(orgId.isNotBlank() && busKey.isNotBlank() && driverUid.isNotBlank()) {
            "orgId, busKey, and driverUid are required"
        }
        busSummariesCol(orgId)
            .document(busKey)
            .update(
                mapOf(
                    "driverUids" to FieldValue.arrayRemove(driverUid),
                    "updatedAtMs" to nowMs
                )
            )
            .await()
    }

    /**
     * Marks `busSummaries/{busKey}` INACTIVE (and clears routes) if it exists when a route is deleted.
     */
    suspend fun markBusSummaryInactive(
        orgId: String,
        busKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Boolean> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) return@runCatching false
        val ref = busSummariesCol(orgId).document(busKey)
        val snap = ref.get().await()
        if (!snap.exists()) return@runCatching false
        ref.set(
            mapOf(
                "status" to BusSummaryContract.STATUS_INACTIVE,
                "routes" to emptyList<Any>(),
                "updatedAtMs" to nowMs,
                "publishedAtMs" to nowMs
            ),
            SetOptions.mergeFields("status", "routes", "updatedAtMs", "publishedAtMs")
        ).await()
        true
    }

    data class BusViewerRemoteState(
        val exists: Boolean,
        val guardianCount: Int,
        val truncated: Boolean,
        val updatedAtMs: Long,
        val estimatedBytes: Int
    )

    /**
     * Single-document on-demand read of `organisations/{orgId}/busViewers/{busKey}` for diagnostics.
     */
    suspend fun fetchBusViewersState(
        orgId: String,
        busKey: String
    ): Result<BusViewerRemoteState> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) {
            return@runCatching BusViewerRemoteState(false, 0, false, 0L, 0)
        }
        val snap = busViewersCol(orgId).document(busKey).get().await()
        if (!snap.exists()) {
            return@runCatching BusViewerRemoteState(false, 0, false, 0L, 0)
        }
        val data = snap.data.orEmpty()
        val uids = (data["guardianUids"] as? List<*>)
            ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()
        val truncated = (data["truncated"] as? Boolean) ?: false
        val updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L
        @Suppress("UNCHECKED_CAST")
        val bytes = BusSummaryEngine.estimateUtf8Bytes(data.filterValues { it != null } as Map<String, Any>)
        BusViewerRemoteState(
            exists = true,
            guardianCount = uids.size,
            truncated = truncated,
            updatedAtMs = updatedAtMs,
            estimatedBytes = bytes
        )
    }

    /**
     * Targeted lookup of `guardianUids` for a small set of students (<= 30 per query) on a bus,
     * requiring zero composite/field indexes.
     */
    suspend fun fetchGuardianUidsByChildKeys(
        orgId: String,
        childKeys: List<String>
    ): Result<Map<String, List<String>>> = runCatching {
        val cleanKeys = childKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (orgId.isBlank() || cleanKeys.isEmpty()) return@runCatching emptyMap()
        val out = LinkedHashMap<String, List<String>>()
        for (chunk in cleanKeys.chunked(30)) {
            val snap = childSummariesCol(orgId)
                .whereIn(FieldPath.documentId(), chunk)
                .get()
                .await()
            for (doc in snap.documents) {
                val uids = (doc.get("guardianUids") as? List<*>)
                    ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                    ?.distinct()
                    .orEmpty()
                out[doc.id] = uids
            }
            for (missingKey in chunk) {
                if (missingKey !in out) out[missingKey] = emptyList()
            }
        }
        out
    }

    suspend fun deleteBusViewersDoc(
        orgId: String,
        busKey: String
    ): Result<Unit> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) return@runCatching
        busViewersCol(orgId).document(busKey).delete().await()
    }

    /**
     * Single-document on-demand `get()` on `organisations/{orgId}/busLive/{busKey}`.
     * Never attaches a persistent listener.
     */
    suspend fun fetchBusLiveOnDemand(
        orgId: String,
        busKey: String
    ): Result<BusLiveSnapshot?> = runCatching {
        if (orgId.isBlank() || busKey.isBlank()) return@runCatching null
        val snap = busLiveCol(orgId).document(busKey).get().await()
        if (!snap.exists()) return@runCatching null
        @Suppress("UNCHECKED_CAST")
        BusLiveSnapshot.fromMap(busKey, snap.data as? Map<String, Any>)
    }

    /**
     * Staff "End stuck trip": deletes `organisations/{orgId}/busLive/{busKey}` and writes an auditLog
     * entry with `targetType = "busLive"`.
     */
    suspend fun endStuckBusTrip(
        orgId: String,
        busKey: String,
        schoolId: String,
        summaryText: String
    ): Result<Unit> = runCatching {
        require(orgId.isNotBlank() && busKey.isNotBlank()) { "orgId and busKey are required" }
        busLiveCol(orgId).document(busKey).delete().await()
        orgRepo.logAuditNonBlocking(
            orgId = orgId,
            action = "END_STUCK_BUS_TRIP",
            targetType = "busLive",
            targetId = busKey,
            summary = summaryText.take(300),
            schoolId = schoolId.takeIf { it.isNotBlank() }
        )
    }
}

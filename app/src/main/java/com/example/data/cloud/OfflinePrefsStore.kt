package com.example.data.cloud

import android.content.Context
import android.os.SystemClock
import com.example.domain.AcademicGradingStructureConfig
import com.example.domain.AdsPolicyEngine
import com.example.domain.AuthMethod
import com.example.domain.FeeCardTemplate
import com.example.domain.FeeSlipAccentPreset
import com.example.domain.FeeSlipDesignSettings
import com.example.domain.OwnerSuiteControlPolicy
import com.example.domain.SuiteCommunityChannel
import com.example.domain.SuiteCommunityPost
import com.example.domain.SuiteStudyResource
import com.example.domain.SuiteStudyResourceKind
import com.example.domain.SuiteTargetAudience
import com.example.domain.SuiteUiPattern
import com.example.domain.SuiteVideoRoomRecord
import com.example.domain.ExamPublishLockRecord
import com.example.domain.ExamTermWeightRule
import com.example.domain.ExamUnlockAuditEntry
import com.example.domain.GradeBoundaryRule
import com.example.domain.SubjectComponentSplitRule
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardTemplate
import com.example.domain.LocalPendingMarkEdit
import com.example.domain.LocalPendingLeaveSubEdit
import com.example.domain.LocalPendingTimetableEdit
import com.example.domain.OrgPlanDocument
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.StudentGroupingRecord
import com.example.domain.UpiPaymentConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight SharedPreferences store for Phase 3 offline session continuity:
 * 1) Persists the last selected orgId per user UID so reopening the app in airplane mode
 *    opens the cached organisation workspace seamlessly.
 * 2) Persists unacknowledged local mark edits across app restarts so latest-edit-wins
 *    conflict detection still notifies the user if their offline edit was replaced on reconnect.
 */
class OfflinePrefsStore(context: Context) {
    internal val appContext: Context = context.applicationContext
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastSelectedOrgId(uid: String): String? =
        prefs.getString(keyLastOrg(uid), null)?.takeIf { it.isNotBlank() }

    fun setLastSelectedOrgId(uid: String, orgId: String?) {
        val editor = prefs.edit()
        if (orgId.isNullOrBlank()) {
            editor.remove(keyLastOrg(uid))
        } else {
            editor.putString(keyLastOrg(uid), orgId)
        }
        editor.apply()
    }

    fun getLastSignInMethod(uid: String): AuthMethod? =
        AuthMethod.fromWire(prefs.getString(keyAuthMethod(uid), null))

    fun setLastSignInMethod(uid: String, method: AuthMethod) {
        prefs.edit().putString(keyAuthMethod(uid), method.wireValue).apply()
    }

    fun loadPendingMarkEdits(uid: String, orgId: String, schoolDocId: String): List<LocalPendingMarkEdit> {
        val raw = prefs.getString(keyPendingMarks(uid), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val oId = obj.optString("orgId")
                    val sId = obj.optString("schoolDocId")
                    if (oId == orgId && sId == schoolDocId) {
                        add(
                            LocalPendingMarkEdit(
                                orgId = oId,
                                schoolDocId = sId,
                                markDocId = obj.optString("markDocId"),
                                studentDocId = obj.optString("studentDocId"),
                                studentName = obj.optString("studentName"),
                                className = obj.optString("className"),
                                subjectName = obj.optString("subjectName"),
                                componentKey = obj.optString("componentKey"),
                                localValue = obj.optString("localValue"),
                                clientEditedAtMs = obj.optLong("clientEditedAtMs", 0L)
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsertPendingMarkEdit(uid: String, edit: LocalPendingMarkEdit) {
        val all = loadAllPendingMarkEdits(uid)
            .filterNot { it.orgId == edit.orgId && it.schoolDocId == edit.schoolDocId && it.markDocId == edit.markDocId }
            .toMutableList()
        all.add(edit)
        // Bound stored list to 400 recent edits for fast serialization
        val bounded = if (all.size > 400) all.takeLast(400) else all
        saveAllPendingMarkEdits(uid, bounded)
    }

    fun replacePendingMarkEditsForSchool(
        uid: String,
        orgId: String,
        schoolDocId: String,
        remainingForSchool: List<LocalPendingMarkEdit>
    ) {
        val others = loadAllPendingMarkEdits(uid)
            .filterNot { it.orgId == orgId && it.schoolDocId == schoolDocId }
        saveAllPendingMarkEdits(uid, others + remainingForSchool)
    }

    fun clearPendingMarkEditsForOrg(uid: String, orgId: String) {
        val others = loadAllPendingMarkEdits(uid).filterNot { it.orgId == orgId }
        saveAllPendingMarkEdits(uid, others)
    }

    fun loadPendingTimetableEdits(uid: String, orgId: String): List<LocalPendingTimetableEdit> =
        loadAllPendingTimetableEdits(uid).filter { it.orgId == orgId }

    fun upsertPendingTimetableEdit(uid: String, edit: LocalPendingTimetableEdit) {
        val all = loadAllPendingTimetableEdits(uid)
            .filterNot { it.orgId == edit.orgId && it.cellId == edit.cellId }
            .toMutableList()
        all.add(edit)
        val bounded = if (all.size > 400) all.takeLast(400) else all
        saveAllPendingTimetableEdits(uid, bounded)
    }

    fun replacePendingTimetableEditsForOrg(
        uid: String,
        orgId: String,
        remainingForOrg: List<LocalPendingTimetableEdit>
    ) {
        val others = loadAllPendingTimetableEdits(uid).filterNot { it.orgId == orgId }
        saveAllPendingTimetableEdits(uid, others + remainingForOrg)
    }

    fun clearPendingTimetableEditsForOrg(uid: String, orgId: String) {
        val others = loadAllPendingTimetableEdits(uid).filterNot { it.orgId == orgId }
        saveAllPendingTimetableEdits(uid, others)
    }

    fun loadPendingLeaveSubEdits(uid: String, orgId: String): List<LocalPendingLeaveSubEdit> =
        loadAllPendingLeaveSubEdits(uid).filter { it.first == orgId }.map { it.second }

    fun upsertPendingLeaveSubEdit(uid: String, orgId: String, edit: LocalPendingLeaveSubEdit) {
        val all = loadAllPendingLeaveSubEdits(uid)
            .filterNot { it.first == orgId && it.second.kind == edit.kind && it.second.docId == edit.docId }
            .toMutableList()
        all.add(orgId to edit)
        val bounded = if (all.size > 400) all.takeLast(400) else all
        saveAllPendingLeaveSubEdits(uid, bounded)
    }

    fun replacePendingLeaveSubEditsForOrg(
        uid: String,
        orgId: String,
        remainingForOrg: List<LocalPendingLeaveSubEdit>
    ) {
        val others = loadAllPendingLeaveSubEdits(uid).filterNot { it.first == orgId }
        saveAllPendingLeaveSubEdits(uid, others + remainingForOrg.map { orgId to it })
    }

    fun clearPendingLeaveSubEditsForOrg(uid: String, orgId: String) {
        val others = loadAllPendingLeaveSubEdits(uid).filterNot { it.first == orgId }
        saveAllPendingLeaveSubEdits(uid, others)
    }

    fun getOrCreateDeviceNodeCode(uid: String): String {
        val key = "device_node_code_${uid.ifBlank { "default" }}"
        val existing = prefs.getString(key, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        var installationUuid = prefs.getString("device_installation_uuid", null)
        if (installationUuid.isNullOrBlank()) {
            installationUuid = java.util.UUID.randomUUID().toString()
            prefs.edit().putString("device_installation_uuid", installationUuid).apply()
        }
        val code = com.example.domain.FeeCollectionEngine.deriveDeviceNodeCode(installationUuid, uid)
        prefs.edit().putString(key, code).apply()
        return code
    }

    fun getLastReceiptSequence(orgId: String, schoolId: String, session: String, deviceNodeCode: String): Int =
        prefs.getInt(keyReceiptSeq(orgId, schoolId, session, deviceNodeCode), 0).coerceAtLeast(0)

    fun setLastReceiptSequence(orgId: String, schoolId: String, session: String, deviceNodeCode: String, seq: Int) {
        prefs.edit().putInt(keyReceiptSeq(orgId, schoolId, session, deviceNodeCode), seq.coerceAtLeast(0)).apply()
    }

    fun reserveNextReceiptSequence(
        orgId: String,
        schoolId: String,
        session: String,
        deviceNodeCode: String,
        existingReceiptsMaxSeq: Int
    ): Int {
        val key = keyReceiptSeq(orgId, schoolId, session, deviceNodeCode)
        val persisted = prefs.getInt(key, 0).coerceAtLeast(0)
        return com.example.domain.ReceiptSequenceAllocator.reserveNextSequence(
            scopeKey = key,
            persistedLastSeq = persisted,
            existingReceiptsMaxSeq = existingReceiptsMaxSeq,
            persist = { nextSeq -> prefs.edit().putInt(key, nextSeq).apply() }
        )
    }

    fun getHindiLabelsEnabled(defaultValue: Boolean? = null): Boolean {
        if (prefs.contains(KEY_HINDI_LABELS_ENABLED)) {
            return prefs.getBoolean(
                KEY_HINDI_LABELS_ENABLED,
                defaultValue ?: defaultHindiFromLocale()
            )
        }
        val initial = defaultValue ?: defaultHindiFromLocale()
        prefs.edit().putBoolean(KEY_HINDI_LABELS_ENABLED, initial).apply()
        return initial
    }

    fun setHindiLabelsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HINDI_LABELS_ENABLED, enabled).apply()
    }

    fun defaultHindiFromLocale(locale: java.util.Locale = java.util.Locale.getDefault()): Boolean =
        locale.language.equals("hi", ignoreCase = true)

    fun isFirstTimeGuideSkipped(uid: String, orgId: String): Boolean =
        prefs.getBoolean(keyFirstTimeGuideSkipped(uid, orgId), false)

    fun setFirstTimeGuideSkipped(uid: String, orgId: String, skipped: Boolean) {
        prefs.edit().putBoolean(keyFirstTimeGuideSkipped(uid, orgId), skipped).apply()
    }

    // =========================================================================
    // PHASE 16A: ADS, SERVER TIME OFFSET & OFFLINE AD-FREE CACHE
    // =========================================================================
    fun getOrInitFirstInstallMs(fallbackNowMs: Long = System.currentTimeMillis()): Long {
        val existing = prefs.getLong(KEY_FIRST_INSTALL_MS, 0L)
        if (existing > 0L) return existing
        val safeNow = fallbackNowMs.coerceAtLeast(1L)
        prefs.edit().putLong(KEY_FIRST_INSTALL_MS, safeNow).apply()
        return safeNow
    }

    fun getLastKnownServerOffsetMs(): Long = prefs.getLong(KEY_SERVER_TIME_OFFSET_MS, 0L)

    fun setLastKnownServerOffsetMs(
        offsetMs: Long,
        wallNowMs: Long = System.currentTimeMillis(),
        elapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ) {
        val syncedServerNow = AdsPolicyEngine.serverNowMs(wallNowMs, offsetMs)
        val prevHighWater = prefs.getLong(KEY_LAST_KNOWN_SERVER_NOW_MS, 0L)
        val nextHighWater = maxOf(prevHighWater, syncedServerNow)
        prefs.edit()
            .putLong(KEY_SERVER_TIME_OFFSET_MS, offsetMs)
            .putLong(KEY_LAST_KNOWN_SERVER_NOW_MS, nextHighWater)
            .putLong(KEY_ELAPSED_ANCHOR_SERVER_NOW_MS, syncedServerNow)
            .putLong(KEY_ELAPSED_ANCHOR_REALTIME_MS, elapsedRealtimeMs.coerceAtLeast(0L))
            .apply()
    }

    /**
     * Resolves current server time using wall clock + server offset + monotonic elapsedRealtime
     * anchor + persisted high-water mark, advancing the high-water mark whenever time progresses.
     */
    fun resolveTrustedServerNowMs(
        wallNowMs: Long = System.currentTimeMillis(),
        serverOffsetMs: Long = getLastKnownServerOffsetMs(),
        elapsedRealtimeMs: Long = SystemClock.elapsedRealtime()
    ): Long {
        val lastKnown = prefs.getLong(KEY_LAST_KNOWN_SERVER_NOW_MS, 0L)
        val anchorServer = prefs.getLong(KEY_ELAPSED_ANCHOR_SERVER_NOW_MS, 0L)
        val anchorElapsed = prefs.getLong(KEY_ELAPSED_ANCHOR_REALTIME_MS, 0L)
        val trusted = AdsPolicyEngine.trustedServerNowMs(
            wallNowMs = wallNowMs,
            serverOffsetMs = serverOffsetMs,
            lastKnownServerNowMs = lastKnown,
            elapsedAnchorServerNowMs = anchorServer,
            elapsedAnchorMs = anchorElapsed,
            currentElapsedMs = elapsedRealtimeMs
        )
        if (trusted > lastKnown) {
            val editor = prefs.edit().putLong(KEY_LAST_KNOWN_SERVER_NOW_MS, trusted)
            if (anchorServer <= 0L || elapsedRealtimeMs < anchorElapsed) {
                // Establish fresh monotonic anchor after reboot or first launch
                editor.putLong(KEY_ELAPSED_ANCHOR_SERVER_NOW_MS, trusted)
                editor.putLong(KEY_ELAPSED_ANCHOR_REALTIME_MS, elapsedRealtimeMs.coerceAtLeast(0L))
            }
            editor.apply()
        }
        return trusted
    }

    fun loadCachedRewardedAdFreeState(uid: String, orgId: String): com.example.domain.RewardedAdFreeState {
        val raw = prefs.getString(keyRewardedAdFree(uid, orgId), null) ?: return com.example.domain.RewardedAdFreeState.EMPTY
        return parseRewardedAdFreeJson(raw)
    }

    fun saveCachedRewardedAdFreeState(uid: String, orgId: String, state: com.example.domain.RewardedAdFreeState) {
        val json = serializeRewardedAdFreeJson(state)
        prefs.edit()
            .putString(keyRewardedAdFree(uid, orgId), json)
            .putString(keyLatestRewardedAdFreeForUser(uid), json)
            .apply()
    }

    fun loadLatestRewardedAdFreeStateForUser(uid: String): com.example.domain.RewardedAdFreeState {
        val raw = prefs.getString(keyLatestRewardedAdFreeForUser(uid), null)
            ?: return com.example.domain.RewardedAdFreeState.EMPTY
        return parseRewardedAdFreeJson(raw)
    }

    fun getCachedOrgSubscription(orgId: String): com.example.domain.OrgSubscription {
        val statusWire = prefs.getString(keyOrgSubStatus(orgId), null)
        val plan = prefs.getString(keyOrgSubPlan(orgId), null).orEmpty()
        val exp = prefs.getLong(keyOrgSubExpiresAt(orgId), -1L).takeIf { it > 0L }
        val autoRenew = prefs.getBoolean("org_sub_autorenew_$orgId", false)
        val updatedAt = prefs.getLong("org_sub_updated_$orgId", -1L).takeIf { it > 0L }
        val tokenHash = prefs.getString("org_sub_token_hash_$orgId", null).orEmpty()
        return com.example.domain.OrgSubscription(
            status = com.example.domain.OrgSubscriptionStatus.fromWire(statusWire),
            plan = plan,
            expiresAtMs = exp,
            autoRenewing = autoRenew,
            updatedAtMs = updatedAt,
            purchaseTokenHash = tokenHash
        )
    }

    fun setCachedOrgSubscription(orgId: String, sub: com.example.domain.OrgSubscription) {
        if (orgId.isBlank()) return
        prefs.edit()
            .putString(keyOrgSubStatus(orgId), sub.status.wireValue)
            .putString(keyOrgSubPlan(orgId), sub.plan)
            .putLong(keyOrgSubExpiresAt(orgId), sub.expiresAtMs ?: -1L)
            .putBoolean("org_sub_autorenew_$orgId", sub.autoRenewing)
            .putLong("org_sub_updated_$orgId", sub.updatedAtMs ?: -1L)
            .putString("org_sub_token_hash_$orgId", sub.purchaseTokenHash)
            .apply()
    }

    fun hasCachedOrgSubscription(orgId: String): Boolean {
        if (orgId.isBlank()) return false
        return prefs.contains(keyOrgSubStatus(orgId)) || prefs.contains(keyOrgPlanDoc(orgId))
    }

    fun hasAnyCachedAdFreeSubscription(orgIds: List<String>, serverNowMs: Long = 0L): Boolean =
        orgIds.any { id -> id.isNotBlank() && getCachedOrgSubscription(id).isEntitledAt(serverNowMs) }

    fun getCachedOrgPlanDocument(orgId: String): OrgPlanDocument? {
        if (orgId.isBlank()) return null
        val raw = prefs.getString(keyOrgPlanDoc(orgId), null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val overridesObj = obj.optJSONObject("limitOverrides")
            val overridesMap = buildMap<String, Int> {
                if (overridesObj != null) {
                    val keys = overridesObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = overridesObj.optInt(k, 0)
                        if (v > 0) put(k, v)
                    }
                }
            }
            val exp = obj.optLong("expiresAtMs", -1L).takeIf { it > 0L }
            OrgPlanDocument(
                planId = obj.optString("planId", SchoolPlanTier.AARAMBH.id),
                state = SchoolPlanState.fromWire(obj.optString("state")) ?: SchoolPlanState.FREE,
                activeChildCount = obj.optInt("activeChildCount", 0).coerceAtLeast(0),
                countedAtMs = obj.optLong("countedAtMs", 0L).coerceAtLeast(0L),
                trialEndsAtMs = obj.optLong("trialEndsAtMs", 0L).coerceAtLeast(0L),
                expiresAtMs = exp,
                limitOverrides = overridesMap,
                updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L),
                productId = obj.optString("productId", ""),
                basePlanId = obj.optString("basePlanId", ""),
                autoRenewing = obj.optBoolean("autoRenewing", false),
                purchaseTokenHash = obj.optString("purchaseTokenHash", ""),
                verifiedAtMs = obj.optLong("verifiedAtMs", 0L).coerceAtLeast(0L),
                latestOrderId = obj.optString("latestOrderId", ""),
                overLimit = obj.optBoolean("overLimit", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun setCachedOrgPlanDocument(orgId: String, doc: OrgPlanDocument) {
        if (orgId.isBlank()) return
        val overridesJson = JSONObject().apply {
            doc.limitOverrides.forEach { (k, v) -> put(k, v) }
        }
        val json = JSONObject().apply {
            put("planId", doc.planId)
            put("state", doc.state.wireValue)
            put("activeChildCount", doc.activeChildCount.coerceAtLeast(0))
            put("countedAtMs", doc.countedAtMs.coerceAtLeast(0L))
            put("trialEndsAtMs", doc.trialEndsAtMs.coerceAtLeast(0L))
            put("expiresAtMs", doc.expiresAtMs ?: -1L)
            put("limitOverrides", overridesJson)
            put("updatedAtMs", doc.updatedAtMs.coerceAtLeast(0L))
            put("productId", doc.productId)
            put("basePlanId", doc.basePlanId)
            put("autoRenewing", doc.autoRenewing)
            put("purchaseTokenHash", doc.purchaseTokenHash)
            put("verifiedAtMs", doc.verifiedAtMs.coerceAtLeast(0L))
            put("latestOrderId", doc.latestOrderId)
            put("overLimit", doc.overLimit)
        }.toString()
        prefs.edit().putString(keyOrgPlanDoc(orgId), json).apply()
    }

    fun savePendingPurchaseVerification(item: com.example.domain.PendingPurchaseVerification) {
        val list = loadPendingPurchaseVerifications()
            .filterNot { it.purchaseToken == item.purchaseToken && it.orgId == item.orgId } + item
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("orgId", p.orgId)
                    put("purchaseToken", p.purchaseToken)
                    put("productId", p.productId)
                    put("basePlanId", p.basePlanId)
                    put("queuedAtMs", p.queuedAtMs)
                }
            )
        }
        prefs.edit().putString("pending_play_purchase_verifications", arr.toString()).apply()
    }

    fun loadPendingPurchaseVerifications(orgIdFilter: String? = null): List<com.example.domain.PendingPurchaseVerification> {
        val raw = prefs.getString("pending_play_purchase_verifications", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val orgId = obj.optString("orgId")
                    val token = obj.optString("purchaseToken")
                    if (orgId.isBlank() || token.isBlank()) continue
                    if (orgIdFilter != null && orgId != orgIdFilter) continue
                    add(
                        com.example.domain.PendingPurchaseVerification(
                            orgId = orgId,
                            purchaseToken = token,
                            productId = obj.optString("productId", com.example.domain.BillingConstants.LEGACY_PRODUCT_AD_FREE),
                            basePlanId = obj.optString("basePlanId", ""),
                            queuedAtMs = obj.optLong("queuedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun removePendingPurchaseVerification(orgId: String, purchaseToken: String) {
        val remaining = loadPendingPurchaseVerifications()
            .filterNot { it.orgId == orgId && it.purchaseToken == purchaseToken }
        val arr = JSONArray()
        remaining.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("orgId", p.orgId)
                    put("purchaseToken", p.purchaseToken)
                    put("productId", p.productId)
                    put("basePlanId", p.basePlanId)
                    put("queuedAtMs", p.queuedAtMs)
                }
            )
        }
        prefs.edit().putString("pending_play_purchase_verifications", arr.toString()).apply()
    }

    fun getDismissedLapsedNoticeMarker(orgId: String): Long =
        prefs.getLong("dismissed_lapsed_sub_notice_$orgId", 0L)

    fun setDismissedLapsedNoticeMarker(orgId: String, markerMs: Long) {
        if (orgId.isBlank()) return
        prefs.edit().putLong("dismissed_lapsed_sub_notice_$orgId", markerMs).apply()
    }

    fun loadInterstitialFrequencyState(): com.example.domain.InterstitialFrequencyState {
        return com.example.domain.InterstitialFrequencyState(
            lastShownServerMs = prefs.getLong(KEY_INTERSTITIAL_LAST_SHOWN_MS, 0L),
            dailyDateKey = prefs.getString(KEY_INTERSTITIAL_DAILY_DATE, null).orEmpty(),
            dailyShownCount = prefs.getInt(KEY_INTERSTITIAL_DAILY_COUNT, 0).coerceAtLeast(0)
        )
    }

    fun saveInterstitialFrequencyState(state: com.example.domain.InterstitialFrequencyState) {
        val prevLast = prefs.getLong(KEY_INTERSTITIAL_LAST_SHOWN_MS, 0L)
        val prevDate = prefs.getString(KEY_INTERSTITIAL_DAILY_DATE, null).orEmpty()
        val prevCount = prefs.getInt(KEY_INTERSTITIAL_DAILY_COUNT, 0).coerceAtLeast(0)
        val safeDate = if (prevDate.isNotBlank() && state.dailyDateKey < prevDate) prevDate else state.dailyDateKey
        val safeCount = if (safeDate == prevDate) maxOf(prevCount, state.dailyShownCount.coerceAtLeast(0)) else state.dailyShownCount.coerceAtLeast(0)
        prefs.edit()
            .putLong(KEY_INTERSTITIAL_LAST_SHOWN_MS, maxOf(prevLast, state.lastShownServerMs.coerceAtLeast(0L)))
            .putString(KEY_INTERSTITIAL_DAILY_DATE, safeDate)
            .putInt(KEY_INTERSTITIAL_DAILY_COUNT, safeCount)
            .apply()
    }

    fun loadInterstitialCapState(): com.example.domain.InterstitialCapState =
        com.example.domain.InterstitialCapState(
            lastShownMs = prefs.getLong(KEY_INTERSTITIAL_LOCAL_LAST_SHOWN_MS, 0L),
            dailyLocalDate = prefs.getString(KEY_INTERSTITIAL_LOCAL_DATE, null).orEmpty(),
            dailyShownCount = prefs.getInt(KEY_INTERSTITIAL_LOCAL_COUNT, 0).coerceAtLeast(0),
            firstSessionOfDayStartMs = prefs.getLong(KEY_INTERSTITIAL_FIRST_SESSION_START_MS, 0L),
            firstSessionLocalDate = prefs.getString(KEY_INTERSTITIAL_FIRST_SESSION_DATE, null).orEmpty()
        )

    fun saveInterstitialCapState(state: com.example.domain.InterstitialCapState) {
        val prevLast = prefs.getLong(KEY_INTERSTITIAL_LOCAL_LAST_SHOWN_MS, 0L)
        val prevDate = prefs.getString(KEY_INTERSTITIAL_LOCAL_DATE, null).orEmpty()
        val prevCount = prefs.getInt(KEY_INTERSTITIAL_LOCAL_COUNT, 0).coerceAtLeast(0)
        val safeDate = if (prevDate.isNotBlank() && state.dailyLocalDate < prevDate) prevDate else state.dailyLocalDate
        val safeCount = if (safeDate == prevDate) maxOf(prevCount, state.dailyShownCount.coerceAtLeast(0)) else state.dailyShownCount.coerceAtLeast(0)
        prefs.edit()
            .putLong(KEY_INTERSTITIAL_LOCAL_LAST_SHOWN_MS, maxOf(prevLast, state.lastShownMs.coerceAtLeast(0L)))
            .putString(KEY_INTERSTITIAL_LOCAL_DATE, safeDate)
            .putInt(KEY_INTERSTITIAL_LOCAL_COUNT, safeCount)
            .putLong(KEY_INTERSTITIAL_FIRST_SESSION_START_MS, state.firstSessionOfDayStartMs.coerceAtLeast(0L))
            .putString(KEY_INTERSTITIAL_FIRST_SESSION_DATE, state.firstSessionLocalDate)
            .apply()
    }

    /**
     * Records a cold app launch and returns Pair(newLaunchCount, previousVersionCodeBeforeThisLaunch).
     * Used strictly for conservative returning-user App-Open ad gating (never first launch or post-update).
     */
    fun recordAppLaunchAndGetPreviousVersion(currentVersionCode: Int): Pair<Int, Int> {
        val prevCount = prefs.getInt(KEY_APP_LAUNCH_COUNT, 0).coerceAtLeast(0)
        val prevVersion = prefs.getInt(KEY_APP_LAST_SEEN_VERSION_CODE, 0).coerceAtLeast(0)
        val nextCount = prevCount + 1
        prefs.edit()
            .putInt(KEY_APP_LAUNCH_COUNT, nextCount)
            .putInt(KEY_APP_LAST_SEEN_VERSION_CODE, currentVersionCode.coerceAtLeast(1))
            .apply()
        return nextCount to prevVersion
    }

    fun getLastAppOpenShownMs(): Long = prefs.getLong(KEY_APP_OPEN_LAST_SHOWN_MS, 0L)

    fun setLastAppOpenShownMs(shownAtMs: Long) {
        val prev = prefs.getLong(KEY_APP_OPEN_LAST_SHOWN_MS, 0L)
        prefs.edit().putLong(KEY_APP_OPEN_LAST_SHOWN_MS, maxOf(prev, shownAtMs.coerceAtLeast(0L))).apply()
    }

    fun getLastActiveOrgIdAnyUser(): String? = prefs.getString(KEY_LAST_ACTIVE_ORG_ID_GLOBAL, null)

    fun setLastActiveOrgIdAnyUser(orgId: String) {
        if (orgId.isBlank()) return
        prefs.edit().putString(KEY_LAST_ACTIVE_ORG_ID_GLOBAL, orgId).apply()
    }

    fun getDebugSubscriptionSimulation(): com.example.domain.DebugSubscriptionSimulation =
        com.example.domain.DebugSubscriptionSimulation.fromWire(
            prefs.getString(KEY_DEBUG_SUB_SIMULATION, null)
        )

    fun setDebugSubscriptionSimulation(sim: com.example.domain.DebugSubscriptionSimulation) {
        prefs.edit().putString(KEY_DEBUG_SUB_SIMULATION, sim.wireValue).apply()
    }

    fun getDebugBypassInstallGrace(): Boolean =
        prefs.getBoolean(KEY_DEBUG_BYPASS_INSTALL_GRACE, false)

    fun setDebugBypassInstallGrace(bypass: Boolean) {
        prefs.edit().putBoolean(KEY_DEBUG_BYPASS_INSTALL_GRACE, bypass).apply()
    }

    private fun serializeRewardedAdFreeJson(state: com.example.domain.RewardedAdFreeState): String =
        JSONObject().apply {
            put("adFreeUntilMs", state.adFreeUntilMs)
            put("windowStartAtMs", state.window.windowStartAtMs)
            put("countInWindow", state.window.countInWindow)
            put("dailyDateKey", state.window.dailyDateKey)
            put("dailyCount", state.window.dailyCount)
            put("totalCount", state.window.totalCount)
            put("lastRewardedAtMs", state.window.lastRewardedAtMs)
        }.toString()

    private fun parseRewardedAdFreeJson(raw: String): com.example.domain.RewardedAdFreeState = try {
        val obj = JSONObject(raw)
        com.example.domain.RewardedAdFreeState(
            adFreeUntilMs = obj.optLong("adFreeUntilMs", 0L).coerceAtLeast(0L),
            window = com.example.domain.RewardedAdsWindow(
                windowStartAtMs = obj.optLong("windowStartAtMs", 0L).coerceAtLeast(0L),
                countInWindow = obj.optInt("countInWindow", 0).coerceAtLeast(0),
                dailyDateKey = obj.optString("dailyDateKey", ""),
                dailyCount = obj.optInt("dailyCount", 0).coerceAtLeast(0),
                totalCount = obj.optLong("totalCount", 0L).coerceAtLeast(0L),
                lastRewardedAtMs = obj.optLong("lastRewardedAtMs", 0L).coerceAtLeast(0L)
            )
        )
    } catch (_: Exception) {
        com.example.domain.RewardedAdFreeState.EMPTY
    }

    // =========================================================================
    // TASK Q1-b: OPTIONAL APP LOCK, CRASH REPORTING CONSENT & PROCESS-DEATH RESTORE
    // (Device-local only — never synced to Firestore)
    // =========================================================================
    fun isAppLockEnabled(): Boolean =
        prefs.getBoolean(KEY_APP_LOCK_ENABLED, false)

    fun setAppLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
    }

    fun getAppLockGracePeriodSeconds(defaultSeconds: Int = DEFAULT_APP_LOCK_GRACE_SECONDS): Int =
        prefs.getInt(KEY_APP_LOCK_GRACE_SECONDS, defaultSeconds).coerceIn(0, 300)

    fun setAppLockGracePeriodSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_APP_LOCK_GRACE_SECONDS, seconds.coerceIn(0, 300)).apply()
    }

    fun hasCrashReportingUserChoice(): Boolean =
        prefs.contains(KEY_CRASH_REPORTING_ENABLED)

    fun isCrashReportingEnabled(defaultForBuild: Boolean): Boolean =
        prefs.getBoolean(KEY_CRASH_REPORTING_ENABLED, defaultForBuild)

    fun setCrashReportingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CRASH_REPORTING_ENABLED, enabled).apply()
    }

    fun getLastSelectedSchoolDocId(uid: String, orgId: String): String? {
        if (uid.isBlank() || orgId.isBlank()) return null
        return prefs.getString(keyLastSchoolDocId(uid, orgId), null)?.takeIf { it.isNotBlank() }
    }

    fun setLastSelectedSchoolDocId(uid: String, orgId: String, schoolDocId: String?) {
        if (uid.isBlank() || orgId.isBlank()) return
        val editor = prefs.edit()
        if (schoolDocId.isNullOrBlank()) {
            editor.remove(keyLastSchoolDocId(uid, orgId))
        } else {
            editor.putString(keyLastSchoolDocId(uid, orgId), schoolDocId)
        }
        editor.apply()
    }

    fun getLastSelectedSession(uid: String, orgId: String): String? {
        if (uid.isBlank() || orgId.isBlank()) return null
        return prefs.getString(keyLastSession(uid, orgId), null)?.takeIf { it.isNotBlank() }
    }

    fun setLastSelectedSession(uid: String, orgId: String, session: String?) {
        if (uid.isBlank() || orgId.isBlank()) return
        val editor = prefs.edit()
        if (session.isNullOrBlank()) {
            editor.remove(keyLastSession(uid, orgId))
        } else {
            editor.putString(keyLastSession(uid, orgId), session)
        }
        editor.apply()
    }

    fun getLastSelectedTopRoute(uid: String, orgId: String): String? {
        if (uid.isBlank() || orgId.isBlank()) return null
        return prefs.getString(keyLastTopRoute(uid, orgId), null)?.takeIf { it.isNotBlank() }
    }

    fun setLastSelectedTopRoute(uid: String, orgId: String, route: String?) {
        if (uid.isBlank() || orgId.isBlank()) return
        val editor = prefs.edit()
        if (route.isNullOrBlank()) {
            editor.remove(keyLastTopRoute(uid, orgId))
        } else {
            editor.putString(keyLastTopRoute(uid, orgId), route)
        }
        editor.apply()
    }

    /**
     * Clears transient cached subscription/plan/lapsed-notice state for [orgId] when switching
     * away from or exiting an organisation. Never touches other organisations' keys or the
     * Play Billing pending verification queue.
     */
    fun clearOrgTransientCaches(orgId: String) {
        if (orgId.isBlank()) return
        val editor = prefs.edit()
        editor.remove(keyOrgSubStatus(orgId))
        editor.remove(keyOrgSubPlan(orgId))
        editor.remove(keyOrgSubExpiresAt(orgId))
        editor.remove(keyOrgPlanDoc(orgId))
        editor.remove("dismissed_lapsed_sub_notice_$orgId")
        if (prefs.getString(KEY_LAST_ACTIVE_ORG_ID_GLOBAL, null) == orgId) {
            editor.remove(KEY_LAST_ACTIVE_ORG_ID_GLOBAL)
        }
        editor.apply()
    }

    fun clearAll() {
        val preservedInstallMs = prefs.getLong(KEY_FIRST_INSTALL_MS, 0L)
        val preservedHighWaterMs = prefs.getLong(KEY_LAST_KNOWN_SERVER_NOW_MS, 0L)
        val hasCrashChoice = prefs.contains(KEY_CRASH_REPORTING_ENABLED)
        val preservedCrashChoice = if (hasCrashChoice) prefs.getBoolean(KEY_CRASH_REPORTING_ENABLED, false) else null
        prefs.edit().clear().apply()
        val editor = prefs.edit()
        if (preservedInstallMs > 0L) {
            editor.putLong(KEY_FIRST_INSTALL_MS, preservedInstallMs)
        }
        if (preservedHighWaterMs > 0L) {
            editor.putLong(KEY_LAST_KNOWN_SERVER_NOW_MS, preservedHighWaterMs)
        }
        if (preservedCrashChoice != null) {
            editor.putBoolean(KEY_CRASH_REPORTING_ENABLED, preservedCrashChoice)
        }
        editor.apply()
        _screenshotProtectionState.value = false
    }

    private fun loadAllPendingMarkEdits(uid: String): List<LocalPendingMarkEdit> {
        val raw = prefs.getString(keyPendingMarks(uid), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val markDocId = obj.optString("markDocId")
                    if (markDocId.isBlank()) continue
                    add(
                        LocalPendingMarkEdit(
                            orgId = obj.optString("orgId"),
                            schoolDocId = obj.optString("schoolDocId"),
                            markDocId = markDocId,
                            studentDocId = obj.optString("studentDocId"),
                            studentName = obj.optString("studentName"),
                            className = obj.optString("className"),
                            subjectName = obj.optString("subjectName"),
                            componentKey = obj.optString("componentKey"),
                            localValue = obj.optString("localValue"),
                            clientEditedAtMs = obj.optLong("clientEditedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAllPendingMarkEdits(uid: String, list: List<LocalPendingMarkEdit>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("orgId", e.orgId)
                    put("schoolDocId", e.schoolDocId)
                    put("markDocId", e.markDocId)
                    put("studentDocId", e.studentDocId)
                    put("studentName", e.studentName)
                    put("className", e.className)
                    put("subjectName", e.subjectName)
                    put("componentKey", e.componentKey)
                    put("localValue", e.localValue)
                    put("clientEditedAtMs", e.clientEditedAtMs)
                }
            )
        }
        prefs.edit().putString(keyPendingMarks(uid), arr.toString()).apply()
    }

    private fun loadAllPendingTimetableEdits(uid: String): List<LocalPendingTimetableEdit> {
        val raw = prefs.getString(keyPendingTimetable(uid), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val cellId = obj.optString("cellId")
                    if (cellId.isBlank()) continue
                    add(
                        LocalPendingTimetableEdit(
                            orgId = obj.optString("orgId"),
                            cellId = cellId,
                            schoolId = obj.optString("schoolId"),
                            session = obj.optString("session"),
                            className = obj.optString("className"),
                            section = obj.optString("section"),
                            dayWire = obj.optString("dayWire"),
                            slotId = obj.optString("slotId"),
                            localSubjectName = obj.optString("localSubjectName"),
                            localTeacherId = obj.optString("localTeacherId"),
                            localTeacherName = obj.optString("localTeacherName"),
                            localLocked = obj.optBoolean("localLocked", false),
                            wasCleared = obj.optBoolean("wasCleared", false),
                            clientEditedAtMs = obj.optLong("clientEditedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAllPendingTimetableEdits(uid: String, list: List<LocalPendingTimetableEdit>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("orgId", e.orgId)
                    put("cellId", e.cellId)
                    put("schoolId", e.schoolId)
                    put("session", e.session)
                    put("className", e.className)
                    put("section", e.section)
                    put("dayWire", e.dayWire)
                    put("slotId", e.slotId)
                    put("localSubjectName", e.localSubjectName)
                    put("localTeacherId", e.localTeacherId)
                    put("localTeacherName", e.localTeacherName)
                    put("localLocked", e.localLocked)
                    put("wasCleared", e.wasCleared)
                    put("clientEditedAtMs", e.clientEditedAtMs)
                }
            )
        }
        prefs.edit().putString(keyPendingTimetable(uid), arr.toString()).apply()
    }

    private fun loadAllPendingLeaveSubEdits(uid: String): List<Pair<String, LocalPendingLeaveSubEdit>> {
        val raw = prefs.getString(keyPendingLeaveSubs(uid), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val docId = obj.optString("docId")
                    val orgId = obj.optString("orgId")
                    if (docId.isBlank() || orgId.isBlank()) continue
                    add(
                        orgId to LocalPendingLeaveSubEdit(
                            kind = obj.optString("kind", "LEAVE"),
                            docId = docId,
                            targetSummary = obj.optString("targetSummary"),
                            localValueSummary = obj.optString("localValueSummary"),
                            wasDeleted = obj.optBoolean("wasDeleted", false),
                            clientEditedAtMs = obj.optLong("clientEditedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAllPendingLeaveSubEdits(uid: String, list: List<Pair<String, LocalPendingLeaveSubEdit>>) {
        val arr = JSONArray()
        list.forEach { (orgId, e) ->
            arr.put(
                JSONObject().apply {
                    put("orgId", orgId)
                    put("kind", e.kind)
                    put("docId", e.docId)
                    put("targetSummary", e.targetSummary)
                    put("localValueSummary", e.localValueSummary)
                    put("wasDeleted", e.wasDeleted)
                    put("clientEditedAtMs", e.clientEditedAtMs)
                }
            )
        }
        prefs.edit().putString(keyPendingLeaveSubs(uid), arr.toString()).apply()
    }

    // =========================================================================
    // TASK Q1-c: PER-SCHOOL ID CARD PRINT SETTINGS (0 Firestore reads/writes)
    // =========================================================================
    fun getIdCardPrintSettings(schoolKey: String): IdCardPrintSettings {
        val safeKey = schoolKey.trim().ifBlank { "default" }
        val raw = prefs.getString(keyIdCardPrintSettings(safeKey), null)
            ?: return IdCardPrintSettings().enforceQ1cInvariants()
        return try {
            val obj = JSONObject(raw)
            IdCardPrintSettings(
                template = IdCardTemplate.fromWire(obj.optString("template", IdCardTemplate.CLASSIC.wireValue)),
                orientation = IdCardOrientation.fromWire(obj.optString("orientation", IdCardOrientation.PORTRAIT.wireValue)),
                paperMode = IdCardPaperMode.fromWire(obj.optString("paperMode", IdCardPaperMode.A4_GRID_WITH_CROP_MARKS.wireValue)),
                sideMode = IdCardSideMode.fromWire(obj.optString("sideMode", IdCardSideMode.FRONT_AND_BACK_DUPLEX.wireValue)),
                duplexFlipEdge = IdCardDuplexFlipEdge.fromWire(obj.optString("duplexFlipEdge", IdCardDuplexFlipEdge.LONG_EDGE.wireValue)),
                photoShape = IdCardPhotoShape.fromWire(obj.optString("photoShape", IdCardPhotoShape.ROUNDED.wireValue)),
                accentColorHex = IdCardAccentPreset.normalizeHex(obj.optString("accentColorHex", "#1E3A5F")),
                showFatherGuardianName = obj.optBoolean("showFatherGuardianName", true),
                showDob = obj.optBoolean("showDob", true),
                showStudentMobile = obj.optBoolean("showStudentMobile", false),
                showStaffMobile = obj.optBoolean("showStaffMobile", false),
                showBloodGroupIfPresent = obj.optBoolean("showBloodGroupIfPresent", true),
                showBackStudentAddress = obj.optBoolean("showBackStudentAddress", true),
                showBackEmergencyPhones = obj.optBoolean("showBackEmergencyPhones", true),
                showBackReturnLine = obj.optBoolean("showBackReturnLine", true),
                showPrincipalSignature = obj.optBoolean("showPrincipalSignature", true),
                showCropMarksOnA4 = obj.optBoolean("showCropMarksOnA4", true),
                validityTextOverride = obj.optString("validityTextOverride", ""),
                backInstructionsText = obj.optString("backInstructionsText", ""),
                schoolTagline = obj.optString("schoolTagline", ""),
                showBackSchoolEmail = obj.optBoolean("showBackSchoolEmail", false),
                showQrZone = false
            ).enforceQ1cInvariants()
        } catch (_: Exception) {
            IdCardPrintSettings().enforceQ1cInvariants()
        }
    }

    fun setIdCardPrintSettings(schoolKey: String, settings: IdCardPrintSettings) {
        val safeKey = schoolKey.trim().ifBlank { "default" }
        val clean = settings.enforceQ1cInvariants()
        val obj = JSONObject().apply {
            put("template", clean.template.wireValue)
            put("orientation", clean.orientation.wireValue)
            put("paperMode", clean.paperMode.wireValue)
            put("sideMode", clean.sideMode.wireValue)
            put("duplexFlipEdge", clean.duplexFlipEdge.wireValue)
            put("photoShape", clean.photoShape.wireValue)
            put("accentColorHex", clean.accentColorHex)
            put("showFatherGuardianName", clean.showFatherGuardianName)
            put("showDob", clean.showDob)
            put("showStudentMobile", clean.showStudentMobile)
            put("showStaffMobile", clean.showStaffMobile)
            put("showBloodGroupIfPresent", clean.showBloodGroupIfPresent)
            put("showBackStudentAddress", clean.showBackStudentAddress)
            put("showBackEmergencyPhones", clean.showBackEmergencyPhones)
            put("showBackReturnLine", clean.showBackReturnLine)
            put("showPrincipalSignature", clean.showPrincipalSignature)
            put("showCropMarksOnA4", clean.showCropMarksOnA4)
            put("validityTextOverride", clean.validityTextOverride)
            put("backInstructionsText", clean.backInstructionsText)
            put("schoolTagline", clean.schoolTagline)
            put("showBackSchoolEmail", clean.showBackSchoolEmail)
            put("showQrZone", false)
        }
        prefs.edit().putString(keyIdCardPrintSettings(safeKey), obj.toString()).apply()
    }

    fun isScreenshotProtectionEnabled(): Boolean {
        val enabled = prefs.getBoolean(KEY_SCREENSHOT_PROTECTION_ENABLED, false)
        _screenshotProtectionState.value = enabled
        return enabled
    }

    fun setScreenshotProtectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SCREENSHOT_PROTECTION_ENABLED, enabled).apply()
        _screenshotProtectionState.value = enabled
    }

    fun loadUpiPaymentConfig(orgId: String, schoolDocId: String): UpiPaymentConfig {
        val raw = prefs.getString(keyUpiConfig(orgId, schoolDocId), null) ?: return UpiPaymentConfig()
        return try {
            val obj = JSONObject(raw)
            UpiPaymentConfig(
                enabled = obj.optBoolean("enabled", false),
                vpa = obj.optString("vpa", ""),
                payeeName = obj.optString("payeeName", ""),
                bankAccountHint = obj.optString("bankAccountHint", ""),
                ifscCode = obj.optString("ifscCode", ""),
                includeAmountInQr = obj.optBoolean("includeAmountInQr", true),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            UpiPaymentConfig()
        }
    }

    fun saveUpiPaymentConfig(orgId: String, schoolDocId: String, config: UpiPaymentConfig) {
        val obj = JSONObject().apply {
            put("enabled", config.enabled)
            put("vpa", config.normalizedVpa)
            put("payeeName", config.payeeName.trim())
            put("bankAccountHint", config.bankAccountHint.trim())
            put("ifscCode", config.ifscCode.trim().uppercase())
            put("includeAmountInQr", config.includeAmountInQr)
            put("updatedAtMs", System.currentTimeMillis())
        }
        prefs.edit().putString(keyUpiConfig(orgId, schoolDocId), obj.toString()).apply()
    }

    private fun keyUpiConfig(orgId: String, schoolDocId: String) =
        "upi_pay_cfg_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    fun loadFeeSlipDesignSettings(orgId: String, schoolDocId: String): FeeSlipDesignSettings {
        val raw = prefs.getString(keyFeeSlipDesign(orgId, schoolDocId), null) ?: return FeeSlipDesignSettings()
        return try {
            val obj = JSONObject(raw)
            FeeSlipDesignSettings(
                template = FeeCardTemplate.fromWire(obj.optString("template")),
                accentPreset = FeeSlipAccentPreset.fromWire(obj.optString("accentPreset")),
                showLateFineBreakdown = obj.optBoolean("showLateFineBreakdown", true),
                showPendingMonthsBadge = obj.optBoolean("showPendingMonthsBadge", true),
                showUpiQrOnSlip = obj.optBoolean("showUpiQrOnSlip", true),
                showOnlineGatewayBadge = obj.optBoolean("showOnlineGatewayBadge", true),
                showVerifyCode = obj.optBoolean("showVerifyCode", true),
                customHeaderTitle = obj.optString("customHeaderTitle", ""),
                customFooterNote = obj.optString("customFooterNote", "")
            )
        } catch (_: Exception) {
            FeeSlipDesignSettings()
        }
    }

    fun saveFeeSlipDesignSettings(orgId: String, schoolDocId: String, settings: FeeSlipDesignSettings) {
        val obj = JSONObject().apply {
            put("template", settings.template.wireValue)
            put("accentPreset", settings.accentPreset.wireValue)
            put("showLateFineBreakdown", settings.showLateFineBreakdown)
            put("showPendingMonthsBadge", settings.showPendingMonthsBadge)
            put("showUpiQrOnSlip", settings.showUpiQrOnSlip)
            put("showOnlineGatewayBadge", settings.showOnlineGatewayBadge)
            put("showVerifyCode", settings.showVerifyCode)
            put("customHeaderTitle", settings.customHeaderTitle.trim().take(60))
            put("customFooterNote", settings.customFooterNote.trim().take(120))
        }
        prefs.edit().putString(keyFeeSlipDesign(orgId, schoolDocId), obj.toString()).apply()
    }

    fun loadOwnerSuiteControlPolicy(orgId: String): OwnerSuiteControlPolicy {
        val raw = prefs.getString(keyOwnerControlPolicy(orgId), null) ?: return OwnerSuiteControlPolicy()
        return try {
            val obj = JSONObject(raw)
            OwnerSuiteControlPolicy(
                allowTeachersCommunityPost = obj.optBoolean("allowTeachersCommunityPost", true),
                allowCrossSchoolNetwork = obj.optBoolean("allowCrossSchoolNetwork", true),
                allowParentCommunityAccess = obj.optBoolean("allowParentCommunityAccess", true),
                allowParentVideoPtm = obj.optBoolean("allowParentVideoPtm", true),
                allowParentOnlineFeeGateway = obj.optBoolean("allowParentOnlineFeeGateway", true),
                allowParentOfflineChess = obj.optBoolean("allowParentOfflineChess", true),
                allowParentChildWiki = obj.optBoolean("allowParentChildWiki", true),
                allowTransportCommunityChat = obj.optBoolean("allowTransportCommunityChat", true),
                allowTransportOfflineGame = obj.optBoolean("allowTransportOfflineGame", false),
                studyToolsEnabled = obj.optBoolean("studyToolsEnabled", true),
                uiPattern = SuiteUiPattern.fromWire(obj.optString("uiPattern")),
                announcementBanner = obj.optString("announcementBanner", "")
            )
        } catch (_: Exception) {
            OwnerSuiteControlPolicy()
        }
    }

    fun saveOwnerSuiteControlPolicy(orgId: String, policy: OwnerSuiteControlPolicy) {
        val obj = JSONObject().apply {
            put("allowTeachersCommunityPost", policy.allowTeachersCommunityPost)
            put("allowCrossSchoolNetwork", policy.allowCrossSchoolNetwork)
            put("allowParentCommunityAccess", policy.allowParentCommunityAccess)
            put("allowParentVideoPtm", policy.allowParentVideoPtm)
            put("allowParentOnlineFeeGateway", policy.allowParentOnlineFeeGateway)
            put("allowParentOfflineChess", policy.allowParentOfflineChess)
            put("allowParentChildWiki", policy.allowParentChildWiki)
            put("allowTransportCommunityChat", policy.allowTransportCommunityChat)
            put("allowTransportOfflineGame", policy.allowTransportOfflineGame)
            put("studyToolsEnabled", policy.studyToolsEnabled)
            put("uiPattern", policy.uiPattern.wireValue)
            put("announcementBanner", policy.announcementBanner.trim().take(280))
        }
        prefs.edit().putString(keyOwnerControlPolicy(orgId), obj.toString()).apply()
    }

    fun loadCommunityPosts(orgId: String): List<SuiteCommunityPost> {
        val raw = prefs.getString(keyCommunityPosts(orgId), null) ?: return defaultCommunityPosts()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val msg = obj.optString("message").trim()
                    if (msg.isBlank()) continue
                    add(
                        SuiteCommunityPost(
                            id = obj.optString("id"),
                            channel = SuiteCommunityChannel.fromWire(obj.optString("channel")),
                            groupTag = obj.optString("groupTag", "General"),
                            authorName = obj.optString("authorName", "Campus Member"),
                            authorRole = obj.optString("authorRole", "Staff"),
                            message = msg,
                            likesCount = obj.optInt("likesCount", 0),
                            isCrossSchool = obj.optBoolean("isCrossSchool", false),
                            createdAtLabel = obj.optString("createdAtLabel", "Today"),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }.ifEmpty { defaultCommunityPosts() }
        } catch (_: Exception) {
            defaultCommunityPosts()
        }
    }

    fun saveCommunityPosts(orgId: String, posts: List<SuiteCommunityPost>) {
        val arr = JSONArray()
        posts.take(40).forEach { post ->
            arr.put(
                JSONObject().apply {
                    put("id", post.id)
                    put("channel", post.channel.wireValue)
                    put("groupTag", post.groupTag)
                    put("authorName", post.authorName)
                    put("authorRole", post.authorRole)
                    put("message", post.message)
                    put("likesCount", post.likesCount)
                    put("isCrossSchool", post.isCrossSchool)
                    put("createdAtLabel", post.createdAtLabel)
                    put("createdAtMs", post.createdAtMs)
                }
            )
        }
        prefs.edit().putString(keyCommunityPosts(orgId), arr.toString()).apply()
    }

    fun loadOrgModuleToggles(orgId: String): Set<com.example.domain.SuiteFeatureModule> {
        val raw = prefs.getString(keyOrgModuleToggles(orgId), null)
        return com.example.domain.SuiteFeatureModule.parse(raw)
    }

    fun saveOrgModuleToggles(orgId: String, modules: Set<com.example.domain.SuiteFeatureModule>) {
        prefs.edit().putString(
            keyOrgModuleToggles(orgId),
            com.example.domain.SuiteFeatureModule.serialize(modules)
        ).apply()
    }

    fun loadOrgEnvironmentPref(orgId: String): com.example.domain.InstitutionEnvironment? =
        com.example.domain.InstitutionEnvironment.fromWire(
            prefs.getString(keyOrgEnvironmentPref(orgId), null)
        )

    fun saveOrgEnvironmentPref(orgId: String, env: com.example.domain.InstitutionEnvironment) {
        prefs.edit().putString(keyOrgEnvironmentPref(orgId), env.wireValue).apply()
    }

    fun loadStudyResources(orgId: String): List<SuiteStudyResource> {
        val raw = prefs.getString(keyStudyResources(orgId), null) ?: return defaultStudyResources()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val body = obj.optString("body").trim()
                    if (title.isBlank() || body.isBlank()) continue
                    val optsArr = obj.optJSONArray("quizOptions")
                    val opts = buildList {
                        if (optsArr != null) {
                            for (j in 0 until optsArr.length()) {
                                val v = optsArr.optString(j).trim()
                                if (v.isNotBlank()) add(v)
                            }
                        }
                    }
                    add(
                        SuiteStudyResource(
                            id = obj.optString("id"),
                            kind = SuiteStudyResourceKind.fromWire(obj.optString("kind")),
                            title = title,
                            subjectOrRoute = obj.optString("subjectOrRoute", "General"),
                            targetAudience = SuiteTargetAudience.fromWire(obj.optString("targetAudience")),
                            body = body,
                            quizOptions = opts,
                            correctOptionIdx = obj.optInt("correctOptionIdx", -1),
                            createdByName = obj.optString("createdByName", "Principal Desk"),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }.ifEmpty { defaultStudyResources() }
        } catch (_: Exception) {
            defaultStudyResources()
        }
    }

    fun saveStudyResources(orgId: String, resources: List<SuiteStudyResource>) {
        val arr = JSONArray()
        resources.take(30).forEach { res ->
            arr.put(
                JSONObject().apply {
                    put("id", res.id)
                    put("kind", res.kind.wireValue)
                    put("title", res.title)
                    put("subjectOrRoute", res.subjectOrRoute)
                    put("targetAudience", res.targetAudience.wireValue)
                    put("body", res.body)
                    put("quizOptions", JSONArray(res.quizOptions.take(6)))
                    put("correctOptionIdx", res.correctOptionIdx)
                    put("createdByName", res.createdByName)
                    put("createdAtMs", res.createdAtMs)
                }
            )
        }
        prefs.edit().putString(keyStudyResources(orgId), arr.toString()).apply()
    }

    fun loadVideoRooms(orgId: String): List<SuiteVideoRoomRecord> {
        val raw = prefs.getString(keyVideoRooms(orgId), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("joinUrl").trim()
                    if (url.isBlank()) continue
                    add(
                        SuiteVideoRoomRecord(
                            id = obj.optString("id"),
                            topic = obj.optString("topic", "Live PTM"),
                            roomCode = obj.optString("roomCode"),
                            joinUrl = url,
                            targetRole = obj.optString("targetRole", "ALL"),
                            createdByName = obj.optString("createdByName", "Principal Desk"),
                            active = obj.optBoolean("active", true),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveVideoRooms(orgId: String, rooms: List<SuiteVideoRoomRecord>) {
        val arr = JSONArray()
        rooms.take(15).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("topic", r.topic)
                    put("roomCode", r.roomCode)
                    put("joinUrl", r.joinUrl)
                    put("targetRole", r.targetRole)
                    put("createdByName", r.createdByName)
                    put("active", r.active)
                    put("createdAtMs", r.createdAtMs)
                }
            )
        }
        prefs.edit().putString(keyVideoRooms(orgId), arr.toString()).apply()
    }

    fun loadCustomConversations(orgId: String): List<com.example.domain.MessengerConversation> {
        val raw = prefs.getString(keyCustomConversations(orgId), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val title = obj.optString("title").trim()
                    val tag = obj.optString("groupTag").trim()
                    if (id.isBlank() || title.isBlank() || tag.isBlank()) continue
                    add(
                        com.example.domain.MessengerConversation(
                            id = id,
                            kind = com.example.domain.MessengerConversationKind.fromWire(obj.optString("kind")),
                            title = title,
                            description = obj.optString("description", ""),
                            channel = SuiteCommunityChannel.fromWire(obj.optString("channel")),
                            groupTag = tag,
                            adminOnlyPost = obj.optBoolean("adminOnlyPost", false),
                            isCustom = true,
                            createdByName = obj.optString("createdByName", ""),
                            createdAtMs = obj.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomConversations(orgId: String, items: List<com.example.domain.MessengerConversation>) {
        val arr = JSONArray()
        items.filter { it.isCustom }.take(40).forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("kind", c.kind.wireValue)
                    put("title", c.title)
                    put("description", c.description)
                    put("channel", c.channel.wireValue)
                    put("groupTag", c.groupTag)
                    put("adminOnlyPost", c.adminOnlyPost)
                    put("createdByName", c.createdByName)
                    put("createdAtMs", c.createdAtMs)
                }
            )
        }
        prefs.edit().putString(keyCustomConversations(orgId), arr.toString()).apply()
    }

    fun loadPinnedPostIds(orgId: String): Set<String> {
        val raw = prefs.getString(keyPinnedPostIds(orgId), null) ?: return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    fun savePinnedPostIds(orgId: String, ids: Set<String>) {
        prefs.edit().putString(keyPinnedPostIds(orgId), ids.take(50).joinToString(",")).apply()
    }

    fun loadPostReactions(orgId: String): Map<String, Map<String, Int>> {
        val raw = prefs.getString(keyPostReactions(orgId), null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, Map<String, Int>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val postId = keys.next()
                val inner = root.optJSONObject(postId) ?: continue
                val counts = LinkedHashMap<String, Int>()
                val emojis = inner.keys()
                while (emojis.hasNext()) {
                    val emoji = emojis.next()
                    val count = inner.optInt(emoji, 0)
                    if (emoji.isNotBlank() && count > 0) counts[emoji] = count
                }
                if (counts.isNotEmpty()) result[postId] = counts
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun savePostReactions(orgId: String, reactions: Map<String, Map<String, Int>>) {
        val root = JSONObject()
        reactions.entries.take(120).forEach { (postId, counts) ->
            val inner = JSONObject()
            counts.entries.filter { it.value > 0 }.take(6).forEach { (emoji, count) ->
                inner.put(emoji, count)
            }
            if (inner.length() > 0) root.put(postId, inner)
        }
        prefs.edit().putString(keyPostReactions(orgId), root.toString()).apply()
    }

    fun loadCampusStoriesJson(orgId: String): String? =
        prefs.getString("suite_campus_stories_${orgId.ifBlank { "default" }}", null)

    fun saveCampusStoriesJson(orgId: String, json: String) {
        prefs.edit().putString("suite_campus_stories_${orgId.ifBlank { "default" }}", json).apply()
    }

    fun loadSyncedPostIds(orgId: String): Set<String> {
        val raw = prefs.getString("suite_synced_post_ids_${orgId.ifBlank { "default" }}", null) ?: return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    fun saveSyncedPostIds(orgId: String, ids: Set<String>) {
        prefs.edit().putString("suite_synced_post_ids_${orgId.ifBlank { "default" }}", ids.take(300).joinToString(",")).apply()
    }

    fun loadPollVotes(orgId: String): Map<String, Int> {
        val raw = prefs.getString("suite_poll_votes_${orgId.ifBlank { "default" }}", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optInt(k, -1)
                    if (k.isNotBlank() && v >= 0) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun savePollVotes(orgId: String, votes: Map<String, Int>) {
        val obj = JSONObject()
        votes.entries.take(200).forEach { (postId, idx) ->
            if (postId.isNotBlank() && idx >= 0) obj.put(postId, idx)
        }
        prefs.edit().putString("suite_poll_votes_${orgId.ifBlank { "default" }}", obj.toString()).apply()
    }

    fun loadUserProfile(uid: String, orgId: String): com.example.domain.SuiteUserProfile {
        val raw = prefs.getString(keyUserProfile(uid, orgId), null)
            ?: return com.example.domain.SuiteUserProfile(uid = uid)
        return try {
            val obj = JSONObject(raw)
            com.example.domain.SuiteUserProfile(
                uid = uid,
                displayName = obj.optString("displayName", ""),
                phone = obj.optString("phone", ""),
                address = obj.optString("address", ""),
                bio = obj.optString("bio", ""),
                photoBase64 = obj.optString("photoBase64", ""),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            com.example.domain.SuiteUserProfile(uid = uid)
        }
    }

    fun saveUserProfile(uid: String, orgId: String, profile: com.example.domain.SuiteUserProfile) {
        val obj = JSONObject().apply {
            put("displayName", profile.displayName.trim().take(80))
            put("phone", profile.phone.trim().take(24))
            put("address", profile.address.trim().take(240))
            put("bio", profile.bio.trim().take(160))
            put("photoBase64", profile.photoBase64)
            put("updatedAtMs", if (profile.updatedAtMs > 0L) profile.updatedAtMs else System.currentTimeMillis())
        }
        prefs.edit().putString(keyUserProfile(uid, orgId), obj.toString()).apply()
    }

    fun loadAiChatHistory(uid: String, orgId: String): List<com.example.domain.AiChatMessage> {
        val raw = prefs.getString(keyAiChatHistory(uid, orgId), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isBlank()) continue
                    add(
                        com.example.domain.AiChatMessage(
                            id = obj.optString("id"),
                            isUser = obj.optBoolean("isUser", false),
                            text = text,
                            timestampMs = obj.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAiChatHistory(uid: String, orgId: String, messages: List<com.example.domain.AiChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(50).forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("isUser", msg.isUser)
                    put("text", msg.text.take(2000))
                    put("timestampMs", msg.timestampMs)
                }
            )
        }
        prefs.edit().putString(keyAiChatHistory(uid, orgId), arr.toString()).apply()
    }

    fun loadMessengerLastSeenMs(uid: String, orgId: String): Long =
        prefs.getLong(keyMessengerLastSeen(uid, orgId), 0L)

    fun saveMessengerLastSeenMs(uid: String, orgId: String, ms: Long) {
        prefs.edit().putLong(keyMessengerLastSeen(uid, orgId), ms).apply()
    }

    private fun defaultStudyResources(): List<SuiteStudyResource> = listOf(
        SuiteStudyResource(
            id = "seed_card_1",
            kind = SuiteStudyResourceKind.STUDY_CARD,
            title = "Active Recall Daily Tip",
            subjectOrRoute = "Science & Math",
            targetAudience = SuiteTargetAudience.PARENT,
            body = "Ask your child to explain 1 concept learned today in their own words for 3 minutes before written homework.",
            createdByName = "Academic Coordinator"
        ),
        SuiteStudyResource(
            id = "seed_route_1",
            kind = SuiteStudyResourceKind.ROUTE_CHECKLIST,
            title = "Pre-Trip 4-Point Safety Verification",
            subjectOrRoute = "All Bus Routes",
            targetAudience = SuiteTargetAudience.TRANSPORT,
            body = "1) Check Brakes & Tyres 2) Verify First-Aid Kit & Fire Extinguisher 3) Confirm GPS & Clean Windshield 4) Lock Emergency Exit Check.",
            createdByName = "Transport Coordinator"
        )
    )

    private fun defaultCommunityPosts(): List<SuiteCommunityPost> = listOf(
        SuiteCommunityPost(
            id = "seed_1",
            channel = SuiteCommunityChannel.CAMPUS_ANNOUNCEMENTS,
            groupTag = "All Campus",
            authorName = "Principal Desk",
            authorRole = "Owner",
            message = "Weekly test marks & homework updates are live for Parent & Coaching portals.",
            likesCount = 3
        ),
        SuiteCommunityPost(
            id = "seed_2",
            channel = SuiteCommunityChannel.CROSS_SCHOOL_NETWORK,
            groupTag = "Educators Forum",
            authorName = "Academic Coordinator",
            authorRole = "Admin",
            message = "Sharing NEP 2020 competency rubric templates across partner schools & coaching academies.",
            likesCount = 5,
            isCrossSchool = true
        )
    )

    fun loadStudentGroupings(orgId: String, schoolDocId: String): Map<String, StudentGroupingRecord> {
        val raw = prefs.getString(keyStudentGroupings(orgId, schoolDocId), null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("studentKey").trim()
                    if (key.isEmpty()) continue
                    val clubsArr = obj.optJSONArray("clubIds")
                    val clubs = buildList {
                        if (clubsArr != null) {
                            for (j in 0 until clubsArr.length()) {
                                val c = clubsArr.optString(j).trim()
                                if (c.isNotEmpty()) add(c)
                            }
                        }
                    }
                    put(
                        key,
                        StudentGroupingRecord(
                            studentKey = key,
                            houseId = obj.optString("houseId", "none"),
                            clubIds = clubs,
                            updatedAtMs = obj.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveStudentGrouping(orgId: String, schoolDocId: String, record: StudentGroupingRecord) {
        val cleanKey = record.studentKey.trim()
        if (cleanKey.isEmpty()) return
        val existing = loadStudentGroupings(orgId, schoolDocId).toMutableMap()
        existing[cleanKey] = record.copy(studentKey = cleanKey, updatedAtMs = System.currentTimeMillis())
        val arr = JSONArray()
        existing.values.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("studentKey", rec.studentKey)
                    put("houseId", rec.houseId)
                    put("clubIds", JSONArray(rec.clubIds))
                    put("updatedAtMs", rec.updatedAtMs)
                }
            )
        }
        prefs.edit().putString(keyStudentGroupings(orgId, schoolDocId), arr.toString()).apply()
    }

    private fun keyStudentGroupings(orgId: String, schoolDocId: String) =
        "student_groupings_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    fun loadAcademicGradingStructure(orgId: String, schoolDocId: String): AcademicGradingStructureConfig {
        val raw = prefs.getString(keyAcademicGradingStructure(orgId, schoolDocId), null)
            ?: return AcademicGradingStructureConfig()
        return try {
            val obj = JSONObject(raw)
            val classMapObj = obj.optJSONObject("passPercentByClassGroup")
            val classMap = buildMap<String, Int> {
                if (classMapObj != null) {
                    val keys = classMapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = classMapObj.optInt(k, -1)
                        if (k.isNotBlank() && v in 1..100) put(k, v)
                    }
                }
            }
            val boundsArr = obj.optJSONArray("gradeBoundaries")
            val bounds = buildList {
                if (boundsArr != null) {
                    for (i in 0 until boundsArr.length()) {
                        val item = boundsArr.optJSONObject(i) ?: continue
                        val g = item.optString("grade").trim()
                        if (g.isNotEmpty()) {
                            add(
                                GradeBoundaryRule(
                                    grade = g,
                                    label = item.optString("label", g),
                                    minPercent = item.optDouble("minPercent", 0.0)
                                )
                            )
                        }
                    }
                }
            }.ifEmpty { AcademicGradingStructureConfig.defaultGradeBoundaries() }
            val weightsArr = obj.optJSONArray("termWeights")
            val weights = buildList {
                if (weightsArr != null) {
                    for (i in 0 until weightsArr.length()) {
                        val item = weightsArr.optJSONObject(i) ?: continue
                        val k = item.optString("examKey").trim()
                        if (k.isNotEmpty()) {
                            add(
                                ExamTermWeightRule(
                                    examKey = k,
                                    displayNameEn = item.optString("displayNameEn", k),
                                    displayNameHi = item.optString("displayNameHi", k),
                                    maxMarks = item.optInt("maxMarks", 100).coerceAtLeast(1),
                                    weightPercent = item.optInt("weightPercent", 0).coerceIn(0, 100)
                                )
                            )
                        }
                    }
                }
            }.ifEmpty { AcademicGradingStructureConfig.defaultTermWeights() }
            val splitsArr = obj.optJSONArray("subjectSplits")
            val splits = buildList {
                if (splitsArr != null) {
                    for (i in 0 until splitsArr.length()) {
                        val item = splitsArr.optJSONObject(i) ?: continue
                        val sName = item.optString("subjectName").trim()
                        if (sName.isNotEmpty()) {
                            add(
                                SubjectComponentSplitRule(
                                    subjectName = sName,
                                    theoryMaxMarks = item.optInt("theoryMaxMarks", 70).coerceAtLeast(0),
                                    practicalMaxMarks = item.optInt("practicalMaxMarks", 30).coerceAtLeast(0),
                                    minTheoryPassPercent = item.optInt("minTheoryPassPercent", 33).coerceIn(1, 100),
                                    minPracticalPassPercent = item.optInt("minPracticalPassPercent", 33).coerceIn(1, 100)
                                )
                            )
                        }
                    }
                }
            }
            AcademicGradingStructureConfig(
                enabled = obj.optBoolean("enabled", false),
                defaultPassPercent = obj.optInt("defaultPassPercent", 33).coerceIn(1, 100),
                passPercentByClassGroup = classMap,
                gradeBoundaries = bounds,
                termWeights = weights,
                subjectSplits = splits,
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            AcademicGradingStructureConfig()
        }
    }

    fun saveAcademicGradingStructure(
        orgId: String,
        schoolDocId: String,
        config: AcademicGradingStructureConfig
    ) {
        val updated = config.copy(updatedAtMs = System.currentTimeMillis())
        val obj = JSONObject().apply {
            put("enabled", updated.enabled)
            put("defaultPassPercent", updated.defaultPassPercent.coerceIn(1, 100))
            put("updatedAtMs", updated.updatedAtMs)
            put(
                "passPercentByClassGroup",
                JSONObject().apply {
                    updated.passPercentByClassGroup.forEach { (k, v) ->
                        if (k.isNotBlank() && v in 1..100) put(k.trim(), v)
                    }
                }
            )
            put(
                "gradeBoundaries",
                JSONArray().apply {
                    updated.gradeBoundaries.forEach { b ->
                        put(
                            JSONObject().apply {
                                put("grade", b.grade)
                                put("label", b.label)
                                put("minPercent", b.minPercent)
                            }
                        )
                    }
                }
            )
            put(
                "termWeights",
                JSONArray().apply {
                    updated.termWeights.forEach { w ->
                        put(
                            JSONObject().apply {
                                put("examKey", w.examKey)
                                put("displayNameEn", w.displayNameEn)
                                put("displayNameHi", w.displayNameHi)
                                put("maxMarks", w.maxMarks)
                                put("weightPercent", w.weightPercent)
                            }
                        )
                    }
                }
            )
            put(
                "subjectSplits",
                JSONArray().apply {
                    updated.subjectSplits.forEach { s ->
                        put(
                            JSONObject().apply {
                                put("subjectName", s.subjectName)
                                put("theoryMaxMarks", s.theoryMaxMarks)
                                put("practicalMaxMarks", s.practicalMaxMarks)
                                put("minTheoryPassPercent", s.minTheoryPassPercent)
                                put("minPracticalPassPercent", s.minPracticalPassPercent)
                            }
                        )
                    }
                }
            )
        }
        prefs.edit().putString(keyAcademicGradingStructure(orgId, schoolDocId), obj.toString()).apply()
    }

    private fun keyAcademicGradingStructure(orgId: String, schoolDocId: String) =
        "d5b_grading_structure_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"

    fun loadExamPublishLocks(
        orgId: String,
        schoolDocId: String,
        session: String
    ): List<ExamPublishLockRecord> {
        val raw = prefs.getString(keyExamPublishLocks(orgId, schoolDocId, session), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val examKey = obj.optString("examKey").trim()
                    if (examKey.isEmpty()) continue
                    add(
                        ExamPublishLockRecord(
                            examKey = examKey,
                            className = obj.optString("className", ""),
                            section = obj.optString("section", ""),
                            isLocked = obj.optBoolean("isLocked", false),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L),
                            updatedByUid = obj.optString("updatedByUid", ""),
                            updatedByName = obj.optString("updatedByName", ""),
                            note = obj.optString("note", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveExamPublishLocks(
        orgId: String,
        schoolDocId: String,
        session: String,
        locks: List<ExamPublishLockRecord>
    ) {
        val arr = JSONArray()
        locks.forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("examKey", rec.examKey)
                    put("className", rec.className)
                    put("section", rec.section)
                    put("isLocked", rec.isLocked)
                    put("updatedAtMs", rec.updatedAtMs)
                    put("updatedByUid", rec.updatedByUid)
                    put("updatedByName", rec.updatedByName)
                    put("note", rec.note)
                }
            )
        }
        prefs.edit().putString(keyExamPublishLocks(orgId, schoolDocId, session), arr.toString()).apply()
    }

    fun loadExamUnlockAuditLog(
        orgId: String,
        schoolDocId: String,
        session: String
    ): List<ExamUnlockAuditEntry> {
        val raw = prefs.getString(keyExamUnlockAudit(orgId, schoolDocId, session), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val examKey = obj.optString("examKey").trim()
                    if (examKey.isEmpty()) continue
                    add(
                        ExamUnlockAuditEntry(
                            examKey = examKey,
                            className = obj.optString("className", ""),
                            section = obj.optString("section", ""),
                            action = obj.optString("action", ""),
                            reason = obj.optString("reason", ""),
                            actorUid = obj.optString("actorUid", ""),
                            actorName = obj.optString("actorName", ""),
                            timestampMs = obj.optLong("timestampMs", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun appendExamUnlockAuditEntry(
        orgId: String,
        schoolDocId: String,
        session: String,
        entry: ExamUnlockAuditEntry
    ) {
        val combined = (listOf(entry) + loadExamUnlockAuditLog(orgId, schoolDocId, session)).take(100)
        val arr = JSONArray()
        combined.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("examKey", item.examKey)
                    put("className", item.className)
                    put("section", item.section)
                    put("action", item.action)
                    put("reason", item.reason)
                    put("actorUid", item.actorUid)
                    put("actorName", item.actorName)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit().putString(keyExamUnlockAudit(orgId, schoolDocId, session), arr.toString()).apply()
    }

    private fun keyExamPublishLocks(orgId: String, schoolDocId: String, session: String) =
        "d5b_exam_locks_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}_${session.ifBlank { "default" }}"

    private fun keyExamUnlockAudit(orgId: String, schoolDocId: String, session: String) =
        "d5b_exam_unlock_audit_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}_${session.ifBlank { "default" }}"

    private fun keyLastOrg(uid: String) = "last_org_$uid"
    private fun keyIdCardPrintSettings(schoolKey: String) = "q1c_id_card_settings_$schoolKey"
    private fun keyLastSchoolDocId(uid: String, orgId: String) = "q1b_last_school_${uid}_$orgId"
    private fun keyLastSession(uid: String, orgId: String) = "q1b_last_session_${uid}_$orgId"
    private fun keyLastTopRoute(uid: String, orgId: String) = "q1b_last_top_route_${uid}_$orgId"
    private fun keyAuthMethod(uid: String) = "auth_method_$uid"
    private fun keyPendingMarks(uid: String) = "pending_marks_$uid"
    private fun keyPendingTimetable(uid: String) = "pending_timetable_$uid"
    private fun keyPendingLeaveSubs(uid: String) = "pending_phase6_$uid"
    private fun keyReceiptSeq(orgId: String, schoolId: String, session: String, node: String) =
        "rcp_seq_${orgId}_${schoolId}_${session}_$node"
    private fun keyFirstTimeGuideSkipped(uid: String, orgId: String) =
        "p13_guide_skipped_${uid.ifBlank { "default" }}_${orgId.ifBlank { "default" }}"
    private fun keyRewardedAdFree(uid: String, orgId: String) =
        "p16a_ad_free_${uid.ifBlank { "default" }}_${orgId.ifBlank { "default" }}"
    private fun keyLatestRewardedAdFreeForUser(uid: String) =
        "p16a_ad_free_latest_${uid.ifBlank { "default" }}"
    private fun keyOrgSubStatus(orgId: String) = "p16a_org_sub_status_$orgId"
    private fun keyOrgSubPlan(orgId: String) = "p16a_org_sub_plan_$orgId"
    private fun keyOrgSubExpiresAt(orgId: String) = "p16a_org_sub_exp_$orgId"
    private fun keyOrgPlanDoc(orgId: String) = "n7_org_plan_doc_$orgId"
    private fun keyFeeSlipDesign(orgId: String, schoolDocId: String) =
        "fee_slip_design_${orgId.ifBlank { "default" }}_${schoolDocId.ifBlank { "default" }}"
    private fun keyOwnerControlPolicy(orgId: String) =
        "owner_suite_control_policy_${orgId.ifBlank { "default" }}"
    private fun keyCommunityPosts(orgId: String) =
        "suite_community_posts_${orgId.ifBlank { "default" }}"
    private fun keyStudyResources(orgId: String) =
        "suite_study_resources_${orgId.ifBlank { "default" }}"
    private fun keyVideoRooms(orgId: String) =
        "suite_video_rooms_${orgId.ifBlank { "default" }}"
    private fun keyOrgModuleToggles(orgId: String) =
        "suite_org_modules_${orgId.ifBlank { "default" }}"
    private fun keyOrgEnvironmentPref(orgId: String) =
        "suite_org_env_${orgId.ifBlank { "default" }}"
    private fun keyCustomConversations(orgId: String) =
        "suite_custom_convs_${orgId.ifBlank { "default" }}"
    private fun keyPinnedPostIds(orgId: String) =
        "suite_pinned_posts_${orgId.ifBlank { "default" }}"
    private fun keyPostReactions(orgId: String) =
        "suite_post_reactions_${orgId.ifBlank { "default" }}"
    private fun keyUserProfile(uid: String, orgId: String) =
        "suite_user_profile_${uid.ifBlank { "local" }}_${orgId.ifBlank { "default" }}"
    private fun keyAiChatHistory(uid: String, orgId: String) =
        "suite_ai_chat_${uid.ifBlank { "local" }}_${orgId.ifBlank { "default" }}"
    private fun keyMessengerLastSeen(uid: String, orgId: String) =
        "suite_messenger_seen_${uid.ifBlank { "local" }}_${orgId.ifBlank { "default" }}"

    companion object {
        private const val PREFS_NAME = "school_report_offline_sync_prefs"
        private const val KEY_HINDI_LABELS_ENABLED = "p13_hindi_labels_enabled"
        private const val KEY_FIRST_INSTALL_MS = "p16a_first_install_ms"
        private const val KEY_SERVER_TIME_OFFSET_MS = "p16a_server_time_offset_ms"
        private const val KEY_LAST_KNOWN_SERVER_NOW_MS = "l1b_last_known_server_now_ms"
        private const val KEY_ELAPSED_ANCHOR_SERVER_NOW_MS = "l1b_elapsed_anchor_server_now_ms"
        private const val KEY_ELAPSED_ANCHOR_REALTIME_MS = "l1b_elapsed_anchor_realtime_ms"
        private const val KEY_INTERSTITIAL_LAST_SHOWN_MS = "p16a_interstitial_last_shown_ms"
        private const val KEY_INTERSTITIAL_DAILY_DATE = "p16a_interstitial_daily_date"
        private const val KEY_INTERSTITIAL_DAILY_COUNT = "p16a_interstitial_daily_count"
        private const val KEY_INTERSTITIAL_LOCAL_LAST_SHOWN_MS = "ads_interstitial_local_last_shown_ms"
        private const val KEY_INTERSTITIAL_LOCAL_DATE = "ads_interstitial_local_date"
        private const val KEY_INTERSTITIAL_LOCAL_COUNT = "ads_interstitial_local_count"
        private const val KEY_INTERSTITIAL_FIRST_SESSION_START_MS = "ads_interstitial_first_session_start_ms"
        private const val KEY_INTERSTITIAL_FIRST_SESSION_DATE = "ads_interstitial_first_session_date"
        private const val KEY_APP_LAUNCH_COUNT = "ads_app_launch_count"
        private const val KEY_APP_LAST_SEEN_VERSION_CODE = "ads_app_last_seen_version_code"
        private const val KEY_APP_OPEN_LAST_SHOWN_MS = "ads_app_open_last_shown_ms"
        private const val KEY_LAST_ACTIVE_ORG_ID_GLOBAL = "ads_last_active_org_id_global"
        private const val KEY_DEBUG_SUB_SIMULATION = "p16a_debug_sub_simulation"
        private const val KEY_DEBUG_BYPASS_INSTALL_GRACE = "p16a_debug_bypass_install_grace"
        private const val KEY_APP_LOCK_ENABLED = "q1b_app_lock_enabled"
        private const val KEY_APP_LOCK_GRACE_SECONDS = "q1b_app_lock_grace_seconds"
        private const val KEY_CRASH_REPORTING_ENABLED = "q1b_crash_reporting_enabled"
        private const val KEY_SCREENSHOT_PROTECTION_ENABLED = "m16_screenshot_protection_enabled"
        const val DEFAULT_APP_LOCK_GRACE_SECONDS = 30

        private val _screenshotProtectionState = MutableStateFlow(false)
        val screenshotProtectionState: StateFlow<Boolean> = _screenshotProtectionState.asStateFlow()
    }
}

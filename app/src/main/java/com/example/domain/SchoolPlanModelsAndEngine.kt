package com.example.domain

import com.example.data.StudentEntity
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import com.example.domain.i18n.suiteUiStr

/**
 * Single Source of Truth for School Organisation Plan structure ("Set C").
 *
 * Price constants below are DEFAULT display labels only; Google Play Billing remains the
 * final price authority (wired in N8).
 */
enum class SchoolPlanTier(
    val id: String,
    val nameHi: String,
    val nameEn: String,
    val minActiveChildren: Int,
    val maxActiveChildren: Int,
    val defaultMonthlyPriceRs: Int,
    val hasAds: Boolean
) {
    AARAMBH(
        id = "aarambh",
        nameHi = "आरंभ",
        nameEn = "Starter",
        minActiveChildren = 0,
        maxActiveChildren = 200,
        defaultMonthlyPriceRs = 0,
        hasAds = true
    ),
    VIKAS(
        id = "vikas",
        nameHi = "विकास",
        nameEn = "Growth",
        minActiveChildren = 201,
        maxActiveChildren = 300,
        defaultMonthlyPriceRs = 509,
        hasAds = false
    ),
    UNNATI(
        id = "unnati",
        nameHi = "उन्नति",
        nameEn = "Advance",
        minActiveChildren = 301,
        maxActiveChildren = 500,
        defaultMonthlyPriceRs = 849,
        hasAds = false
    ),
    SHIKHAR(
        id = "shikhar",
        nameHi = "शिखर",
        nameEn = "Peak",
        minActiveChildren = 501,
        maxActiveChildren = 1_000,
        defaultMonthlyPriceRs = 1_525,
        hasAds = false
    ),
    ASEEM(
        id = "aseem",
        nameHi = "असीम",
        nameEn = "Unlimited",
        minActiveChildren = 1_001,
        maxActiveChildren = SchoolPlanCatalog.DEFAULT_ASEEM_INTERNAL_CAP,
        defaultMonthlyPriceRs = 2_499,
        hasAds = false
    );

    val defaultYearlyPriceRs: Int
        get() = defaultMonthlyPriceRs * SchoolPlanCatalog.YEARLY_MULTIPLIER_MONTHS

    val isFreeTier: Boolean
        get() = this == AARAMBH

    val isUnlimitedDisplay: Boolean
        get() = this == ASEEM

    fun displayName(isHindi: Boolean): String = if (isHindi) nameHi else nameEn

    /**
     * Bilingual display range. Never leaks the internal 3,000 cap on [ASEEM].
     */
    fun rangeLabel(isHindi: Boolean): String = when (this) {
        AARAMBH -> suiteUiStr(isHindi, "200 तक बच्चे", "Up to 200 children")
        VIKAS -> suiteUiStr(isHindi, "201–300 बच्चे", "201–300 children")
        UNNATI -> suiteUiStr(isHindi, "301–500 बच्चे", "301–500 children")
        SHIKHAR -> suiteUiStr(isHindi, "501–1,000 बच्चे", "501–1,000 children")
        ASEEM -> suiteUiStr(isHindi, "असीमित बच्चे", "Unlimited children")
    }

    /**
     * Compact limit label used in Home chip and progress headers. Never leaks 3,000.
     */
    fun compactCapLabel(isHindi: Boolean, overrideCap: Int? = null): String = when {
        this == ASEEM && overrideCap == null -> suiteUiStr(isHindi, "असीमित", "Unlimited")
        else -> (overrideCap ?: maxActiveChildren).toString()
    }
}

enum class SchoolPlanState(val wireValue: String) {
    TRIAL_7D("TRIAL_7D"),
    FREE("FREE"),
    ACTIVE_PAID("ACTIVE_PAID"),
    EXPIRED_GRACE("EXPIRED_GRACE"),
    EXPIRED("EXPIRED");

    val suppressesAllAds: Boolean
        get() = this == TRIAL_7D || this == ACTIVE_PAID || this == EXPIRED_GRACE

    val isTrialActive: Boolean
        get() = this == TRIAL_7D

    fun badgeLabel(isHindi: Boolean): String = when (this) {
        TRIAL_7D -> suiteUiStr(isHindi, "7-दिन ट्रायल", "7-Day Trial")
        FREE -> suiteUiStr(isHindi, "मुफ़्त प्लान", "Free Plan")
        ACTIVE_PAID -> suiteUiStr(isHindi, "सक्रिय पेड प्लान", "Active Paid Plan")
        EXPIRED_GRACE -> suiteUiStr(isHindi, "ग्रेस अवधि", "Grace Period")
        EXPIRED -> suiteUiStr(isHindi, "प्लान समाप्त", "Expired")
    }

    companion object {
        fun fromWire(raw: String?): SchoolPlanState? {
            val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return entries.firstOrNull { it.wireValue == clean }
        }
    }
}

enum class BillingCycleOption {
    MONTHLY,
    YEARLY
}

/**
 * Persisted organisation-level plan document (`organisations/{orgId}/subscription/current`).
 * One doc per organisation.
 */
data class OrgPlanDocument(
    val planId: String = SchoolPlanTier.AARAMBH.id,
    val state: SchoolPlanState = SchoolPlanState.TRIAL_7D,
    val activeChildCount: Int = 0,
    val countedAtMs: Long = 0L,
    val trialEndsAtMs: Long = 0L,
    val expiresAtMs: Long? = null,
    val limitOverrides: Map<String, Int> = emptyMap(),
    val updatedAtMs: Long = 0L,
    val productId: String = "",
    val basePlanId: String = "",
    val autoRenewing: Boolean = false,
    val purchaseTokenHash: String = "",
    val verifiedAtMs: Long = 0L,
    val latestOrderId: String = "",
    val overLimit: Boolean = false
)

data class OrgPlanStatusSnapshot(
    val currentPlan: SchoolPlanTier = SchoolPlanTier.AARAMBH,
    val recommendedPlan: SchoolPlanTier = SchoolPlanTier.AARAMBH,
    val state: SchoolPlanState = SchoolPlanState.TRIAL_7D,
    val activeChildCount: Int = 0,
    val countedAtMs: Long = 0L,
    val isCachedFallback: Boolean = false,
    val currentLimit: Int = SchoolPlanTier.AARAMBH.maxActiveChildren,
    val isUnlimitedDisplay: Boolean = false,
    val usageFraction: Float = 0f,
    val isApproachingLimit: Boolean = false,
    val isOverLimit: Boolean = false,
    val trialEndsAtMs: Long = 0L,
    val trialDaysRemaining: Int = 0,
    val expiresAtMs: Long? = null,
    val suppressesAllAds: Boolean = true,
    val activeProductId: String = "",
    val currentBasePlanId: String = "",
    val autoRenewing: Boolean = false
) {
    val shouldShowHomeApproachingBanner: Boolean
        get() = isApproachingLimit && !isOverLimit

    val shouldShowHomeOverLimitBanner: Boolean
        get() = isOverLimit

    fun chipLimitLabel(isHindi: Boolean): String =
        if (isUnlimitedDisplay) {
            suiteUiStr(isHindi, "असीमित", "Unlimited")
        } else {
            currentLimit.toString()
        }
}

data class StudentAddLimitCheckResult(
    val allowed: Boolean,
    val activeCount: Int,
    val currentLimit: Int,
    val isUnlimitedDisplay: Boolean,
    val excessCount: Int,
    val remainingSlots: Int,
    val currentPlan: SchoolPlanTier,
    val recommendedPlan: SchoolPlanTier
)

data class BulkImportLimitEvaluation(
    val allowed: Boolean,
    val activeCount: Int,
    val currentLimit: Int,
    val isUnlimitedDisplay: Boolean,
    val addRowsCount: Int,
    val updateRowsCount: Int,
    val allowedNewAdditions: Int,
    val rowsOverLimit: Int,
    val recommendedPlan: SchoolPlanTier
)

object SchoolPlanCatalog {
    const val DEFAULT_TRIAL_DAYS: Int = 7
    const val DAY_MS: Long = 86_400_000L
    const val DEFAULT_ASEEM_INTERNAL_CAP: Int = 3_000
    const val APPROACHING_LIMIT_THRESHOLD: Double = 0.90
    const val YEARLY_MULTIPLIER_MONTHS: Int = 10
    const val YEARLY_FREE_MONTHS: Int = 2
    const val PLAN_DOC_COLLECTION: String = "subscription"
    const val PLAN_DOC_ID: String = "current"

    val plans: List<SchoolPlanTier> = SchoolPlanTier.entries

    fun fromId(raw: String?): SchoolPlanTier {
        val clean = raw?.trim()?.lowercase(Locale.US).orEmpty()
        return when (clean) {
            "aarambh", "starter", "free" -> SchoolPlanTier.AARAMBH
            "vikas", "growth" -> SchoolPlanTier.VIKAS
            "unnati", "advance", "advanced" -> SchoolPlanTier.UNNATI
            "shikhar", "peak" -> SchoolPlanTier.SHIKHAR
            "aseem", "unlimited" -> SchoolPlanTier.ASEEM
            else -> SchoolPlanTier.AARAMBH
        }
    }

    fun planForActiveCount(activeCount: Int): SchoolPlanTier {
        val safe = max(0, activeCount)
        return when {
            safe <= SchoolPlanTier.AARAMBH.maxActiveChildren -> SchoolPlanTier.AARAMBH
            safe <= SchoolPlanTier.VIKAS.maxActiveChildren -> SchoolPlanTier.VIKAS
            safe <= SchoolPlanTier.UNNATI.maxActiveChildren -> SchoolPlanTier.UNNATI
            safe <= SchoolPlanTier.SHIKHAR.maxActiveChildren -> SchoolPlanTier.SHIKHAR
            else -> SchoolPlanTier.ASEEM
        }
    }

    fun effectiveTrialDays(remoteConfig: RemoteAdsConfig): Int =
        remoteConfig.planTrialDays.coerceIn(0, 365)

    fun effectiveAseemCap(remoteConfig: RemoteAdsConfig): Int =
        remoteConfig.aseemInternalCap.coerceAtLeast(1_001)

    fun effectiveCapForTier(
        tier: SchoolPlanTier,
        remoteConfig: RemoteAdsConfig = RemoteAdsConfig(),
        limitOverrides: Map<String, Int> = emptyMap()
    ): Int {
        val custom = limitOverrides[tier.id]
        if (custom != null && custom > 0) return custom
        return if (tier == SchoolPlanTier.ASEEM) {
            effectiveAseemCap(remoteConfig)
        } else {
            tier.maxActiveChildren
        }
    }

    fun formatPriceRs(amountRs: Int, isHindi: Boolean): String {
        if (amountRs <= 0) {
            return suiteUiStr(isHindi, "मुफ़्त", "Free")
        }
        val formatter = NumberFormat.getIntegerInstance(Locale("en", "IN"))
        return "₹${formatter.format(amountRs)}"
    }
}

object SchoolPlanEngine {

    /**
     * Builds quick lookup keys for active (non-cancelled) Transfer Certificates (TC).
     */
    fun buildTcIssuedStudentLookup(
        certificates: List<SchoolCertificateRecord>,
        schoolDocId: String? = null
    ): Pair<Set<String>, Set<String>> {
        val docOrIdKeys = mutableSetOf<String>()
        val sessionAdmKeys = mutableSetOf<String>()
        certificates.forEach { cert ->
            if (cert.certificateType == CertificateType.TC && !cert.isCancelled) {
                if (!schoolDocId.isNullOrBlank() && cert.schoolId != schoolDocId) return@forEach
                val sid = cert.studentId.trim()
                if (sid.isNotEmpty()) {
                    docOrIdKeys += sid
                }
                val adm = cert.studentAdmNo.trim().lowercase(Locale.US)
                val sess = cert.session.trim().lowercase(Locale.US)
                if (adm.isNotEmpty()) {
                    sessionAdmKeys += "$sess|$adm"
                }
            }
        }
        return docOrIdKeys to sessionAdmKeys
    }

    /**
     * CANONICAL SINGLE HELPER for whether a student is "active" in the current session.
     * Active child = status ACTIVE in the CURRENT session (not LEFT, not ARCHIVED, not TC-issued).
     */
    fun isStudentActiveInSession(
        student: StudentEntity,
        currentSession: String,
        studentDocId: String? = null,
        tcIssuedStudentIds: Set<String> = emptySet(),
        tcIssuedSessionAdmKeys: Set<String> = emptySet()
    ): Boolean {
        if (!StudentLifecycle.isActiveInSession(student, currentSession, studentDocId = studentDocId.orEmpty())) {
            return false
        }
        if (studentDocId != null && studentDocId.isNotBlank() && studentDocId in tcIssuedStudentIds) {
            return false
        }
        if (student.id != 0L && student.id.toString() in tcIssuedStudentIds) {
            return false
        }
        val adm = student.admNo.trim().lowercase(Locale.US)
        if (adm.isNotEmpty()) {
            val sess = student.session.trim().lowercase(Locale.US)
            if ("$sess|$adm" in tcIssuedSessionAdmKeys) return false
        }
        return true
    }

    /**
     * Counts active children across already-loaded students for [currentSession] using the
     * canonical [isStudentActiveInSession] helper.
     */
    fun countActiveStudentsInSession(
        students: List<StudentEntity>,
        currentSession: String,
        studentDocIdByLongId: Map<Long, String> = emptyMap(),
        certificates: List<SchoolCertificateRecord> = emptyList(),
        schoolDocId: String? = null
    ): Int {
        val (tcIds, tcAdmKeys) = buildTcIssuedStudentLookup(certificates, schoolDocId)
        return students.count { st ->
            isStudentActiveInSession(
                student = st,
                currentSession = currentSession,
                studentDocId = studentDocIdByLongId[st.id],
                tcIssuedStudentIds = tcIds,
                tcIssuedSessionAdmKeys = tcAdmKeys
            )
        }
    }

    /**
     * Derives the effective organisation plan status from the persisted [planDoc],
     * server-verified [orgSubscription], organisation [orgCreatedAtMs], current [nowMs],
     * and the active child count.
     */
    fun evaluateOrgPlanStatus(
        planDoc: OrgPlanDocument?,
        orgSubscription: OrgSubscription,
        orgCreatedAtMs: Long?,
        activeChildCount: Int,
        countedAtMs: Long,
        isCachedFallback: Boolean = false,
        remoteConfig: RemoteAdsConfig = RemoteAdsConfig(),
        nowMs: Long = System.currentTimeMillis()
    ): OrgPlanStatusSnapshot {
        val safeCount = max(0, activeChildCount)
        val trialDays = SchoolPlanCatalog.effectiveTrialDays(remoteConfig)
        val trialEndsAtMs = resolveTrialEndsAtMs(
            planDoc = planDoc,
            orgCreatedAtMs = orgCreatedAtMs,
            trialDays = trialDays,
            fallbackNowMs = nowMs
        )
        val trialActive = trialDays > 0 && trialEndsAtMs > nowMs
        val trialDaysRemaining = if (trialActive) {
            ceil((trialEndsAtMs - nowMs).toDouble() / SchoolPlanCatalog.DAY_MS).toInt().coerceAtLeast(1)
        } else {
            0
        }

        val overrides = planDoc?.limitOverrides.orEmpty()
        val effectiveState = resolveEffectiveState(
            planDoc = planDoc,
            orgSubscription = orgSubscription,
            trialActive = trialActive,
            nowMs = nowMs
        )

        val currentTier = resolveEffectiveTier(
            planDoc = planDoc,
            orgSubscription = orgSubscription,
            effectiveState = effectiveState
        )

        // During 7-day trial, all paid features & capacity are unlocked up to Aseem internal cap;
        // after trial expires, the active tier's limit governs new additions.
        val limitForEnforcement = if (effectiveState == SchoolPlanState.TRIAL_7D) {
            SchoolPlanCatalog.effectiveCapForTier(SchoolPlanTier.ASEEM, remoteConfig, overrides)
        } else {
            SchoolPlanCatalog.effectiveCapForTier(currentTier, remoteConfig, overrides)
        }

        val isUnlimitedCap = currentTier == SchoolPlanTier.ASEEM || effectiveState == SchoolPlanState.TRIAL_7D
        val safeLimit = max(1, limitForEnforcement)
        val fraction = safeCount.toFloat() / safeLimit.toFloat()
        val approachingThresholdCount = ceil(safeLimit * SchoolPlanCatalog.APPROACHING_LIMIT_THRESHOLD).toInt()
        val isOver = (safeCount > safeLimit) || (planDoc?.overLimit == true && effectiveState == SchoolPlanState.ACTIVE_PAID)
        val isApproaching = !isUnlimitedCap && !isOver && safeCount >= approachingThresholdCount

        val recommended = SchoolPlanCatalog.planForActiveCount(safeCount)
        val resolvedExpiresAtMs = orgSubscription.expiresAtMs ?: planDoc?.expiresAtMs
        val resolvedBasePlan = planDoc?.basePlanId?.takeIf { it.isNotBlank() } ?: orgSubscription.plan
        val resolvedProductId = planDoc?.productId?.takeIf { it.isNotBlank() }
            ?: BillingConstants.productIdForTier(currentTier).orEmpty()
        val resolvedAutoRenew = planDoc?.autoRenewing ?: orgSubscription.autoRenewing

        return OrgPlanStatusSnapshot(
            currentPlan = currentTier,
            recommendedPlan = recommended,
            state = effectiveState,
            activeChildCount = safeCount,
            countedAtMs = countedAtMs,
            isCachedFallback = isCachedFallback,
            currentLimit = safeLimit,
            isUnlimitedDisplay = isUnlimitedCap,
            usageFraction = fraction.coerceAtLeast(0f),
            isApproachingLimit = isApproaching,
            isOverLimit = isOver,
            trialEndsAtMs = trialEndsAtMs,
            trialDaysRemaining = trialDaysRemaining,
            expiresAtMs = resolvedExpiresAtMs,
            suppressesAllAds = effectiveState.suppressesAllAds,
            activeProductId = resolvedProductId,
            currentBasePlanId = resolvedBasePlan,
            autoRenewing = resolvedAutoRenew
        )
    }

    fun resolveTrialEndsAtMs(
        planDoc: OrgPlanDocument?,
        orgCreatedAtMs: Long?,
        trialDays: Int,
        @Suppress("UNUSED_PARAMETER") fallbackNowMs: Long
    ): Long {
        if (trialDays <= 0) return 0L
        val docTrialEnd = planDoc?.trialEndsAtMs ?: 0L
        if (docTrialEnd > 0L) return docTrialEnd
        val created = orgCreatedAtMs?.takeIf { it > 0L } ?: return 0L
        return created + trialDays * SchoolPlanCatalog.DAY_MS
    }

    private fun resolveEffectiveState(
        planDoc: OrgPlanDocument?,
        orgSubscription: OrgSubscription,
        trialActive: Boolean,
        nowMs: Long
    ): SchoolPlanState {
        // Server-verified Play Billing state has top authority
        when (orgSubscription.status) {
            OrgSubscriptionStatus.ACTIVE,
            OrgSubscriptionStatus.CANCELLED_ACTIVE -> {
                if (orgSubscription.isEntitledAt(nowMs)) return SchoolPlanState.ACTIVE_PAID
                return SchoolPlanState.EXPIRED
            }
            OrgSubscriptionStatus.GRACE,
            OrgSubscriptionStatus.ON_HOLD -> return SchoolPlanState.EXPIRED_GRACE
            OrgSubscriptionStatus.EXPIRED,
            OrgSubscriptionStatus.REVOKED -> {
                return if (trialActive) SchoolPlanState.TRIAL_7D else SchoolPlanState.EXPIRED
            }
            OrgSubscriptionStatus.NONE -> Unit
        }

        if (planDoc != null) {
            when (planDoc.state) {
                SchoolPlanState.ACTIVE_PAID -> {
                    val exp = planDoc.expiresAtMs
                    return if (exp == null || exp <= 0L || nowMs < exp) {
                        SchoolPlanState.ACTIVE_PAID
                    } else {
                        SchoolPlanState.EXPIRED
                    }
                }
                SchoolPlanState.EXPIRED_GRACE -> return SchoolPlanState.EXPIRED_GRACE
                SchoolPlanState.EXPIRED -> return if (trialActive) SchoolPlanState.TRIAL_7D else SchoolPlanState.EXPIRED
                SchoolPlanState.FREE -> return if (trialActive) SchoolPlanState.TRIAL_7D else SchoolPlanState.FREE
                SchoolPlanState.TRIAL_7D -> return if (trialActive) SchoolPlanState.TRIAL_7D else SchoolPlanState.FREE
            }
        }

        return if (trialActive) SchoolPlanState.TRIAL_7D else SchoolPlanState.FREE
    }

    private fun resolveEffectiveTier(
        planDoc: OrgPlanDocument?,
        orgSubscription: OrgSubscription,
        effectiveState: SchoolPlanState
    ): SchoolPlanTier {
        if (effectiveState == SchoolPlanState.TRIAL_7D ||
            effectiveState == SchoolPlanState.FREE ||
            effectiveState == SchoolPlanState.EXPIRED
        ) {
            // Even if legacy Play sub had a tier id while active, expired/free enforces Aarambh starter limit unless grace
            if (effectiveState == SchoolPlanState.FREE || effectiveState == SchoolPlanState.EXPIRED) {
                return SchoolPlanTier.AARAMBH
            }
            // Trial preserves Starter base id with full paid capacity unlocked
            return planDoc?.let { SchoolPlanCatalog.fromId(it.planId) } ?: SchoolPlanTier.AARAMBH
        }

        val fromDoc = planDoc?.planId?.takeIf { it.isNotBlank() }?.let { id ->
            val lower = id.trim().lowercase(Locale.US)
            when (lower) {
                "vikas", "unnati", "shikhar", "aseem", "aarambh",
                "growth", "advance", "peak", "unlimited", "starter" -> SchoolPlanCatalog.fromId(lower)
                else -> null
            }
        }
        if (fromDoc != null && fromDoc != SchoolPlanTier.AARAMBH) return fromDoc

        // Compatibility bridge with pre-N8 2-plan ad-free subscription (`school_ad_free` monthly/yearly):
        // an active legacy Play subscription does not arbitrarily restrict schools below 200.
        if (orgSubscription.suppressesAllAds && fromDoc == null) {
            return SchoolPlanTier.ASEEM
        }
        return fromDoc ?: SchoolPlanTier.AARAMBH
    }

    /**
     * Merges Set C plan entitlement with existing [OrgSubscription] for ads suppression.
     * - Trial (TRIAL_7D), Active Paid (ACTIVE_PAID), and Grace (EXPIRED_GRACE) suppress ALL ads.
     * - Debug simulation overrides (FORCE_ACTIVE / FORCE_FREE) continue to work in debug builds.
     */
    fun mergePlanWithOrgSubscriptionForAds(
        orgSubscription: OrgSubscription,
        planStatus: OrgPlanStatusSnapshot,
        isDebugBuild: Boolean,
        debugSimulation: DebugSubscriptionSimulation
    ): OrgSubscription {
        if (isDebugBuild) {
            when (debugSimulation) {
                DebugSubscriptionSimulation.FORCE_ACTIVE -> return OrgSubscription(
                    status = OrgSubscriptionStatus.ACTIVE,
                    plan = "debug_simulated"
                )
                DebugSubscriptionSimulation.FORCE_FREE -> return OrgSubscription(
                    status = OrgSubscriptionStatus.NONE,
                    plan = ""
                )
                DebugSubscriptionSimulation.FOLLOW_SERVER -> Unit
            }
        }
        if (orgSubscription.suppressesAllAds) return orgSubscription
        if (planStatus.suppressesAllAds) {
            val mappedStatus = when (planStatus.state) {
                SchoolPlanState.TRIAL_7D -> OrgSubscriptionStatus.ACTIVE
                SchoolPlanState.ACTIVE_PAID -> OrgSubscriptionStatus.ACTIVE
                SchoolPlanState.EXPIRED_GRACE -> OrgSubscriptionStatus.GRACE
                else -> OrgSubscriptionStatus.NONE
            }
            return OrgSubscription(
                status = mappedStatus,
                plan = planStatus.currentPlan.id,
                expiresAtMs = planStatus.expiresAtMs ?: planStatus.trialEndsAtMs.takeIf { it > 0L }
            )
        }
        return orgSubscription
    }

    /**
     * Checks whether adding [addingCount] NEW active students is allowed under [planStatus].
     * Edits to existing students NEVER pass through this gate — only new creations.
     */
    fun checkCanAddNewStudents(
        planStatus: OrgPlanStatusSnapshot,
        addingCount: Int = 1
    ): StudentAddLimitCheckResult {
        val add = max(0, addingCount)
        if (add == 0) {
            return StudentAddLimitCheckResult(
                allowed = true,
                activeCount = planStatus.activeChildCount,
                currentLimit = planStatus.currentLimit,
                isUnlimitedDisplay = planStatus.isUnlimitedDisplay,
                excessCount = 0,
                remainingSlots = max(0, planStatus.currentLimit - planStatus.activeChildCount),
                currentPlan = planStatus.currentPlan,
                recommendedPlan = planStatus.recommendedPlan
            )
        }
        val projected = planStatus.activeChildCount + add
        val allowed = projected <= planStatus.currentLimit
        val excess = max(0, projected - planStatus.currentLimit)
        val remaining = max(0, planStatus.currentLimit - planStatus.activeChildCount)
        return StudentAddLimitCheckResult(
            allowed = allowed,
            activeCount = planStatus.activeChildCount,
            currentLimit = planStatus.currentLimit,
            isUnlimitedDisplay = planStatus.isUnlimitedDisplay,
            excessCount = excess,
            remainingSlots = remaining,
            currentPlan = planStatus.currentPlan,
            recommendedPlan = SchoolPlanCatalog.planForActiveCount(projected)
        )
    }

    /**
     * Evaluates Bulk Student Import before running.
     * Matching updates ([updateRowsCount]) are ALWAYS allowed even when over limit;
     * ONLY new additions ([addRowsCount]) are checked against [planStatus.currentLimit].
     */
    fun evaluateBulkImportLimit(
        planStatus: OrgPlanStatusSnapshot,
        addRowsCount: Int,
        updateRowsCount: Int
    ): BulkImportLimitEvaluation {
        val safeAdds = max(0, addRowsCount)
        val safeUpdates = max(0, updateRowsCount)
        if (safeAdds == 0) {
            return BulkImportLimitEvaluation(
                allowed = true,
                activeCount = planStatus.activeChildCount,
                currentLimit = planStatus.currentLimit,
                isUnlimitedDisplay = planStatus.isUnlimitedDisplay,
                addRowsCount = 0,
                updateRowsCount = safeUpdates,
                allowedNewAdditions = max(0, planStatus.currentLimit - planStatus.activeChildCount),
                rowsOverLimit = 0,
                recommendedPlan = planStatus.recommendedPlan
            )
        }
        val projected = planStatus.activeChildCount + safeAdds
        val rowsOver = max(0, projected - planStatus.currentLimit)
        val allowedSlots = max(0, planStatus.currentLimit - planStatus.activeChildCount)
        return BulkImportLimitEvaluation(
            allowed = rowsOver == 0,
            activeCount = planStatus.activeChildCount,
            currentLimit = planStatus.currentLimit,
            isUnlimitedDisplay = planStatus.isUnlimitedDisplay,
            addRowsCount = safeAdds,
            updateRowsCount = safeUpdates,
            allowedNewAdditions = allowedSlots,
            rowsOverLimit = rowsOver,
            recommendedPlan = SchoolPlanCatalog.planForActiveCount(projected)
        )
    }
}

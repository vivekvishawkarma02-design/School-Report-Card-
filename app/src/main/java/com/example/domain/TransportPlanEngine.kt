package com.example.domain

import java.util.Locale
import kotlin.math.ceil

/**
 * TASK M14 — Transport Plan (per-vehicle entitlements) pure domain models & engine.
 *
 * Strictly separate from [SchoolPlanTier] / `subscription/current` (school-level plan).
 * Evaluates which vehicles in a school get PAID (live GPS + no ads), FREE (1 bus + 1 van
 * per school, manual stop ticks + ads), or OVER_LIMIT (works like FREE with a clear
 * "not in plan" notice).
 *
 * All functions are 100% pure, deterministic, and clock-injected (`nowMs`) for unit & fuzz tests.
 */

enum class TransportVehicleClass(val wireValue: String) {
    BUS("BUS"),
    VAN("VAN");

    companion object {
        fun fromWire(raw: String?): TransportVehicleClass =
            if (raw.equals("VAN", ignoreCase = true)) VAN else BUS
    }
}

enum class TransportPlanTier(val wireValue: String) {
    PAID("PAID"),
    FREE("FREE"),
    OVER_LIMIT("OVER_LIMIT");

    companion object {
        fun fromWire(raw: String?): TransportPlanTier = when (raw?.trim()?.uppercase(Locale.ROOT)) {
            "PAID" -> PAID
            "OVER_LIMIT" -> OVER_LIMIT
            else -> FREE
        }
    }
}

enum class TransportPlanLifecycleState {
    /** No paid transport plan doc exists (or 0 slots with no validity timestamp). */
    NO_PLAN,

    /** Paid transport plan is active (`nowMs <= validUntilMs`). */
    ACTIVE,

    /** Validity passed, still inside grace (`validUntilMs < nowMs <= graceUntilMs`); paid benefits remain active. */
    IN_GRACE,

    /** Grace period ended (`nowMs > graceUntilMs`); paid slots count as 0. */
    EXPIRED
}

object TransportPlanConstants {
    const val SCHEMA_VERSION = 1
    const val DOC_ID_CURRENT = "current"

    const val FREE_BUS_ALLOWANCE = 1
    const val FREE_VAN_ALLOWANCE = 1

    const val MIN_PAID_SLOTS = 0
    const val MAX_PAID_SLOTS = 10

    const val DEFAULT_BUS_SLOT_PRICE_RS = 99
    const val DEFAULT_VAN_SLOT_PRICE_RS = 59
    const val MIN_SLOT_PRICE_RS = 1
    const val MAX_SLOT_PRICE_RS = 9999

    const val DEFAULT_GRACE_HOURS = 24
    const val MIN_GRACE_HOURS = 0
    const val MAX_GRACE_HOURS = 72

    const val HOUR_MS = 3_600_000L
    const val DAY_MS = 86_400_000L
    const val EXPIRY_WARNING_WINDOW_DAYS = 3
    const val EXPIRY_WARNING_WINDOW_MS = EXPIRY_WARNING_WINDOW_DAYS * DAY_MS

    val ALLOWED_MONTHS = listOf(1, 3, 6, 12)

    const val STATE_ACTIVE = "ACTIVE"
    const val STATE_CANCELLED = "CANCELLED"
    const val REQUEST_STATUS_REQUESTED = "requested"

    const val MSG_NONE = ""
    const val MSG_NOT_IN_PLAN = "NOT_IN_PLAN"
    const val MSG_PLAN_EXPIRED = "PLAN_EXPIRED"

    const val MAX_NOTE_LEN = 200
    const val MAX_ACTIVATED_BY_LEN = 80
    const val MAX_PHONE_LEN = 20
    const val MAX_NAME_LEN = 120

    val ALLOWED_MESSAGE_CODES = setOf(MSG_NONE, MSG_NOT_IN_PLAN, MSG_PLAN_EXPIRED)
}

/**
 * Editable monthly display prices (GST-inclusive). Remote Config (`appConfig/adsConfig`
 * fields `bus_slot_price_rs` / `van_slot_price_rs`) updates these within `[1, 9999]`.
 * Play Billing will remain the price authority when integrated later.
 */
data class TransportPlanPricingConfig(
    val busSlotPriceRs: Int = TransportPlanConstants.DEFAULT_BUS_SLOT_PRICE_RS,
    val vanSlotPriceRs: Int = TransportPlanConstants.DEFAULT_VAN_SLOT_PRICE_RS
) {
    val safeBusPriceRs: Int
        get() = busSlotPriceRs.coerceIn(
            TransportPlanConstants.MIN_SLOT_PRICE_RS,
            TransportPlanConstants.MAX_SLOT_PRICE_RS
        )

    val safeVanPriceRs: Int
        get() = vanSlotPriceRs.coerceIn(
            TransportPlanConstants.MIN_SLOT_PRICE_RS,
            TransportPlanConstants.MAX_SLOT_PRICE_RS
        )

    fun estimateMonthlyRs(busSlots: Int, vanSlots: Int): Int {
        val b = busSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
        val v = vanSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
        return b * safeBusPriceRs + v * safeVanPriceRs
    }

    fun estimateTotalRs(busSlots: Int, vanSlots: Int, months: Int): Int {
        val m = if (months in TransportPlanConstants.ALLOWED_MONTHS) months else 1
        return estimateMonthlyRs(busSlots, vanSlots) * m
    }

    companion object {
        fun fromRemoteAdsConfig(config: RemoteAdsConfig): TransportPlanPricingConfig =
            TransportPlanPricingConfig(
                busSlotPriceRs = config.busSlotPriceRs.coerceIn(
                    TransportPlanConstants.MIN_SLOT_PRICE_RS,
                    TransportPlanConstants.MAX_SLOT_PRICE_RS
                ),
                vanSlotPriceRs = config.vanSlotPriceRs.coerceIn(
                    TransportPlanConstants.MIN_SLOT_PRICE_RS,
                    TransportPlanConstants.MAX_SLOT_PRICE_RS
                )
            )
    }
}

/**
 * Firestore document at `organisations/{orgId}/transportPlan/current`.
 * Written ONLY by the app owner via Firebase Console / Admin SDK; clients cannot write it.
 */
data class TransportPlanDocument(
    val schemaVersion: Int = TransportPlanConstants.SCHEMA_VERSION,
    val busSlots: Int = 0,
    val vanSlots: Int = 0,
    val validUntilMs: Long = 0L,
    val graceHours: Int = TransportPlanConstants.DEFAULT_GRACE_HOURS,
    val state: String = TransportPlanConstants.STATE_ACTIVE,
    val updatedAtMs: Long = 0L,
    val note: String = "",
    val activatedBy: String = ""
) {
    val safeBusSlots: Int
        get() = busSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)

    val safeVanSlots: Int
        get() = vanSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)

    val safeGraceHours: Int
        get() = graceHours.coerceIn(TransportPlanConstants.MIN_GRACE_HOURS, TransportPlanConstants.MAX_GRACE_HOURS)

    val safeValidUntilMs: Long
        get() = validUntilMs.coerceAtLeast(0L)

    val graceUntilMs: Long
        get() = if (safeValidUntilMs > 0L) {
            safeValidUntilMs + safeGraceHours.toLong() * TransportPlanConstants.HOUR_MS
        } else {
            0L
        }

    val isCancelledInformational: Boolean
        get() = state.equals(TransportPlanConstants.STATE_CANCELLED, ignoreCase = true)

    companion object {
        fun fromMap(data: Map<String, Any?>?): TransportPlanDocument? {
            if (data == null) return null
            val schemaVersion = (data["schemaVersion"] as? Number)?.toInt() ?: TransportPlanConstants.SCHEMA_VERSION
            val busSlots = ((data["busSlots"] as? Number)?.toInt() ?: 0)
                .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
            val vanSlots = ((data["vanSlots"] as? Number)?.toInt() ?: 0)
                .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS)
            val validUntilMs = ((data["validUntilMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val graceHours = ((data["graceHours"] as? Number)?.toInt() ?: TransportPlanConstants.DEFAULT_GRACE_HOURS)
                .coerceIn(TransportPlanConstants.MIN_GRACE_HOURS, TransportPlanConstants.MAX_GRACE_HOURS)
            val rawState = (data["state"] as? String)?.trim()?.uppercase(Locale.ROOT).orEmpty()
            val state = if (rawState == TransportPlanConstants.STATE_CANCELLED) {
                TransportPlanConstants.STATE_CANCELLED
            } else {
                TransportPlanConstants.STATE_ACTIVE
            }
            val updatedAtMs = ((data["updatedAtMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
            val note = (data["note"] as? String)?.trim()?.take(TransportPlanConstants.MAX_NOTE_LEN).orEmpty()
            val activatedBy = (data["activatedBy"] as? String)?.trim()?.take(TransportPlanConstants.MAX_ACTIVATED_BY_LEN).orEmpty()
            return TransportPlanDocument(
                schemaVersion = schemaVersion,
                busSlots = busSlots,
                vanSlots = vanSlots,
                validUntilMs = validUntilMs,
                graceHours = graceHours,
                state = state,
                updatedAtMs = updatedAtMs,
                note = note,
                activatedBy = activatedBy
            )
        }
    }
}

/**
 * Firestore document at `organisations/{orgId}/transportPlanRequests/current`.
 * Written by the active school OWNER to request manual activation from the app team.
 */
data class TransportPlanRequestDocument(
    val schemaVersion: Int = TransportPlanConstants.SCHEMA_VERSION,
    val requestedBusSlots: Int = 0,
    val requestedVanSlots: Int = 0,
    val months: Int = 1,
    val contactPhone: String = "",
    val note: String = "",
    val status: String = TransportPlanConstants.REQUEST_STATUS_REQUESTED,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val orgName: String = "",
    val ownerName: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "schemaVersion" to TransportPlanConstants.SCHEMA_VERSION,
        "requestedBusSlots" to requestedBusSlots,
        "requestedVanSlots" to requestedVanSlots,
        "months" to months,
        "contactPhone" to contactPhone,
        "note" to note,
        "status" to TransportPlanConstants.REQUEST_STATUS_REQUESTED,
        "createdAtMs" to createdAtMs,
        "updatedAtMs" to updatedAtMs,
        "orgName" to orgName,
        "ownerName" to ownerName
    )

    companion object {
        private val PHONE_ALLOWED_REGEX = Regex("^[0-9+]+$")

        fun sanitizePhone(raw: String): String {
            val cleaned = buildString {
                raw.trim().forEachIndexed { idx, ch ->
                    when {
                        ch in '0'..'9' -> append(ch)
                        ch == '+' && idx == 0 -> append(ch)
                    }
                }
            }
            return cleaned.take(TransportPlanConstants.MAX_PHONE_LEN)
        }

        fun validatePhone(raw: String): String? {
            val cleaned = sanitizePhone(raw)
            if (cleaned.isEmpty()) return "Please enter your phone number."
            if (!PHONE_ALLOWED_REGEX.matches(cleaned)) return "Phone number may contain only digits and +."
            val digitCount = cleaned.count { it in '0'..'9' }
            if (digitCount < 7 || digitCount > 15) return "Enter a valid 7 to 15 digit phone number."
            return null
        }

        fun validateForWrite(request: TransportPlanRequestDocument): List<String> {
            val errors = mutableListOf<String>()
            if (request.schemaVersion != TransportPlanConstants.SCHEMA_VERSION) {
                errors += "schemaVersion must be 1."
            }
            if (request.requestedBusSlots !in TransportPlanConstants.MIN_PAID_SLOTS..TransportPlanConstants.MAX_PAID_SLOTS) {
                errors += "Bus slots must be between 0 and 10."
            }
            if (request.requestedVanSlots !in TransportPlanConstants.MIN_PAID_SLOTS..TransportPlanConstants.MAX_PAID_SLOTS) {
                errors += "Van slots must be between 0 and 10."
            }
            if (request.months !in TransportPlanConstants.ALLOWED_MONTHS) {
                errors += "Duration must be 1, 3, 6, or 12 months."
            }
            if (request.contactPhone.isEmpty() ||
                request.contactPhone.length > TransportPlanConstants.MAX_PHONE_LEN ||
                !PHONE_ALLOWED_REGEX.matches(request.contactPhone)
            ) {
                errors += "Phone number must be 1..20 chars of digits and +."
            } else {
                val digits = request.contactPhone.count { it in '0'..'9' }
                if (digits < 7) errors += "Enter a valid phone number with at least 7 digits."
            }
            if (request.note.length > TransportPlanConstants.MAX_NOTE_LEN) {
                errors += "Note must be at most 200 characters."
            }
            if (request.status != TransportPlanConstants.REQUEST_STATUS_REQUESTED) {
                errors += "status must be 'requested'."
            }
            if (request.createdAtMs <= 0L || request.updatedAtMs <= 0L || request.updatedAtMs < request.createdAtMs) {
                errors += "Timestamps must be positive with updatedAtMs >= createdAtMs."
            }
            if (request.orgName.length > TransportPlanConstants.MAX_NAME_LEN) {
                errors += "orgName must be at most 120 characters."
            }
            if (request.ownerName.length > TransportPlanConstants.MAX_NAME_LEN) {
                errors += "ownerName must be at most 120 characters."
            }
            return errors
        }

        fun fromMap(data: Map<String, Any?>?): TransportPlanRequestDocument? {
            if (data == null) return null
            return TransportPlanRequestDocument(
                schemaVersion = (data["schemaVersion"] as? Number)?.toInt() ?: TransportPlanConstants.SCHEMA_VERSION,
                requestedBusSlots = ((data["requestedBusSlots"] as? Number)?.toInt() ?: 0)
                    .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS),
                requestedVanSlots = ((data["requestedVanSlots"] as? Number)?.toInt() ?: 0)
                    .coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS),
                months = (data["months"] as? Number)?.toInt() ?: 1,
                contactPhone = (data["contactPhone"] as? String).orEmpty(),
                note = (data["note"] as? String).orEmpty(),
                status = (data["status"] as? String).orEmpty().ifBlank { TransportPlanConstants.REQUEST_STATUS_REQUESTED },
                createdAtMs = (data["createdAtMs"] as? Number)?.toLong() ?: 0L,
                updatedAtMs = (data["updatedAtMs"] as? Number)?.toLong() ?: 0L,
                orgName = (data["orgName"] as? String).orEmpty(),
                ownerName = (data["ownerName"] as? String).orEmpty()
            )
        }
    }
}

data class TransportVehicleEntitlementInput(
    val busKey: String,
    val vehicleClass: TransportVehicleClass,
    val createdAtMs: Long = 0L,
    val planPinned: Boolean = false,
    val displayName: String = "",
    val isActive: Boolean = true
)

data class VehiclePlanEntitlement(
    val busKey: String,
    val vehicleClass: TransportVehicleClass,
    val planTier: TransportPlanTier,
    val gpsAllowed: Boolean,
    val adsRequired: Boolean,
    val planValidUntilMs: Long,
    val planGraceUntilMs: Long,
    val planMessageCode: String,
    val isPinned: Boolean = false,
    val pinIgnoredDueToSlotCap: Boolean = false
)

data class TransportPlanEvaluation(
    val state: TransportPlanLifecycleState,
    val busFreeAllowance: Int = TransportPlanConstants.FREE_BUS_ALLOWANCE,
    val vanFreeAllowance: Int = TransportPlanConstants.FREE_VAN_ALLOWANCE,
    val configuredBusSlots: Int = 0,
    val configuredVanSlots: Int = 0,
    val effectiveBusSlots: Int = 0,
    val effectiveVanSlots: Int = 0,
    val activeBusCount: Int = 0,
    val activeVanCount: Int = 0,
    val busPaidAssignedCount: Int = 0,
    val vanPaidAssignedCount: Int = 0,
    val busOverLimitCount: Int = 0,
    val vanOverLimitCount: Int = 0,
    val validUntilMs: Long = 0L,
    val graceUntilMs: Long = 0L,
    val daysLeft: Int = 0,
    val isExpiringSoon: Boolean = false,
    val isCancelledInformational: Boolean = false,
    val entitlementsByBusKey: Map<String, VehiclePlanEntitlement> = emptyMap(),
    val ignoredPinBusKeys: Set<String> = emptySet(),
    val paidBusKeys: List<String> = emptyList(),
    val overLimitBusKeys: List<String> = emptyList()
) {
    val totalOverLimitCount: Int get() = busOverLimitCount + vanOverLimitCount
    val hasEffectivePaidSlots: Boolean get() = effectiveBusSlots > 0 || effectiveVanSlots > 0

    fun entitlementFor(busKey: String, fallbackVehicleType: String? = null): VehiclePlanEntitlement =
        entitlementsByBusKey[busKey] ?: VehiclePlanEntitlement(
            busKey = busKey,
            vehicleClass = TransportPlanEngine.classifyVehicleClass(fallbackVehicleType),
            planTier = TransportPlanTier.FREE,
            gpsAllowed = false,
            adsRequired = true,
            planValidUntilMs = 0L,
            planGraceUntilMs = 0L,
            planMessageCode = TransportPlanConstants.MSG_NONE
        )
}

object TransportPlanEngine {

    /**
     * Pure vehicle class classifier from the existing `TransportRouteRecord.vehicleType` string.
     *
     * Rule (owner's decision):
     * - Trimmed & lowercased text containing `"van"` or `"वैन"` -> [TransportVehicleClass.VAN]
     * - Everything else (including `"Bus"`, `"School Bus"`, `"Tempo Traveller"`, empty/null) -> [TransportVehicleClass.BUS]
     */
    fun classifyVehicleClass(vehicleType: String?): TransportVehicleClass {
        val normalized = vehicleType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return TransportVehicleClass.BUS
        return if (normalized.contains("van") || normalized.contains("वैन")) {
            TransportVehicleClass.VAN
        } else {
            TransportVehicleClass.BUS
        }
    }

    fun toEntitlementInputs(routes: List<TransportRouteRecord>): List<TransportVehicleEntitlementInput> =
        routes.map { route ->
            TransportVehicleEntitlementInput(
                busKey = route.id,
                vehicleClass = classifyVehicleClass(route.vehicleType),
                createdAtMs = route.effectiveCreatedOrderMs,
                planPinned = route.planPinned,
                displayName = route.vehicleNumber.ifBlank { route.routeName },
                isActive = route.active
            )
        }

    fun evaluateForRoutes(
        routes: List<TransportRouteRecord>,
        plan: TransportPlanDocument?,
        nowMs: Long
    ): TransportPlanEvaluation = evaluate(
        vehicles = toEntitlementInputs(routes),
        plan = plan,
        nowMs = nowMs
    )

    /**
     * Evaluates deterministic per-vehicle entitlements for a school's active vehicles.
     *
     * Exact grace boundary convention:
     * - `ACTIVE`:   `validUntilMs > 0 && nowMs <= validUntilMs` -> paid slots active.
     * - `IN_GRACE`: `validUntilMs > 0 && nowMs > validUntilMs && nowMs <= graceUntilMs` -> paid slots STILL active.
     * - `EXPIRED`:  `nowMs > graceUntilMs` (or `validUntilMs == 0` when slots > 0) -> paid slots count as 0.
     * - `NO_PLAN`:  `plan == null` or (`busSlots == 0 && vanSlots == 0 && validUntilMs == 0`).
     *
     * Allocation order within each class (BUS and VAN evaluated independently):
     * 1. Pinned active vehicles (`planPinned == true`) sorted by `(createdAtMs asc, busKey asc)` up to effective paid slots.
     *    Any extra pinned vehicles beyond the paid slot count get `pinIgnoredDueToSlotCap = true`.
     * 2. Oldest remaining unpinned active vehicles sorted by `(createdAtMs asc, busKey asc)` up to effective paid slots.
     * 3. Next oldest remaining active vehicle receives the school's FREE allowance (1 BUS + 1 VAN).
     * 4. All remaining (LAST ADDED) active vehicles receive `OVER_LIMIT` (`gpsAllowed = false`, `adsRequired = true`).
     */
    fun evaluate(
        vehicles: List<TransportVehicleEntitlementInput>,
        plan: TransportPlanDocument?,
        nowMs: Long
    ): TransportPlanEvaluation {
        val configuredBus = plan?.safeBusSlots ?: 0
        val configuredVan = plan?.safeVanSlots ?: 0
        val validUntil = plan?.safeValidUntilMs ?: 0L
        val graceUntil = plan?.graceUntilMs ?: 0L
        val hasAnyPlanConfig = plan != null && (configuredBus > 0 || configuredVan > 0 || validUntil > 0L)

        val state = when {
            !hasAnyPlanConfig -> TransportPlanLifecycleState.NO_PLAN
            validUntil > 0L && nowMs <= validUntil -> TransportPlanLifecycleState.ACTIVE
            validUntil > 0L && nowMs <= graceUntil -> TransportPlanLifecycleState.IN_GRACE
            else -> TransportPlanLifecycleState.EXPIRED
        }

        val benefitsActive = state == TransportPlanLifecycleState.ACTIVE || state == TransportPlanLifecycleState.IN_GRACE
        val effectiveBusSlots = if (benefitsActive) configuredBus else 0
        val effectiveVanSlots = if (benefitsActive) configuredVan else 0
        val isExpired = state == TransportPlanLifecycleState.EXPIRED

        val activeVehicles = vehicles.filter { it.isActive && it.busKey.isNotBlank() }
        val buses = activeVehicles.filter { it.vehicleClass == TransportVehicleClass.BUS }
        val vans = activeVehicles.filter { it.vehicleClass == TransportVehicleClass.VAN }

        val busAlloc = allocateClass(
            vehicles = buses,
            vehicleClass = TransportVehicleClass.BUS,
            effectivePaidSlots = effectiveBusSlots,
            configuredPaidSlotsBeforeExpiry = if (isExpired) configuredBus else 0,
            freeAllowance = TransportPlanConstants.FREE_BUS_ALLOWANCE,
            validUntilMs = if (benefitsActive) validUntil else 0L,
            graceUntilMs = if (benefitsActive) graceUntil else 0L
        )
        val vanAlloc = allocateClass(
            vehicles = vans,
            vehicleClass = TransportVehicleClass.VAN,
            effectivePaidSlots = effectiveVanSlots,
            configuredPaidSlotsBeforeExpiry = if (isExpired) configuredVan else 0,
            freeAllowance = TransportPlanConstants.FREE_VAN_ALLOWANCE,
            validUntilMs = if (benefitsActive) validUntil else 0L,
            graceUntilMs = if (benefitsActive) graceUntil else 0L
        )

        val allEntitlements = LinkedHashMap<String, VehiclePlanEntitlement>(activeVehicles.size)
        busAlloc.entitlements.forEach { allEntitlements[it.busKey] = it }
        vanAlloc.entitlements.forEach { allEntitlements[it.busKey] = it }

        // Inactive vehicles never consume slots; expose a safe FREE non-GPS record if queried.
        vehicles.filterNot { it.isActive }.forEach { inactive ->
            if (inactive.busKey.isNotBlank() && !allEntitlements.containsKey(inactive.busKey)) {
                allEntitlements[inactive.busKey] = VehiclePlanEntitlement(
                    busKey = inactive.busKey,
                    vehicleClass = inactive.vehicleClass,
                    planTier = TransportPlanTier.FREE,
                    gpsAllowed = false,
                    adsRequired = true,
                    planValidUntilMs = 0L,
                    planGraceUntilMs = 0L,
                    planMessageCode = TransportPlanConstants.MSG_NONE,
                    isPinned = inactive.planPinned,
                    pinIgnoredDueToSlotCap = false
                )
            }
        }

        val daysLeft = when (state) {
            TransportPlanLifecycleState.ACTIVE -> {
                val remaining = (validUntil - nowMs).coerceAtLeast(0L)
                ceil(remaining.toDouble() / TransportPlanConstants.DAY_MS.toDouble()).toInt().coerceAtLeast(0)
            }
            else -> 0
        }

        val paidKeys = (busAlloc.paidKeys + vanAlloc.paidKeys)
        val isExpiringSoon = when (state) {
            TransportPlanLifecycleState.IN_GRACE -> paidKeys.isNotEmpty()
            TransportPlanLifecycleState.ACTIVE ->
                paidKeys.isNotEmpty() && (validUntil - nowMs) <= TransportPlanConstants.EXPIRY_WARNING_WINDOW_MS
            else -> false
        }

        return TransportPlanEvaluation(
            state = state,
            busFreeAllowance = TransportPlanConstants.FREE_BUS_ALLOWANCE,
            vanFreeAllowance = TransportPlanConstants.FREE_VAN_ALLOWANCE,
            configuredBusSlots = configuredBus,
            configuredVanSlots = configuredVan,
            effectiveBusSlots = effectiveBusSlots,
            effectiveVanSlots = effectiveVanSlots,
            activeBusCount = buses.size,
            activeVanCount = vans.size,
            busPaidAssignedCount = busAlloc.paidKeys.size,
            vanPaidAssignedCount = vanAlloc.paidKeys.size,
            busOverLimitCount = busAlloc.overLimitKeys.size,
            vanOverLimitCount = vanAlloc.overLimitKeys.size,
            validUntilMs = validUntil,
            graceUntilMs = graceUntil,
            daysLeft = daysLeft,
            isExpiringSoon = isExpiringSoon,
            isCancelledInformational = plan?.isCancelledInformational == true,
            entitlementsByBusKey = allEntitlements,
            ignoredPinBusKeys = busAlloc.ignoredPinKeys + vanAlloc.ignoredPinKeys,
            paidBusKeys = paidKeys,
            overLimitBusKeys = busAlloc.overLimitKeys + vanAlloc.overLimitKeys
        )
    }

    /**
     * Returns the active vehicles that are currently [TransportPlanTier.PAID] and would lose
     * their paid slot (demote to FREE or OVER_LIMIT) if the school's slots changed to
     * ([proposedBusSlots], [proposedVanSlots]).
     */
    fun previewSlotReductionDemotions(
        vehicles: List<TransportVehicleEntitlementInput>,
        currentPlan: TransportPlanDocument?,
        proposedBusSlots: Int,
        proposedVanSlots: Int,
        nowMs: Long
    ): List<TransportVehicleEntitlementInput> {
        val currentEval = evaluate(vehicles, currentPlan, nowMs)
        if (currentEval.paidBusKeys.isEmpty()) return emptyList()
        val syntheticPlan = (currentPlan ?: TransportPlanDocument()).copy(
            busSlots = proposedBusSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS),
            vanSlots = proposedVanSlots.coerceIn(TransportPlanConstants.MIN_PAID_SLOTS, TransportPlanConstants.MAX_PAID_SLOTS),
            validUntilMs = maxOf(currentPlan?.safeValidUntilMs ?: 0L, nowMs + TransportPlanConstants.DAY_MS)
        )
        val proposedEval = evaluate(vehicles, syntheticPlan, nowMs)
        val currentPaid = currentEval.paidBusKeys.toSet()
        val proposedPaid = proposedEval.paidBusKeys.toSet()
        val demotedKeys = currentPaid - proposedPaid
        if (demotedKeys.isEmpty()) return emptyList()
        return vehicles
            .filter { it.isActive && it.busKey in demotedKeys }
            .sortedWith(compareBy<TransportVehicleEntitlementInput>({ it.createdAtMs }, { it.busKey }))
    }

    private data class ClassAllocationResult(
        val entitlements: List<VehiclePlanEntitlement>,
        val paidKeys: List<String>,
        val overLimitKeys: List<String>,
        val ignoredPinKeys: Set<String>
    )

    private fun allocateClass(
        vehicles: List<TransportVehicleEntitlementInput>,
        vehicleClass: TransportVehicleClass,
        effectivePaidSlots: Int,
        configuredPaidSlotsBeforeExpiry: Int,
        freeAllowance: Int,
        validUntilMs: Long,
        graceUntilMs: Long
    ): ClassAllocationResult {
        if (vehicles.isEmpty()) {
            return ClassAllocationResult(emptyList(), emptyList(), emptyList(), emptySet())
        }
        val orderComparator = compareBy<TransportVehicleEntitlementInput>({ it.createdAtMs }, { it.busKey })
        val sortedAll = vehicles.sortedWith(orderComparator)
        val pinned = sortedAll.filter { it.planPinned }
        val unpinned = sortedAll.filterNot { it.planPinned }

        val paidPinned = pinned.take(effectivePaidSlots)
        val overflowPinned = pinned.drop(effectivePaidSlots)
        val remainingPaidSlots = (effectivePaidSlots - paidPinned.size).coerceAtLeast(0)
        val paidUnpinned = unpinned.take(remainingPaidSlots)

        val paidList = paidPinned + paidUnpinned
        val paidKeySet = paidList.map { it.busKey }.toSet()
        val ignoredPinKeys = overflowPinned.map { it.busKey }.toSet()

        // Non-paid vehicles sorted by creation order: oldest get FREE allowance, LAST ADDED get OVER_LIMIT.
        val nonPaidOrdered = sortedAll.filterNot { it.busKey in paidKeySet }
        val freeList = nonPaidOrdered.take(freeAllowance)
        val overLimitList = nonPaidOrdered.drop(freeAllowance)

        // If a paid plan for this class expired, identify which vehicles lost coverage
        // (i.e., were within the prior paid+free capacity before expiry).
        val expiredCoverageCount = if (configuredPaidSlotsBeforeExpiry > 0) {
            configuredPaidSlotsBeforeExpiry + freeAllowance
        } else {
            0
        }
        val expiredAffectedKeys: Set<String> = if (expiredCoverageCount > 0) {
            val wouldHaveBeenPaid = (pinned.take(configuredPaidSlotsBeforeExpiry) +
                unpinned.take((configuredPaidSlotsBeforeExpiry - pinned.size).coerceAtLeast(0)))
                .map { it.busKey }.toSet()
            val wouldHaveBeenFree = sortedAll.filterNot { it.busKey in wouldHaveBeenPaid }
                .take(freeAllowance).map { it.busKey }.toSet()
            wouldHaveBeenPaid + wouldHaveBeenFree
        } else {
            emptySet()
        }

        val out = mutableListOf<VehiclePlanEntitlement>()
        for (v in paidList) {
            out += VehiclePlanEntitlement(
                busKey = v.busKey,
                vehicleClass = vehicleClass,
                planTier = TransportPlanTier.PAID,
                gpsAllowed = true,
                adsRequired = false,
                planValidUntilMs = validUntilMs,
                planGraceUntilMs = graceUntilMs,
                planMessageCode = TransportPlanConstants.MSG_NONE,
                isPinned = v.planPinned,
                pinIgnoredDueToSlotCap = false
            )
        }
        for (v in freeList) {
            val msg = if (v.busKey in expiredAffectedKeys) {
                TransportPlanConstants.MSG_PLAN_EXPIRED
            } else {
                TransportPlanConstants.MSG_NONE
            }
            out += VehiclePlanEntitlement(
                busKey = v.busKey,
                vehicleClass = vehicleClass,
                planTier = TransportPlanTier.FREE,
                gpsAllowed = false,
                adsRequired = true,
                planValidUntilMs = 0L,
                planGraceUntilMs = 0L,
                planMessageCode = msg,
                isPinned = v.planPinned,
                pinIgnoredDueToSlotCap = v.busKey in ignoredPinKeys
            )
        }
        for (v in overLimitList) {
            val msg = if (v.busKey in expiredAffectedKeys) {
                TransportPlanConstants.MSG_PLAN_EXPIRED
            } else {
                TransportPlanConstants.MSG_NOT_IN_PLAN
            }
            out += VehiclePlanEntitlement(
                busKey = v.busKey,
                vehicleClass = vehicleClass,
                planTier = TransportPlanTier.OVER_LIMIT,
                gpsAllowed = false,
                adsRequired = true,
                planValidUntilMs = 0L,
                planGraceUntilMs = 0L,
                planMessageCode = msg,
                isPinned = v.planPinned,
                pinIgnoredDueToSlotCap = v.busKey in ignoredPinKeys
            )
        }

        return ClassAllocationResult(
            entitlements = out,
            paidKeys = paidList.map { it.busKey },
            overLimitKeys = overLimitList.map { it.busKey },
            ignoredPinKeys = ignoredPinKeys
        )
    }
}

package com.example.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * TASK M17 — Public Bus Route Contract v1 (`organisations/{orgId}/busRoutes/{busKey}`).
 *
 * Readable by guardians listed in `busViewers/{busKey}.guardianUids` (`get` only, never `list`)
 * and by school staff with transport/settings/students access.
 *
 * Strict privacy & size contract:
 * - ZERO PII: never contains driver name/phone, conductor name/phone, licence number,
 *   student names/keys, or guardian UIDs.
 * - `shifts` list has at most 2 entries (`MORNING`, `EVENING`).
 * - Each shift has at most 40 stops (`order` 0..99, optional `stopId` <= 64, `name` 1..60,
 *   `timeLabel` "" or "HH:mm", optional `lat` -90..90 & `lng` -180..180 both present or both absent).
 * - Inactive / archived / deleted buses publish `shifts: []` so parents do not see stale stops.
 * - Active buses with 0 stops are skipped (returns `null` from [BusRouteEngine.buildRoute]).
 */
object BusRouteContract {
    const val SCHEMA_VERSION: Int = 1
    const val SHIFT_MORNING: String = "MORNING"
    const val SHIFT_EVENING: String = "EVENING"

    const val MAX_SHIFTS: Int = 2
    const val MAX_STOPS_PER_SHIFT: Int = 40
    const val MAX_BUS_KEY_CHARS: Int = 64
    const val MAX_STOP_ID_CHARS: Int = 64
    const val MAX_STOP_NAME_CHARS: Int = 60
    const val MAX_TIME_LABEL_CHARS: Int = 5
    const val MIN_EPOCH_MS: Long = 1_577_836_800_000L // 2020-01-01T00:00:00Z
    const val MAX_DOCUMENT_BYTES: Int = 45_000

    val VALID_VEHICLE_CLASSES: Set<String> = setOf("BUS", "VAN")
    val VALID_SHIFTS: Set<String> = setOf(SHIFT_MORNING, SHIFT_EVENING)
    val TIME_LABEL_REGEX: Regex = Regex("^$|^([01][0-9]|2[0-3]):[0-5][0-9]$")
    val SAFE_ID_REGEX: Regex = Regex("^[a-zA-Z0-9_\\-]{1,64}$")

    val REQUIRED_TOP_LEVEL_KEYS: Set<String> = setOf(
        "schemaVersion",
        "orgId",
        "busKey",
        "vehicleClass",
        "shifts",
        "updatedAtMs"
    )
    val OPTIONAL_TOP_LEVEL_KEYS: Set<String> = setOf("truncated")
    val ALLOWED_TOP_LEVEL_KEYS: Set<String> = REQUIRED_TOP_LEVEL_KEYS + OPTIONAL_TOP_LEVEL_KEYS
    val ALLOWED_SHIFT_KEYS: Set<String> = setOf("shift", "stops")
    val ALLOWED_STOP_KEYS: Set<String> = setOf("order", "stopId", "name", "timeLabel", "lat", "lng")

    val FORBIDDEN_KEYS: Set<String> = setOf(
        "driverName",
        "driverPhone",
        "conductorName",
        "conductorPhone",
        "driverLicenceNo",
        "licenceNo",
        "licenseNo",
        "phone",
        "mobile",
        "students",
        "childKey",
        "childKeys",
        "childName",
        "guardianUids",
        "guardianPhone",
        "guardianName",
        "ownerContractorName",
        "ownerContractorPhone",
        "monthlyFeeRs",
        "monthlyRentRs"
    )
}

enum class BusRouteTrigger(
    val labelEn: String,
    val labelHi: String
) {
    ROUTE_SAVED("Route / stops saved", "रूट / स्टॉप सहेजे गए"),
    ROUTE_TOGGLED("Bus active status changed", "बस सक्रिय स्थिति बदली"),
    ROUTE_DELETED("Bus removed", "बस हटाई गई"),
    MANUAL_SYNC("Manual sync", "मैन्युअल सिंक");

    fun label(isHindi: Boolean): String = com.example.domain.i18n.suiteUiStr(isHindi, labelHi, labelEn)
}

data class BusRouteStopItem(
    val order: Int,
    val stopId: String? = null,
    val name: String,
    val timeLabel: String = "",
    val lat: Double? = null,
    val lng: Double? = null
) {
    fun toMap(): Map<String, Any> {
        val cleanName = ChildSummarySanitizer.sanitizeFreeText(
            name,
            BusRouteContract.MAX_STOP_NAME_CHARS
        ).ifBlank {
            ChildSummarySanitizer.safeTruncate(
                name.trim(),
                BusRouteContract.MAX_STOP_NAME_CHARS,
                addEllipsis = false
            ).ifBlank { "Stop" }
        }
        val cleanTime = BusSummarySanitizer.normalizeTimeHHmm(timeLabel) ?: ""
        return linkedMapOf<String, Any>(
            "order" to order.coerceIn(0, 99),
            "name" to cleanName,
            "timeLabel" to cleanTime
        ).apply {
            val cleanStopId = stopId?.trim()?.take(BusRouteContract.MAX_STOP_ID_CHARS).orEmpty()
            if (cleanStopId.isNotEmpty()) {
                put("stopId", cleanStopId)
            }
            if (StopLocationParser.isValidCoordinatePair(lat, lng)) {
                put("lat", lat!!)
                put("lng", lng!!)
            }
        }
    }
}

data class BusRouteShiftItem(
    val shift: String,
    val stops: List<BusRouteStopItem> = emptyList()
) {
    fun toMap(): Map<String, Any> {
        val cleanShift = shift.trim().uppercase(Locale.US)
            .takeIf { it in BusRouteContract.VALID_SHIFTS }
            ?: BusRouteContract.SHIFT_MORNING
        return linkedMapOf(
            "shift" to cleanShift,
            "stops" to stops.take(BusRouteContract.MAX_STOPS_PER_SHIFT).map { it.toMap() }
        )
    }
}

data class BuiltBusRoute(
    val busKey: String,
    val orgId: String,
    val vehicleClass: String,
    val shifts: List<BusRouteShiftItem>,
    val updatedAtMs: Long,
    val truncated: Boolean,
    val routeHash: String,
    val estimatedBytes: Int,
    val payload: Map<String, Any>
)

object BusRouteEngine {

    /**
     * Builds the public `organisations/{orgId}/busRoutes/{busKey}` document for a [TransportRouteRecord].
     *
     * Rules:
     * - Returns `null` when [orgId] or [route.id] is blank, OR when the bus is ACTIVE with 0 stops.
     * - When `!route.active`, returns a valid route doc with `shifts: []` so parents no longer see stale stops.
     * - When `route.active` with `>= 1` stops:
     *   - `MORNING` shift lists stops in declared order (1..N, max 40) with their `pickupTime` (`HH:mm` or `""`).
     *   - `EVENING` shift lists stops in reverse order (1..N, max 40) with `timeLabel = ""` (drop time unset).
     *   - Sets `truncated = true` if `route.stops.size > 40`.
     */
    fun buildRoute(
        orgId: String,
        route: TransportRouteRecord,
        nowMs: Long
    ): BuiltBusRoute? {
        val cleanOrgId = orgId.trim()
        val cleanBusKey = route.id.trim().take(BusRouteContract.MAX_BUS_KEY_CHARS)
        if (cleanOrgId.isEmpty() || cleanBusKey.isEmpty()) return null

        val vehicleClass = TransportPlanEngine.classifyVehicleClass(route.vehicleType).wireValue
        val safeNowMs = nowMs.coerceAtLeast(BusRouteContract.MIN_EPOCH_MS)

        if (!route.active) {
            return assembleDocument(
                orgId = cleanOrgId,
                busKey = cleanBusKey,
                vehicleClass = vehicleClass,
                shifts = emptyList(),
                updatedAtMs = safeNowMs,
                truncated = false
            )
        }

        val validStops = route.stops.filter { it.stopName.isNotBlank() }
        if (validStops.isEmpty()) return null

        val wasTruncated = validStops.size > BusRouteContract.MAX_STOPS_PER_SHIFT
        val cappedForward = validStops.take(BusRouteContract.MAX_STOPS_PER_SHIFT)

        val morningStops = cappedForward.mapIndexed { idx, stop ->
            val hasCoords = StopLocationParser.isValidCoordinatePair(stop.lat, stop.lng)
            BusRouteStopItem(
                order = idx + 1,
                stopId = stop.stopId.trim().take(BusRouteContract.MAX_STOP_ID_CHARS).takeIf { it.isNotEmpty() },
                name = stop.stopName,
                timeLabel = BusSummarySanitizer.normalizeTimeHHmm(stop.pickupTime) ?: "",
                lat = if (hasCoords) stop.lat else null,
                lng = if (hasCoords) stop.lng else null
            )
        }

        val eveningStops = cappedForward.asReversed().mapIndexed { idx, stop ->
            val hasCoords = StopLocationParser.isValidCoordinatePair(stop.lat, stop.lng)
            BusRouteStopItem(
                order = idx + 1,
                stopId = stop.stopId.trim().take(BusRouteContract.MAX_STOP_ID_CHARS).takeIf { it.isNotEmpty() },
                name = stop.stopName,
                timeLabel = "",
                lat = if (hasCoords) stop.lat else null,
                lng = if (hasCoords) stop.lng else null
            )
        }

        val shifts = listOf(
            BusRouteShiftItem(shift = BusRouteContract.SHIFT_MORNING, stops = morningStops),
            BusRouteShiftItem(shift = BusRouteContract.SHIFT_EVENING, stops = eveningStops)
        )

        return assembleDocument(
            orgId = cleanOrgId,
            busKey = cleanBusKey,
            vehicleClass = vehicleClass,
            shifts = shifts,
            updatedAtMs = safeNowMs,
            truncated = wasTruncated
        )
    }

    /**
     * Builds an empty (`shifts: []`) public bus route document used when a bus is archived or deleted.
     */
    fun buildEmptyRoute(
        orgId: String,
        busKey: String,
        vehicleType: String = "Bus",
        nowMs: Long
    ): BuiltBusRoute? {
        val cleanOrgId = orgId.trim()
        val cleanBusKey = busKey.trim().take(BusRouteContract.MAX_BUS_KEY_CHARS)
        if (cleanOrgId.isEmpty() || cleanBusKey.isEmpty()) return null
        val vehicleClass = TransportPlanEngine.classifyVehicleClass(vehicleType).wireValue
        return assembleDocument(
            orgId = cleanOrgId,
            busKey = cleanBusKey,
            vehicleClass = vehicleClass,
            shifts = emptyList(),
            updatedAtMs = nowMs.coerceAtLeast(BusRouteContract.MIN_EPOCH_MS),
            truncated = false
        )
    }

    private fun assembleDocument(
        orgId: String,
        busKey: String,
        vehicleClass: String,
        shifts: List<BusRouteShiftItem>,
        updatedAtMs: Long,
        truncated: Boolean
    ): BuiltBusRoute {
        val shiftMaps = shifts.take(BusRouteContract.MAX_SHIFTS).map { it.toMap() }
        val payload = linkedMapOf<String, Any>(
            "schemaVersion" to BusRouteContract.SCHEMA_VERSION,
            "orgId" to orgId,
            "busKey" to busKey,
            "vehicleClass" to vehicleClass,
            "shifts" to shiftMaps,
            "updatedAtMs" to updatedAtMs
        ).apply {
            if (truncated) {
                put("truncated", true)
            }
        }
        val hashInput = LinkedHashMap<String, Any>(payload).apply {
            remove("updatedAtMs")
        }
        val routeHash = computeStableHash(hashInput)
        val estimatedBytes = ChildSummaryEngine.estimateUtf8DocumentBytes(payload)
        return BuiltBusRoute(
            busKey = busKey,
            orgId = orgId,
            vehicleClass = vehicleClass,
            shifts = shifts,
            updatedAtMs = updatedAtMs,
            truncated = truncated,
            routeHash = routeHash,
            estimatedBytes = estimatedBytes,
            payload = payload
        )
    }

    internal fun computeStableHash(map: Map<String, Any>): String {
        val sb = StringBuilder(256)
        appendCanonical(sb, map)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sb.toString().toByteArray(StandardCharsets.UTF_8))
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            hex.append(String.format(Locale.US, "%02x", b))
        }
        return hex.toString()
    }

    private fun appendCanonical(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Map<*, *> -> {
                sb.append('{')
                val sortedKeys = value.keys.mapNotNull { it as? String }.sorted()
                sortedKeys.forEachIndexed { idx, key ->
                    if (idx > 0) sb.append(',')
                    sb.append('"').append(key).append("\":")
                    appendCanonical(sb, value[key])
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                value.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(',')
                    appendCanonical(sb, item)
                }
                sb.append(']')
            }
            is String -> sb.append('"').append(value).append('"')
            else -> sb.append(value.toString())
        }
    }
}

/**
 * Local schema validator mirroring `firestore.rules` `match /busRoutes/{I}` (`N0`, `N1`, `N2`).
 */
object BusRouteLocalSchemaValidator {

    data class ValidationResult(
        val valid: Boolean,
        val failureReasonEn: String = "",
        val failureReasonHi: String = ""
    )

    fun validate(
        orgId: String,
        busKey: String,
        payload: Map<String, Any>
    ): ValidationResult {
        val keys = payload.keys
        val missing = BusRouteContract.REQUIRED_TOP_LEVEL_KEYS - keys
        if (missing.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Missing required busRoute keys: ${missing.sorted().joinToString(", ")}",
                failureReasonHi = "busRoute में आवश्यक फ़ील्ड अनुपस्थित हैं: ${missing.sorted().joinToString(", ")}"
            )
        }
        val extra = keys - BusRouteContract.ALLOWED_TOP_LEVEL_KEYS
        if (extra.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Disallowed busRoute top-level keys: ${extra.sorted().joinToString(", ")}",
                failureReasonHi = "busRoute में अमान्य फ़ील्ड: ${extra.sorted().joinToString(", ")}"
            )
        }
        val forbidden = findForbiddenKeys(payload)
        if (forbidden.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Forbidden PII keys in busRoute: ${forbidden.sorted().joinToString(", ")}",
                failureReasonHi = "busRoute में प्रतिबंधित PII फ़ील्ड: ${forbidden.sorted().joinToString(", ")}"
            )
        }
        if ((payload["schemaVersion"] as? Number)?.toLong() != BusRouteContract.SCHEMA_VERSION.toLong()) {
            return ValidationResult(false, "schemaVersion must be 1", "schemaVersion 1 होना चाहिए")
        }
        if (payload["orgId"] != orgId) {
            return ValidationResult(false, "orgId mismatch", "orgId मेल नहीं खाता")
        }
        if (payload["busKey"] != busKey || !BusRouteContract.SAFE_ID_REGEX.matches(busKey)) {
            return ValidationResult(false, "Invalid busKey", "अमान्य busKey")
        }
        val vehicleClass = payload["vehicleClass"] as? String
        if (vehicleClass !in BusRouteContract.VALID_VEHICLE_CLASSES) {
            return ValidationResult(false, "vehicleClass must be BUS or VAN", "vehicleClass BUS या VAN होना चाहिए")
        }
        val updatedAtMs = (payload["updatedAtMs"] as? Number)?.toLong() ?: 0L
        if (updatedAtMs < BusRouteContract.MIN_EPOCH_MS) {
            return ValidationResult(false, "updatedAtMs out of range", "updatedAtMs अमान्य है")
        }
        if ("truncated" in payload && payload["truncated"] !is Boolean) {
            return ValidationResult(false, "truncated must be boolean", "truncated बूलियन होना चाहिए")
        }
        val shifts = payload["shifts"] as? List<*>
            ?: return ValidationResult(false, "shifts must be a list", "shifts एक सूची होनी चाहिए")
        if (shifts.size > BusRouteContract.MAX_SHIFTS) {
            return ValidationResult(false, "shifts exceeds ${BusRouteContract.MAX_SHIFTS}", "shifts सीमा से अधिक है")
        }
        for ((sIdx, shiftRaw) in shifts.withIndex()) {
            val shiftMap = shiftRaw as? Map<*, *>
                ?: return ValidationResult(false, "shifts[$sIdx] must be a map", "shifts[$sIdx] अमान्य है")
            val shiftKeys = shiftMap.keys.mapNotNull { it as? String }.toSet()
            if (shiftKeys != BusRouteContract.ALLOWED_SHIFT_KEYS) {
                return ValidationResult(false, "shifts[$sIdx] keys invalid", "shifts[$sIdx] फ़ील्ड अमान्य हैं")
            }
            val shiftName = shiftMap["shift"] as? String
            if (shiftName !in BusRouteContract.VALID_SHIFTS) {
                return ValidationResult(false, "shifts[$sIdx].shift must be MORNING or EVENING", "shift अमान्य है")
            }
            val stops = shiftMap["stops"] as? List<*>
                ?: return ValidationResult(false, "shifts[$sIdx].stops must be a list", "stops सूची होनी चाहिए")
            if (stops.size > BusRouteContract.MAX_STOPS_PER_SHIFT) {
                return ValidationResult(
                    false,
                    "shifts[$sIdx].stops (${stops.size}) exceeds ${BusRouteContract.MAX_STOPS_PER_SHIFT}",
                    "stops सीमा से अधिक हैं"
                )
            }
            for ((stIdx, stopRaw) in stops.withIndex()) {
                val st = stopRaw as? Map<*, *>
                    ?: return ValidationResult(false, "stops[$stIdx] must be a map", "stops[$stIdx] अमान्य है")
                val stKeys = st.keys.mapNotNull { it as? String }.toSet()
                val extraSt = stKeys - BusRouteContract.ALLOWED_STOP_KEYS
                if (extraSt.isNotEmpty()) {
                    return ValidationResult(
                        false,
                        "Disallowed stop keys: ${extraSt.sorted().joinToString(", ")}",
                        "स्टॉप में अमान्य फ़ील्ड"
                    )
                }
                val order = (st["order"] as? Number)?.toInt() ?: -1
                val name = st["name"] as? String
                val timeLabel = st["timeLabel"] as? String
                if (order !in 0..99 || name.isNullOrBlank() || name.length > BusRouteContract.MAX_STOP_NAME_CHARS) {
                    return ValidationResult(false, "Invalid stop order/name at [$stIdx]", "स्टॉप क्रम या नाम अमान्य है")
                }
                if (timeLabel == null || !BusRouteContract.TIME_LABEL_REGEX.matches(timeLabel)) {
                    return ValidationResult(false, "Invalid timeLabel '$timeLabel' at [$stIdx]", "अमान्य समय प्रारूप")
                }
                if ("stopId" in st) {
                    val stopId = st["stopId"] as? String
                    if (stopId == null || stopId.length > BusRouteContract.MAX_STOP_ID_CHARS) {
                        return ValidationResult(false, "Invalid stopId at [$stIdx]", "अमान्य stopId")
                    }
                }
                val hasLat = "lat" in st
                val hasLng = "lng" in st
                if (hasLat != hasLng) {
                    return ValidationResult(false, "lat and lng must both be present or both absent", "lat और lng दोनों एक साथ होने चाहिए")
                }
                if (hasLat && hasLng) {
                    val lat = (st["lat"] as? Number)?.toDouble()
                    val lng = (st["lng"] as? Number)?.toDouble()
                    if (!StopLocationParser.isValidCoordinatePair(lat, lng)) {
                        return ValidationResult(false, "lat/lng out of range at [$stIdx]", "अमान्य निर्देशांक")
                    }
                }
            }
        }
        val bytes = ChildSummaryEngine.estimateUtf8DocumentBytes(payload)
        if (bytes > BusRouteContract.MAX_DOCUMENT_BYTES) {
            return ValidationResult(false, "busRoute size ($bytes B) exceeds cap", "busRoute आकार सीमा से अधिक है")
        }
        return ValidationResult(valid = true)
    }

    private fun findForbiddenKeys(value: Any?, acc: MutableSet<String> = LinkedHashSet()): Set<String> {
        when (value) {
            is Map<*, *> -> {
                for ((k, v) in value) {
                    val key = k as? String ?: continue
                    if (key in BusRouteContract.FORBIDDEN_KEYS) acc.add(key)
                    findForbiddenKeys(v, acc)
                }
            }
            is List<*> -> value.forEach { findForbiddenKeys(it, acc) }
        }
        return acc
    }
}

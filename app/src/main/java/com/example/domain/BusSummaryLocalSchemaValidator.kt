package com.example.domain

/**
 * Local schema validator verifying that a [BuiltBusSummary.payload] satisfies every invariant
 * enforced by `firestore.rules` (`busSummaries/{busKey}`) before sending over the network.
 *
 * Extracted from `BusSummaryEngine.kt` to keep each domain file modular and under 1,200 lines.
 */
object BusSummaryLocalSchemaValidator {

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
        val missing = BusSummaryContract.REQUIRED_TOP_LEVEL_KEYS - keys
        if (missing.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Missing required busSummary keys: ${missing.sorted().joinToString(", ")}",
                failureReasonHi = "busSummary में आवश्यक फ़ील्ड अनुपस्थित हैं: ${missing.sorted().joinToString(", ")}"
            )
        }
        val extra = keys - BusSummaryContract.ALLOWED_TOP_LEVEL_KEYS
        if (extra.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Disallowed top-level keys in busSummary: ${extra.sorted().joinToString(", ")}",
                failureReasonHi = "busSummary में अमान्य फ़ील्ड: ${extra.sorted().joinToString(", ")}"
            )
        }
        val allKeys = BusSummarySanitizer.collectAllKeys(payload)
        val forbiddenFound = allKeys.intersect(BusSummaryContract.FORBIDDEN_KEYS)
        if (forbiddenFound.isNotEmpty()) {
            return ValidationResult(
                valid = false,
                failureReasonEn = "Forbidden PII keys found in busSummary: ${forbiddenFound.sorted().joinToString(", ")}",
                failureReasonHi = "busSummary में प्रतिबंधित फ़ील्ड पाए गए: ${forbiddenFound.sorted().joinToString(", ")}"
            )
        }
        if ((payload["schemaVersion"] as? Number)?.toInt() != BusSummaryContract.SCHEMA_VERSION) {
            return ValidationResult(false, "schemaVersion must be 1", "schemaVersion 1 होना चाहिए")
        }
        if (payload["orgId"] != orgId) {
            return ValidationResult(false, "orgId mismatch", "orgId मेल नहीं खाता")
        }
        if (payload["busKey"] != busKey) {
            return ValidationResult(false, "busKey mismatch", "busKey मेल नहीं खाता")
        }
        val schoolId = payload["schoolId"] as? String
        if (schoolId.isNullOrBlank()) {
            return ValidationResult(false, "schoolId is blank", "schoolId खाली है")
        }
        val busName = payload["busName"] as? String
        if (busName.isNullOrBlank() || busName.length > BusSummaryContract.MAX_BUS_NAME_CHARS) {
            return ValidationResult(false, "busName must be 1..80 chars", "busName 1..80 अक्षरों का होना चाहिए")
        }
        val busNumber = payload["busNumber"] as? String
        if (busNumber == null || busNumber.length > BusSummaryContract.MAX_BUS_NUMBER_CHARS) {
            return ValidationResult(false, "busNumber must be 0..40 chars", "busNumber 0..40 अक्षरों का होना चाहिए")
        }
        val status = payload["status"] as? String
        if (status !in BusSummaryContract.VALID_STATUSES) {
            return ValidationResult(false, "Invalid status: $status", "अमान्य स्थिति: $status")
        }
        val drivers = payload["driverUids"] as? List<*>
        if (drivers == null || drivers.size > BusSummaryContract.MAX_DRIVERS_PER_BUS) {
            return ValidationResult(false, "driverUids must be a list of at most 2 UIDs", "driverUids में अधिकतम 2 UID हो सकते हैं")
        }
        val updatedAtMs = (payload["updatedAtMs"] as? Number)?.toLong() ?: 0L
        val publishedAtMs = (payload["publishedAtMs"] as? Number)?.toLong() ?: 0L
        if (updatedAtMs < BusSummaryContract.MIN_EPOCH_MS || publishedAtMs < BusSummaryContract.MIN_EPOCH_MS) {
            return ValidationResult(false, "Timestamps must be >= 2020-01-01", "टाइमस्टैम्प >= 2020-01-01 होना चाहिए")
        }
        val summaryHash = payload["summaryHash"] as? String
        if (summaryHash.isNullOrBlank() || summaryHash.length !in 16..128) {
            return ValidationResult(false, "Invalid summaryHash", "अमान्य summaryHash")
        }
        if (payload["truncated"] !is Boolean) {
            return ValidationResult(false, "truncated must be Boolean", "truncated बूलियन होना चाहिए")
        }
        val routes = payload["routes"] as? List<*>
            ?: return ValidationResult(false, "routes must be a List", "routes सूची होनी चाहिए")
        if (routes.size > BusSummaryContract.MAX_ROUTES_PER_BUS) {
            return ValidationResult(false, "routes exceeds cap of 2", "routes सीमा 2 से अधिक है")
        }
        var totalStops = 0
        var totalStudents = 0
        for (routeObj in routes) {
            val rMap = routeObj as? Map<*, *>
                ?: return ValidationResult(false, "route item must be a Map", "route आइटम Map होना चाहिए")
            val rKeys = rMap.keys.mapNotNull { it as? String }.toSet()
            if ((rKeys - BusSummaryContract.ALLOWED_ROUTE_KEYS).isNotEmpty()) {
                return ValidationResult(false, "Disallowed keys in route", "route में अमान्य फ़ील्ड")
            }
            val shift = rMap["shift"] as? String
            if (shift !in BusSummaryContract.VALID_SHIFTS) {
                return ValidationResult(false, "Invalid route shift: $shift", "अमान्य रूट शिफ्ट: $shift")
            }
            val stops = rMap["stops"] as? List<*>
                ?: return ValidationResult(false, "route.stops must be a List", "route.stops सूची होनी चाहिए")
            totalStops += stops.size
            for (stopObj in stops) {
                val sMap = stopObj as? Map<*, *>
                    ?: return ValidationResult(false, "stop item must be a Map", "stop आइटम Map होना चाहिए")
                val sKeys = sMap.keys.mapNotNull { it as? String }.toSet()
                if ((sKeys - BusSummaryContract.ALLOWED_STOP_KEYS).isNotEmpty()) {
                    return ValidationResult(false, "Disallowed keys in stop", "stop में अमान्य फ़ील्ड")
                }
                val hasLat = "lat" in sMap
                val hasLng = "lng" in sMap
                if (hasLat != hasLng) {
                    return ValidationResult(false, "Stop lat and lng must both be present or both omitted", "स्टॉप lat और lng दोनों एक साथ होने चाहिए")
                }
                if (hasLat) {
                    val latVal = (sMap["lat"] as? Number)?.toDouble()
                    val lngVal = (sMap["lng"] as? Number)?.toDouble()
                    if (!StopLocationParser.isValidCoordinatePair(latVal, lngVal)) {
                        return ValidationResult(false, "Invalid stop lat/lng coordinates", "अमान्य स्टॉप निर्देशांक")
                    }
                }
                val students = sMap["students"] as? List<*>
                    ?: return ValidationResult(false, "stop.students must be a List", "stop.students सूची होनी चाहिए")
                totalStudents += students.size
                for (stuObj in students) {
                    val stMap = stuObj as? Map<*, *>
                        ?: return ValidationResult(false, "student item must be a Map", "student आइटम Map होना चाहिए")
                    val stKeys = stMap.keys.mapNotNull { it as? String }.toSet()
                    if ((stKeys - BusSummaryContract.ALLOWED_STUDENT_KEYS).isNotEmpty()) {
                        return ValidationResult(false, "Disallowed keys in bus student item", "छात्र आइटम में अमान्य फ़ील्ड")
                    }
                }
            }
        }
        if (totalStops > BusSummaryContract.MAX_STOPS_PER_BUS) {
            return ValidationResult(false, "Total stops ($totalStops) exceeds 40", "कुल स्टॉप ($totalStops) सीमा 40 से अधिक हैं")
        }
        if (totalStudents > BusSummaryContract.MAX_STUDENTS_PER_BUS) {
            return ValidationResult(false, "Total students ($totalStudents) exceeds 60", "कुल छात्र ($totalStudents) सीमा 60 से अधिक हैं")
        }
        if ("vehicleChecks" in payload) {
            val vc = payload["vehicleChecks"] as? Map<*, *>
                ?: return ValidationResult(false, "vehicleChecks must be a Map", "vehicleChecks Map होना चाहिए")
            val vcKeys = vc.keys.mapNotNull { it as? String }.toSet()
            if ((vcKeys - BusSummaryContract.ALLOWED_VEHICLE_CHECK_KEYS).isNotEmpty()) {
                return ValidationResult(false, "Disallowed keys in vehicleChecks", "vehicleChecks में अमान्य फ़ील्ड")
            }
        }
        if ("childKeys" in payload) {
            val ck = payload["childKeys"] as? List<*>
                ?: return ValidationResult(false, "childKeys must be a List", "childKeys सूची होनी चाहिए")
            if (ck.size > BusSummaryContract.MAX_CHILD_KEYS_PER_BUS) {
                return ValidationResult(
                    false,
                    "childKeys (${ck.size}) exceeds cap of ${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS}",
                    "childKeys सीमा ${BusSummaryContract.MAX_CHILD_KEYS_PER_BUS} से अधिक है"
                )
            }
            for (item in ck) {
                val s = item as? String
                if (s == null || s.length !in 1..BusSummaryContract.MAX_CHILD_KEY_CHARS) {
                    return ValidationResult(false, "Every childKey must be a 1..64 char String", "प्रत्येक childKey 1..64 अक्षरों का होना चाहिए")
                }
            }
        }
        if ("childKeysTruncated" in payload && payload["childKeysTruncated"] !is Boolean) {
            return ValidationResult(false, "childKeysTruncated must be Boolean", "childKeysTruncated बूलियन होना चाहिए")
        }
        val presentPlanKeys = keys.intersect(BusSummaryContract.PLAN_OPTIONAL_KEYS)
        if (presentPlanKeys.isNotEmpty()) {
            if (presentPlanKeys.size != BusSummaryContract.PLAN_OPTIONAL_KEYS.size) {
                return ValidationResult(
                    false,
                    "All 8 transport plan fields must be present together when publishing plan metadata",
                    "परिवहन प्लान के सभी 8 फ़ील्ड एक साथ होने चाहिए"
                )
            }
            val vc = payload["vehicleClass"] as? String
            if (vc !in setOf("BUS", "VAN")) {
                return ValidationResult(false, "Invalid vehicleClass: $vc", "अमान्य vehicleClass: $vc")
            }
            val tier = payload["planTier"] as? String
            if (tier !in setOf("PAID", "FREE", "OVER_LIMIT")) {
                return ValidationResult(false, "Invalid planTier: $tier", "अमान्य planTier: $tier")
            }
            val gps = payload["gpsAllowed"] as? Boolean
                ?: return ValidationResult(false, "gpsAllowed must be Boolean", "gpsAllowed बूलियन होना चाहिए")
            val ads = payload["adsRequired"] as? Boolean
                ?: return ValidationResult(false, "adsRequired must be Boolean", "adsRequired बूलियन होना चाहिए")
            val validUntil = (payload["planValidUntilMs"] as? Number)?.toLong() ?: -1L
            val graceUntil = (payload["planGraceUntilMs"] as? Number)?.toLong() ?: -1L
            val msgCode = payload["planMessageCode"] as? String
            val planPubAt = (payload["planPublishedAtMs"] as? Number)?.toLong() ?: -1L
            if (msgCode == null || msgCode !in TransportPlanConstants.ALLOWED_MESSAGE_CODES) {
                return ValidationResult(false, "Invalid planMessageCode: $msgCode", "अमान्य planMessageCode")
            }
            if (planPubAt < BusSummaryContract.MIN_EPOCH_MS) {
                return ValidationResult(false, "planPublishedAtMs must be >= 2020-01-01", "अमान्य planPublishedAtMs")
            }
            if (tier == "PAID") {
                if (!gps || ads || validUntil <= 0L || graceUntil < validUntil) {
                    return ValidationResult(
                        false,
                        "PAID tier requires gpsAllowed=true, adsRequired=false, planValidUntilMs>0, planGraceUntilMs>=planValidUntilMs",
                        "PAID प्लान के फ़ील्ड असंगत हैं"
                    )
                }
            } else {
                if (gps || !ads || validUntil != 0L || graceUntil != 0L) {
                    return ValidationResult(
                        false,
                        "Non-PAID tier requires gpsAllowed=false, adsRequired=true, planValidUntilMs=0, planGraceUntilMs=0",
                        "FREE/OVER_LIMIT प्लान के फ़ील्ड असंगत हैं"
                    )
                }
            }
        }
        val bytes = BusSummaryEngine.estimateUtf8Bytes(payload)
        if (bytes >= BusSummaryContract.MAX_DOCUMENT_BYTES) {
            return ValidationResult(false, "busSummary payload ($bytes B) exceeds 90,000 B cap", "busSummary आकार ($bytes B) सीमा से अधिक है")
        }
        return ValidationResult(valid = true)
    }
}

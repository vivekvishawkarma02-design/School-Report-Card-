package com.example.domain

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import java.util.Locale

/**
 * TASK D7a — Driver Data Contract v1.1: Typed models & contract constants for `busSummaries/{busKey}`.
 *
 * Extracted from `BusSummaryEngine.kt` to keep domain files modular and well under 1,200 lines.
 *
 * Document path: `organisations/{orgId}/busSummaries/{busKey}` (`busKey` = stable `TransportRouteRecord.id`).
 * - Read-only for linked active `DRIVER` / `HELPER` crew (`uid in driverUids` while `status == "ACTIVE"`).
 * - Hard caps: <= 2 routes, <= 40 stops total, <= 60 embedded stop-student cards,
 *   <= 120 `childKeys` (raised from 60 in D7a for big buses), <= 2 `driverUids`, < 90,000 B UTF-8.
 */
object BusSummaryContract {
    const val SCHEMA_VERSION: Int = 1
    const val STATUS_ACTIVE: String = "ACTIVE"
    const val STATUS_INACTIVE: String = "INACTIVE"

    const val SHIFT_MORNING: String = "MORNING"
    const val SHIFT_EVENING: String = "EVENING"
    const val SHIFT_BOTH: String = "BOTH"

    const val MAX_DRIVERS_PER_BUS: Int = 2
    const val MAX_ROUTES_PER_BUS: Int = 2
    const val MAX_STOPS_PER_BUS: Int = 40
    const val MAX_STUDENTS_PER_BUS: Int = 60
    const val MAX_CHILD_KEYS_PER_BUS: Int = 120
    const val MAX_CHILD_KEY_CHARS: Int = 64
    const val MAX_DOCUMENT_BYTES: Int = 90_000

    const val MAX_SCHOOL_NAME_CHARS: Int = 120
    const val MAX_BUS_NAME_CHARS: Int = 80
    const val MAX_BUS_NUMBER_CHARS: Int = 40
    const val MAX_ROUTE_NAME_CHARS: Int = 80
    const val MAX_STOP_NAME_CHARS: Int = 80
    const val MAX_CHILD_NAME_CHARS: Int = 80
    const val MAX_CLASS_NAME_CHARS: Int = 40
    const val MAX_SECTION_CHARS: Int = 16

    const val MIN_EPOCH_MS: Long = 1_577_836_800_000L // 2020-01-01T00:00:00Z

    val VALID_STATUSES: Set<String> = setOf(STATUS_ACTIVE, STATUS_INACTIVE)
    val VALID_SHIFTS: Set<String> = setOf(SHIFT_MORNING, SHIFT_EVENING, SHIFT_BOTH)

    val REQUIRED_TOP_LEVEL_KEYS: Set<String> = setOf(
        "schemaVersion",
        "orgId",
        "schoolId",
        "schoolDisplayName",
        "busKey",
        "busName",
        "busNumber",
        "driverUids",
        "status",
        "updatedAtMs",
        "publishedAtMs",
        "summaryHash",
        "truncated",
        "routes"
    )

    val PLAN_OPTIONAL_KEYS: Set<String> = setOf(
        "vehicleClass",
        "planTier",
        "gpsAllowed",
        "adsRequired",
        "planValidUntilMs",
        "planGraceUntilMs",
        "planMessageCode",
        "planPublishedAtMs"
    )

    val OPTIONAL_TOP_LEVEL_KEYS: Set<String> = setOf(
        "vehicleChecks",
        "lastLinkCode",
        "childKeys",
        "childKeysTruncated"
    ) + PLAN_OPTIONAL_KEYS

    val ALLOWED_TOP_LEVEL_KEYS: Set<String> = REQUIRED_TOP_LEVEL_KEYS + OPTIONAL_TOP_LEVEL_KEYS
    val ALLOWED_ROUTE_KEYS: Set<String> = setOf("routeName", "shift", "stops")
    val ALLOWED_STOP_KEYS: Set<String> = setOf("order", "stopName", "plannedTime", "students", "lat", "lng")
    val ALLOWED_STUDENT_KEYS: Set<String> = setOf(
        "childKey",
        "childName",
        "className",
        "section",
        "rollNo",
        "photoUrl",
        "guardianCount"
    )
    val ALLOWED_VEHICLE_CHECK_KEYS: Set<String> = setOf(
        "insuranceExpiry",
        "fitnessExpiry",
        "pucExpiry",
        "permitExpiry"
    )

    /**
     * Explicit list of forbidden keys that MUST NEVER appear at any nesting depth inside `busSummaries`.
     */
    val FORBIDDEN_KEYS: Set<String> = setOf(
        "phone",
        "mobile",
        "secondMobile",
        "driverPhone",
        "conductorPhone",
        "guardianPhone",
        "guardianMobile",
        "guardianName",
        "fatherName",
        "motherName",
        "address",
        "aadhaar",
        "aadhaarLast4",
        "pan",
        "driverLicenceNo",
        "licenceNo",
        "licenseNo",
        "documentNumber",
        "photoBase64",
        "fees",
        "totalDue",
        "marks",
        "results",
        "attendance",
        "salary",
        "netSalary",
        "guardianUids",
        "guardianPhones",
        // Never publish prices, invoices, or billing/plan request financials to driver docs
        "priceRs",
        "busSlotPriceRs",
        "vanSlotPriceRs",
        "monthlyPriceRs",
        "totalPriceRs",
        "estimatedPriceRs",
        "contactPhone"
    )
}

// =============================================================================
// TYPED BUS SUMMARY MODELS
// =============================================================================

data class BusSummaryStudentItem(
    val childKey: String,
    val childName: String,
    val className: String,
    val section: String,
    val rollNo: Int? = null,
    val photoUrl: String? = null,
    val guardianCount: Int? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "childKey" to childKey.trim().take(128),
        "childName" to ChildSummarySanitizer.safeTruncate(
            childName.trim(),
            BusSummaryContract.MAX_CHILD_NAME_CHARS
        ).ifBlank { "Student" },
        "className" to ChildSummarySanitizer.safeTruncate(
            className.trim(),
            BusSummaryContract.MAX_CLASS_NAME_CHARS,
            addEllipsis = false
        ),
        "section" to ChildSummarySanitizer.safeTruncate(
            section.trim(),
            BusSummaryContract.MAX_SECTION_CHARS,
            addEllipsis = false
        )
    ).apply {
        if (rollNo != null && rollNo > 0) {
            put("rollNo", rollNo.coerceAtMost(99_999))
        }
        val cleanPhoto = ChildSummarySanitizer.sanitizePhotoUrl(photoUrl)
        if (!cleanPhoto.isNullOrEmpty()) {
            put("photoUrl", cleanPhoto)
        }
        if (guardianCount != null && guardianCount >= 0) {
            put("guardianCount", guardianCount.coerceIn(0, ChildSummaryContract.MAX_GUARDIANS_PER_CHILD))
        }
    }
}

data class BusSummaryStopItem(
    val order: Int,
    val stopName: String,
    val plannedTime: String? = null,
    val students: List<BusSummaryStudentItem> = emptyList(),
    val lat: Double? = null,
    val lng: Double? = null
) {
    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>(
        "order" to order.coerceIn(0, 999),
        "stopName" to ChildSummarySanitizer.safeTruncate(
            stopName.trim(),
            BusSummaryContract.MAX_STOP_NAME_CHARS
        ).ifBlank { "Stop" },
        "students" to students.map { it.toMap() }
    ).apply {
        val cleanTime = BusSummarySanitizer.normalizeTimeHHmm(plannedTime)
        if (!cleanTime.isNullOrEmpty()) {
            put("plannedTime", cleanTime)
        }
        if (StopLocationParser.isValidCoordinatePair(lat, lng)) {
            put("lat", lat!!)
            put("lng", lng!!)
        }
    }
}

data class BusSummaryRouteItem(
    val routeName: String,
    val shift: String = BusSummaryContract.SHIFT_BOTH,
    val stops: List<BusSummaryStopItem> = emptyList()
) {
    fun toMap(): Map<String, Any> {
        val normalizedShift = shift.trim().uppercase(Locale.US)
            .takeIf { it in BusSummaryContract.VALID_SHIFTS }
            ?: BusSummaryContract.SHIFT_BOTH
        return linkedMapOf(
            "routeName" to ChildSummarySanitizer.safeTruncate(
                routeName.trim(),
                BusSummaryContract.MAX_ROUTE_NAME_CHARS
            ).ifBlank { "Route" },
            "shift" to normalizedShift,
            "stops" to stops.map { it.toMap() }
        )
    }
}

data class BusSummaryVehicleChecks(
    val insuranceExpiry: String? = null,
    val fitnessExpiry: String? = null,
    val pucExpiry: String? = null,
    val permitExpiry: String? = null
) {
    val isEmpty: Boolean
        get() = insuranceExpiry.isNullOrBlank() &&
            fitnessExpiry.isNullOrBlank() &&
            pucExpiry.isNullOrBlank() &&
            permitExpiry.isNullOrBlank()

    fun toMap(): Map<String, Any> = linkedMapOf<String, Any>().apply {
        BusSummarySanitizer.cleanIsoDateOrNull(insuranceExpiry)?.let { put("insuranceExpiry", it) }
        BusSummarySanitizer.cleanIsoDateOrNull(fitnessExpiry)?.let { put("fitnessExpiry", it) }
        BusSummarySanitizer.cleanIsoDateOrNull(pucExpiry)?.let { put("pucExpiry", it) }
        BusSummarySanitizer.cleanIsoDateOrNull(permitExpiry)?.let { put("permitExpiry", it) }
    }
}

/**
 * Optional explicit multi-route override for callers with separate Morning/Evening runs on the same bus.
 */
data class BusSummaryRouteSpec(
    val routeName: String,
    val shift: String = BusSummaryContract.SHIFT_BOTH,
    val stops: List<TransportStop> = emptyList(),
    val assignedStudents: List<StudentEntity> = emptyList()
)

data class BusSummaryBuildInput(
    val orgId: String,
    val schoolDocId: String,
    val school: SchoolEntity?,
    val route: TransportRouteRecord,
    val allSchoolStudents: List<StudentEntity> = emptyList(),
    val studentDocIdByLongId: Map<Long, String> = emptyMap(),
    val certificates: List<SchoolCertificateRecord> = emptyList(),
    val vehicleDocuments: List<TransportVehicleDocumentRecord> = emptyList(),
    val existingDriverUids: List<String> = emptyList(),
    val existingPhotoUrlByChildKey: Map<String, String> = emptyMap(),
    val suppressPhotoChildKeys: Set<String> = emptySet(),
    val guardianCountByChildKey: Map<String, Int> = emptyMap(),
    val explicitRouteSpecs: List<BusSummaryRouteSpec> = emptyList(),
    val forceInactive: Boolean = false,
    val nowMs: Long = System.currentTimeMillis(),
    val maxDocumentBytes: Int = BusSummaryContract.MAX_DOCUMENT_BYTES,
    val vehicleEntitlement: VehiclePlanEntitlement? = null,
    val activeSession: String = "",
    val filterByActiveSession: Boolean = false
)

data class BuiltBusSummary(
    val busKey: String,
    val orgId: String,
    val schoolId: String,
    val status: String,
    val summaryHash: String,
    val truncated: Boolean,
    val estimatedBytes: Int,
    val routeCount: Int,
    val stopCount: Int,
    val studentCount: Int,
    val payload: Map<String, Any>,
    val childKeys: List<String> = emptyList(),
    val childKeysTruncated: Boolean = false
)

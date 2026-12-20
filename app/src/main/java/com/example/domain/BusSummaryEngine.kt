package com.example.domain

import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * TASK M10 / D7a — Driver Data Contract v1.1: Pure Kotlin Bus Summary Builder & Sanitizer.
 *
 * Typed models & [BusSummaryContract] live in `BusSummaryModelsAndContract.kt`, and local
 * schema validation lives in `BusSummaryLocalSchemaValidator.kt`.
 */
object BusSummarySanitizer {
    private val HHMM_24_REGEX = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")
    private val HHMM_12_REGEX = Regex("""(?i)^(\d{1,2}):([0-5]\d)\s*(AM|PM)$""")
    private val ISO_DATE_REGEX = Regex("""^\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$""")

    /**
     * Normalizes valid time strings ("7:30", "07:30", "07:30 AM", "2:15 PM") to strict 24h `"HH:mm"`.
     * Returns null for blank or unparseable values so invalid strings are omitted cleanly.
     */
    fun normalizeTimeHHmm(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val m24 = HHMM_24_REGEX.matchEntire(trimmed)
        if (m24 != null) {
            val h = m24.groupValues[1].toInt()
            val m = m24.groupValues[2].toInt()
            return String.format(Locale.US, "%02d:%02d", h, m)
        }
        val m12 = HHMM_12_REGEX.matchEntire(trimmed)
        if (m12 != null) {
            val h12 = m12.groupValues[1].toIntOrNull() ?: return null
            val m = m12.groupValues[2].toIntOrNull() ?: return null
            if (h12 !in 1..12) return null
            val ampm = m12.groupValues[3].uppercase(Locale.US)
            val h24 = when {
                ampm == "AM" && h12 == 12 -> 0
                ampm == "PM" && h12 != 12 -> h12 + 12
                else -> h12
            }
            return String.format(Locale.US, "%02d:%02d", h24, m)
        }
        return null
    }

    /** Validates strict ISO `yyyy-MM-dd` date; returns null otherwise. */
    fun cleanIsoDateOrNull(raw: String?): String? {
        val clean = raw?.trim()?.take(10).orEmpty()
        if (clean.length != 10 || !ISO_DATE_REGEX.matches(clean)) return null
        return if (CurriculumDateMath.isValidIsoDate(clean)) clean else null
    }

    /**
     * Recursively strips any key outside the strict allow-list so forbidden fields can NEVER leak.
     */
    fun enforceAllowList(raw: Map<String, Any>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            if (k !in BusSummaryContract.ALLOWED_TOP_LEVEL_KEYS) continue
            when (k) {
                "routes" -> {
                    val routes = (v as? List<*>).orEmpty()
                        .take(BusSummaryContract.MAX_ROUTES_PER_BUS)
                        .mapNotNull { item -> (item as? Map<*, *>)?.let { filterRouteMap(it) } }
                    out[k] = routes
                }
                "vehicleChecks" -> {
                    val m = v as? Map<*, *> ?: continue
                    val filtered = filterFlatMap(m, BusSummaryContract.ALLOWED_VEHICLE_CHECK_KEYS)
                    if (filtered.isNotEmpty()) out[k] = filtered
                }
                "childKeys" -> {
                    val keys = (v as? List<*>).orEmpty()
                        .mapNotNull { item ->
                            (item as? String)?.trim()?.takeIf { s ->
                                s.length in 1..BusSummaryContract.MAX_CHILD_KEY_CHARS
                            }
                        }
                        .distinct()
                        .sorted()
                        .take(BusSummaryContract.MAX_CHILD_KEYS_PER_BUS)
                    out[k] = keys
                }
                "childKeysTruncated" -> {
                    if (v is Boolean) out[k] = v
                }
                else -> out[k] = v
            }
        }
        return out
    }

    private fun filterRouteMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in BusSummaryContract.ALLOWED_ROUTE_KEYS || v == null) continue
            if (key == "stops") {
                val stops = (v as? List<*>).orEmpty().mapNotNull { item ->
                    (item as? Map<*, *>)?.let { filterStopMap(it) }
                }
                out[key] = stops
            } else {
                out[key] = v
            }
        }
        return out
    }

    private fun filterStopMap(raw: Map<*, *>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key !in BusSummaryContract.ALLOWED_STOP_KEYS || v == null) continue
            if (key == "students") {
                val students = (v as? List<*>).orEmpty().mapNotNull { item ->
                    (item as? Map<*, *>)?.let { filterFlatMap(it, BusSummaryContract.ALLOWED_STUDENT_KEYS) }
                }
                out[key] = students
            } else {
                out[key] = v
            }
        }
        return out
    }

    private fun filterFlatMap(raw: Map<*, *>, allowed: Set<String>): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        for ((k, v) in raw) {
            val key = k as? String ?: continue
            if (key in allowed && v != null) {
                out[key] = v
            }
        }
        return out
    }

    /**
     * Recursively collects every map key present in [payload] (for unit & property test assertions).
     */
    fun collectAllKeys(value: Any?): Set<String> {
        val keys = LinkedHashSet<String>()
        fun walk(v: Any?) {
            when (v) {
                is Map<*, *> -> {
                    for ((k, child) in v) {
                        if (k is String) keys.add(k)
                        walk(child)
                    }
                }
                is List<*> -> {
                    for (item in v) walk(item)
                }
            }
        }
        walk(value)
        return keys
    }
}

// =============================================================================
// BUS SUMMARY ENGINE (PURE KOTLIN)
// =============================================================================

object BusSummaryEngine {

    /**
     * Builds a sanitized, capped, size-bounded, hash-stamped `busSummaries/{busKey}` document.
     */
    fun buildSummary(input: BusSummaryBuildInput): BuiltBusSummary {
        val safeNowMs = input.nowMs.coerceAtLeast(BusSummaryContract.MIN_EPOCH_MS)
        val busKey = input.route.id.trim().ifBlank { "bus_unknown" }
        val status = if (input.forceInactive || !input.route.active) {
            BusSummaryContract.STATUS_INACTIVE
        } else {
            BusSummaryContract.STATUS_ACTIVE
        }

        val schoolDisplayName = ChildSummarySanitizer.sanitizeFreeText(
            input.school?.name?.ifBlank { "School" } ?: "School",
            BusSummaryContract.MAX_SCHOOL_NAME_CHARS
        ).ifBlank { "School" }

        val busName = ChildSummarySanitizer.sanitizeFreeText(
            input.route.routeName.ifBlank { busKey },
            BusSummaryContract.MAX_BUS_NAME_CHARS
        ).ifBlank {
            ChildSummarySanitizer.safeTruncate(busKey, BusSummaryContract.MAX_BUS_NAME_CHARS, addEllipsis = false)
        }

        val busNumber = ChildSummarySanitizer.sanitizeFreeText(
            input.route.vehicleNumber,
            BusSummaryContract.MAX_BUS_NUMBER_CHARS
        )

        val cleanDriverUids = input.existingDriverUids
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(BusSummaryContract.MAX_DRIVERS_PER_BUS)

        // Filter to active students eligible for this bus (NEVER LEFT / ARCHIVED / TC-issued).
        // When D6-1 flag `promotion_continuity_v2_enabled` is ON, callers set filterByActiveSession=true
        // so promoted students (old ACTIVE + new ACTIVE) are not double-counted across sessions.
        val sessionFilter = if (input.filterByActiveSession) input.activeSession.trim() else ""
        val activeTransportStudents = input.allSchoolStudents.filter { st ->
            if (!st.usesTransport) return@filter false
            if (sessionFilter.isNotEmpty() && !st.session.trim().equals(sessionFilter, ignoreCase = true)) {
                return@filter false
            }
            val docId = input.studentDocIdByLongId[st.id] ?: st.id.toString()
            StudentLifecycle.isActive(
                student = st,
                studentDocId = docId,
                schoolDocId = input.schoolDocId,
                certificates = input.certificates
            )
        }

        val routeSpecs: List<BusSummaryRouteSpec> = if (input.explicitRouteSpecs.isNotEmpty()) {
            if (sessionFilter.isNotEmpty()) {
                input.explicitRouteSpecs.map { spec ->
                    spec.copy(
                        assignedStudents = spec.assignedStudents.filter { st ->
                            st.session.trim().equals(sessionFilter, ignoreCase = true)
                        }
                    )
                }
            } else {
                input.explicitRouteSpecs
            }
        } else {
            val matchedStudents = activeTransportStudents.filter { st ->
                studentBelongsToRoute(st, input.route)
            }
            listOf(
                BusSummaryRouteSpec(
                    routeName = input.route.routeName.ifBlank { busName },
                    shift = BusSummaryContract.SHIFT_BOTH,
                    stops = input.route.stops,
                    assignedStudents = matchedStudents
                )
            )
        }

        var truncated = false
        val cappedSpecs = if (routeSpecs.size > BusSummaryContract.MAX_ROUTES_PER_BUS) {
            truncated = true
            routeSpecs.take(BusSummaryContract.MAX_ROUTES_PER_BUS)
        } else {
            routeSpecs
        }

        var remainingStopsBudget = BusSummaryContract.MAX_STOPS_PER_BUS
        var remainingStudentsBudget = BusSummaryContract.MAX_STUDENTS_PER_BUS

        val builtRoutes = mutableListOf<BusSummaryRouteItem>()
        for (spec in cappedSpecs) {
            val routeResult = buildSingleRoute(
                spec = spec,
                studentDocIdByLongId = input.studentDocIdByLongId,
                schoolDocId = input.schoolDocId,
                certificates = input.certificates,
                existingPhotoUrlByChildKey = input.existingPhotoUrlByChildKey,
                suppressPhotoChildKeys = input.suppressPhotoChildKeys,
                guardianCountByChildKey = input.guardianCountByChildKey,
                remainingStopsBudget = remainingStopsBudget,
                remainingStudentsBudget = remainingStudentsBudget
            )
            if (routeResult.wasTruncated) truncated = true
            remainingStopsBudget = (remainingStopsBudget - routeResult.route.stops.size).coerceAtLeast(0)
            val usedStudents = routeResult.route.stops.sumOf { it.students.size }
            remainingStudentsBudget = (remainingStudentsBudget - usedStudents).coerceAtLeast(0)
            builtRoutes += routeResult.route
        }

        // D7a: Sorted unique allow-list of ACTIVE transport student doc IDs on this bus (cap 120).
        // Used by firestore.rules (`childBusStatus/{childKey}_{yyyyMMdd}` and `_{M|E}`) to authorise boarding marks.
        val allEligibleChildKeys = routeSpecs.asSequence()
            .flatMap { it.assignedStudents.asSequence() }
            .filter { it.usesTransport }
            .mapNotNull { st ->
                val childKey = (input.studentDocIdByLongId[st.id] ?: st.id.toString()).trim()
                if (childKey.isEmpty() || childKey.length > BusSummaryContract.MAX_CHILD_KEY_CHARS) {
                    return@mapNotNull null
                }
                val isActive = StudentLifecycle.isActive(
                    student = st,
                    studentDocId = childKey,
                    schoolDocId = input.schoolDocId,
                    certificates = input.certificates
                )
                if (isActive) childKey else null
            }
            .distinct()
            .sorted()
            .toList()
        var workingChildKeysTruncated = allEligibleChildKeys.size > BusSummaryContract.MAX_CHILD_KEYS_PER_BUS
        var workingChildKeys = allEligibleChildKeys.take(BusSummaryContract.MAX_CHILD_KEYS_PER_BUS)

        val vehicleChecks = buildVehicleChecks(
            route = input.route,
            vehicleDocuments = input.vehicleDocuments
        )
        val effectiveEntitlement = input.vehicleEntitlement ?: VehiclePlanEntitlement(
            busKey = busKey,
            vehicleClass = TransportPlanEngine.classifyVehicleClass(input.route.vehicleType),
            planTier = TransportPlanTier.FREE,
            gpsAllowed = false,
            adsRequired = true,
            planValidUntilMs = 0L,
            planGraceUntilMs = 0L,
            planMessageCode = TransportPlanConstants.MSG_NONE
        )

        var workingRoutes = builtRoutes.toList()
        var currentPayload = assemblePayload(
            orgId = input.orgId,
            schoolDocId = input.schoolDocId,
            schoolDisplayName = schoolDisplayName,
            busKey = busKey,
            busName = busName,
            busNumber = busNumber,
            driverUids = cleanDriverUids,
            status = status,
            nowMs = safeNowMs,
            truncated = truncated,
            routes = workingRoutes,
            vehicleChecks = vehicleChecks,
            childKeys = workingChildKeys,
            childKeysTruncated = workingChildKeysTruncated,
            entitlement = effectiveEntitlement
        )

        var estimatedBytes = estimateUtf8Bytes(currentPayload)
        val byteLimit = input.maxDocumentBytes.coerceAtLeast(2_048)
        // Reserve room for `"summaryHash":"<64-hex>"` (~80 bytes) stamped after trimming.
        val preHashBudget = (byteLimit - 96).coerceAtLeast(1_536)

        // Progressive size trimming to stay strictly < maxDocumentBytes (90 KB)
        if (estimatedBytes >= preHashBudget) {
            truncated = true
            // Step 1: drop optional photoUrl fields first (preserves every student & stop)
            workingRoutes = stripStudentPhotos(workingRoutes)
            currentPayload = assemblePayload(
                orgId = input.orgId,
                schoolDocId = input.schoolDocId,
                schoolDisplayName = schoolDisplayName,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                driverUids = cleanDriverUids,
                status = status,
                nowMs = safeNowMs,
                truncated = true,
                routes = workingRoutes,
                vehicleChecks = vehicleChecks,
                childKeys = workingChildKeys,
                childKeysTruncated = workingChildKeysTruncated,
                entitlement = effectiveEntitlement
            )
            estimatedBytes = estimateUtf8Bytes(currentPayload)
        }

        // Step 2: trim trailing students from the last stops until strictly under budget
        var safetyIterations = 0
        while (estimatedBytes >= preHashBudget && safetyIterations < 200) {
            safetyIterations++
            val trimmed = trimLastStudentOrStop(workingRoutes) ?: break
            workingRoutes = trimmed
            truncated = true
            currentPayload = assemblePayload(
                orgId = input.orgId,
                schoolDocId = input.schoolDocId,
                schoolDisplayName = schoolDisplayName,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                driverUids = cleanDriverUids,
                status = status,
                nowMs = safeNowMs,
                truncated = true,
                routes = workingRoutes,
                vehicleChecks = vehicleChecks,
                childKeys = workingChildKeys,
                childKeysTruncated = workingChildKeysTruncated,
                entitlement = effectiveEntitlement
            )
            estimatedBytes = estimateUtf8Bytes(currentPayload)
        }

        // Step 3 (last resort under ultra-tight budgets): trim trailing childKeys if still over budget
        while (estimatedBytes >= preHashBudget && workingChildKeys.isNotEmpty()) {
            workingChildKeys = workingChildKeys.dropLast(1)
            workingChildKeysTruncated = true
            truncated = true
            currentPayload = assemblePayload(
                orgId = input.orgId,
                schoolDocId = input.schoolDocId,
                schoolDisplayName = schoolDisplayName,
                busKey = busKey,
                busName = busName,
                busNumber = busNumber,
                driverUids = cleanDriverUids,
                status = status,
                nowMs = safeNowMs,
                truncated = true,
                routes = workingRoutes,
                vehicleChecks = vehicleChecks,
                childKeys = workingChildKeys,
                childKeysTruncated = workingChildKeysTruncated,
                entitlement = effectiveEntitlement
            )
            estimatedBytes = estimateUtf8Bytes(currentPayload)
        }

        val sanitizedPayload = BusSummarySanitizer.enforceAllowList(currentPayload)
        val finalHash = computeSummaryHash(sanitizedPayload)
        val finalPayload = LinkedHashMap<String, Any>(sanitizedPayload).apply {
            put("summaryHash", finalHash)
        }
        val finalBytes = estimateUtf8Bytes(finalPayload)

        val totalStops = workingRoutes.sumOf { it.stops.size }
        val totalStudents = workingRoutes.sumOf { r -> r.stops.sumOf { it.students.size } }

        return BuiltBusSummary(
            busKey = busKey,
            orgId = input.orgId.trim(),
            schoolId = input.schoolDocId.trim(),
            status = status,
            summaryHash = finalHash,
            truncated = truncated,
            estimatedBytes = finalBytes,
            routeCount = workingRoutes.size,
            stopCount = totalStops,
            studentCount = totalStudents,
            payload = finalPayload,
            childKeys = workingChildKeys,
            childKeysTruncated = workingChildKeysTruncated
        )
    }

    private data class BuiltSingleRouteResult(
        val route: BusSummaryRouteItem,
        val wasTruncated: Boolean
    )

    private fun buildSingleRoute(
        spec: BusSummaryRouteSpec,
        studentDocIdByLongId: Map<Long, String>,
        schoolDocId: String,
        certificates: List<SchoolCertificateRecord>,
        existingPhotoUrlByChildKey: Map<String, String>,
        suppressPhotoChildKeys: Set<String>,
        guardianCountByChildKey: Map<String, Int>,
        remainingStopsBudget: Int,
        remainingStudentsBudget: Int
    ): BuiltSingleRouteResult {
        var wasTruncated = false

        // Filter spec students strictly to active transport riders & deduplicate by childKey
        val activeUniqueStudents = LinkedHashMap<String, StudentEntity>()
        for (st in spec.assignedStudents) {
            if (!st.usesTransport) continue
            val childKey = (studentDocIdByLongId[st.id] ?: st.id.toString()).trim()
            if (childKey.isEmpty() || childKey in activeUniqueStudents) continue
            val isActive = StudentLifecycle.isActive(
                student = st,
                studentDocId = childKey,
                schoolDocId = schoolDocId,
                certificates = certificates
            )
            if (!isActive) continue
            activeUniqueStudents[childKey] = st
        }

        // Order students deterministically by class, section, rollNo, name, childKey
        val orderedStudents = activeUniqueStudents.entries.sortedWith(
            compareBy<Map.Entry<String, StudentEntity>> { it.value.className.lowercase(Locale.US) }
                .thenBy { it.value.section.lowercase(Locale.US) }
                .thenBy { if (it.value.rollNo > 0) it.value.rollNo else Int.MAX_VALUE }
                .thenBy { it.value.name.lowercase(Locale.US) }
                .thenBy { it.key }
        )

        // Assign each student to their matching stop (by stopId first, then stopName case-insensitive)
        val cleanStops = spec.stops.filter { it.stopName.isNotBlank() }
        val studentsByStopIndex = LinkedHashMap<Int, MutableList<Pair<String, StudentEntity>>>()
        cleanStops.indices.forEach { idx -> studentsByStopIndex[idx] = mutableListOf() }
        val unassignedStopStudents = mutableListOf<Pair<String, StudentEntity>>()

        for ((childKey, st) in orderedStudents) {
            val matchedIndex = cleanStops.indexOfFirst { stop ->
                (st.transportStopId.isNotBlank() && stop.stopId.equals(st.transportStopId, ignoreCase = true)) ||
                    (st.transportStopName.isNotBlank() && stop.stopName.equals(st.transportStopName.trim(), ignoreCase = true))
            }
            if (matchedIndex >= 0) {
                studentsByStopIndex.getValue(matchedIndex).add(childKey to st)
            } else {
                unassignedStopStudents.add(childKey to st)
            }
        }

        // Build ordered stop entries (1-based order)
        data class RawStopHolder(
            val order: Int,
            val stopName: String,
            val plannedTime: String?,
            val lat: Double?,
            val lng: Double?,
            val students: List<Pair<String, StudentEntity>>
        )

        val allRawStops = mutableListOf<RawStopHolder>()
        cleanStops.forEachIndexed { idx, stop ->
            val hasValidCoords = StopLocationParser.isValidCoordinatePair(stop.lat, stop.lng)
            allRawStops += RawStopHolder(
                order = idx + 1,
                stopName = stop.stopName,
                plannedTime = BusSummarySanitizer.normalizeTimeHHmm(stop.pickupTime),
                lat = if (hasValidCoords) stop.lat else null,
                lng = if (hasValidCoords) stop.lng else null,
                students = studentsByStopIndex[idx].orEmpty()
            )
        }
        if (unassignedStopStudents.isNotEmpty()) {
            allRawStops += RawStopHolder(
                order = cleanStops.size + 1,
                stopName = "Unassigned Stop",
                plannedTime = null,
                lat = null,
                lng = null,
                students = unassignedStopStudents
            )
        }

        // Apply bus-wide stop cap and student cap
        val cappedStops = if (allRawStops.size > remainingStopsBudget) {
            wasTruncated = true
            allRawStops.take(remainingStopsBudget)
        } else {
            allRawStops
        }

        var studentsLeft = remainingStudentsBudget
        val finalStops = cappedStops.map { rawStop ->
            val takenPairs = if (rawStop.students.size > studentsLeft) {
                wasTruncated = true
                rawStop.students.take(studentsLeft.coerceAtLeast(0))
            } else {
                rawStop.students
            }
            studentsLeft = (studentsLeft - takenPairs.size).coerceAtLeast(0)

            val studentItems = takenPairs.map { (childKey, st) ->
                val photoAllowed = childKey !in suppressPhotoChildKeys
                val photoUrl = if (photoAllowed) {
                    ChildSummarySanitizer.sanitizePhotoUrl(existingPhotoUrlByChildKey[childKey])
                } else {
                    null
                }
                val cleanName = ChildSummarySanitizer.sanitizeFreeText(
                    st.name,
                    BusSummaryContract.MAX_CHILD_NAME_CHARS
                ).ifBlank {
                    ChildSummarySanitizer.safeTruncate(st.name.trim(), BusSummaryContract.MAX_CHILD_NAME_CHARS)
                        .ifBlank { "Student" }
                }
                val cleanClass = ChildSummarySanitizer.sanitizeFreeText(
                    st.className,
                    BusSummaryContract.MAX_CLASS_NAME_CHARS
                ).ifBlank {
                    ChildSummarySanitizer.safeTruncate(st.className.trim(), BusSummaryContract.MAX_CLASS_NAME_CHARS, addEllipsis = false)
                }
                val cleanSection = ChildSummarySanitizer.safeTruncate(
                    st.section.trim(),
                    BusSummaryContract.MAX_SECTION_CHARS,
                    addEllipsis = false
                )
                BusSummaryStudentItem(
                    childKey = childKey,
                    childName = cleanName,
                    className = cleanClass,
                    section = cleanSection,
                    rollNo = st.rollNo.takeIf { it > 0 },
                    photoUrl = photoUrl,
                    guardianCount = guardianCountByChildKey[childKey]?.coerceIn(0, ChildSummaryContract.MAX_GUARDIANS_PER_CHILD)
                )
            }

            val cleanStopName = ChildSummarySanitizer.sanitizeFreeText(
                rawStop.stopName,
                BusSummaryContract.MAX_STOP_NAME_CHARS
            ).ifBlank {
                ChildSummarySanitizer.safeTruncate(rawStop.stopName.trim(), BusSummaryContract.MAX_STOP_NAME_CHARS)
                    .ifBlank { "Stop ${rawStop.order}" }
            }

            BusSummaryStopItem(
                order = rawStop.order,
                stopName = cleanStopName,
                plannedTime = rawStop.plannedTime,
                students = studentItems,
                lat = rawStop.lat,
                lng = rawStop.lng
            )
        }

        val cleanRouteName = ChildSummarySanitizer.sanitizeFreeText(
            spec.routeName,
            BusSummaryContract.MAX_ROUTE_NAME_CHARS
        ).ifBlank {
            ChildSummarySanitizer.safeTruncate(spec.routeName.trim(), BusSummaryContract.MAX_ROUTE_NAME_CHARS)
                .ifBlank { "Route" }
        }

        return BuiltSingleRouteResult(
            route = BusSummaryRouteItem(
                routeName = cleanRouteName,
                shift = spec.shift,
                stops = finalStops
            ),
            wasTruncated = wasTruncated
        )
    }

    private fun studentBelongsToRoute(student: StudentEntity, route: TransportRouteRecord): Boolean {
        if (student.transportRouteId.isNotBlank() && route.id.isNotBlank()) {
            if (student.transportRouteId.equals(route.id, ignoreCase = true)) return true
            // When student has an explicit different routeId, do not match by routeName alone
            return false
        }
        return student.transportRouteName.isNotBlank() &&
            route.routeName.isNotBlank() &&
            student.transportRouteName.trim().equals(route.routeName.trim(), ignoreCase = true)
    }

    /**
     * Extracts ONLY ISO expiry dates (`yyyy-MM-dd`) for Insurance, Fitness, PUC, Permit.
     * NEVER copies documentNumber, photoBase64, notes, or driver licence numbers.
     */
    private fun buildVehicleChecks(
        route: TransportRouteRecord,
        vehicleDocuments: List<TransportVehicleDocumentRecord>
    ): BusSummaryVehicleChecks? {
        if (vehicleDocuments.isEmpty()) return null
        val routeVehicleNorm = route.vehicleNumber.trim()
        val matchingDocs = vehicleDocuments.filter { doc ->
            val schoolMatches = route.schoolId.isBlank() || doc.schoolId.isBlank() || doc.schoolId == route.schoolId
            if (!schoolMatches) return@filter false
            val idMatches = doc.routeId.isNotBlank() && route.id.isNotBlank() && doc.routeId == route.id
            val vehicleMatches = doc.routeId.isBlank() &&
                routeVehicleNorm.isNotBlank() &&
                doc.vehicleNumber.trim().equals(routeVehicleNorm, ignoreCase = true)
            idMatches || vehicleMatches
        }
        if (matchingDocs.isEmpty()) return null

        fun latestExpiryFor(type: VehicleDocumentType): String? =
            matchingDocs
                .filter { it.docType == type }
                .mapNotNull { BusSummarySanitizer.cleanIsoDateOrNull(it.expiryDateIso) }
                .maxOrNull()

        val checks = BusSummaryVehicleChecks(
            insuranceExpiry = latestExpiryFor(VehicleDocumentType.INSURANCE),
            fitnessExpiry = latestExpiryFor(VehicleDocumentType.FITNESS),
            pucExpiry = latestExpiryFor(VehicleDocumentType.PUC),
            permitExpiry = latestExpiryFor(VehicleDocumentType.PERMIT)
        )
        return checks.takeUnless { it.isEmpty }
    }

    private fun assemblePayload(
        orgId: String,
        schoolDocId: String,
        schoolDisplayName: String,
        busKey: String,
        busName: String,
        busNumber: String,
        driverUids: List<String>,
        status: String,
        nowMs: Long,
        truncated: Boolean,
        routes: List<BusSummaryRouteItem>,
        vehicleChecks: BusSummaryVehicleChecks?,
        childKeys: List<String>,
        childKeysTruncated: Boolean,
        entitlement: VehiclePlanEntitlement
    ): Map<String, Any> = linkedMapOf<String, Any>(
        "schemaVersion" to BusSummaryContract.SCHEMA_VERSION,
        "orgId" to orgId.trim(),
        "schoolId" to schoolDocId.trim(),
        "schoolDisplayName" to schoolDisplayName,
        "busKey" to busKey,
        "busName" to busName,
        "busNumber" to busNumber,
        "driverUids" to driverUids,
        "status" to status,
        "updatedAtMs" to nowMs,
        "publishedAtMs" to nowMs,
        "summaryHash" to "",
        "truncated" to truncated,
        "routes" to routes.map { it.toMap() },
        "childKeys" to childKeys,
        "vehicleClass" to entitlement.vehicleClass.wireValue,
        "planTier" to entitlement.planTier.wireValue,
        "gpsAllowed" to entitlement.gpsAllowed,
        "adsRequired" to entitlement.adsRequired,
        "planValidUntilMs" to entitlement.planValidUntilMs,
        "planGraceUntilMs" to entitlement.planGraceUntilMs,
        "planMessageCode" to entitlement.planMessageCode,
        "planPublishedAtMs" to nowMs
    ).apply {
        if (childKeysTruncated) {
            put("childKeysTruncated", true)
        }
        if (vehicleChecks != null && !vehicleChecks.isEmpty) {
            val map = vehicleChecks.toMap()
            if (map.isNotEmpty()) put("vehicleChecks", map)
        }
    }

    private fun stripStudentPhotos(routes: List<BusSummaryRouteItem>): List<BusSummaryRouteItem> =
        routes.map { r ->
            r.copy(
                stops = r.stops.map { s ->
                    s.copy(students = s.students.map { st -> st.copy(photoUrl = null) })
                }
            )
        }

    private fun trimLastStudentOrStop(routes: List<BusSummaryRouteItem>): List<BusSummaryRouteItem>? {
        val mutableRoutes = routes.toMutableList()
        // First try dropping the last student from the last non-empty stop
        for (ri in mutableRoutes.indices.reversed()) {
            val r = mutableRoutes[ri]
            val stops = r.stops.toMutableList()
            for (si in stops.indices.reversed()) {
                val s = stops[si]
                if (s.students.isNotEmpty()) {
                    stops[si] = s.copy(students = s.students.dropLast(1))
                    mutableRoutes[ri] = r.copy(stops = stops)
                    return mutableRoutes
                }
            }
        }
        // Next drop the last stop from the last non-empty route
        for (ri in mutableRoutes.indices.reversed()) {
            val r = mutableRoutes[ri]
            if (r.stops.isNotEmpty()) {
                mutableRoutes[ri] = r.copy(stops = r.stops.dropLast(1))
                return mutableRoutes
            }
        }
        return null
    }

    /**
     * Computes a deterministic SHA-256 hex digest over the semantic payload, excluding
     * volatile sync/link metadata (`updatedAtMs`, `publishedAtMs`, `summaryHash`, `driverUids`, `lastLinkCode`)
     * so unchanged bus data never triggers redundant Firestore writes.
     */
    fun computeSummaryHash(payload: Map<String, Any>): String {
        val semantic = LinkedHashMap<String, Any>()
        val volatileKeys = setOf(
            "updatedAtMs",
            "publishedAtMs",
            "planPublishedAtMs",
            "summaryHash",
            "driverUids",
            "lastLinkCode"
        )
        for ((k, v) in payload) {
            if (k !in volatileKeys) semantic[k] = v
        }
        val sb = StringBuilder(512)
        appendCanonical(sb, semantic)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sb.toString().toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Conservative UTF-8 byte estimator (canonical JSON UTF-8 bytes + small Firestore field overhead).
     */
    fun estimateUtf8Bytes(payload: Map<String, Any>): Int {
        val sb = StringBuilder(512)
        appendCanonical(sb, payload)
        return sb.toString().toByteArray(StandardCharsets.UTF_8).size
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
            is String -> {
                sb.append('"').append(value).append('"')
            }
            else -> sb.append(value.toString())
        }
    }
}

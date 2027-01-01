package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.BuiltBusRoute
import com.example.domain.BuiltBusSummary
import com.example.domain.BuiltBusViewers
import com.example.domain.BusRouteEngine
import com.example.domain.BusRouteTrigger
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryTrigger
import com.example.domain.BusViewerBuildInput
import com.example.domain.BusViewerEngine
import com.example.domain.BusViewerTrigger
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.DriverBridgeAccessPolicy
import com.example.domain.DriverLinkCodeRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportVehicleDocumentRecord
import com.example.domain.VehicleDocumentType
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

/**
 * TASK M10 — ViewModel bridge connecting SchoolViewModel transport/student mutations and
 * the Driver Link UI to [BusSummaryEngine], [BusSummaryPublisher], and [DriverLinkRepository].
 *
 * Kept in its own dedicated file so `SchoolViewModel.kt` and `ExamsStockTransportViewModelExtensions.kt`
 * stay compact and modular.
 */

fun SchoolViewModel.buildBusSummarySnapshot(
    route: TransportRouteRecord,
    schoolDocId: String,
    state: SchoolUiState = uiState.value,
    nowMs: Long = System.currentTimeMillis(),
    forceInactive: Boolean = false
): BuiltBusSummary {
    val school = state.schools.firstOrNull { state.schoolDocIdByLongId[it.id] == schoolDocId }
        ?: state.activeSchool
    val schoolLongId = school.id
    val v2SessionFilterEnabled = com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()
    val activeSession = state.activeOrg?.settings?.currentSession?.ifBlank { state.settings.currentSession }
        ?: state.settings.currentSession
    val schoolStudents = state.allStudents.filter { st ->
        st.schoolId == schoolLongId && (
            !v2SessionFilterEnabled || activeSession.isBlank() ||
                st.session.trim().equals(activeSession.trim(), ignoreCase = true)
            )
    }

    val privacyProfile = state.privacyProfileForSchool(schoolDocId)
    val purposes = privacyProfile.consentPurposes
    val suppressPhotoChildKeys = LinkedHashSet<String>()
    val guardianCountByChildKey = HashMap<String, Int>()
    val childLinksSnapshot = childLinkStates.value

    for (st in schoolStudents) {
        val childKey = state.studentDocIdFor(st.id)
        if (childKey.isBlank()) continue
        if (state.isStudentPhotoConsentWithdrawn(childKey, schoolDocId)) {
            suppressPhotoChildKeys.add(childKey)
        }
        val linkState = childLinksSnapshot[childKey]
        if (linkState != null) {
            guardianCountByChildKey[childKey] = linkState.linkedCount
        }
    }

    val existingDrivers = busLinkStates.value[route.id]?.driverUids.orEmpty()
    val vehicleDocs = state.transportVehicleDocuments.filter {
        it.schoolId.isBlank() || it.schoolId == schoolDocId
    }
    val schoolRoutes = state.transportRoutes.filter { it.schoolId == schoolDocId }
        .let { list -> if (list.any { it.id == route.id }) list.map { if (it.id == route.id) route else it } else list + route }
    val planEval = com.example.domain.TransportPlanEngine.evaluateForRoutes(
        routes = schoolRoutes,
        plan = transportPlan.value,
        nowMs = nowMs
    )
    val vehicleEntitlement = planEval.entitlementFor(route.id, route.vehicleType)

    return BusSummaryEngine.buildSummary(
        BusSummaryBuildInput(
            orgId = orgId,
            schoolDocId = schoolDocId,
            school = school,
            route = route,
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = state.studentDocIdByLongId,
            certificates = state.schoolCertificates,
            vehicleDocuments = vehicleDocs,
            existingDriverUids = existingDrivers,
            suppressPhotoChildKeys = suppressPhotoChildKeys,
            guardianCountByChildKey = guardianCountByChildKey,
            forceInactive = forceInactive,
            nowMs = nowMs,
            vehicleEntitlement = vehicleEntitlement,
            activeSession = activeSession,
            filterByActiveSession = v2SessionFilterEnabled && activeSession.isNotBlank()
        )
    )
}

/**
 * Schedules a debounced, hash-deduplicated bus summary publish for a single route/bus.
 */
fun SchoolViewModel.scheduleBusSummarySyncForBus(
    route: TransportRouteRecord,
    schoolDocId: String = route.schoolId.ifBlank { uiState.value.activeSchoolDocId },
    trigger: BusSummaryTrigger,
    stateOverride: SchoolUiState? = null,
    forceWrite: Boolean = false
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || route.id.isBlank()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val summary = buildBusSummarySnapshot(
        route = route,
        schoolDocId = schoolDocId,
        state = state
    )
    busSummaryPublisher.enqueueIfPermitted(
        orgId = orgId,
        schoolDocId = schoolDocId,
        accessProfile = state.accessProfile,
        summary = summary,
        trigger = trigger,
        forceWrite = forceWrite
    )
    scheduleBusViewersSyncForBus(
        route = route,
        schoolDocId = schoolDocId,
        trigger = BusViewerTrigger.ROUTE_OR_BUS_EDIT,
        stateOverride = state,
        forceWrite = forceWrite
    )
    scheduleBusRouteSyncForBus(
        route = route,
        schoolDocId = schoolDocId,
        trigger = BusRouteTrigger.ROUTE_SAVED,
        stateOverride = state,
        forceWrite = forceWrite
    )
}

fun SchoolViewModel.buildBusRouteSnapshot(
    route: TransportRouteRecord,
    nowMs: Long = System.currentTimeMillis()
): BuiltBusRoute? = BusRouteEngine.buildRoute(
    orgId = orgId,
    route = route,
    nowMs = nowMs
)

fun SchoolViewModel.scheduleBusRouteSyncForBus(
    route: TransportRouteRecord,
    schoolDocId: String = route.schoolId.ifBlank { uiState.value.activeSchoolDocId },
    trigger: BusRouteTrigger = BusRouteTrigger.ROUTE_SAVED,
    stateOverride: SchoolUiState? = null,
    forceWrite: Boolean = false
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || route.id.isBlank()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val built = buildBusRouteSnapshot(route = route) ?: return
    busRoutePublisher.enqueueIfPermitted(
        orgId = orgId,
        schoolDocId = schoolDocId,
        accessProfile = state.accessProfile,
        route = built,
        trigger = trigger,
        forceWrite = forceWrite
    )
}

/**
 * Schedules debounced, hash-deduplicated bus summary publishes for all routes in a school
 * (or only the specific routes impacted by [affectedRouteIds] / [affectedStudents]).
 */
fun SchoolViewModel.scheduleBusSummarySyncForSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    trigger: BusSummaryTrigger,
    stateOverride: SchoolUiState? = null,
    affectedRouteIds: Set<String> = emptySet(),
    affectedStudents: List<StudentEntity> = emptyList()
) {
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val schoolRoutes = state.transportRoutes.filter { it.schoolId == schoolDocId && it.id.isNotBlank() }
    if (schoolRoutes.isEmpty()) return

    val targetRoutes = if (affectedRouteIds.isNotEmpty()) {
        schoolRoutes.filter { it.id in affectedRouteIds }
    } else if (affectedStudents.isNotEmpty()) {
        val stuRouteIds = affectedStudents.mapNotNull { it.transportRouteId.trim().takeIf(String::isNotEmpty) }.toSet()
        val stuRouteNames = affectedStudents.mapNotNull { it.transportRouteName.trim().lowercase().takeIf(String::isNotEmpty) }.toSet()
        if (stuRouteIds.isEmpty() && stuRouteNames.isEmpty()) {
            // A student may have just been removed from a route — refresh all school routes (hash-deduplicated!)
            schoolRoutes
        } else {
            schoolRoutes.filter { r ->
                r.id in stuRouteIds || r.routeName.trim().lowercase() in stuRouteNames
            }.ifEmpty { schoolRoutes }
        }
    } else {
        schoolRoutes
    }

    for (route in targetRoutes) {
        val summary = buildBusSummarySnapshot(
            route = route,
            schoolDocId = schoolDocId,
            state = state
        )
        busSummaryPublisher.enqueueIfPermitted(
            orgId = orgId,
            schoolDocId = schoolDocId,
            accessProfile = state.accessProfile,
            summary = summary,
            trigger = trigger
        )
    }

    val viewerTrigger = when (trigger) {
        BusSummaryTrigger.STUDENT_TRANSPORT_CHANGE -> BusViewerTrigger.STUDENT_TRANSPORT_CHANGE
        BusSummaryTrigger.STUDENT_LEFT_OR_ARCHIVE -> BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE
        BusSummaryTrigger.ROUTE_OR_STOP_EDIT,
        BusSummaryTrigger.BUS_OR_DRIVER_EDIT,
        BusSummaryTrigger.TRANSPORT_PLAN_CHANGE -> BusViewerTrigger.ROUTE_OR_BUS_EDIT
        else -> null
    }
    if (viewerTrigger != null) {
        scheduleBusViewersSyncForRoutes(
            schoolDocId = schoolDocId,
            routes = targetRoutes,
            trigger = viewerTrigger,
            state = state
        )
    }

    val routeTrigger = when (trigger) {
        BusSummaryTrigger.ROUTE_OR_STOP_EDIT,
        BusSummaryTrigger.BUS_OR_DRIVER_EDIT -> BusRouteTrigger.ROUTE_SAVED
        BusSummaryTrigger.TRANSPORT_PLAN_CHANGE -> BusRouteTrigger.ROUTE_TOGGLED
        else -> null
    }
    if (routeTrigger != null) {
        for (route in targetRoutes) {
            scheduleBusRouteSyncForBus(
                route = route,
                schoolDocId = schoolDocId,
                trigger = routeTrigger,
                stateOverride = state
            )
        }
    }
}

/**
 * Called after deleting a transport route: marks its `busSummaries/{busKey}` INACTIVE,
 * deletes `busViewers/{busKey}`, and revokes active codes.
 */
fun SchoolViewModel.onTransportRouteDeletedForBusSummary(route: TransportRouteRecord) {
    if (orgId.isBlank() || route.id.isBlank()) return
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    viewModelScope.launch {
        runCatching { driverLinkRepo.revokeAllCodesForBus(orgId, route.id) }
        runCatching { driverLinkRepo.deleteBusViewersDoc(orgId, route.id) }
        runCatching {
            val emptyRoute = BusRouteEngine.buildEmptyRoute(
                orgId = orgId,
                busKey = route.id,
                vehicleType = route.vehicleType,
                nowMs = System.currentTimeMillis()
            )
            if (emptyRoute != null) {
                busRoutePublisher.publishImmediate(
                    orgId = orgId,
                    route = emptyRoute,
                    trigger = BusRouteTrigger.ROUTE_DELETED,
                    forceWrite = true
                )
            }
        }
        val res = driverLinkRepo.markBusSummaryInactive(orgId, route.id)
        if (res.getOrDefault(false)) {
            busSummaryPublisher.recordExternalTrigger(
                busKey = route.id,
                trigger = BusSummaryTrigger.ROUTE_OR_STOP_EDIT,
                outcome = "MARKED_INACTIVE",
                publishedAtMs = System.currentTimeMillis()
            )
        }
    }
}

/**
 * Called after saving or deleting a vehicle document: refreshes matching route(s) `vehicleChecks` dates.
 */
fun SchoolViewModel.onTransportVehicleDocChangedForBusSummary(
    doc: TransportVehicleDocumentRecord,
    deleted: Boolean = false
) {
    if (orgId.isBlank()) return
    val state = uiState.value
    val schoolDocId = doc.schoolId.ifBlank { state.activeSchoolDocId }
    if (schoolDocId.isBlank()) return
    val patchedDocs = if (deleted) {
        state.transportVehicleDocuments.filterNot { it.id == doc.id }
    } else {
        state.transportVehicleDocuments.filterNot { it.id == doc.id } + doc
    }
    val patchedState = state.copy(transportVehicleDocuments = patchedDocs)
    val matchingRouteIds = patchedState.transportRoutes
        .filter { r ->
            r.schoolId == schoolDocId && (
                (doc.routeId.isNotBlank() && r.id == doc.routeId) ||
                    (doc.vehicleNumber.isNotBlank() && r.vehicleNumber.equals(doc.vehicleNumber, ignoreCase = true))
                )
        }
        .map { it.id }
        .toSet()
    scheduleBusSummarySyncForSchool(
        schoolDocId = schoolDocId,
        trigger = BusSummaryTrigger.VEHICLE_DOC_EDIT,
        stateOverride = patchedState,
        affectedRouteIds = matchingRouteIds
    )
}

/**
 * Loads Driver-app link status (linked drivers + active codes + summary metadata) for one bus.
 */
fun SchoolViewModel.loadBusDriverLinkState(route: TransportRouteRecord) {
    if (orgId.isBlank() || route.id.isBlank()) return
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canViewBusSummary(state.accessProfile, schoolDocId)) return
    val canListCodes = DriverBridgeAccessPolicy.canManageDriverLinks(state.accessProfile, schoolDocId)

    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        driverLinkRepo.fetchBusLinkState(orgId, route.id, canListCodes = canListCodes)
            .onSuccess { linkState ->
                _busLinkStates.value = _busLinkStates.value + (route.id to linkState)
                busSummaryPublisher.updateLinkedDriverCount(
                    busKey = route.id,
                    linkedDriverCount = linkState.linkedCount,
                    publishedAtMs = linkState.publishedAtMs,
                    documentBytes = linkState.estimatedBytes,
                    truncated = linkState.truncated
                )
            }
            .onFailure { e ->
                val prev = _busLinkStates.value[route.id]
                _busLinkStates.value = _busLinkStates.value + (
                    route.id to (prev ?: com.example.domain.BusDriverLinkState(busKey = route.id, schoolId = schoolDocId))
                        .copy(lastError = friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "ड्राइवर लिंक स्थिति लोड नहीं हो सकी।", "Unable to load driver link status.")))
                    )
            }
        runCatching { driverLinkRepo.fetchBusViewersState(orgId, route.id) }
            .getOrNull()
            ?.onSuccess { viewerRemote ->
                if (viewerRemote.exists) {
                    busViewerPublisher.recordObservedRemoteState(
                        busKey = route.id,
                        guardianCount = viewerRemote.guardianCount,
                        truncated = viewerRemote.truncated,
                        updatedAtMs = viewerRemote.updatedAtMs,
                        documentBytes = viewerRemote.estimatedBytes
                    )
                }
            }
        _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
    }
}

/**
 * Immediately publishes the latest bus summary + `busViewers` for [route]
 * (used by the manual sync button on the sheet/health card).
 */
fun SchoolViewModel.syncBusSummaryNow(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (orgId.isBlank() || route.id.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "बस रूट नहीं मिला।", "Bus route not found."))
        return
    }
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या सेटिंग्स संपादन अनुमति आवश्यक है।", "Transport or Settings edit permission required."))
        return
    }
    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        val summary = buildBusSummarySnapshot(route = route, schoolDocId = schoolDocId, state = state)
        val res = busSummaryPublisher.publishImmediate(
            orgId = orgId,
            summary = summary,
            trigger = BusSummaryTrigger.MANUAL_SYNC,
            forceWrite = true
        )
        runCatching {
            val viewers = buildBusViewersWithLookup(route = route, schoolDocId = schoolDocId, state = state, forceLookup = true)
            busViewerPublisher.publishImmediate(
                orgId = orgId,
                viewers = viewers,
                trigger = BusViewerTrigger.MANUAL_SYNC,
                forceWrite = true
            )
        }
        runCatching {
            val builtRoute = buildBusRouteSnapshot(route = route)
            if (builtRoute != null) {
                busRoutePublisher.publishImmediate(
                    orgId = orgId,
                    route = builtRoute,
                    trigger = BusRouteTrigger.MANUAL_SYNC,
                    forceWrite = true
                )
            }
        }
        res.onSuccess {
            loadBusDriverLinkState(route)
            onResult(true, null)
        }.onFailure { e ->
            _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "बस सारांश सिंक नहीं हो सका। इंटरनेट जांचें।", "Unable to sync bus summary. Check internet connection.")))
        }
    }
}

fun SchoolViewModel.buildBusViewersSnapshot(
    route: TransportRouteRecord,
    schoolDocId: String,
    state: SchoolUiState = uiState.value,
    guardianMapOverride: Map<String, List<String>>? = null,
    nowMs: Long = System.currentTimeMillis()
): BuiltBusViewers {
    val school = state.schools.firstOrNull { state.schoolDocIdByLongId[it.id] == schoolDocId }
        ?: state.activeSchool
    val schoolLongId = school.id
    val v2SessionFilterEnabled = com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()
    val activeSession = state.activeOrg?.settings?.currentSession?.ifBlank { state.settings.currentSession }
        ?: state.settings.currentSession
    val schoolStudents = state.allStudents.filter { st ->
        st.schoolId == schoolLongId && (
            !v2SessionFilterEnabled || activeSession.isBlank() ||
                st.session.trim().equals(activeSession.trim(), ignoreCase = true)
            )
    }
    val mergedGuardians = LinkedHashMap<String, List<String>>()
    mergedGuardians.putAll(busViewerPublisher.snapshotCachedGuardianUids())
    childLinkStates.value.forEach { (childKey, linkState) ->
        mergedGuardians[childKey] = linkState.guardianUids
    }
    guardianMapOverride?.forEach { (childKey, uids) ->
        mergedGuardians[childKey] = uids
    }
    return BusViewerEngine.buildViewers(
        BusViewerBuildInput(
            orgId = orgId,
            schoolDocId = schoolDocId,
            route = route,
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = state.studentDocIdByLongId,
            certificates = state.schoolCertificates,
            guardianUidsByChildKey = mergedGuardians,
            nowMs = nowMs,
            activeSession = activeSession,
            filterByActiveSession = v2SessionFilterEnabled && activeSession.isNotBlank()
        )
    )
}

private suspend fun SchoolViewModel.buildBusViewersWithLookup(
    route: TransportRouteRecord,
    schoolDocId: String,
    state: SchoolUiState,
    forceLookup: Boolean = false
): BuiltBusViewers {
    val school = state.schools.firstOrNull { state.schoolDocIdByLongId[it.id] == schoolDocId }
        ?: state.activeSchool
    val schoolLongId = school.id
    val v2SessionFilterEnabled = com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()
    val activeSession = state.activeOrg?.settings?.currentSession?.ifBlank { state.settings.currentSession }
        ?: state.settings.currentSession
    val schoolStudents = state.allStudents.filter { st ->
        st.schoolId == schoolLongId && (
            !v2SessionFilterEnabled || activeSession.isBlank() ||
                st.session.trim().equals(activeSession.trim(), ignoreCase = true)
            )
    }
    val cached = busViewerPublisher.snapshotCachedGuardianUids()
    val linked = childLinkStates.value

    val missingKeys = schoolStudents.mapNotNull { st ->
        if (!st.usesTransport) return@mapNotNull null
        val childKey = state.studentDocIdFor(st.id)
        if (childKey.isBlank()) return@mapNotNull null
        val matchesBus = (st.transportRouteId.isNotBlank() && st.transportRouteId == route.id) ||
            (st.transportRouteId.isBlank() && st.transportRouteName.equals(route.routeName, ignoreCase = true))
        if (!matchesBus) return@mapNotNull null
        val needsFetch = forceLookup || (childKey !in linked && childKey !in cached)
        if (needsFetch) childKey else null
    }.distinct()

    if (missingKeys.isNotEmpty()) {
        runCatching { driverLinkRepo.fetchGuardianUidsByChildKeys(orgId, missingKeys) }
            .getOrNull()
            ?.getOrNull()
            ?.let { fetched -> busViewerPublisher.updateGuardianUidsCache(fetched) }
    }
    return buildBusViewersSnapshot(route = route, schoolDocId = schoolDocId, state = state)
}

fun SchoolViewModel.scheduleBusViewersSyncForBus(
    route: TransportRouteRecord,
    schoolDocId: String = route.schoolId.ifBlank { uiState.value.activeSchoolDocId },
    trigger: BusViewerTrigger,
    stateOverride: SchoolUiState? = null,
    forceWrite: Boolean = false
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || route.id.isBlank()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    viewModelScope.launch {
        val viewers = buildBusViewersWithLookup(route = route, schoolDocId = schoolDocId, state = state)
        busViewerPublisher.enqueueIfPermitted(
            orgId = orgId,
            schoolDocId = schoolDocId,
            accessProfile = state.accessProfile,
            viewers = viewers,
            trigger = trigger,
            forceWrite = forceWrite
        )
    }
}

private fun SchoolViewModel.scheduleBusViewersSyncForRoutes(
    schoolDocId: String,
    routes: List<TransportRouteRecord>,
    trigger: BusViewerTrigger,
    state: SchoolUiState
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || routes.isEmpty()) return
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    viewModelScope.launch {
        for (route in routes) {
            val viewers = buildBusViewersWithLookup(route = route, schoolDocId = schoolDocId, state = state)
            busViewerPublisher.enqueueIfPermitted(
                orgId = orgId,
                schoolDocId = schoolDocId,
                accessProfile = state.accessProfile,
                viewers = viewers,
                trigger = trigger
            )
        }
    }
}

/**
 * TASK D6-3 (Part 4) — Clears stale old-session `childKey` entries from [BusViewerPublisher]'s
 * guardian cache after session promotion, strictly gated behind `promotion_continuity_v2_enabled`.
 */
fun applyPromotionBusViewerCacheCleanup(
    publisher: com.example.data.cloud.BusViewerPublisher,
    oldChildKeys: Collection<String>,
    v2Enabled: Boolean = com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()
): Int {
    if (!v2Enabled || oldChildKeys.isEmpty()) return 0
    val uniqueKeys = oldChildKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    uniqueKeys.forEach { publisher.clearChildGuardianCache(it) }
    return uniqueKeys.size
}

/**
 * TASK D6-3 (Part 4) — Rebuilds and enqueues `busViewers/{busKey}` for every route in [schoolDocId]
 * after promotion (and after parent-link carry-forward), strictly gated behind
 * `promotion_continuity_v2_enabled` and [DriverBridgeAccessPolicy.canWriteBusSummary].
 * Reuses existing [buildBusViewersWithLookup] and [busViewerPublisher] with zero new Firestore call sites.
 */
fun SchoolViewModel.scheduleBusViewersSyncForSchool(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    trigger: BusViewerTrigger = BusViewerTrigger.STUDENT_LEFT_OR_ARCHIVE,
    forceLookup: Boolean = false
) {
    if (!com.example.data.cloud.PromotionContinuityFlags.isV2Enabled()) return
    if (orgId.isBlank() || schoolDocId.isBlank()) return
    val state = uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val schoolRoutes = state.transportRoutes.filter { it.schoolId == schoolDocId && it.id.isNotBlank() }
    if (schoolRoutes.isEmpty()) return
    viewModelScope.launch {
        for (route in schoolRoutes) {
            val viewers = buildBusViewersWithLookup(
                route = route,
                schoolDocId = schoolDocId,
                state = state,
                forceLookup = forceLookup
            )
            busViewerPublisher.enqueueIfPermitted(
                orgId = orgId,
                schoolDocId = schoolDocId,
                accessProfile = state.accessProfile,
                viewers = viewers,
                trigger = trigger
            )
        }
    }
}

/**
 * Immediate non-debounced `busViewers/{busKey}` update for student leaving / archive / erasure
 * or guardian unlinking, ensuring live location read access is revoked without debounce delay.
 */
fun SchoolViewModel.publishBusViewersImmediateForStudentChange(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    affectedStudents: List<StudentEntity>,
    trigger: BusViewerTrigger,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || affectedStudents.isEmpty()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val schoolRoutes = state.transportRoutes.filter { it.schoolId == schoolDocId && it.id.isNotBlank() }
    if (schoolRoutes.isEmpty()) return

    val routeIds = affectedStudents.mapNotNull { it.transportRouteId.trim().takeIf(String::isNotEmpty) }.toSet()
    val routeNames = affectedStudents.mapNotNull { it.transportRouteName.trim().lowercase().takeIf(String::isNotEmpty) }.toSet()
    val targetRoutes = if (routeIds.isEmpty() && routeNames.isEmpty()) {
        schoolRoutes
    } else {
        schoolRoutes.filter { it.id in routeIds || it.routeName.trim().lowercase() in routeNames }
            .ifEmpty { schoolRoutes }
    }
    viewModelScope.launch {
        for (route in targetRoutes) {
            val viewers = buildBusViewersWithLookup(route = route, schoolDocId = schoolDocId, state = state)
            busViewerPublisher.publishImmediate(
                orgId = orgId,
                viewers = viewers,
                trigger = trigger,
                forceWrite = false
            )
        }
    }
}

/**
 * M12 — Immediate non-debounced `busSummaries/{busKey}` republish on student leaving / archive / erasure
 * so `busSummaries/{busKey}.childKeys` revokes driver boarding-mark permission without debounce delay.
 */
fun SchoolViewModel.publishBusSummaryImmediateForStudentChange(
    schoolDocId: String = uiState.value.activeSchoolDocId,
    affectedStudents: List<StudentEntity>,
    trigger: BusSummaryTrigger,
    stateOverride: SchoolUiState? = null
) {
    if (orgId.isBlank() || schoolDocId.isBlank() || affectedStudents.isEmpty()) return
    val state = stateOverride ?: uiState.value
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    val schoolRoutes = state.transportRoutes.filter { it.schoolId == schoolDocId && it.id.isNotBlank() }
    if (schoolRoutes.isEmpty()) return

    val routeIds = affectedStudents.mapNotNull { it.transportRouteId.trim().takeIf(String::isNotEmpty) }.toSet()
    val routeNames = affectedStudents.mapNotNull { it.transportRouteName.trim().lowercase().takeIf(String::isNotEmpty) }.toSet()
    val targetRoutes = if (routeIds.isEmpty() && routeNames.isEmpty()) {
        schoolRoutes
    } else {
        schoolRoutes.filter { it.id in routeIds || it.routeName.trim().lowercase() in routeNames }
            .ifEmpty { schoolRoutes }
    }
    viewModelScope.launch {
        for (route in targetRoutes) {
            val summary = buildBusSummarySnapshot(route = route, schoolDocId = schoolDocId, state = state)
            busSummaryPublisher.publishImmediate(
                orgId = orgId,
                summary = summary,
                trigger = trigger,
                forceWrite = false
            )
        }
    }
}

/**
 * Single on-demand `get()` on `organisations/{orgId}/busLive/{busKey}` (never opens a listener).
 */
fun SchoolViewModel.checkLiveBusOnDemand(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (orgId.isBlank() || route.id.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "बस रूट नहीं मिला।", "Bus route not found."))
        return
    }
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canViewBusSummary(state.accessProfile, schoolDocId)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या सेटिंग्स अनुमति आवश्यक है।", "Transport or Settings permission required."))
        return
    }
    _busLiveLoadingKeys.value = _busLiveLoadingKeys.value + route.id
    viewModelScope.launch {
        driverLinkRepo.fetchBusLiveOnDemand(orgId, route.id)
            .onSuccess { snapshot ->
                _busLiveSnapshots.value = _busLiveSnapshots.value + (route.id to snapshot)
                _busLiveCheckedAtMs.value = _busLiveCheckedAtMs.value + (route.id to System.currentTimeMillis())
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "लाइव बस स्थिति की जाँच नहीं हो सकी।", "Unable to check live bus status.")))
            }
        _busLiveLoadingKeys.value = _busLiveLoadingKeys.value - route.id
    }
}

/**
 * Staff "End stuck trip": deletes `organisations/{orgId}/busLive/{busKey}` and writes audit log.
 */
fun SchoolViewModel.endStuckTripForBus(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canManageDriverLinks(state.accessProfile, schoolDocId)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या सेटिंग्स संपादन अनुमति आवश्यक है।", "Transport or Settings edit permission required."))
        return
    }
    val isHi = state.phase10HindiLabels
    val snapshot = _busLiveSnapshots.value[route.id]
    val tripInfo = snapshot?.tripId?.takeIf { it.isNotBlank() }?.let { " (trip $it)" }.orEmpty()
    val auditSummary = "Staff ended stuck live trip for bus '${route.routeName}'$tripInfo"
    _busLiveLoadingKeys.value = _busLiveLoadingKeys.value + route.id
    viewModelScope.launch {
        driverLinkRepo.endStuckBusTrip(
            orgId = orgId,
            busKey = route.id,
            schoolId = schoolDocId,
            summaryText = auditSummary
        ).onSuccess {
            _busLiveSnapshots.value = _busLiveSnapshots.value + (route.id to null)
            _busLiveCheckedAtMs.value = _busLiveCheckedAtMs.value + (route.id to System.currentTimeMillis())
            emitMessage(
                com.example.domain.i18n.suiteUiFmt(
                    isHi,
                    "{0} की अटकी लाइव ट्रिप बंद की गई।",
                    "Ended stuck live trip for {0}.",
                    route.routeName
                )
            )
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "अटकी हुई यात्रा समाप्त नहीं हो सकी।", "Unable to end stuck trip.")))
        }
        _busLiveLoadingKeys.value = _busLiveLoadingKeys.value - route.id
    }
}

/**
 * Creates a single-use, 7-day driver link code for [route] (bootstrapping `busSummaries/{busKey}` first if needed).
 */
fun SchoolViewModel.generateDriverLinkCodeForBus(
    route: TransportRouteRecord,
    onResult: (Result<DriverLinkCodeRecord>) -> Unit = {}
) {
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canManageDriverLinks(state.accessProfile, schoolDocId)) {
        onResult(Result.failure(SecurityException("Transport or Settings edit permission is required to create driver link codes.")))
        return
    }
    if (!route.active) {
        onResult(Result.failure(IllegalStateException("Activate this bus route before creating a driver link code.")))
        return
    }
    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        val summary = buildBusSummarySnapshot(route = route, schoolDocId = schoolDocId, state = state)
        val res = driverLinkRepo.createDriverLinkCode(
            orgId = orgId,
            schoolId = schoolDocId,
            busKey = route.id,
            bootstrapSummary = summary,
            publisher = busSummaryPublisher
        )
        res.onSuccess {
            loadBusDriverLinkState(route)
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} के लिए ड्राइवर लिंक कोड बनाया गया।", "Driver link code created for {0}", route.routeName))
        }.onFailure {
            _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
        }
        onResult(res)
    }
}

/**
 * Revokes an active driver link code for [route].
 */
fun SchoolViewModel.revokeDriverLinkCodeForBus(
    route: TransportRouteRecord,
    code: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canManageDriverLinks(state.accessProfile, schoolDocId)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या सेटिंग्स संपादन अनुमति आवश्यक है।", "Transport or Settings edit permission required."))
        return
    }
    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        driverLinkRepo.revokeDriverLinkCode(orgId, code)
            .onSuccess {
                busSummaryPublisher.recordExternalTrigger(
                    busKey = route.id,
                    trigger = BusSummaryTrigger.DRIVER_LINK_OR_REVOKE,
                    outcome = "CODE_REVOKED"
                )
                loadBusDriverLinkState(route)
                emitMessage(p10Label(uiState.value.phase10HindiLabels, "ड्राइवर लिंक कोड रद्द किया गया।", "Driver link code revoked"))
                onResult(true, null)
            }
            .onFailure { e ->
                _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "कोड रद्द नहीं हो सका।", "Unable to revoke code.")))
            }
    }
}

/**
 * Removes a linked driver UID from [route]'s bus summary.
 */
fun SchoolViewModel.removeLinkedDriverFromBus(
    route: TransportRouteRecord,
    driverUid: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canRemoveDriver(state.accessProfile, schoolDocId)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या सेटिंग्स संपादन अनुमति आवश्यक है।", "Transport or Settings edit permission required."))
        return
    }
    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        driverLinkRepo.removeLinkedDriver(orgId, route.id, driverUid)
            .onSuccess {
                busSummaryPublisher.recordExternalTrigger(
                    busKey = route.id,
                    trigger = BusSummaryTrigger.DRIVER_LINK_OR_REVOKE,
                    outcome = "DRIVER_REMOVED"
                )
                loadBusDriverLinkState(route)
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} से जुड़ा ड्राइवर हटाया गया।", "Removed linked driver from {0}", route.routeName))
                onResult(true, null)
            }
            .onFailure { e ->
                _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "ड्राइवर हटाया नहीं जा सका।", "Unable to remove driver.")))
            }
    }
}

fun SchoolViewModel.deleteTransportRouteRecord(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, route.schoolId) && !state.canEditTransport) {
        val msg = p10Label(state.phase10HindiLabels, "रूट हटाने के लिए परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required to delete a route.")
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val check = TransportEngine.checkRouteDeletion(route, state.sessionStudents)
    if (!check.canDeleteDirectly) {
        val msg = p10Fmt(
            state.phase10HindiLabels,
            "'{0}' नहीं हटाया जा सकता: {1} छात्र जुड़े हैं। पहले सभी छात्रों को बदलें या रूट निष्क्रिय करें।",
            "Cannot delete '{0}': {1} students are assigned. Move all students or deactivate instead.",
            route.routeName,
            check.assignedCount
        )
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        campusOpsRepo.deleteTransportRoute(orgId, route.schoolId, route.id, route.routeName)
            .onSuccess {
                onTransportRouteDeletedForBusSummary(route)
                val patchedState = uiState.value.copy(
                    transportRoutes = uiState.value.transportRoutes.filterNot { it.id == route.id }
                )
                scheduleBusSummarySyncForSchool(
                    schoolDocId = route.schoolId,
                    trigger = BusSummaryTrigger.TRANSPORT_PLAN_CHANGE,
                    stateOverride = patchedState
                )
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "रूट '{0}' हटाया गया।", "Deleted route '{0}'", route.routeName))
                onResult(true, null)
            }
            .onFailure { e ->
                val msg = friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "रूट हटाया नहीं जा सका।", "Unable to delete route."))
                emitMessage(msg)
                onResult(false, msg)
            }
    }
}

/**
 * M14 — Debounced, hash-deduplicated republish across all schools when `transportPlan/current` changes.
 * Only buses whose plan tier / flags / validity actually changed will trigger Firestore writes.
 */
fun SchoolViewModel.scheduleBusSummarySyncForAllSchoolsOnPlanChange() {
    if (orgId.isBlank()) return
    val state = uiState.value
    val schoolIds = state.transportRoutes.map { it.schoolId }.filter { it.isNotBlank() }.distinct()
    for (sid in schoolIds) {
        scheduleBusSummarySyncForSchool(
            schoolDocId = sid,
            trigger = BusSummaryTrigger.TRANSPORT_PLAN_CHANGE,
            stateOverride = state
        )
    }
}

/**
 * M14 — Owner-only submission of `organisations/{orgId}/transportPlanRequests/current`.
 */
fun SchoolViewModel.submitTransportPlanRequest(
    requestedBusSlots: Int,
    requestedVanSlots: Int,
    months: Int,
    rawPhone: String,
    note: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.isOwner) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल स्कूल मालिक परिवहन प्लान का अनुरोध कर सकते हैं।", "Only the school Owner can request a Transport plan."))
        return
    }
    if (orgId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "संगठन नहीं मिला।", "Organisation not found."))
        return
    }
    val cleanPhone = com.example.domain.TransportPlanRequestDocument.sanitizePhone(rawPhone)
    val phoneErr = com.example.domain.TransportPlanRequestDocument.validatePhone(cleanPhone)
    if (phoneErr != null) {
        onResult(false, phoneErr)
        return
    }
    val nowMs = System.currentTimeMillis()
    val existingCreatedAt = transportPlanRequest.value?.createdAtMs?.takeIf { it >= 1_577_836_800_000L } ?: nowMs
    val request = com.example.domain.TransportPlanRequestDocument(
        schemaVersion = com.example.domain.TransportPlanConstants.SCHEMA_VERSION,
        requestedBusSlots = requestedBusSlots.coerceIn(0, com.example.domain.TransportPlanConstants.MAX_PAID_SLOTS),
        requestedVanSlots = requestedVanSlots.coerceIn(0, com.example.domain.TransportPlanConstants.MAX_PAID_SLOTS),
        months = if (months in com.example.domain.TransportPlanConstants.ALLOWED_MONTHS) months else 1,
        contactPhone = cleanPhone,
        note = note.trim().take(com.example.domain.TransportPlanConstants.MAX_NOTE_LEN),
        status = com.example.domain.TransportPlanConstants.REQUEST_STATUS_REQUESTED,
        createdAtMs = existingCreatedAt.coerceAtMost(nowMs),
        updatedAtMs = nowMs,
        orgName = state.activeOrg?.name?.trim()?.take(com.example.domain.TransportPlanConstants.MAX_NAME_LEN).orEmpty(),
        ownerName = state.currentMember?.name?.trim()?.take(com.example.domain.TransportPlanConstants.MAX_NAME_LEN).orEmpty()
    )
    _isSubmittingTransportPlanRequest.value = true
    viewModelScope.launch {
        transportPlanRepo.submitTransportPlanRequest(orgId, request)
            .onSuccess {
                _transportPlanRequest.value = request
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "अनुरोध भेजा नहीं जा सका। इंटरनेट जांचकर पुनः प्रयास करें।", "Unable to send request. Please check internet and try again.")))
            }
        _isSubmittingTransportPlanRequest.value = false
    }
}

fun SchoolViewModel.cancelTransportPlanRequest(
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!state.isOwner) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "केवल स्कूल मालिक परिवहन प्लान अनुरोध रद्द कर सकते हैं।", "Only the school Owner can cancel a Transport plan request."))
        return
    }
    _isSubmittingTransportPlanRequest.value = true
    viewModelScope.launch {
        transportPlanRepo.cancelTransportPlanRequest(orgId)
            .onSuccess {
                _transportPlanRequest.value = null
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "अनुरोध रद्द नहीं हो सका।", "Unable to cancel request.")))
            }
        _isSubmittingTransportPlanRequest.value = false
    }
}

fun SchoolViewModel.saveTransportVehicleDocument(
    existing: TransportVehicleDocumentRecord?,
    route: TransportRouteRecord?,
    vehicleNumber: String,
    docType: VehicleDocumentType,
    documentNumber: String,
    expiryDateIso: String,
    photoBase64: String,
    note: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route?.schoolId ?: state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "वाहन दस्तावेज़ प्रबंधित करने के लिए परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required to manage vehicle documents."))
        return
    }
    val cleanExp = expiryDateIso.trim()
    if (!LeaveSubDateUtils.isValidIsoDate(cleanExp)) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया मान्य समाप्ति तिथि दर्ज करें (उदा. 2026-08-15)।", "Please enter a valid expiry date (e.g. 2026-08-15)."))
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val rec = TransportVehicleDocumentRecord(
        id = existing?.id.orEmpty(),
        schoolId = schoolDocId,
        routeId = route?.id ?: existing?.routeId.orEmpty(),
        vehicleNumber = vehicleNumber.trim().ifBlank { route?.vehicleNumber.orEmpty() },
        docType = docType,
        documentNumber = documentNumber.trim(),
        expiryDateIso = cleanExp,
        photoBase64 = photoBase64,
        note = note.trim()
    )
    viewModelScope.launch {
        campusOpsRepo.saveTransportVehicleDocument(orgId, rec, actorName)
            .onSuccess { savedId ->
                onTransportVehicleDocChangedForBusSummary(rec.copy(id = savedId.ifBlank { rec.id }), deleted = false)
                emitMessage(
                    p10Fmt(
                        uiState.value.phase10HindiLabels,
                        "{0} सेव हो गया (समाप्ति {1})।",
                        "Saved {0} (exp {1})",
                        p10Label(uiState.value.phase10HindiLabels, docType.labelHi, docType.labelEn),
                        cleanExp
                    )
                )
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "वाहन दस्तावेज़ सहेजा नहीं जा सका।", "Unable to save vehicle document.")))
            }
    }
}

fun SchoolViewModel.deleteTransportVehicleDocument(
    doc: TransportVehicleDocumentRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, doc.schoolId) && !state.canEditTransport) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
        return
    }
    viewModelScope.launch {
        campusOpsRepo.deleteTransportVehicleDocument(orgId, doc.schoolId, doc.id, "${doc.docType.labelEn} (${doc.vehicleNumber})")
            .onSuccess {
                onTransportVehicleDocChangedForBusSummary(doc, deleted = true)
                emitMessage(p10Label(uiState.value.phase10HindiLabels, "वाहन दस्तावेज़ हटाया गया।", "Removed vehicle document"))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "दस्तावेज़ हटाया नहीं जा सका।", "Unable to delete document.")))
            }
    }
}

package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.domain.BuiltBusSummary
import com.example.domain.BusSummaryBuildInput
import com.example.domain.BusSummaryEngine
import com.example.domain.BusSummaryTrigger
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
    val schoolStudents = state.allStudents.filter { it.schoolId == schoolLongId }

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
            nowMs = nowMs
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
}

/**
 * Called after deleting a transport route: marks its `busSummaries/{busKey}` INACTIVE and revokes active codes.
 */
fun SchoolViewModel.onTransportRouteDeletedForBusSummary(route: TransportRouteRecord) {
    if (orgId.isBlank() || route.id.isBlank()) return
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) return
    viewModelScope.launch {
        runCatching { driverLinkRepo.revokeAllCodesForBus(orgId, route.id) }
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
                        .copy(lastError = friendlyFirestoreErrorMessage(e, "Unable to load driver link status."))
                    )
            }
        _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
    }
}

/**
 * Immediately publishes the latest bus summary for [route] (used by the manual sync button on the sheet/health card).
 */
fun SchoolViewModel.syncBusSummaryNow(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (orgId.isBlank() || route.id.isBlank()) {
        onResult(false, "Bus route not found.")
        return
    }
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!DriverBridgeAccessPolicy.canWriteBusSummary(state.accessProfile, schoolDocId)) {
        onResult(false, "Transport or Settings edit permission required.")
        return
    }
    _busLinkLoadingKeys.value = _busLinkLoadingKeys.value + route.id
    viewModelScope.launch {
        val summary = buildBusSummarySnapshot(route = route, schoolDocId = schoolDocId, state = state)
        busSummaryPublisher.publishImmediate(
            orgId = orgId,
            summary = summary,
            trigger = BusSummaryTrigger.MANUAL_SYNC,
            forceWrite = true
        ).onSuccess {
            loadBusDriverLinkState(route)
            onResult(true, null)
        }.onFailure { e ->
            _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to sync bus summary. Check internet connection."))
        }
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
            emitMessage("Driver link code created for ${route.routeName}")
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
        onResult(false, "Transport or Settings edit permission required.")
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
                emitMessage("Driver link code revoked")
                onResult(true, null)
            }
            .onFailure { e ->
                _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to revoke code."))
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
        onResult(false, "Transport or Settings edit permission required.")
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
                emitMessage("Removed linked driver from ${route.routeName}")
                onResult(true, null)
            }
            .onFailure { e ->
                _busLinkLoadingKeys.value = _busLinkLoadingKeys.value - route.id
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to remove driver."))
            }
    }
}

fun SchoolViewModel.deleteTransportRouteRecord(
    route: TransportRouteRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, route.schoolId) && !state.canEditTransport) {
        val msg = "Transport Edit permission required to delete a route."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    val check = TransportEngine.checkRouteDeletion(route, state.sessionStudents)
    if (!check.canDeleteDirectly) {
        val msg = "Cannot delete '${route.routeName}': ${check.assignedCount} students are assigned. Move all students or deactivate instead."
        emitMessage(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        campusOpsRepo.deleteTransportRoute(orgId, route.schoolId, route.id, route.routeName)
            .onSuccess {
                onTransportRouteDeletedForBusSummary(route)
                emitMessage("Deleted route '${route.routeName}'")
                onResult(true, null)
            }
            .onFailure { e ->
                val msg = friendlyFirestoreErrorMessage(e, "Unable to delete route.")
                emitMessage(msg)
                onResult(false, msg)
            }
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
        onResult(false, "Active school not found.")
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required to manage vehicle documents.")
        return
    }
    val cleanExp = expiryDateIso.trim()
    if (!LeaveSubDateUtils.isValidIsoDate(cleanExp)) {
        onResult(false, "Please enter a valid expiry date (YYYY-MM-DD).")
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
                emitMessage("Saved ${docType.labelEn} (exp $cleanExp)")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to save vehicle document."))
            }
    }
}

fun SchoolViewModel.deleteTransportVehicleDocument(
    doc: TransportVehicleDocumentRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, doc.schoolId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    viewModelScope.launch {
        campusOpsRepo.deleteTransportVehicleDocument(orgId, doc.schoolId, doc.id, "${doc.docType.labelEn} (${doc.vehicleNumber})")
            .onSuccess {
                onTransportVehicleDocChangedForBusSummary(doc, deleted = true)
                emitMessage("Removed vehicle document")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to delete document."))
            }
    }
}

package com.example.ui

import androidx.lifecycle.viewModelScope
import com.example.data.StudentEntity
import com.example.data.cloud.OrgAcademicRepository
import com.example.domain.CampusOpsAccessEvaluator
import com.example.domain.CashBookEngine
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.LeaveSubDateUtils
import com.example.domain.OfficeOpsAccessEvaluator
import com.example.domain.PaymentMode
import com.example.domain.TransportDuesSummary
import com.example.domain.TransportEngine
import com.example.domain.TransportFeeApplyPreviewRow
import com.example.domain.TransportMigrationItem
import com.example.domain.TransportMonthlyProfitLossReport
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportRouteSummary
import com.example.domain.TransportSettingsConfig
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.domain.VehicleOwnershipType
import com.example.ui.design.formatIndianRupees
import com.example.util.ExamsStockTransportPdfGenerator
import com.example.util.TransportDuesPdfBundle
import com.example.util.TransportMonthlySummaryPdfBundle
import com.example.util.TransportRoutePdfBundle
import com.example.util.friendlyFirestoreErrorMessage
import kotlinx.coroutines.launch

// =============================================================================
// VIEWMODEL EXTENSIONS: TRANSPORT ROUTES, STUDENTS, DUES, LINKED EXPENSES & REPORTS
// (Split from ExamsStockTransportViewModelExtensions.kt to keep files < 1,200 lines.)
// =============================================================================

private fun StudentEntity.toTransportPatch(studentDocId: String): OrgAcademicRepository.StudentTransportPatch =
    OrgAcademicRepository.StudentTransportPatch(
        studentDocId = studentDocId,
        studentName = name,
        usesTransport = usesTransport,
        transportRouteId = transportRouteId,
        transportRouteName = transportRouteName,
        transportStopId = transportStopId,
        transportStopName = transportStopName,
        transportTripType = transportTripType,
        transportMonthlyAmount = transportMonthlyAmount,
        transportStartMonth = transportStartMonth,
        transportEndMonth = transportEndMonth,
        transportFeeOverridden = transportFeeOverridden,
        transportOverrideRemark = transportOverrideRemark,
        transportPriorMonthlyAmount = transportPriorMonthlyAmount,
        transportFeeEffectiveFromMonth = transportFeeEffectiveFromMonth
    )

fun SchoolViewModel.saveTransportRouteRecord(
    existing: TransportRouteRecord?,
    routeName: String,
    vehicleNumber: String,
    vehicleType: String,
    seatCapacity: Int,
    driverName: String,
    driverPhone: String,
    monthlyFeeRs: Int,
    stops: List<TransportStop>,
    pickupOnlyFeeRs: Int = existing?.pickupOnlyFeeRs ?: 0,
    dropOnlyFeeRs: Int = existing?.dropOnlyFeeRs ?: 0,
    vehicleOwnership: VehicleOwnershipType = existing?.vehicleOwnership ?: VehicleOwnershipType.OWN,
    ownerContractorName: String = existing?.ownerContractorName.orEmpty(),
    ownerContractorPhone: String = existing?.ownerContractorPhone.orEmpty(),
    monthlyRentRs: Int = existing?.monthlyRentRs ?: 0,
    driverLicenceNo: String = existing?.driverLicenceNo.orEmpty(),
    driverLicenceExpiryIso: String = existing?.driverLicenceExpiryIso.orEmpty(),
    conductorName: String = existing?.conductorName.orEmpty(),
    conductorPhone: String = existing?.conductorPhone.orEmpty(),
    active: Boolean = existing?.active ?: true,
    planPinned: Boolean = existing?.planPinned ?: false,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, "Active school not found. Please select a school first.")
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "View-only access: Ask the Owner for Transport Edit permission to save routes.")
        return
    }
    if (routeName.trim().isEmpty()) {
        onResult(false, "Please enter a route name.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cleanOwnership = vehicleOwnership
    val effectivePinned = if (state.isOwner) planPinned else (existing?.planPinned ?: false)
    val stableCreatedMs = existing?.effectiveCreatedOrderMs?.takeIf { it > 0L } ?: System.currentTimeMillis()
    val rec = TransportRouteRecord(
        id = existing?.id.orEmpty(),
        schoolId = schoolDocId,
        routeName = routeName.trim(),
        vehicleNumber = vehicleNumber.trim(),
        vehicleType = vehicleType.trim().ifBlank { "Bus" },
        seatCapacity = seatCapacity.coerceIn(1, 200),
        driverName = driverName.trim(),
        driverPhone = driverPhone.trim(),
        monthlyFeeRs = monthlyFeeRs.coerceAtLeast(0),
        pickupOnlyFeeRs = pickupOnlyFeeRs.coerceAtLeast(0),
        dropOnlyFeeRs = dropOnlyFeeRs.coerceAtLeast(0),
        vehicleOwnership = cleanOwnership,
        ownerContractorName = if (cleanOwnership == VehicleOwnershipType.RENTED) ownerContractorName.trim() else "",
        ownerContractorPhone = if (cleanOwnership == VehicleOwnershipType.RENTED) ownerContractorPhone.trim() else "",
        monthlyRentRs = if (cleanOwnership == VehicleOwnershipType.RENTED) monthlyRentRs.coerceAtLeast(0) else 0,
        driverLicenceNo = driverLicenceNo.trim(),
        driverLicenceExpiryIso = driverLicenceExpiryIso.trim(),
        conductorName = conductorName.trim(),
        conductorPhone = conductorPhone.trim(),
        stops = stops.filter { it.stopName.isNotBlank() },
        active = active,
        planPinned = effectivePinned,
        createdAtMs = stableCreatedMs
    )
    viewModelScope.launch {
        campusOpsRepo.saveTransportRoute(orgId, rec, actorName)
            .onSuccess { savedRouteId ->
                val savedRoute = rec.copy(id = savedRouteId)
                val patchedState = uiState.value.copy(
                    transportRoutes = uiState.value.transportRoutes.filterNot { it.id == savedRoute.id } + savedRoute
                )
                val affectedStudents = patchedState.allStudents.filter { st ->
                    st.usesTransport && (
                        st.transportRouteId == savedRoute.id ||
                            st.transportRouteName.equals(savedRoute.routeName, ignoreCase = true) ||
                            (existing != null && st.transportRouteName.equals(existing.routeName, ignoreCase = true))
                        )
                }
                if (affectedStudents.isNotEmpty()) {
                    scheduleChildSummarySyncForStudents(
                        students = affectedStudents,
                        schoolDocId = schoolDocId,
                        trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                        stateOverride = patchedState
                    )
                }
                val entitlementAffectingChange = existing == null ||
                    existing.planPinned != savedRoute.planPinned ||
                    existing.active != savedRoute.active ||
                    com.example.domain.TransportPlanEngine.classifyVehicleClass(existing.vehicleType) !=
                    com.example.domain.TransportPlanEngine.classifyVehicleClass(savedRoute.vehicleType)
                if (entitlementAffectingChange) {
                    scheduleBusSummarySyncForSchool(
                        schoolDocId = schoolDocId,
                        trigger = com.example.domain.BusSummaryTrigger.TRANSPORT_PLAN_CHANGE,
                        stateOverride = patchedState
                    )
                } else {
                    scheduleBusSummarySyncForBus(savedRoute, schoolDocId, com.example.domain.BusSummaryTrigger.ROUTE_OR_STOP_EDIT, patchedState)
                }
                emitMessage("Saved route '${rec.routeName}'")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to save transport route. Check internet and try again."))
            }
    }
}

fun SchoolViewModel.toggleTransportRouteActive(
    route: TransportRouteRecord,
    active: Boolean,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, route.schoolId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required to change route status.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val updatedRoute = route.copy(active = active)
    viewModelScope.launch {
        campusOpsRepo.saveTransportRoute(orgId, updatedRoute, actorName)
            .onSuccess {
                val patchedState = uiState.value.copy(
                    transportRoutes = uiState.value.transportRoutes.filterNot { it.id == updatedRoute.id } + updatedRoute
                )
                val affectedStudents = patchedState.allStudents.filter { st ->
                    st.usesTransport && (
                        st.transportRouteId == updatedRoute.id ||
                            st.transportRouteName.equals(updatedRoute.routeName, ignoreCase = true)
                        )
                }
                if (affectedStudents.isNotEmpty()) {
                    scheduleChildSummarySyncForStudents(
                        students = affectedStudents,
                        schoolDocId = route.schoolId,
                        trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                        stateOverride = patchedState
                    )
                }
                scheduleBusSummarySyncForSchool(
                    schoolDocId = route.schoolId,
                    trigger = com.example.domain.BusSummaryTrigger.TRANSPORT_PLAN_CHANGE,
                    stateOverride = patchedState
                )
                emitMessage(if (active) "Activated '${route.routeName}'" else "Deactivated '${route.routeName}'")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update route status."))
            }
    }
}

// deleteTransportRouteRecord, saveTransportVehicleDocument, and deleteTransportVehicleDocument
// live in DriverBridgeViewModelExtensions.kt (same package com.example.ui) with busSummary hooks.

fun SchoolViewModel.moveAllStudentsFromRoute(
    sourceRoute: TransportRouteRecord,
    targetRoute: TransportRouteRecord,
    stopName: String = "",
    preserveOverriddenFees: Boolean = true,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = sourceRoute.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    if (sourceRoute.id == targetRoute.id) {
        onResult(false, "Choose a different destination route.")
        return
    }
    val assigned = TransportEngine.checkRouteDeletion(sourceRoute, state.sessionStudents).assignedStudents
    if (assigned.isEmpty()) {
        onResult(false, "No active students on '${sourceRoute.routeName}'.")
        return
    }
    val updatedPairs = assigned.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        val updated = TransportEngine.assignStudentToRoute(
            student = st,
            route = targetRoute,
            stopName = stopName.ifBlank { st.transportStopName },
            preserveExistingAmountIfPositive = preserveOverriddenFees && st.transportFeeOverridden
        )
        updated to updated.toTransportPatch(docId)
    }
    val patches = updatedPairs.map { it.second }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_ROUTE_BULK_MOVE",
            auditSummary = "Moved ${patches.size} students from '${sourceRoute.routeName}' to '${targetRoute.routeName}'"
        ).onSuccess { count ->
            val updatedStudents = updatedPairs.map { it.first }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Moved $count students to '${targetRoute.routeName}'")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to move students."))
        }
    }
}

fun SchoolViewModel.assignStudentToTransportRoute(
    student: StudentEntity,
    route: TransportRouteRecord,
    stopName: String,
    preserveExistingAmountIfPositive: Boolean = true,
    explicitMonthlyFeeOverride: Int? = null,
    stopId: String? = null,
    tripType: TransportTripType = TransportTripType.fromRaw(student.transportTripType),
    startMonth: String? = null,
    endMonth: String? = null,
    overrideRemark: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport or Student Register Edit permission required.")
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, "Student cloud record not synced yet. Try again in a moment.")
        return
    }
    val updated = TransportEngine.assignStudentToRoute(
        student = student,
        route = route,
        stopName = stopName,
        preserveExistingAmountIfPositive = preserveExistingAmountIfPositive,
        explicitMonthlyFeeOverride = explicitMonthlyFeeOverride,
        stopId = stopId,
        tripType = tripType,
        startMonth = startMonth,
        endMonth = endMonth,
        overrideRemark = overrideRemark
    )
    viewModelScope.launch {
        academicRepo.updateStudentTransportAssignment(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            studentName = student.name,
            usesTransport = true,
            transportRouteId = updated.transportRouteId,
            transportRouteName = updated.transportRouteName,
            transportStopName = updated.transportStopName,
            transportMonthlyAmount = updated.transportMonthlyAmount,
            transportStopId = updated.transportStopId,
            transportTripType = updated.transportTripType,
            transportStartMonth = updated.transportStartMonth,
            transportEndMonth = updated.transportEndMonth,
            transportFeeOverridden = updated.transportFeeOverridden,
            transportOverrideRemark = updated.transportOverrideRemark,
            transportPriorMonthlyAmount = updated.transportPriorMonthlyAmount,
            transportFeeEffectiveFromMonth = updated.transportFeeEffectiveFromMonth
        ).onSuccess {
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == updated.id) updated else it }
            )
            scheduleChildSummarySyncForStudent(
                student = updated,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Assigned ${student.name} to ${route.routeName} (${formatIndianRupees(updated.transportMonthlyAmount)}/mo)")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to assign student to route."))
        }
    }
}

fun SchoolViewModel.bulkAssignOrMoveTransportStudents(
    students: List<StudentEntity>,
    route: TransportRouteRecord,
    stop: TransportStop?,
    tripType: TransportTripType,
    startMonth: String,
    endMonth: String = "",
    keepCustomFeeOverrides: Boolean = true,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport or Student Register Edit permission required.")
        return
    }
    if (students.isEmpty()) {
        onResult(false, "Select at least one student first.")
        return
    }
    val capacityExceeded = route.seatCapacity > 0 && TransportEngine.willExceedCapacity(
        route = route,
        currentStudents = state.allStudents,
        additionalStudentIds = students.map { it.id }.toSet()
    )
    val updatedPairs = students.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        val updated = TransportEngine.assignStudentToRoute(
            student = st,
            route = route,
            stopName = stop?.stopName.orEmpty(),
            preserveExistingAmountIfPositive = keepCustomFeeOverrides && st.transportFeeOverridden,
            stopId = stop?.stopId,
            tripType = tripType,
            startMonth = startMonth.ifBlank { st.transportStartMonth },
            endMonth = endMonth
        )
        updated to updated.toTransportPatch(docId)
    }
    val patches = updatedPairs.map { it.second }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_STUDENTS_BULK_ASSIGNED",
            auditSummary = "Assigned/moved ${patches.size} students to '${route.routeName}' (${stop?.stopName ?: "Route fee"}, ${tripType.labelEn})"
        ).onSuccess { count ->
            val updatedStudents = updatedPairs.map { it.first }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            val capWarning = if (capacityExceeded) {
                " (Warning: exceeds seat capacity of ${route.seatCapacity})"
            } else {
                ""
            }
            emitMessage("Updated $count students on '${route.routeName}'$capWarning")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update selected students."))
        }
    }
}

fun SchoolViewModel.bulkChangeStudentTripType(
    students: List<StudentEntity>,
    tripType: TransportTripType,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val updatedPairs = students.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        val updated = TransportEngine.changeStudentTripType(st, tripType, state.transportRoutes)
        updated to updated.toTransportPatch(docId)
    }
    val patches = updatedPairs.map { it.second }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_BULK_TRIP_TYPE",
            auditSummary = "Changed trip type to ${tripType.labelEn} for ${patches.size} students"
        ).onSuccess { count ->
            val updatedStudents = updatedPairs.map { it.first }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Updated trip type (${tripType.labelEn}) for $count students")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update trip types."))
        }
    }
}

fun SchoolViewModel.bulkSetStudentTransportMonths(
    students: List<StudentEntity>,
    startMonth: String,
    endMonth: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val cleanStart = startMonth.trim().uppercase()
    if (cleanStart.isEmpty()) {
        onResult(false, "Please choose a start month.")
        return
    }
    val cleanEnd = endMonth.trim().uppercase()
    val updatedPairs = students.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        val updated = st.copy(usesTransport = true, transportStartMonth = cleanStart, transportEndMonth = cleanEnd)
        updated to updated.toTransportPatch(docId)
    }
    val patches = updatedPairs.map { it.second }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_BULK_MONTHS",
            auditSummary = "Set start=$cleanStart${if (cleanEnd.isNotBlank()) ", end=$cleanEnd" else ""} for ${patches.size} students"
        ).onSuccess { count ->
            val updatedStudents = updatedPairs.map { it.first }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Updated transport months for $count students")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update transport months."))
        }
    }
}

fun SchoolViewModel.bulkRemoveStudentsFromTransport(
    students: List<StudentEntity>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val updatedPairs = students.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        val updated = TransportEngine.removeStudentFromRoute(st)
        updated to updated.toTransportPatch(docId)
    }
    val patches = updatedPairs.map { it.second }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_BULK_REMOVED",
            auditSummary = "Removed ${patches.size} students from school transport"
        ).onSuccess { count ->
            val updatedStudents = updatedPairs.map { it.first }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Removed $count students from transport")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to remove students from transport."))
        }
    }
}

fun SchoolViewModel.overrideStudentTransportFee(
    student: StudentEntity,
    newMonthlyAmountRs: Int,
    remark: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val cleanRemark = remark.trim()
    if (cleanRemark.isEmpty()) {
        onResult(false, "Remark is mandatory when overriding a student's transport fee.")
        return
    }
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport or Student Register Edit permission required.")
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, "Student cloud record not found.")
        return
    }
    val updated = TransportEngine.overrideStudentFee(student, newMonthlyAmountRs, cleanRemark)
    viewModelScope.launch {
        academicRepo.updateStudentTransportAssignment(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            studentName = student.name,
            usesTransport = updated.usesTransport,
            transportRouteId = updated.transportRouteId,
            transportRouteName = updated.transportRouteName,
            transportStopName = updated.transportStopName,
            transportMonthlyAmount = updated.transportMonthlyAmount,
            transportStopId = updated.transportStopId,
            transportTripType = updated.transportTripType,
            transportStartMonth = updated.transportStartMonth,
            transportEndMonth = updated.transportEndMonth,
            transportFeeOverridden = true,
            transportOverrideRemark = cleanRemark,
            customAuditAction = "TRANSPORT_FEE_OVERRIDDEN",
            customAuditSummary = "Overrode transport fee for '${student.name}' to ${formatIndianRupees(updated.transportMonthlyAmount)}/mo ($cleanRemark)"
        ).onSuccess {
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == updated.id) updated else it }
            )
            scheduleChildSummarySyncForStudent(
                student = updated,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Overrode transport fee for ${student.name} (${formatIndianRupees(updated.transportMonthlyAmount)}/mo)")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to save transport fee override."))
        }
    }
}

fun SchoolViewModel.resetStudentTransportFeeToRoute(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport or Student Register Edit permission required.")
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, "Student cloud record not found.")
        return
    }
    val updated = TransportEngine.resetStudentFeeToRoute(student, state.transportRoutes)
    viewModelScope.launch {
        academicRepo.updateStudentTransportAssignment(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            studentName = student.name,
            usesTransport = updated.usesTransport,
            transportRouteId = updated.transportRouteId,
            transportRouteName = updated.transportRouteName,
            transportStopName = updated.transportStopName,
            transportMonthlyAmount = updated.transportMonthlyAmount,
            transportStopId = updated.transportStopId,
            transportTripType = updated.transportTripType,
            transportStartMonth = updated.transportStartMonth,
            transportEndMonth = updated.transportEndMonth,
            transportFeeOverridden = false,
            transportOverrideRemark = "",
            customAuditAction = "TRANSPORT_FEE_RESET_TO_ROUTE",
            customAuditSummary = "Reset transport fee for '${student.name}' to route rate ${formatIndianRupees(updated.transportMonthlyAmount)}/mo"
        ).onSuccess {
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == updated.id) updated else it }
            )
            scheduleChildSummarySyncForStudent(
                student = updated,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Reset ${student.name} to route fee ${formatIndianRupees(updated.transportMonthlyAmount)}/mo")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to reset fee to route amount."))
        }
    }
}

fun SchoolViewModel.applyLegacyTransportMigration(
    items: List<TransportMigrationItem>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    if (items.isEmpty()) {
        onResult(true, null)
        return
    }
    val patches = items.mapNotNull { item ->
        val docId = state.studentDocIdFor(item.student.id)
        if (docId.isBlank()) return@mapNotNull null
        item.student.toTransportPatch(docId)
    }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_LEGACY_MIGRATED",
            auditSummary = "Assigned session start month (${items.first().assignedStartMonth}) to ${patches.size} legacy transport students"
        ).onSuccess { count ->
            val updatedStudents = items.map { it.student }
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Migrated $count students (start month set to ${items.first().assignedStartMonth})")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to migrate students."))
        }
    }
}

fun SchoolViewModel.applyRouteFeeUpdateToStudents(
    updatedRoute: TransportRouteRecord,
    previewRows: List<TransportFeeApplyPreviewRow>,
    effectiveFromMonth: String,
    orderedSessionMonths: List<String>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = updatedRoute.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val updatedStudents = TransportEngine.buildUpdatedStudentsForFeeChange(
        previewRows = previewRows,
        updatedRoute = updatedRoute,
        effectiveFromMonth = effectiveFromMonth,
        orderedSessionMonths = orderedSessionMonths
    )
    if (updatedStudents.isEmpty()) {
        onResult(true, null)
        return
    }
    val patches = updatedStudents.mapNotNull { st ->
        val docId = state.studentDocIdFor(st.id)
        if (docId.isBlank()) return@mapNotNull null
        st.toTransportPatch(docId)
    }
    viewModelScope.launch {
        academicRepo.batchUpdateStudentTransportFields(
            orgId = orgId,
            schoolDocId = schoolDocId,
            patches = patches,
            auditAction = "TRANSPORT_ROUTE_FEE_APPLIED",
            auditSummary = "Applied '${updatedRoute.routeName}' updated fee to ${patches.size} non-overridden students from $effectiveFromMonth"
        ).onSuccess { count ->
            val byId = updatedStudents.associateBy { it.id }
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { byId[it.id] ?: it }
            )
            scheduleChildSummarySyncForStudents(
                students = updatedStudents,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Applied updated fee to $count students from $effectiveFromMonth")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to apply route fee update."))
        }
    }
}

fun SchoolViewModel.removeStudentFromTransportRoute(
    student: StudentEntity,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, "Student cloud record not found.")
        return
    }
    val removedStudent = TransportEngine.removeStudentFromRoute(student)
    viewModelScope.launch {
        academicRepo.updateStudentTransportAssignment(
            orgId = orgId,
            schoolDocId = schoolDocId,
            studentDocId = studentDocId,
            studentName = student.name,
            usesTransport = false,
            transportRouteId = "",
            transportRouteName = "",
            transportStopName = "",
            transportMonthlyAmount = 0
        ).onSuccess {
            val patchedState = uiState.value.copy(
                allStudents = uiState.value.allStudents.map { if (it.id == removedStudent.id) removedStudent else it }
            )
            scheduleChildSummarySyncForStudent(
                student = removedStudent,
                studentDocId = studentDocId,
                schoolDocId = schoolDocId,
                trigger = com.example.domain.ChildSummaryTrigger.TRANSPORT,
                stateOverride = patchedState
            )
            emitMessage("Removed ${student.name} from transport")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update student transport."))
        }
    }
}

// saveTransportVehicleDocument & deleteTransportVehicleDocument relocated to DriverBridgeViewModelExtensions.kt

fun SchoolViewModel.saveTransportExpenseCategories(
    categories: List<String>,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, "Active school not found.")
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, "Transport Edit permission required.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cleanCats = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        .ifEmpty { TransportSettingsConfig.DEFAULT_TRANSPORT_EXPENSE_CATEGORIES }
    val cfg = state.transportSettingsForSchool(schoolDocId).copy(expenseCategories = cleanCats)
    viewModelScope.launch {
        campusOpsRepo.saveTransportSettings(orgId, cfg, actorName)
            .onSuccess {
                emitMessage("Saved ${cleanCats.size} transport expense categories")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to save transport categories."))
            }
    }
}

fun SchoolViewModel.addTransportExpenseToCashBook(
    dateIso: String,
    route: TransportRouteRecord?,
    vehicleNumber: String,
    transportCategory: String,
    amount: Int,
    paymentMode: PaymentMode,
    note: String,
    billPhotoBase64: String,
    approvedByAdminUid: String = "",
    approvedByAdminName: String = "",
    approvalNote: String = "",
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val schoolDocId = route?.schoolId ?: state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, "Active school not found.")
        return
    }
    val canTransportEdit = CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) || state.canEditTransport
    val canCashEdit = OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, schoolDocId) || state.canEditCashBook
    if (!canTransportEdit && !canCashEdit) {
        onResult(false, "Transport Edit or Cash Book Edit permission required to log vehicle expenses.")
        return
    }
    val cleanCategory = transportCategory.trim()
    if (cleanCategory.isEmpty()) {
        onResult(false, "Please choose an expense category (e.g. Diesel, Repair).")
        return
    }
    val settings = state.cashBookSettingsForSchool(schoolDocId)
    val err = CashBookEngine.validateNewOrEditedEntry(
        entryType = CashBookEntryType.EXPENSE,
        category = "Transport - $cleanCategory",
        amount = amount,
        member = state.accessProfile,
        approvalLimitRs = settings.expenseApprovalLimitRs,
        approvedByAdminUid = approvedByAdminUid
    )
    if (err != null) {
        onResult(false, err)
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val nowMs = System.currentTimeMillis()
    val cleanVeh = vehicleNumber.trim().ifBlank { route?.vehicleNumber.orEmpty() }
    val vehTag = cleanVeh.ifBlank { route?.routeName.orEmpty() }
    val enrichedNote = buildString {
        if (vehTag.isNotBlank()) append("[$vehTag] ")
        append(note.trim())
    }.trim().take(300)

    val entry = CashBookEntryRecord(
        id = "",
        schoolId = schoolDocId,
        dateIso = dateIso.trim().takeIf { LeaveSubDateUtils.isValidIsoDate(it) } ?: LeaveSubDateUtils.todayIso(),
        entryType = CashBookEntryType.EXPENSE,
        category = "Transport - $cleanCategory",
        amount = amount,
        paymentMode = paymentMode,
        note = enrichedNote,
        billPhotoBase64 = billPhotoBase64,
        approvedByAdminUid = approvedByAdminUid.trim(),
        approvedByAdminName = approvedByAdminName.trim(),
        approvalNote = approvalNote.trim(),
        createdByUid = currentUserId,
        createdByName = actorName,
        createdAtMs = nowMs,
        updatedByUid = currentUserId,
        updatedByName = actorName,
        clientEditedAtMs = nowMs,
        sourceModule = "TRANSPORT",
        transportRouteId = route?.id.orEmpty(),
        vehicleNumber = cleanVeh,
        transportCategory = cleanCategory
    )
    viewModelScope.launch {
        officeOpsRepo.addCashBookEntry(orgId, entry)
            .onSuccess {
                emitMessage("Logged ${formatIndianRupees(amount)} ($cleanCategory) into Cash Book")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to log transport expense."))
            }
    }
}

fun SchoolViewModel.editTransportExpenseInCashBook(
    original: CashBookEntryRecord,
    route: TransportRouteRecord?,
    vehicleNumber: String,
    transportCategory: String,
    newAmount: Int,
    newPaymentMode: PaymentMode,
    newNote: String,
    newBillPhotoBase64: String,
    editReason: String,
    approvedByAdminUid: String = original.approvedByAdminUid,
    approvedByAdminName: String = original.approvedByAdminName,
    approvalNote: String = original.approvalNote,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val canTransportEdit = CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, original.schoolId) || state.canEditTransport
    val canCashEdit = OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, original.schoolId) || state.canEditCashBook
    if (!canTransportEdit && !canCashEdit) {
        onResult(false, "Transport Edit or Cash Book Edit permission required.")
        return
    }
    val cleanCat = transportCategory.trim()
    val settings = state.cashBookSettingsForSchool(original.schoolId)
    val err = CashBookEngine.validateNewOrEditedEntry(
        entryType = original.entryType,
        category = "Transport - $cleanCat",
        amount = newAmount,
        member = state.accessProfile,
        approvalLimitRs = settings.expenseApprovalLimitRs,
        approvedByAdminUid = approvedByAdminUid
    )
    if (err != null) {
        onResult(false, err)
        return
    }
    if (editReason.trim().isEmpty()) {
        onResult(false, "Please enter an edit reason.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cleanVeh = vehicleNumber.trim().ifBlank { route?.vehicleNumber.orEmpty() }
    viewModelScope.launch {
        officeOpsRepo.editCashBookEntry(
            orgId = orgId,
            original = original,
            newCategory = "Transport - $cleanCat",
            newAmount = newAmount,
            newPaymentMode = newPaymentMode,
            newNote = newNote,
            newBillPhotoBase64 = newBillPhotoBase64,
            editReason = editReason,
            editorName = actorName,
            approvedByAdminUid = approvedByAdminUid,
            approvedByAdminName = approvedByAdminName,
            approvalNote = approvalNote,
            newTransportRouteId = route?.id.orEmpty(),
            newVehicleNumber = cleanVeh,
            newTransportCategory = cleanCat
        ).onSuccess {
            emitMessage("Updated transport expense ${formatIndianRupees(newAmount)} ($cleanCat)")
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, "Unable to update transport expense."))
        }
    }
}

fun SchoolViewModel.cancelTransportExpenseInCashBook(
    original: CashBookEntryRecord,
    cancelReason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val canTransportEdit = CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, original.schoolId) || state.canEditTransport
    val canCashEdit = OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, original.schoolId) || state.canEditCashBook
    if (!canTransportEdit && !canCashEdit) {
        onResult(false, "Transport Edit or Cash Book Edit permission required.")
        return
    }
    if (cancelReason.trim().isEmpty()) {
        onResult(false, "Please enter a cancellation reason.")
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    viewModelScope.launch {
        officeOpsRepo.cancelCashBookEntry(orgId, original, cancelReason, actorName)
            .onSuccess {
                emitMessage("Cancelled transport expense ${formatIndianRupees(original.amount)}")
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, "Unable to cancel transport expense."))
            }
    }
}

fun SchoolViewModel.generateTransportRouteListPdf(summary: TransportRouteSummary) {
    val state = uiState.value
    val bundle = TransportRoutePdfBundle(
        school = state.activeSchool,
        session = state.filter.session,
        generatedDateIso = LeaveSubDateUtils.todayIso(),
        summary = summary
    )
    launchDocumentPdfJob(title = "Route List • ${summary.route.routeName}", sizeLabel = "A4 Portrait") {
        ExamsStockTransportPdfGenerator.generateTransportRouteListPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateTransportDriverListPdf(summary: TransportRouteSummary) {
    val state = uiState.value
    val bundle = TransportRoutePdfBundle(
        school = state.activeSchool,
        session = state.filter.session,
        generatedDateIso = LeaveSubDateUtils.todayIso(),
        summary = summary
    )
    launchDocumentPdfJob(title = "Driver List • ${summary.route.routeName}", sizeLabel = "A4 Portrait") {
        ExamsStockTransportPdfGenerator.generateTransportDriverListPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateTransportDuesReportPdf(
    duesSummary: TransportDuesSummary,
    unassignedStudents: List<StudentEntity>,
    routes: List<TransportRouteRecord>
) {
    val state = uiState.value
    val bundle = TransportDuesPdfBundle(
        school = state.activeSchool,
        session = state.filter.session,
        generatedDateIso = LeaveSubDateUtils.todayIso(),
        duesSummary = duesSummary,
        unassignedStudents = unassignedStudents,
        routes = routes
    )
    launchDocumentPdfJob(title = "Transport Dues • ${duesSummary.monthCode}", sizeLabel = "A4 Portrait") {
        ExamsStockTransportPdfGenerator.generateTransportDuesAndFeeListPdf(appContext, bundle)
    }
}

fun SchoolViewModel.generateTransportMonthlySummaryPdf(report: TransportMonthlyProfitLossReport) {
    val state = uiState.value
    val bundle = TransportMonthlySummaryPdfBundle(
        school = state.activeSchool,
        generatedDateIso = LeaveSubDateUtils.todayIso(),
        report = report
    )
    launchDocumentPdfJob(title = "Transport Summary • ${report.monthCode}", sizeLabel = "A4 Portrait") {
        ExamsStockTransportPdfGenerator.generateTransportMonthlySummaryPdf(appContext, bundle)
    }
}

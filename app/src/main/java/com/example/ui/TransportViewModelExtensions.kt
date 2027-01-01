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
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (schoolDocId.isBlank()) {
        onResult(false, p10Label(hi, "सक्रिय स्कूल नहीं मिला। कृपया पहले एक स्कूल चुनें।", "Active school not found. Please select a school first."))
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, p10Label(hi, "केवल देखने की अनुमति: रूट सेव करने के लिए स्वामी से परिवहन संपादन अनुमति लें।", "View-only access: Ask the Owner for Transport Edit permission to save routes."))
        return
    }
    if (routeName.trim().isEmpty()) {
        onResult(false, p10Label(hi, "कृपया रूट का नाम दर्ज करें।", "Please enter a route name."))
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
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "रूट '{0}' सेव हो गया।", "Saved route '{0}'", rec.routeName))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन रूट सेव नहीं हो सका। इंटरनेट जाँचकर पुनः प्रयास करें।", "Unable to save transport route. Check internet and try again.")))
            }
    }
}

fun SchoolViewModel.toggleTransportRouteActive(
    route: TransportRouteRecord,
    active: Boolean,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, route.schoolId) && !state.canEditTransport) {
        onResult(false, p10Label(hi, "रूट स्थिति बदलने के लिए परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required to change route status."))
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
                emitMessage(
                    if (active) p10Fmt(uiState.value.phase10HindiLabels, "'{0}' सक्रिय किया गया।", "Activated '{0}'", route.routeName)
                    else p10Fmt(uiState.value.phase10HindiLabels, "'{0}' निष्क्रिय किया गया।", "Deactivated '{0}'", route.routeName)
                )
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "रूट स्थिति अपडेट नहीं हो सकी।", "Unable to update route status.")))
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
    val hi = state.phase10HindiLabels
    val schoolDocId = sourceRoute.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, p10Label(hi, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
        return
    }
    if (sourceRoute.id == targetRoute.id) {
        onResult(false, p10Label(hi, "कृपया कोई दूसरा गंतव्य रूट चुनें।", "Choose a different destination route."))
        return
    }
    val assigned = TransportEngine.checkRouteDeletion(sourceRoute, state.sessionStudents).assignedStudents
    if (assigned.isEmpty()) {
        onResult(false, p10Fmt(hi, "'{0}' पर कोई सक्रिय छात्र नहीं है।", "No active students on '{0}'.", sourceRoute.routeName))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} छात्रों को '{1}' में स्थानांतरित किया गया।", "Moved {0} students to '{1}'", count, targetRoute.routeName))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्र स्थानांतरित नहीं हो सके।", "Unable to move students.")))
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
    val hi = state.phase10HindiLabels
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, p10Label(hi, "परिवहन या छात्र रजिस्टर संपादन अनुमति आवश्यक है।", "Transport or Student Register Edit permission required."))
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, p10Label(hi, "छात्र क्लाउड रिकॉर्ड अभी सिंक नहीं हुआ। थोड़ी देर बाद पुनः प्रयास करें।", "Student cloud record not synced yet. Try again in a moment."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} को {1} से जोड़ा गया ({2}/माह)।", "Assigned {0} to {1} ({2}/mo)", student.name, route.routeName, formatIndianRupees(updated.transportMonthlyAmount)))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्र को रूट से नहीं जोड़ा जा सका।", "Unable to assign student to route.")))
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
    val hi = state.phase10HindiLabels
    val schoolDocId = route.schoolId.ifBlank { state.activeSchoolDocId }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, p10Label(hi, "परिवहन या छात्र रजिस्टर संपादन अनुमति आवश्यक है।", "Transport or Student Register Edit permission required."))
        return
    }
    if (students.isEmpty()) {
        onResult(false, p10Label(hi, "पहले कम से कम एक छात्र चुनें।", "Select at least one student first."))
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
            val freshHi = uiState.value.phase10HindiLabels
            val msg = if (capacityExceeded) {
                p10Fmt(freshHi, "'{1}' पर {0} छात्र अपडेट हुए (चेतावनी: सीट क्षमता {2} से अधिक)।", "Updated {0} students on '{1}' (Warning: exceeds seat capacity of {2})", count, route.routeName, route.seatCapacity)
            } else {
                p10Fmt(freshHi, "'{1}' पर {0} छात्र अपडेट हुए।", "Updated {0} students on '{1}'", count, route.routeName)
            }
            emitMessage(msg)
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "चुने गए छात्र अपडेट नहीं हो सके।", "Unable to update selected students.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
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
            val freshHi = uiState.value.phase10HindiLabels
            emitMessage(p10Fmt(freshHi, "{1} छात्रों का यात्रा प्रकार ({0}) अपडेट किया गया।", "Updated trip type ({0}) for {1} students", p10Label(freshHi, tripType.labelHi, tripType.labelEn), count))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "यात्रा प्रकार अपडेट नहीं हो सके।", "Unable to update trip types.")))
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
    val hi = state.phase10HindiLabels
    val schoolDocId = state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, p10Label(hi, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
        return
    }
    val cleanStart = startMonth.trim().uppercase()
    if (cleanStart.isEmpty()) {
        onResult(false, p10Label(hi, "कृपया प्रारंभ माह चुनें।", "Please choose a start month."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} छात्रों के परिवहन माह अपडेट हुए।", "Updated transport months for {0} students", count))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन माह अपडेट नहीं हो सके।", "Unable to update transport months.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} छात्रों को परिवहन से हटाया गया।", "Removed {0} students from transport", count))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्रों को परिवहन से हटाया नहीं जा सका।", "Unable to remove students from transport.")))
        }
    }
}

fun SchoolViewModel.overrideStudentTransportFee(
    student: StudentEntity,
    newMonthlyAmountRs: Int,
    remark: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    val state = uiState.value
    val hi = state.phase10HindiLabels
    val cleanRemark = remark.trim()
    if (cleanRemark.isEmpty()) {
        onResult(false, p10Label(hi, "छात्र का परिवहन शुल्क बदलने के लिए टिप्पणी अनिवार्य है।", "Remark is mandatory when overriding a student's transport fee."))
        return
    }
    val schoolDocId = state.schoolDocIdByLongId[student.schoolId] ?: state.activeSchoolDocId
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport && !state.canEditStudentRegister) {
        onResult(false, p10Label(hi, "परिवहन या छात्र रजिस्टर संपादन अनुमति आवश्यक है।", "Transport or Student Register Edit permission required."))
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, p10Label(hi, "छात्र क्लाउड रिकॉर्ड नहीं मिला।", "Student cloud record not found."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} का परिवहन शुल्क बदला गया ({1}/माह)।", "Overrode transport fee for {0} ({1}/mo)", student.name, formatIndianRupees(updated.transportMonthlyAmount)))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन शुल्क बदलाव सेव नहीं हो सका।", "Unable to save transport fee override.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या छात्र रजिस्टर संपादन अनुमति आवश्यक है।", "Transport or Student Register Edit permission required."))
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "छात्र क्लाउड रिकॉर्ड नहीं मिला।", "Student cloud record not found."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} को रूट शुल्क {1}/माह पर रीसेट किया गया।", "Reset {0} to route fee {1}/mo", student.name, formatIndianRupees(updated.transportMonthlyAmount)))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "शुल्क रूट दर पर रीसेट नहीं हो सका।", "Unable to reset fee to route amount.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} छात्रों को माइग्रेट किया गया (प्रारंभ माह {1})।", "Migrated {0} students (start month set to {1})", count, items.first().assignedStartMonth))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्र माइग्रेट नहीं हो सके।", "Unable to migrate students.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{1} से {0} छात्रों पर अपडेटेड शुल्क लागू हुआ।", "Applied updated fee to {0} students from {1}", count, effectiveFromMonth))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "रूट शुल्क अपडेट लागू नहीं हो सका।", "Unable to apply route fee update.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
        return
    }
    val studentDocId = state.studentDocIdFor(student.id)
    if (studentDocId.isBlank()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "छात्र क्लाउड रिकॉर्ड नहीं मिला।", "Student cloud record not found."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} को परिवहन से हटाया गया।", "Removed {0} from transport", student.name))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "छात्र परिवहन अपडेट नहीं हो सका।", "Unable to update student transport.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    if (!CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) && !state.canEditTransport) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन संपादन अनुमति आवश्यक है।", "Transport Edit permission required."))
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    val cleanCats = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        .ifEmpty { TransportSettingsConfig.DEFAULT_TRANSPORT_EXPENSE_CATEGORIES }
    val cfg = state.transportSettingsForSchool(schoolDocId).copy(expenseCategories = cleanCats)
    viewModelScope.launch {
        campusOpsRepo.saveTransportSettings(orgId, cfg, actorName)
            .onSuccess {
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} परिवहन खर्च श्रेणियाँ सेव हो गईं।", "Saved {0} transport expense categories", cleanCats.size))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन श्रेणियाँ सेव नहीं हो सकीं।", "Unable to save transport categories.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "सक्रिय स्कूल नहीं मिला।", "Active school not found."))
        return
    }
    val canTransportEdit = CampusOpsAccessEvaluator.canEditTransport(state.accessProfile, schoolDocId) || state.canEditTransport
    val canCashEdit = OfficeOpsAccessEvaluator.canEditCashBook(state.accessProfile, schoolDocId) || state.canEditCashBook
    if (!canTransportEdit && !canCashEdit) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "वाहन खर्च दर्ज करने के लिए परिवहन या रोकड़ बही संपादन अनुमति आवश्यक है।", "Transport Edit or Cash Book Edit permission required to log vehicle expenses."))
        return
    }
    val cleanCategory = transportCategory.trim()
    if (cleanCategory.isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया खर्च श्रेणी चुनें (जैसे डीज़ल, मरम्मत)।", "Please choose an expense category (e.g. Diesel, Repair)."))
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
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "{0} ({1}) रोकड़ बही में दर्ज किया गया।", "Logged {0} ({1}) into Cash Book", formatIndianRupees(amount), cleanCategory))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन खर्च दर्ज नहीं हो सका।", "Unable to log transport expense.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या रोकड़ बही संपादन अनुमति आवश्यक है।", "Transport Edit or Cash Book Edit permission required."))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया संपादन का कारण लिखें।", "Please enter an edit reason."))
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
            emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "परिवहन खर्च {0} ({1}) अपडेट हो गया।", "Updated transport expense {0} ({1})", formatIndianRupees(newAmount), cleanCat))
            onResult(true, null)
        }.onFailure { e ->
            onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन खर्च अपडेट नहीं हो सका।", "Unable to update transport expense.")))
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
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "परिवहन या रोकड़ बही संपादन अनुमति आवश्यक है।", "Transport Edit or Cash Book Edit permission required."))
        return
    }
    if (cancelReason.trim().isEmpty()) {
        onResult(false, p10Label(uiState.value.phase10HindiLabels, "कृपया रद्द करने का कारण लिखें।", "Please enter a cancellation reason."))
        return
    }
    val actorName = state.currentMember?.name?.ifBlank { state.currentMember.email } ?: "Staff"
    viewModelScope.launch {
        officeOpsRepo.cancelCashBookEntry(orgId, original, cancelReason, actorName)
            .onSuccess {
                emitMessage(p10Fmt(uiState.value.phase10HindiLabels, "परिवहन खर्च {0} रद्द किया गया।", "Cancelled transport expense {0}", formatIndianRupees(original.amount)))
                onResult(true, null)
            }
            .onFailure { e ->
                onResult(false, friendlyFirestoreErrorMessage(e, p10Label(uiState.value.phase10HindiLabels, "परिवहन खर्च रद्द नहीं हो सका।", "Unable to cancel transport expense.")))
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

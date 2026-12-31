package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportStop
import com.example.domain.TransportTripType
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt
import com.example.domain.i18n.suiteUiStr
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentRegisterTransportSection(
    isHindi: Boolean,
    usesTransport: Boolean,
    onUsesTransportChange: (Boolean) -> Unit,
    routes: List<TransportRouteRecord>,
    allSchoolStudents: List<StudentEntity>,
    existingStudentId: Long?,
    selectedRouteId: String,
    selectedStopId: String,
    selectedStopName: String,
    routeDisplayFallback: String,
    onRouteDisplayFallbackChange: (String) -> Unit,
    selectedTripType: TransportTripType,
    selectedStartMonth: String,
    selectedEndMonth: String,
    chargedMonths: List<String>,
    amountText: String,
    onAmountTextChange: (String) -> Unit,
    feeOverridden: Boolean,
    overrideRemark: String,
    onOverrideRemarkChange: (String) -> Unit,
    overCapacityAcknowledged: Boolean,
    onOverCapacityAcknowledgedChange: (Boolean) -> Unit,
    onSelectRoute: (TransportRouteRecord) -> Unit,
    onSelectStop: (TransportRouteRecord, TransportStop) -> Unit,
    onSelectTripType: (TransportTripType) -> Unit,
    onSelectStartMonth: (String) -> Unit,
    onSelectEndMonth: (String) -> Unit,
    onToggleOverride: (Boolean) -> Unit,
    onResetToRouteFee: () -> Unit,
    canNavigateToTransport: Boolean,
    onCreateRouteShortcut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("register_transport_section"),
        verticalArrangement = Arrangement.spacedBy(spacing.sm)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p10Label(isHindi, "स्कूल वाहन सुविधा", "Uses School Transport"),
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "शुल्क चार्ट में मासिक वाहन शुल्क जोड़ेगा",
                        "Adds monthly Transport fee column for this student"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            Switch(
                checked = usesTransport,
                onCheckedChange = onUsesTransportChange,
                modifier = Modifier.testTag("register_dialog_transport_switch")
            )
        }

        if (usesTransport) {
            if (routes.isEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Subtle,
                    tintOverride = colors.warningMoneyDueContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_no_routes_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.md),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी कोई सक्रिय रूट नहीं बना है। पहले वाहन रूट बनाएं या मैन्युअल लिखें।",
                                "No transport routes exist yet. Create a route first or enter details below."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warningMoneyDue
                        )
                        if (canNavigateToTransport) {
                            GlassButton(
                                text = p10Label(isHindi, "रूट बनाएं", "Create Transport Route"),
                                variant = GlassButtonVariant.Secondary,
                                onClick = onCreateRouteShortcut,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_create_route_shortcut")
                            )
                        }
                    }
                }
            } else {
                val pickedRoute = routes.firstOrNull { it.id == selectedRouteId }
                Text(
                    text = p10Label(isHindi, "रूट चुनें *", "Select Transport Route *"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryAccent,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    routes.forEach { rt ->
                        val seatsUsed = allSchoolStudents.count { TransportEngine.studentMatchesRoute(it, rt) }
                        GlassChip(
                            label = "${rt.routeName} (${formatIndianRupees(rt.monthlyFeeRs)} • $seatsUsed/${rt.seatCapacity})",
                            selected = selectedRouteId == rt.id,
                            onClick = { onSelectRoute(rt) }
                        )
                    }
                }

                if (pickedRoute != null) {
                    val targetIds = if (existingStudentId != null && existingStudentId > 0L) {
                        setOf(existingStudentId)
                    } else {
                        setOf(-999999L)
                    }
                    val wouldExceed = TransportEngine.willExceedCapacity(pickedRoute, allSchoolStudents, targetIds)
                    if (wouldExceed) {
                        GlassSurface(
                            shape = RoundedCornerShape(radii.sm),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.negativeAmountContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(spacing.sm)) {
                                Text(
                                    text = suiteUiFmt(isHindi, "⚠ रूट '{0}' की सीटें ({1}) भर चुकी हैं।", "⚠ Seats on '{0}' ({1}) are full.", pickedRoute.routeName, pickedRoute.seatCapacity),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.negativeAmount,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Checkbox(
                                        checked = overCapacityAcknowledged,
                                        onCheckedChange = onOverCapacityAcknowledgedChange
                                    )
                                    Text(
                                        text = p10Label(isHindi, "क्षमता से अधिक जोड़ने की पुष्टि करें", "Confirm over-capacity assignment"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (pickedRoute.stops.isNotEmpty()) {
                        Text(
                            text = p10Label(isHindi, "स्टॉप चुनें", "Select Stop"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            pickedRoute.stops.forEach { st ->
                                val stopFee = pickedRoute.effectiveFeeFor(
                                    stopId = st.stopId,
                                    stopName = st.stopName,
                                    tripType = selectedTripType
                                )
                                val isSel = (selectedStopId.isNotBlank() && st.stopId == selectedStopId) ||
                                    selectedStopName.equals(st.stopName, ignoreCase = true)
                                GlassChip(
                                    label = "${st.stopName} (${formatIndianRupees(stopFee)})",
                                    selected = isSel,
                                    onClick = { onSelectStop(pickedRoute, st) }
                                )
                            }
                        }
                    }
                }

                Text(
                    text = p10Label(isHindi, "यात्रा प्रकार", "Trip Type"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    TransportTripType.entries.forEach { trip ->
                        GlassChip(
                            label = suiteUiStr(isHindi, trip.labelHi, trip.labelEn),
                            selected = selectedTripType == trip,
                            onClick = { onSelectTripType(trip) },
                            modifier = Modifier.testTag("register_trip_${trip.wireValue}")
                        )
                    }
                }

                Text(
                    text = p10Label(isHindi, "शुरुआती महीना *", "Start Month *"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    chargedMonths.forEach { m ->
                        GlassChip(
                            label = m,
                            selected = selectedStartMonth.equals(m, ignoreCase = true),
                            onClick = { onSelectStartMonth(m) }
                        )
                    }
                }

                Text(
                    text = p10Label(isHindi, "समाप्ति महीना (वैकल्पिक)", "End Month (Optional)"),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = p10Label(isHindi, "पूरा सत्र", "Full Session"),
                        selected = selectedEndMonth.isBlank(),
                        onClick = { onSelectEndMonth("") }
                    )
                    chargedMonths.forEach { m ->
                        GlassChip(
                            label = m,
                            selected = selectedEndMonth.equals(m, ignoreCase = true),
                            onClick = { onSelectEndMonth(m) }
                        )
                    }
                }

                if (pickedRoute != null) {
                    val computedFee = pickedRoute.effectiveFeeFor(
                        stopId = selectedStopId,
                        stopName = selectedStopName,
                        tripType = selectedTripType
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = suiteUiFmt(isHindi, "स्वचालित फीस: {0}/माह", "Route/Stop Rate: {0}/mo", formatIndianRupees(computedFee)),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = p10Label(isHindi, "व्यक्तिगत शुल्क बदलें", "Override Amount Manually"),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = feeOverridden,
                            onCheckedChange = onToggleOverride,
                            modifier = Modifier.testTag("register_transport_override_switch")
                        )
                    }
                    if (feeOverridden) {
                        GlassButton(
                            text = suiteUiFmt(isHindi, "रूट फीस ({0}) पर रीसेट करें", "Reset to Route Fee ({0})", formatIndianRupees(computedFee)),
                            variant = GlassButtonVariant.Secondary,
                            onClick = onResetToRouteFee,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_transport_reset_fee_btn")
                        )
                    }
                }
            }

            GlassTextField(
                value = routeDisplayFallback,
                onValueChange = onRouteDisplayFallbackChange,
                label = p10Label(isHindi, "रूट / स्टॉप लेबल", "Route / Stop Label"),
                singleLine = true,
                modifier = Modifier.testTag("register_dialog_route_input")
            )
            GlassTextField(
                value = amountText,
                onValueChange = {
                    val digits = it.filter { ch -> ch.isDigit() }
                    onAmountTextChange(digits)
                    if (!feeOverridden && routes.isNotEmpty()) {
                        onToggleOverride(true)
                    }
                },
                label = p10Label(isHindi, "मासिक ₹ *", "Monthly Rs. *"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.testTag("register_dialog_transport_amount_input")
            )
            if (feeOverridden) {
                GlassTextField(
                    value = overrideRemark,
                    onValueChange = onOverrideRemarkChange,
                    label = p10Label(isHindi, "ओवरराइड टिप्पणी *", "Override Remark *"),
                    placeholder = p10Label(isHindi, "उदा. भाई-बहन या आधे रूट की छूट", "e.g., Sibling discount / half-route concession"),
                    singleLine = true,
                    modifier = Modifier.testTag("register_transport_override_remark_input")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentClassSectionChangeDialog(
    viewModel: SchoolViewModel,
    student: StudentEntity,
    availableClasses: List<String>,
    onDismiss: () -> Unit,
    isHindi: Boolean = viewModel.uiState.value.phase10HindiLabels
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var selectedClass by remember { mutableStateOf(student.className) }
    var selectedSection by remember { mutableStateOf(student.section.ifBlank { "A" }) }
    var rollNoText by remember { mutableStateOf(student.rollNo.toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedClass, selectedSection) {
        if (!selectedClass.equals(student.className, ignoreCase = true) ||
            !selectedSection.equals(student.section, ignoreCase = true)
        ) {
            val nextRoll = viewModel.suggestRollNo(
                schoolId = student.schoolId,
                session = student.session,
                className = selectedClass,
                section = selectedSection
            )
            rollNoText = nextRoll.toString()
        }
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "कक्षा व सेक्शन बदलें", "Change Class & Section"),
        subtitle = p10Fmt(isHindi, "{0} • वर्तमान: कक्षा {1}-{2} (रोल {3})", "{0} • Current: Class {1}-{2} (Roll {3})", student.name, student.className, student.section, student.rollNo),
        confirmLabel = p10Label(isHindi, "कक्षा / सेक्शन अपडेट करें", "Update Class / Section"),
        onConfirm = {
            viewModel.changeStudentClassAndSection(
                student = student,
                newClassName = selectedClass,
                newSection = selectedSection,
                newRollNo = rollNoText.toIntOrNull() ?: student.rollNo
            ) { ok, err ->
                if (ok) onDismiss() else errorMsg = err
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        errorMsg?.takeIf { it.isNotBlank() }?.let { err ->
            Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        Text(p10Label(isHindi, "नई कक्षा:", "New Class:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            availableClasses.forEach { cls ->
                GlassChip(
                    label = cls,
                    selected = selectedClass.equals(cls, ignoreCase = true),
                    onClick = { selectedClass = cls }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm), modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = selectedSection,
                    onValueChange = { selectedSection = it.uppercase() },
                    label = p10Label(isHindi, "नया सेक्शन", "New Section"),
                    singleLine = true
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                GlassTextField(
                    value = rollNoText,
                    onValueChange = { rollNoText = it.filter { ch -> ch.isDigit() } },
                    label = p10Label(isHindi, "नया रोल नं.", "New Roll No."),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        }
    }
}

@Composable
internal fun StudentStatusChangeDialog(
    viewModel: SchoolViewModel,
    student: StudentEntity,
    onUpgradePlan: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val uiState = viewModel.uiState.value
    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val stuDocId = uiState.studentDocIdFor(student.id)
    val tcIndex = remember(uiState.schoolCertificates) {
        com.example.domain.StudentLifecycle.buildTcIssuedIndex(uiState.schoolCertificates)
    }
    val isCurrentlyActive = com.example.domain.StudentLifecycle.isActive(
        student = student,
        studentDocId = stuDocId,
        tcIndex = tcIndex,
        schoolDocId = schoolDocId
    )
    var planLimitError by remember { mutableStateOf<String?>(null) }

    if (isCurrentlyActive) {
        LaunchedEffect(stuDocId, schoolDocId) {
            if (stuDocId.isNotBlank()) {
                viewModel.loadStudentDocumentsForStudent(stuDocId, schoolDocId)
                viewModel.loadLibraryLoansForLeavingCheckIfNeeded(schoolDocId)
            }
        }
        val todayIso = remember { LeaveSubDateUtils.todayIso() }
        val activePickups = uiState.authorizedPickups.count {
            it.schoolId == schoolDocId && it.studentId == stuDocId && it.active
        }
        val openPasses = uiState.gatePasses.count {
            it.schoolId == schoolDocId && it.studentId == stuDocId && !it.isCancelled && it.dateIso >= todayIso
        }
        val originalsToReturn = uiState.originalDocumentsToReturnForStudent(stuDocId, schoolDocId)
        val libraryClearance = uiState.libraryClearanceForStudent(stuDocId, schoolDocId)
        LeaveSchoolConfirmDialog(
            student = student,
            issueTc = false,
            initialDateIso = student.leftDate.ifBlank { todayIso },
            initialReason = student.leftReason,
            activePickupsCount = activePickups,
            openGatePassesCount = openPasses,
            originalDocumentsToReturn = originalsToReturn,
            libraryClearance = libraryClearance,
            isHindi = isHindi,
            onConfirm = { dateIso, reason ->
                viewModel.executeAtomicStudentLeave(
                    student = student,
                    leftDateIso = dateIso,
                    leftReason = reason,
                    issueTc = false
                ) { ok, _, _ ->
                    if (ok) onDismiss()
                }
            },
            onDismiss = onDismiss
        )
    } else {
        val availableSessions = remember(uiState.allStudents, uiState.filter.session) {
            (listOf(uiState.filter.session) + uiState.allStudents.map { it.session })
                .filter { it.isNotBlank() }
                .distinct()
        }
        ReadmitStudentDialog(
            student = student,
            availableSessions = availableSessions,
            availableClasses = uiState.activeSchoolClassNames,
            defaultSession = uiState.filter.session,
            isHindi = isHindi,
            planLimitBlockedMessage = planLimitError,
            onUpgradePlan = onUpgradePlan,
            onConfirm = { targetSession, targetClass, targetSec, reason ->
                viewModel.readmitLeftStudent(
                    student = student,
                    targetSession = targetSession,
                    targetClassName = targetClass,
                    targetSection = targetSec,
                    reason = reason,
                    onPlanLimitBlocked = { blockedMsg -> planLimitError = blockedMsg }
                ) { ok, _ ->
                    if (ok) onDismiss()
                }
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun SiblingLinkDialog(
    viewModel: SchoolViewModel,
    primaryStudent: StudentEntity,
    allSchoolStudents: List<StudentEntity>,
    onDismiss: () -> Unit,
    isHindi: Boolean = viewModel.uiState.value.phase10HindiLabels
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    var search by remember { mutableStateOf(primaryStudent.fatherName.ifBlank { primaryStudent.mobile }) }
    val selectedSiblingIds = remember {
        mutableStateListOf<Long>().apply {
            if (primaryStudent.siblingGroupId.isNotBlank()) {
                allSchoolStudents
                    .filter { it.id != primaryStudent.id && it.siblingGroupId.equals(primaryStudent.siblingGroupId, ignoreCase = true) }
                    .forEach { add(it.id) }
            }
        }
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val candidates = remember(allSchoolStudents, primaryStudent.id, search) {
        val q = search.trim().lowercase()
        allSchoolStudents
            .filter { it.id != primaryStudent.id }
            .filter {
                q.isBlank() ||
                    it.name.lowercase().contains(q) ||
                    it.fatherName.lowercase().contains(q) ||
                    it.motherName.lowercase().contains(q) ||
                    it.mobile.lowercase().contains(q) ||
                    it.admNo.lowercase().contains(q)
            }
            .take(30)
    }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = p10Label(isHindi, "भाई-बहन जोड़ें", "Link Siblings"),
        subtitle = primaryStudent.name,
        confirmLabel = p10Fmt(isHindi, "चयनित जोड़ें ({0})", "Link Selected ({0})", selectedSiblingIds.size),
        onConfirm = {
            viewModel.linkStudentsAsSiblings(primaryStudent, selectedSiblingIds.toList()) { ok, err ->
                if (ok) onDismiss() else errorMsg = err
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द करें", "Cancel"),
        onDismiss = onDismiss
    ) {
        errorMsg?.takeIf { it.isNotBlank() }?.let { err ->
            Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall)
        }
        GlassTextField(
            value = search,
            onValueChange = { search = it },
            label = p10Label(isHindi, "पिता का नाम, मोबाइल या छात्र नाम खोजें", "Search by father name, mobile, student name"),
            leadingIcon = Icons.Default.Search,
            singleLine = true
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            candidates.forEach { cand ->
                val checked = cand.id in selectedSiblingIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            if (checked) selectedSiblingIds.remove(cand.id) else selectedSiblingIds.add(cand.id)
                        }
                        .padding(vertical = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = {
                            if (checked) selectedSiblingIds.remove(cand.id) else selectedSiblingIds.add(cand.id)
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${cand.name} (${cand.className}-${cand.section}, Adm ${cand.admNo})",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            p10Fmt(isHindi, "पिता: {0} • मो.: {1}", "Father: {0} • Mob: {1}", cand.fatherName.ifBlank { "—" }, cand.mobile.ifBlank { "—" }),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        }
        if (primaryStudent.siblingGroupId.isNotBlank()) {
            GlassButton(
                text = p10Fmt(isHindi, "{0} को परिवार समूह से अलग करें", "Unlink {0} from family group", primaryStudent.name),
                variant = GlassButtonVariant.Text,
                isDestructive = true,
                onClick = {
                    viewModel.unlinkStudentFromSiblings(primaryStudent) { ok, err ->
                        if (ok) onDismiss() else errorMsg = err
                    }
                }
            )
        }
    }
}

package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.BusSummaryContract
import com.example.domain.FeeStructureConfig
import com.example.domain.SuiteErpInsightsEngine
import com.example.domain.TransportDeleteCheckResult
import com.example.domain.TransportEngine
import com.example.domain.TransportMigrationItem
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportRouteSummary
import com.example.domain.TransportSchoolSummary
import com.example.domain.VehicleOwnershipType
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.domain.i18n.suiteUiFmt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportRoutesTab(
    isHindi: Boolean,
    canEdit: Boolean,
    isOwner: Boolean = false,
    planEvaluation: com.example.domain.TransportPlanEvaluation? = null,
    pendingPlanRequest: com.example.domain.TransportPlanRequestDocument? = null,
    onOpenChoosePlan: () -> Unit = {},
    allRoutesForSchool: List<TransportRouteRecord>,
    schoolStudents: List<StudentEntity>,
    schoolSummary: TransportSchoolSummary,
    structure: FeeStructureConfig,
    viewModel: SchoolViewModel,
    onJumpToNeedsAttentionStudents: () -> Unit,
    onJumpToAssignRouteStudents: (String) -> Unit
) {
    val context = LocalContext.current
    val spacing = AppTheme.spacing
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    var showInactiveRoutes by remember { mutableStateOf(true) }
    var showRouteDialog by remember { mutableStateOf(false) }
    var editingRoute by remember { mutableStateOf<TransportRouteRecord?>(null) }
    var deleteDialogTarget by remember { mutableStateOf<Pair<TransportRouteRecord, TransportDeleteCheckResult>?>(null) }
    var applyFeeTargetRoute by remember { mutableStateOf<TransportRouteRecord?>(null) }
    var driverLinkTargetRoute by remember { mutableStateOf<TransportRouteRecord?>(null) }

    val displayedSummaries = remember(schoolSummary.routeSummaries, showInactiveRoutes) {
        if (showInactiveRoutes) schoolSummary.routeSummaries
        else schoolSummary.routeSummaries.filter { it.route.active }
    }

    val scrollBottomPad = rememberScrollBottomPadding()
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("transport_routes_list"),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.sm,
                bottom = if (canEdit) DesignTokens.Spacing.xl else scrollBottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            if (planEvaluation != null) {
                item(key = "transport_plan_card") {
                    TransportPlanSummaryCard(
                        evaluation = planEvaluation,
                        routes = allRoutesForSchool,
                        pendingRequest = pendingPlanRequest,
                        isOwner = isOwner,
                        isHindi = isHindi,
                        onOpenChoosePlan = onOpenChoosePlan
                    )
                }
            }

            if (schoolSummary.routeSummaries.isNotEmpty()) {
                item(key = "transport_fleet_health_summary") {
                    val fleetHealth = remember(schoolSummary) {
                        SuiteErpInsightsEngine.computeFleetHealthSummary(schoolSummary)
                    }
                    val capRatio = if (fleetHealth.totalCapacity > 0) {
                        (fleetHealth.totalSeatsUsed.toFloat() / fleetHealth.totalCapacity.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    GlassCard(
                        intensity = GlassIntensity.Regular,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_fleet_health_card")
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "फ़्लीट स्वास्थ्य सारांश", "Fleet Health Summary"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            StatusChip(
                                label = suiteUiFmt(isHindi, "सक्रिय {0}/{1} • उपयोग {2}%", "Active {0}/{1} • {2}% Fill", fleetHealth.activeRoutes, fleetHealth.totalRoutes, fleetHealth.occupancyPercent),
                                tone = if (fleetHealth.overCapacityCount > 0) StatusTone.WARNING else StatusTone.SUCCESS,
                                isHindi = isHindi
                            )
                        }
                        LinearProgressIndicator(
                            progress = { capRatio },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (fleetHealth.overCapacityCount > 0) colors.negativeAmount else colors.primaryAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    GlassChip(
                        label = if (showInactiveRoutes) p10Label(isHindi, "बंद रूट भी दिख रहे हैं", "Showing Inactive")
                        else p10Label(isHindi, "केवल सक्रिय रूट", "Active Only"),
                        selected = showInactiveRoutes,
                        onClick = { showInactiveRoutes = !showInactiveRoutes }
                    )
                }
            }

            if (schoolSummary.unassignedTransportStudents.isNotEmpty()) {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(radii.md),
                        intensity = GlassIntensity.Regular,
                        tintOverride = colors.warningMoneyDueContainer,
                        borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(spacing.md),
                            verticalArrangement = Arrangement.spacedBy(spacing.sm)
                        ) {
                            Text(
                                text = suiteUiFmt(isHindi, "{0} छात्र ट्रांसपोर्ट पर हैं पर किसी रूट से नहीं जुड़े हैं।", "{0} transport student(s) have no route linked yet.", schoolSummary.unassignedTransportStudents.size),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.warningMoneyDue
                            )
                            GlassButton(
                                text = p10Label(isHindi, "छात्र टैब में ठीक करें", "Review in Students Tab"),
                                onClick = onJumpToNeedsAttentionStudents,
                                variant = GlassButtonVariant.Secondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("transport_fix_unassigned_button")
                            )
                        }
                    }
                }
            }

            if (displayedSummaries.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई रूट नहीं", "No Transport Routes"),
                        message = p10Label(
                            isHindi,
                            "अभी कोई वाहन रूट नहीं बना है। नीचे 'नया रूट जोड़ें' दबाएँ।",
                            "No transport routes configured yet. Tap 'Add Route / Vehicle' below."
                        ),
                        icon = Icons.Default.DirectionsBus
                    )
                }
            } else {
                items(displayedSummaries, key = { it.route.id }) { summary ->
                    val entitlement = planEvaluation?.entitlementFor(summary.route.id, summary.route.vehicleType)
                    TransportRouteCard(
                        summary = summary,
                        entitlement = entitlement,
                        canEdit = canEdit,
                        isHindi = isHindi,
                        onCallDriver = { phone ->
                            if (phone.isNotBlank()) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                                }
                            }
                        },
                        onEdit = { editingRoute = summary.route; showRouteDialog = true },
                        onToggleActive = {
                            viewModel.toggleTransportRouteActive(summary.route, !summary.route.active)
                        },
                        onDeleteRequest = {
                            val check = TransportEngine.checkRouteDeletion(summary.route, schoolStudents)
                            deleteDialogTarget = summary.route to check
                        },
                        onApplyFeesToStudents = { applyFeeTargetRoute = summary.route },
                        onAssignStudents = { onJumpToAssignRouteStudents(summary.route.id) },
                        onPrintRouteList = { viewModel.generateTransportRouteListPdf(summary) },
                        onPrintDriverList = { viewModel.generateTransportDriverListPdf(summary) },
                        onOpenDriverLink = { driverLinkTargetRoute = summary.route }
                    )
                }
            }
        }

        if (canEdit) {
            StickyGlassActionBar(
                summaryText = p10Label(isHindi, "कुल सक्रिय रूट", "Active Routes"),
                summaryValue = "${allRoutesForSchool.count { it.active }}",
                applyNavigationBarInsets = false
            ) {
                GlassButton(
                    text = p10Label(isHindi, "नया रूट जोड़ें", "Add Route / Vehicle"),
                    onClick = { editingRoute = null; showRouteDialog = true },
                    variant = GlassButtonVariant.Primary,
                    leadingIcon = Icons.Default.Add,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_add_route_button")
                )
            }
        }
    }

    if (showRouteDialog) {
        var pendingPlanPinned by remember(editingRoute) { mutableStateOf(editingRoute?.planPinned ?: false) }
        TransportRouteEditorDialog(
            existing = editingRoute,
            isHindi = isHindi,
            isOwner = isOwner,
            currentClassPaidSlotsFor = { cls ->
                when (cls) {
                    com.example.domain.TransportVehicleClass.BUS -> planEvaluation?.effectiveBusSlots ?: 0
                    com.example.domain.TransportVehicleClass.VAN -> planEvaluation?.effectiveVanSlots ?: 0
                }
            },
            otherPinnedCountFor = { cls ->
                allRoutesForSchool.count { r ->
                    r.active &&
                        r.id != editingRoute?.id &&
                        r.planPinned &&
                        com.example.domain.TransportPlanEngine.classifyVehicleClass(r.vehicleType) == cls
                }
            },
            planPinned = pendingPlanPinned,
            onPlanPinnedChange = { pendingPlanPinned = it },
            onDismiss = { showRouteDialog = false },
            onSave = { name, vehNo, vehType, cap, driver, phone, fee, stops, pickupFee, dropFee, ownership, contractor, contractorPhone, rent, licNo, licExp, condName, condPhone, setError ->
                viewModel.saveTransportRouteRecord(
                    existing = editingRoute,
                    routeName = name,
                    vehicleNumber = vehNo,
                    vehicleType = vehType,
                    seatCapacity = cap,
                    driverName = driver,
                    driverPhone = phone,
                    monthlyFeeRs = fee,
                    stops = stops,
                    pickupOnlyFeeRs = pickupFee,
                    dropOnlyFeeRs = dropFee,
                    vehicleOwnership = ownership,
                    ownerContractorName = contractor,
                    ownerContractorPhone = contractorPhone,
                    monthlyRentRs = rent,
                    driverLicenceNo = licNo,
                    driverLicenceExpiryIso = licExp,
                    conductorName = condName,
                    conductorPhone = condPhone,
                    active = editingRoute?.active ?: true,
                    planPinned = if (isOwner) pendingPlanPinned else (editingRoute?.planPinned ?: false)
                ) { ok, err ->
                    if (ok) showRouteDialog = false else setError(err ?: p10Label(isHindi, "रूट सेव नहीं हो सका", "Unable to save route"))
                }
            }
        )
    }

    deleteDialogTarget?.let { (route, check) ->
        BlockedOrConfirmDeleteRouteDialog(
            route = route,
            checkResult = check,
            alternativeRoutes = allRoutesForSchool.filter { it.id != route.id && it.active },
            isHindi = isHindi,
            onDismiss = { deleteDialogTarget = null },
            onDeactivate = {
                viewModel.toggleTransportRouteActive(route, false) { ok, _ ->
                    if (ok) deleteDialogTarget = null
                }
            },
            onMoveAllStudents = { targetRoute, preserveOverrides, setErr ->
                viewModel.moveAllStudentsFromRoute(
                    sourceRoute = route,
                    targetRoute = targetRoute,
                    preserveOverriddenFees = preserveOverrides
                ) { ok, err ->
                    if (ok) deleteDialogTarget = null else setErr(err ?: p10Label(isHindi, "स्थानांतरण विफल", "Move failed"))
                }
            },
            onConfirmDeleteEmpty = {
                viewModel.deleteTransportRouteRecord(route) { ok, _ ->
                    if (ok) deleteDialogTarget = null
                }
            }
        )
    }

    applyFeeTargetRoute?.let { rt ->
        ApplyRouteFeePreviewDialog(
            route = rt,
            schoolStudents = schoolStudents,
            structure = structure,
            isHindi = isHindi,
            onDismiss = { applyFeeTargetRoute = null },
            onConfirmApply = { rows, effMonth, setErr ->
                viewModel.applyRouteFeeUpdateToStudents(
                    updatedRoute = rt,
                    previewRows = rows,
                    effectiveFromMonth = effMonth,
                    orderedSessionMonths = structure.monthOrder
                ) { ok, err ->
                    if (ok) applyFeeTargetRoute = null else setErr(err ?: p10Label(isHindi, "अपडेट विफल", "Update failed"))
                }
            }
        )
    }

    driverLinkTargetRoute?.let { rt ->
        val uiSnap = viewModel.uiState.value
        val canManageDriverLinks = com.example.domain.DriverBridgeAccessPolicy.canManageDriverLinks(
            uiSnap.accessProfile,
            rt.schoolId.ifBlank { uiSnap.activeSchoolDocId }
        )
        BusDriverLinkDialog(
            route = rt,
            schoolDisplayName = uiSnap.activeSchool.name,
            isHindi = isHindi,
            canManage = canManageDriverLinks,
            viewModel = viewModel,
            vehicleEntitlement = planEvaluation?.entitlementFor(rt.id, rt.vehicleType),
            onDismiss = { driverLinkTargetRoute = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransportRouteCard(
    summary: TransportRouteSummary,
    entitlement: com.example.domain.VehiclePlanEntitlement? = null,
    canEdit: Boolean,
    isHindi: Boolean,
    onCallDriver: (String) -> Unit,
    onEdit: () -> Unit,
    onToggleActive: () -> Unit,
    onDeleteRequest: () -> Unit,
    onApplyFeesToStudents: () -> Unit,
    onAssignStudents: () -> Unit,
    onPrintRouteList: () -> Unit,
    onPrintDriverList: () -> Unit,
    onOpenDriverLink: () -> Unit
) {
    val route = summary.route
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    var showStopsTable by remember { mutableStateOf(false) }

    GlassCard(
        intensity = if (route.active) GlassIntensity.Regular else GlassIntensity.Subtle,
        borderOverride = when {
            summary.isOverCapacity -> BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.7f))
            else -> null
        },
        modifier = Modifier.testTag("transport_route_card_${route.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.DirectionsBus,
                contentDescription = null,
                tint = if (route.active) colors.primaryAccent else colors.textSecondary
            )
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = route.routeName + if (!route.active) p10Label(isHindi, " (बंद)", " (Inactive)") else "",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                Text(
                    text = "${route.vehicleType} ${route.vehicleNumber.ifBlank { "-" }} • ${route.vehicleOwnership.label(isHindi)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusChip(
                label = "${summary.seatsUsed}/${route.seatCapacity}",
                tone = if (summary.isOverCapacity) StatusTone.ERROR else StatusTone.SUCCESS,
                isHindi = isHindi
            )
        }

        if (route.seatCapacity > 0) {
            val seatFill = (summary.seatsUsed.toFloat() / route.seatCapacity.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { seatFill },
                modifier = Modifier.fillMaxWidth(),
                color = if (summary.isOverCapacity) colors.negativeAmount else colors.positiveAmount,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        if (route.active && entitlement != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
            ) {
                VehiclePlanTierBadge(entitlement = entitlement, isHindi = isHindi)
                if (entitlement.isPinned && entitlement.planTier == com.example.domain.TransportPlanTier.PAID) {
                    StatusChip(
                        label = p10Label(isHindi, "पेड स्लॉट पिन", "Pinned slot"),
                        tone = StatusTone.INFO,
                        isHindi = isHindi
                    )
                }
            }
            VehicleOverLimitNotice(entitlement = entitlement, isHindi = isHindi)
        }

        if (summary.isOverCapacity) {
            Text(
                text = suiteUiFmt(isHindi, "सीट क्षमता से अधिक छात्र हैं", "Over capacity ({0}/{1})", summary.seatsUsed, route.seatCapacity),
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount,
                fontWeight = FontWeight.Bold
            )
        }
        if (summary.seatsUsed > BusSummaryContract.MAX_CHILD_KEYS_PER_BUS) {
            Text(
                text = suiteUiFmt(isHindi, "इस रूट पर {0} सक्रिय छात्र हैं। ड्राइवर बोर्डिंग सूची {1} छात्रों तक सीमित रहेगी; कृपया छात्रों को दो बस रूट में बाँटें।", "{0} active riders on this route. Driver boarding allow-list caps at {1} students; split riders across buses.", summary.seatsUsed, BusSummaryContract.MAX_CHILD_KEYS_PER_BUS),
                style = MaterialTheme.typography.labelSmall,
                color = colors.negativeAmount,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("transport_over_120_warning_${route.id}")
            )
        }

        Text(
            text = buildString {
                append("${p10Label(isHindi, "ड्राइवर", "Driver")}: ${route.driverName.ifBlank { "-" }}")
                if (route.driverPhone.isNotBlank()) append(" (${route.driverPhone})")
                if (route.conductorName.isNotBlank()) append(" • ${p10Label(isHindi, "कंडक्टर", "Cond")}: ${route.conductorName}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
        if (route.vehicleOwnership == VehicleOwnershipType.RENTED && (route.ownerContractorName.isNotBlank() || route.monthlyRentRs > 0)) {
            Text(
                text = "${p10Label(isHindi, "ठेकेदार", "Contractor")}: ${route.ownerContractorName.ifBlank { "-" }} • ${p10Label(isHindi, "किराया", "Rent")}: ${formatIndianRupees(route.monthlyRentRs)}${p10Label(isHindi, "/माह", "/mo")}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        val pickupDisp = formatIndianRupees(if (route.pickupOnlyFeeRs > 0) route.pickupOnlyFeeRs else route.monthlyFeeRs)
        val dropDisp = formatIndianRupees(if (route.dropOnlyFeeRs > 0) route.dropOnlyFeeRs else route.monthlyFeeRs)
        Text(
            text = "${p10Label(isHindi, "दोनों", "Both")} ${formatIndianRupees(route.monthlyFeeRs)} • ${p10Label(isHindi, "पिकअप", "Pick")} $pickupDisp • ${p10Label(isHindi, "ड्रॉप", "Drop")} $dropDisp • ${p10Label(isHindi, "अनुमानित आय", "Expected")}: ${formatIndianRupees(summary.expectedMonthlyIncomeRs)}${p10Label(isHindi, "/माह", "/mo")}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.positiveAmount,
            fontWeight = FontWeight.SemiBold
        )

        if (route.stops.isNotEmpty()) {
            GlassButton(
                text = if (showStopsTable) suiteUiFmt(isHindi, "स्टॉप तालिका छुपाएँ ({0})", "Hide Stop Table ({0})", route.stops.size)
                else suiteUiFmt(isHindi, "स्टॉप व शुल्क तालिका देखें ({0})", "View Stop Fee Table ({0})", route.stops.size),
                onClick = { showStopsTable = !showStopsTable },
                variant = GlassButtonVariant.Text
            )
            if (showStopsTable) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.sm),
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        route.stops.forEachIndexed { i, st ->
                            val both = if (st.monthlyFeeRs > 0) st.monthlyFeeRs else route.monthlyFeeRs
                            val pick = st.feeForTripType(com.example.domain.TransportTripType.PICKUP_ONLY, route)
                            val drop = st.feeForTripType(com.example.domain.TransportTripType.DROP_ONLY, route)
                            Text(
                                text = "${i + 1}. ${st.stopName}" +
                                    (if (st.pickupTime.isNotBlank()) " (${st.pickupTime})" else "") +
                                    " — ${p10Label(isHindi, "दोनों", "Both")} ${formatIndianRupees(both)} • ${p10Label(isHindi, "पिकअप", "Pick")} ${formatIndianRupees(pick)} • ${p10Label(isHindi, "ड्रॉप", "Drop")} ${formatIndianRupees(drop)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (route.driverPhone.isNotBlank()) {
                GlassButton(
                    text = p10Label(isHindi, "कॉल", "Call"),
                    onClick = { onCallDriver(route.driverPhone) },
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Call
                )
            }
            GlassButton(
                text = p10Label(isHindi, "रूट PDF", "Route PDF"),
                onClick = onPrintRouteList,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier.testTag("transport_print_route_pdf_${route.id}")
            )
            GlassButton(
                text = p10Label(isHindi, "ड्राइवर PDF", "Driver PDF"),
                onClick = onPrintDriverList,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.PictureAsPdf,
                modifier = Modifier.testTag("transport_print_driver_pdf_${route.id}")
            )
            GlassButton(
                text = suiteUiFmt(isHindi, "छात्र ({0})", "Students ({0})", summary.seatsUsed),
                onClick = onAssignStudents,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.People
            )
            GlassButton(
                text = p10Label(isHindi, "ड्राइवर लिंक", "Driver link"),
                onClick = onOpenDriverLink,
                variant = GlassButtonVariant.Secondary,
                leadingIcon = Icons.Default.Link,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("transport_driver_link_btn_${route.id}")
            )
            if (canEdit) {
                GlassButton(
                    text = p10Label(isHindi, "बदलें", "Edit"),
                    onClick = onEdit,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.Edit,
                    modifier = Modifier.testTag("route_edit_btn_${route.id}")
                )
                GlassButton(
                    text = p10Label(isHindi, "शुल्क लागू करें", "Apply Fees"),
                    onClick = onApplyFeesToStudents,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = Icons.Default.PriceChange,
                    modifier = Modifier.testTag("route_apply_fee_btn_${route.id}")
                )
                GlassButton(
                    text = if (route.active) p10Label(isHindi, "बंद करें", "Deactivate")
                    else p10Label(isHindi, "चालू करें", "Activate"),
                    onClick = onToggleActive,
                    variant = GlassButtonVariant.Secondary,
                    leadingIcon = if (route.active) Icons.Default.Block else Icons.Default.CheckCircle
                )
                GlassButton(
                    text = p10Label(isHindi, "हटाएँ", "Delete"),
                    onClick = onDeleteRequest,
                    variant = GlassButtonVariant.Secondary,
                    isDestructive = true,
                    leadingIcon = Icons.Default.Delete,
                    modifier = Modifier.testTag("route_delete_btn_${route.id}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BlockedOrConfirmDeleteRouteDialog(
    route: TransportRouteRecord,
    checkResult: TransportDeleteCheckResult,
    alternativeRoutes: List<TransportRouteRecord>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onDeactivate: () -> Unit,
    onMoveAllStudents: (TransportRouteRecord, Boolean, (String) -> Unit) -> Unit,
    onConfirmDeleteEmpty: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    var selectedTargetId by remember { mutableStateOf(alternativeRoutes.firstOrNull()?.id.orEmpty()) }
    var preserveOverrides by remember { mutableStateOf(true) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = if (checkResult.canDeleteDirectly) {
            p10Label(isHindi, "रूट हटाने की पुष्टि", "Delete Route?")
        } else {
            p10Label(isHindi, "रूट हटाना अवरुद्ध", "Cannot Delete Route Directly")
        },
        icon = Icons.Default.WarningAmber,
        confirmLabel = if (checkResult.canDeleteDirectly) p10Label(isHindi, "हटाएँ", "Delete Route") else p10Label(isHindi, "बंद करें", "Close"),
        onConfirm = { if (checkResult.canDeleteDirectly) onConfirmDeleteEmpty() else onDismiss() },
        dismissLabel = if (checkResult.canDeleteDirectly) p10Label(isHindi, "बंद करें", "Close") else null,
        isDestructiveConfirm = checkResult.canDeleteDirectly
    ) {
        if (checkResult.canDeleteDirectly) {
            Text(
                text = suiteUiFmt(isHindi, "'{0}' पर कोई छात्र नहीं है। क्या आप इसे स्थायी रूप से हटाना चाहते हैं?", "'{0}' has 0 assigned students. Delete this route permanently?", route.routeName),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        } else {
            GlassSurface(
                tintOverride = colors.negativeAmountContainer,
                borderOverride = BorderStroke(1.dp, colors.negativeAmount.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(radii.md),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.negativeAmount)
                    Text(
                        text = suiteUiFmt(isHindi, "इस रूट पर {0} छात्र हैं। पहले सभी छात्रों को दूसरे रूट पर भेजें या रूट को बंद करें।", "{0} student(s) are on '{1}'. Move all students to another route or deactivate the route instead.", checkResult.assignedCount, route.routeName),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (alternativeRoutes.isNotEmpty()) {
                Text(
                    text = suiteUiFmt(isHindi, "सभी छात्रों को इस रूट पर भेजें:", "Move all {0} students to:", checkResult.assignedCount),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    alternativeRoutes.forEach { alt ->
                        GlassChip(
                            label = alt.routeName,
                            selected = selectedTargetId == alt.id,
                            onClick = { selectedTargetId = alt.id }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Checkbox(checked = preserveOverrides, onCheckedChange = { preserveOverrides = it })
                    Text(
                        text = p10Label(isHindi, "कस्टम शुल्क सुरक्षित रखें", "Keep individually overridden fees"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
                GlassButton(
                    text = suiteUiFmt(isHindi, "सभी {0} छात्र भेजें", "Move All {0} Students", checkResult.assignedCount),
                    onClick = {
                        val tgt = alternativeRoutes.firstOrNull { it.id == selectedTargetId }
                        if (tgt == null) {
                            errMsg = p10Label(isHindi, "कृपया गंतव्य रूट चुनें।", "Please choose a destination route.")
                        } else {
                            onMoveAllStudents(tgt, preserveOverrides) { errMsg = it }
                        }
                    },
                    variant = GlassButtonVariant.Primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_delete_move_all_button")
                )
            } else {
                Text(
                    text = p10Label(isHindi, "कोई दूसरा सक्रिय रूट उपलब्ध नहीं है।", "No other active route available to move students into."),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }

            GlassButton(
                text = p10Label(isHindi, "रूट बंद करें", "Deactivate Route Instead"),
                onClick = onDeactivate,
                variant = GlassButtonVariant.Secondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blocked_delete_deactivate_button")
            )
        }
        errMsg?.let { err ->
            Text(err, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun ApplyRouteFeePreviewDialog(
    route: TransportRouteRecord,
    schoolStudents: List<StudentEntity>,
    structure: FeeStructureConfig,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmApply: (List<com.example.domain.TransportFeeApplyPreviewRow>, String, (String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val (previewRows, excludedOverridden) = remember(route, schoolStudents) {
        TransportEngine.buildApplyRouteFeePreview(schoolStudents, route)
    }
    var effectiveFromMonth by remember(structure.monthOrder) {
        mutableStateOf(structure.monthOrder.firstOrNull() ?: "APR")
    }
    var errMsg by remember { mutableStateOf<String?>(null) }
    val changedCount = previewRows.count { it.hasChange }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "नया रूट शुल्क लागू करें: {0}", "Apply Fees: {0}", route.routeName),
        confirmLabel = suiteUiFmt(isHindi, "लागू करें ({0})", "Apply ({0})", changedCount),
        onConfirm = {
            if (changedCount > 0) {
                onConfirmApply(previewRows, effectiveFromMonth) { errMsg = it }
            }
        },
        dismissLabel = p10Label(isHindi, "रद्द", "Cancel"),
        confirmTestTag = "apply_fee_preview_confirm_button"
    ) {
        if (excludedOverridden > 0) {
            GlassSurface(
                tintOverride = colors.warningMoneyDueContainer,
                borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(radii.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = suiteUiFmt(isHindi, "{0} ओवरराइड किए गए छात्र बाहर रखे गए हैं (उनका शुल्क नहीं बदलेगा)।", "{0} overridden student(s) excluded automatically.", excludedOverridden),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warningMoneyDue,
                    modifier = Modifier.padding(spacing.sm)
                )
            }
        }
        Text(
            text = p10Label(
                isHindi,
                "किस महीने से नया शुल्क लागू हो? (पिछले व भुगतान किए जा चुके महीने सुरक्षित रहेंगे)",
                "Effective from month (already paid & prior months remain unchanged):"
            ),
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
            structure.monthOrder.forEach { mCode ->
                GlassChip(
                    label = mCode,
                    selected = effectiveFromMonth.equals(mCode, ignoreCase = true),
                    onClick = { effectiveFromMonth = mCode }
                )
            }
        }

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
        Text(
            text = "${p10Label(isHindi, "पूर्वावलोकन", "Preview")}: $changedCount / ${previewRows.size} ${p10Label(isHindi, "छात्रों में बदलाव", "will update")}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        if (previewRows.isEmpty()) {
            Text(
                p10Label(isHindi, "इस रूट पर कोई गैर-ओवरराइड छात्र नहीं है।", "No non-overridden students on this route."),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            previewRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${row.student.name} (${row.student.className})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            "${row.stopDisplayName} • ${row.tripType.label(isHindi)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    Text(
                        text = "${formatIndianRupees(row.oldMonthlyAmountRs)} → ${formatIndianRupees(row.newMonthlyAmountRs)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (row.hasChange) colors.primaryAccent else colors.textSecondary
                    )
                }
                HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
            }
        }
        errMsg?.let { Text(it, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun LegacyTransportMigrationDialog(
    items: List<TransportMigrationItem>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmMigrate: ((String) -> Unit) -> Unit
) {
    val colors = AppTheme.colors
    var errMsg by remember { mutableStateOf<String?>(null) }
    val firstMonth = items.firstOrNull()?.assignedStartMonth ?: "APR"

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiFmt(isHindi, "पुराने छात्रों का शुरुआती महीना सेट करें", "Migrate Start Month ({0})", items.size),
        confirmLabel = suiteUiFmt(isHindi, "पुष्टि करें ({0})", "Migrate ({0})", items.size),
        onConfirm = { onConfirmMigrate { errMsg = it } },
        dismissLabel = p10Label(isHindi, "बाद में", "Later"),
        confirmTestTag = "confirm_legacy_migration_button"
    ) {
        Text(
            text = suiteUiFmt(isHindi, "इन छात्रों के ट्रांसपोर्ट खाते में शुरुआती महीना खाली है। सभी को सत्र के पहले ट्रांसपोर्ट महीने ({0}) पर सेट करने से कोई पुरानी रसीद या बकाया नहीं बदलेगा।", "These students have no start month saved. Setting {0} keeps all existing paid cells and dues identical.", firstMonth),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${item.student.name} (${item.student.className}-${item.student.section})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(item.currentRouteName, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                }
                Text(
                    "→ ${item.assignedStartMonth}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.positiveAmount
                )
            }
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.4f))
        }
        errMsg?.let { Text(it, color = colors.negativeAmount, style = MaterialTheme.typography.bodySmall) }
    }
}

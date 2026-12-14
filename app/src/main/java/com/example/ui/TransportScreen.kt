package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LeaveSubDateUtils
import com.example.domain.TransportEngine
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.util.ImageUtils

internal fun currentSessionMonthCode(todayIso: String = LeaveSubDateUtils.todayIso()): String {
    val mm = todayIso.drop(5).take(2)
    return when (mm) {
        "04" -> "APR"
        "05" -> "MAY"
        "06" -> "JUN"
        "07" -> "JUL"
        "08" -> "AUG"
        "09" -> "SEP"
        "10" -> "OCT"
        "11" -> "NOV"
        "12" -> "DEC"
        "01" -> "JAN"
        "02" -> "FEB"
        "03" -> "MAR"
        else -> "APR"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransportScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    initialTab: Int? = null,
    initialOpenCategoriesDialog: Boolean = false,
    onJumpConsumed: () -> Unit = {},
    onOpenSendQueueForTransportDues: (monthCode: String, routeIdFilter: String?) -> Unit = { _, _ -> },
    onOpenStudentProfile: (com.example.data.StudentEntity) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val transportPlan by viewModel.transportPlan.collectAsStateWithLifecycle()
    val transportPlanRequest by viewModel.transportPlanRequest.collectAsStateWithLifecycle()
    val transportPlanPricing by viewModel.transportPlanPricing.collectAsStateWithLifecycle()
    val isSubmittingTransportPlanRequest by viewModel.isSubmittingTransportPlanRequest.collectAsStateWithLifecycle()
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val glass = AppTheme.glass

    val isHindi = uiState.phase10HindiLabels
    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEditTransport = uiState.canEditTransport
    val canAssignStudents = uiState.canEditTransport || uiState.canEditStudentRegister

    var selectedTab by remember { mutableIntStateOf((initialTab ?: 0).coerceIn(0, 3)) }
    var jumpNeedsAttention by remember { mutableStateOf(false) }
    var jumpRouteId by remember { mutableStateOf<String?>(null) }
    var showMigrationDialog by remember { mutableStateOf(false) }
    var showChoosePlanScreen by remember { mutableStateOf(false) }
    var photoPreviewTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(initialTab) {
        if (initialTab != null) {
            selectedTab = initialTab.coerceIn(0, 3)
            if (!initialOpenCategoriesDialog) {
                onJumpConsumed()
            }
        }
    }

    val allRoutesForSchool = remember(uiState.transportRoutes, schoolDocId) {
        uiState.transportRoutes
            .filter { it.schoolId == schoolDocId }
            .sortedBy { it.routeName.lowercase() }
    }
    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id, session) {
        uiState.allStudents.filter {
            it.schoolId == uiState.activeSchool.id &&
                it.session.equals(session, ignoreCase = true) &&
                com.example.domain.StudentLifecycle.isActive(it)
        }
    }
    val studentsWithDocIds = remember(schoolStudents, uiState.studentDocIdByLongId) {
        schoolStudents.map { st -> uiState.studentDocIdFor(st.id) to st }
    }
    val structure = remember(uiState.effectivePhase11FeeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForCampusOps(schoolDocId, session)
    }
    val overridesByStudentDocId = remember(uiState.effectivePhase11FeeOverrides, schoolDocId, session) {
        uiState.effectivePhase11FeeOverrides
            .filter { it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true) }
            .associateBy { it.studentId }
    }
    val receipts = remember(uiState.effectivePhase11FeeReceipts, schoolDocId, session) {
        uiState.effectivePhase11FeeReceipts.filter {
            it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
        }
    }

    val schoolSummary = remember(allRoutesForSchool, schoolStudents) {
        TransportEngine.computeSchoolTransportSummary(allRoutesForSchool, schoolStudents)
    }

    val currentMonthCode = remember(structure.monthOrder) {
        val cur = currentSessionMonthCode()
        if (structure.monthOrder.any { it.equals(cur, ignoreCase = true) }) cur
        else structure.monthOrder.firstOrNull() ?: "APR"
    }
    val thisMonthDuesSummary = remember(
        currentMonthCode,
        studentsWithDocIds,
        allRoutesForSchool,
        structure,
        overridesByStudentDocId,
        receipts
    ) {
        TransportEngine.computeTransportDuesForMonth(
            monthCode = currentMonthCode,
            studentsWithDocIds = studentsWithDocIds,
            routes = allRoutesForSchool,
            structure = structure,
            overridesByStudentDocId = overridesByStudentDocId,
            receipts = receipts
        )
    }

    val migrationItems = remember(schoolStudents, allRoutesForSchool, structure) {
        TransportEngine.findAndPrepareLegacyMigration(schoolStudents, allRoutesForSchool, structure)
    }

    val transportPlanEvaluation = remember(allRoutesForSchool, transportPlan) {
        com.example.domain.TransportPlanEngine.evaluateForRoutes(
            routes = allRoutesForSchool,
            plan = transportPlan,
            nowMs = System.currentTimeMillis()
        )
    }

    if (showChoosePlanScreen && uiState.isOwner) {
        val defaultPhone = uiState.currentMember?.mobile?.ifBlank { uiState.activeSchool.mobile }.orEmpty()
        ChooseTransportPlanScreen(
            currentPlan = transportPlan,
            pendingRequest = transportPlanRequest,
            routes = allRoutesForSchool,
            pricing = transportPlanPricing,
            defaultOwnerPhone = defaultPhone,
            isHindi = isHindi,
            isSubmitting = isSubmittingTransportPlanRequest,
            onSubmitRequest = { busSlots, vanSlots, months, phone, note, onDone ->
                viewModel.submitTransportPlanRequest(
                    requestedBusSlots = busSlots,
                    requestedVanSlots = vanSlots,
                    months = months,
                    rawPhone = phone,
                    note = note,
                    onResult = onDone
                )
            },
            onCancelPendingRequest = { onDone ->
                viewModel.cancelTransportPlanRequest(onResult = onDone)
            },
            onBack = { showChoosePlanScreen = false }
        )
        return
    }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }

    photoPreviewTarget?.let { (label, b64) ->
        val bmp = remember(b64) { ImageUtils.decodeBase64ToBitmap(b64) }
        GlassDialog(
            onDismissRequest = { photoPreviewTarget = null },
            title = label,
            confirmLabel = p10Label(isHindi, "बंद करें", "Close"),
            onConfirm = { photoPreviewTarget = null },
            dismissLabel = null
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 380.dp)
                        .clip(RoundedCornerShape(radii.md))
                )
            } else {
                Text(
                    text = p10Label(isHindi, "फोटो लोड नहीं हो सकी।", "Unable to decode photo."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }

    if (showMigrationDialog && migrationItems.isNotEmpty()) {
        LegacyTransportMigrationDialog(
            items = migrationItems,
            isHindi = isHindi,
            onDismiss = { showMigrationDialog = false },
            onConfirmMigrate = { setErr ->
                viewModel.applyLegacyTransportMigration(migrationItems) { ok, err ->
                    if (ok) showMigrationDialog = false else setErr(err ?: "Migration failed")
                }
            }
        )
    }

    GlassBackdropCanvas(modifier = Modifier.fillMaxSize()) {
        if (!uiState.canViewTransport) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(spacing.xl),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = p10Label(isHindi, "ट्रांसपोर्ट अनुमति आवश्यक", "Transport Access Needed"),
                    message = p10Label(
                        isHindi,
                        "आपको ट्रांसपोर्ट मॉड्यूल की अनुमति नहीं है। स्कूल स्वामी (Owner) से Transport अनुमति लें।",
                        "You do not have access to the Transport module. Ask your school Owner for Transport access."
                    ),
                    icon = Icons.Default.Lock,
                    actionLabel = p10Label(isHindi, "वापस", "Go Back"),
                    onAction = onBack
                )
            }
            return@GlassBackdropCanvas
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("phase11_transport_screen")
        ) {
            TransportTopHeader(
                schoolName = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(uiState.activeSchool, isHindi),
                session = session,
                activeRouteCount = allRoutesForSchool.count { it.active },
                isHindi = isHindi,
                onBack = onBack,
                onToggleHindi = { viewModel.toggleHindiLabels() },
                applyStatusBarInsets = true,
                modifier = Modifier.fillMaxWidth()
            )

            TransportSummaryBar(
                totalTransportStudents = schoolSummary.totalTransportStudents,
                seatsUsed = schoolSummary.totalSeatsUsed,
                totalCapacity = schoolSummary.totalCapacity,
                expectedMonthlyIncomeRs = schoolSummary.totalExpectedMonthlyIncomeRs,
                monthCode = currentMonthCode,
                duesThisMonthRs = thisMonthDuesSummary.totalDueRs,
                isHindi = isHindi,
                modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs)
            )

            if (migrationItems.isNotEmpty() && canEditTransport) {
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Regular,
                    tintOverride = colors.warningMoneyDueContainer,
                    borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.xs)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = spacing.md, vertical = spacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "${migrationItems.size} पुराने छात्रों का शुरुआती महीना सेट करें",
                                "${migrationItems.size} legacy student(s) need start month"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warningMoneyDue,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(spacing.sm))
                        GlassButton(
                            text = p10Label(isHindi, "समीक्षा करें", "Review"),
                            onClick = { showMigrationDialog = true },
                            variant = GlassButtonVariant.Secondary,
                            modifier = Modifier.testTag("transport_open_migration_button")
                        )
                    }
                }
            }

            GlassSurface(
                shape = RoundedCornerShape(0.dp),
                intensity = GlassIntensity.Regular,
                modifier = Modifier.fillMaxWidth()
            ) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    edgePadding = spacing.md,
                    containerColor = if (glass.glassEnabled) Color.Transparent else colors.solidSurface,
                    contentColor = colors.primaryAccent,
                    divider = { HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.6f)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("transport_tab_bar")
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        selectedContentColor = colors.primaryAccent,
                        unselectedContentColor = colors.textSecondary,
                        text = { Text(p10Label(isHindi, "रूट्स", "Routes"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.DirectionsBus, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("transport_tab_0")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        selectedContentColor = colors.primaryAccent,
                        unselectedContentColor = colors.textSecondary,
                        text = { Text(p10Label(isHindi, "छात्र", "Students"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("transport_tab_1")
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        selectedContentColor = colors.primaryAccent,
                        unselectedContentColor = colors.textSecondary,
                        text = { Text(p10Label(isHindi, "बकाया", "Dues"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("transport_tab_2")
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        selectedContentColor = colors.primaryAccent,
                        unselectedContentColor = colors.textSecondary,
                        text = { Text(p10Label(isHindi, "वाहन व खर्च", "Vehicles & Expenses"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("transport_tab_3")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    0 -> TransportRoutesTab(
                        isHindi = isHindi,
                        canEdit = canEditTransport,
                        isOwner = uiState.isOwner,
                        planEvaluation = transportPlanEvaluation,
                        pendingPlanRequest = transportPlanRequest,
                        onOpenChoosePlan = { if (uiState.isOwner) showChoosePlanScreen = true },
                        allRoutesForSchool = allRoutesForSchool,
                        schoolStudents = schoolStudents,
                        schoolSummary = schoolSummary,
                        structure = structure,
                        viewModel = viewModel,
                        onJumpToNeedsAttentionStudents = {
                            jumpNeedsAttention = true
                            jumpRouteId = null
                            selectedTab = 1
                        },
                        onJumpToAssignRouteStudents = { rtId ->
                            jumpNeedsAttention = false
                            jumpRouteId = rtId
                            selectedTab = 1
                        }
                    )
                    1 -> TransportStudentsTab(
                        isHindi = isHindi,
                        canAssignStudents = canAssignStudents,
                        allRoutesForSchool = allRoutesForSchool,
                        schoolStudents = schoolStudents,
                        schoolSummary = schoolSummary,
                        classNames = uiState.activeSchoolClassNames,
                        structure = structure,
                        viewModel = viewModel,
                        initialModeNeedsAttention = jumpNeedsAttention,
                        initialPreselectedRouteId = jumpRouteId,
                        onConsumeStudentFilters = {
                            jumpNeedsAttention = false
                            jumpRouteId = null
                        },
                        onOpenStudentProfile = onOpenStudentProfile
                    )
                    2 -> TransportDuesTab(
                        isHindi = isHindi,
                        canViewFees = uiState.canViewFees,
                        allRoutesForSchool = allRoutesForSchool,
                        studentsWithDocIds = studentsWithDocIds,
                        schoolSummary = schoolSummary,
                        classNames = uiState.activeSchoolClassNames,
                        structure = structure,
                        overridesByStudentDocId = overridesByStudentDocId,
                        receipts = receipts,
                        viewModel = viewModel,
                        onJumpToNeedsAttentionStudents = {
                            jumpNeedsAttention = true
                            jumpRouteId = null
                            selectedTab = 1
                        },
                        onOpenSendQueueForTransportDues = onOpenSendQueueForTransportDues
                    )
                    3 -> TransportVehiclesTab(
                        uiState = uiState,
                        isHindi = isHindi,
                        allRoutesForSchool = allRoutesForSchool,
                        studentsWithDocIds = studentsWithDocIds,
                        structure = structure,
                        overridesByStudentDocId = overridesByStudentDocId,
                        receipts = receipts,
                        viewModel = viewModel,
                        initialOpenCategoriesDialog = initialOpenCategoriesDialog,
                        onJumpConsumed = onJumpConsumed,
                        onPreviewPhotoBase64 = { title, b64 -> photoPreviewTarget = title to b64 }
                    )
                }
            }
        }
    }
}

@Composable
internal fun TransportTopHeader(
    schoolName: String,
    session: String,
    activeRouteCount: Int,
    isHindi: Boolean,
    onBack: () -> Unit,
    onToggleHindi: () -> Unit,
    applyStatusBarInsets: Boolean = true,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val shouldApplyTopInsets = (applyStatusBarInsets || com.example.ui.designsystem.LocalEnforceStatusBarTopInsetsInGlassTopBar.current) &&
        !com.example.ui.designsystem.LocalStatusBarTopInsetConsumed.current
    val topInsetsModifier = if (shouldApplyTopInsets) {
        Modifier.windowInsetsPadding(com.example.ui.designsystem.statusBarAndCutoutTopInsets())
    } else {
        Modifier
    }

    GlassSurface(
        shape = androidx.compose.ui.graphics.RectangleShape,
        intensity = GlassIntensity.Prominent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("transport_header")
    ) {
        // Two-row header: keeps language toggle safely below title row at 320dp + 1.5x font scale
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(topInsetsModifier)
                .padding(horizontal = spacing.md, vertical = spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("transport_back_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "ट्रांसपोर्ट प्रबंधन", "Transport"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_header_title")
                    )
                    Text(
                        text = "$schoolName • $session • $activeRouteCount route(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transport_header_subtitle")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BilingualLanguageToggleChip(
                    isHindi = isHindi,
                    onToggle = onToggleHindi,
                    modifier = Modifier.testTag("transport_lang_toggle")
                )
            }
        }
    }
}

@Composable
internal fun TransportSummaryBar(
    totalTransportStudents: Int,
    seatsUsed: Int,
    totalCapacity: Int,
    expectedMonthlyIncomeRs: Int,
    monthCode: String,
    duesThisMonthRs: Int,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    GlassCard(
        intensity = GlassIntensity.Prominent,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(spacing.md),
        modifier = modifier
            .fillMaxWidth()
            .testTag("transport_summary_bar")
    ) {
        // 2x2 KPI grid guarantees zero clipping even at 320dp + 1.5x font scale
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            SummaryKpiCell(
                label = p10Label(isHindi, "ट्रांसपोर्ट छात्र", "Students"),
                value = "$totalTransportStudents",
                valueColor = colors.primaryAccent,
                modifier = Modifier.weight(1f)
            )
            SummaryKpiCell(
                label = p10Label(isHindi, "सीट उपयोग", "Seats Used"),
                value = "$seatsUsed/$totalCapacity",
                valueColor = if (seatsUsed > totalCapacity && totalCapacity > 0) colors.negativeAmount else colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            SummaryKpiCell(
                label = p10Label(isHindi, "अनुमानित मासिक आय", "Expected / Mo"),
                value = "₹$expectedMonthlyIncomeRs",
                valueColor = colors.positiveAmount,
                modifier = Modifier.weight(1f)
            )
            SummaryKpiCell(
                label = p10Label(isHindi, "इस माह बकाया ($monthCode)", "Dues ($monthCode)"),
                value = "₹$duesThisMonthRs",
                valueColor = if (duesThisMonthRs > 0) colors.negativeAmount else colors.positiveAmount,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryKpiCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = AppTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

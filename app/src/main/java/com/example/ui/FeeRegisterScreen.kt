package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.EntityLookup
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeRegisterDatePreset
import com.example.domain.FeeRegisterRow
import com.example.domain.FeeRegisterStatusFilter
import com.example.domain.FeeRegisterSummary
import com.example.domain.FeeRegisterTypeFilter
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PaymentMode
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.FormField
import com.example.ui.design.InfoCard
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.SkeletonList
import com.example.ui.design.StatCard
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.rememberAnimatedCountUp
import com.example.ui.design.semanticColorsFor
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme

private const val FEE_REGISTER_PAGE_SIZE = 50

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeeRegisterScreen(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel? = null,
    initialDatePreset: FeeRegisterDatePreset? = null,
    initialStudentIdFilter: String? = null,
    initialStudentLabel: String? = null,
    initialSearchQuery: String? = null,
    onInitialFilterConsumed: () -> Unit = {},
    onOpenReceiptPdf: ((FeeReceiptRecord) -> Unit)? = null,
    onBack: () -> Unit,
    todayIsoOverride: String? = null
) {
    BackHandler(onBack = onBack)

    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isHindi = uiState.phase10HindiLabels
    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canViewFees = uiState.canViewFees
    val canEditFees = uiState.canEditFees
    val todayIso = remember(todayIsoOverride) { todayIsoOverride ?: LeaveSubDateUtils.todayIso() }

    if (viewModel != null) {
        val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
        if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
            TimetablePdfPreviewDialog(
                pdfState = pdfState,
                onSavePdfToUri = viewModel::saveTimetablePdfToUri,
                onSaveZipToUri = viewModel::saveTimetableZipToUri,
                onDismiss = viewModel::clearTimetablePdfPreview
            )
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf(initialSearchQuery ?: "") }
    var allSessions by rememberSaveable { mutableStateOf(initialStudentIdFilter != null) }
    var datePreset by rememberSaveable { mutableStateOf(initialDatePreset ?: FeeRegisterDatePreset.ALL_DATES) }
    var customFromDateIso by rememberSaveable { mutableStateOf("") }
    var customToDateIso by rememberSaveable { mutableStateOf("") }
    var selectedClassFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedModeFilter by rememberSaveable { mutableStateOf<PaymentMode?>(null) }
    var selectedStatusFilter by rememberSaveable { mutableStateOf(FeeRegisterStatusFilter.ALL) }
    var selectedTypeFilter by rememberSaveable { mutableStateOf(FeeRegisterTypeFilter.ALL) }
    var studentIdFilter by rememberSaveable { mutableStateOf(initialStudentIdFilter) }
    var studentLabelFilter by rememberSaveable { mutableStateOf(initialStudentLabel) }
    var showClassChips by rememberSaveable { mutableStateOf(false) }
    var visibleCount by rememberSaveable { mutableIntStateOf(FEE_REGISTER_PAGE_SIZE) }

    LaunchedEffect(initialDatePreset, initialStudentIdFilter, initialStudentLabel, initialSearchQuery) {
        var changed = false
        if (initialDatePreset != null) {
            datePreset = initialDatePreset
            changed = true
        }
        if (initialStudentIdFilter != null) {
            studentIdFilter = initialStudentIdFilter
            studentLabelFilter = initialStudentLabel
            allSessions = true
            changed = true
        }
        if (!initialSearchQuery.isNullOrBlank()) {
            searchQuery = initialSearchQuery
            changed = true
        }
        if (changed) {
            onInitialFilterConsumed()
        }
    }

    val entityLookup: EntityLookup = remember(
        activeSchoolDocId,
        session,
        uiState.allStudents,
        uiState.studentDocIdByLongId,
        uiState.schoolDocIdByLongId,
        uiState.schoolClasses
    ) {
        uiState.entityLookup(activeSchoolDocId, session)
    }

    val allReceipts = uiState.feeReceipts

    val availableClasses = remember(uiState.activeSchoolClassNames, allReceipts, activeSchoolDocId) {
        val receiptClasses = allReceipts
            .filter { it.schoolId == activeSchoolDocId && it.className.isNotBlank() }
            .map { it.className }
        (uiState.activeSchoolClassNames + receiptClasses)
            .distinct()
            .sorted()
    }

    val summary: FeeRegisterSummary = remember(
        allReceipts,
        activeSchoolDocId,
        session,
        allSessions,
        searchQuery,
        datePreset,
        customFromDateIso,
        customToDateIso,
        selectedClassFilter,
        selectedModeFilter,
        selectedStatusFilter,
        selectedTypeFilter,
        studentIdFilter,
        entityLookup,
        todayIso
    ) {
        FeeReportsAndQueueEngine.buildFeeRegister(
            receipts = allReceipts,
            schoolId = activeSchoolDocId,
            session = session,
            allSessions = allSessions,
            datePreset = datePreset,
            fromDateIso = customFromDateIso.takeIf { it.isNotBlank() },
            toDateIso = customToDateIso.takeIf { it.isNotBlank() },
            todayIso = todayIso,
            classNameFilter = selectedClassFilter,
            paymentModeFilter = selectedModeFilter,
            statusFilter = selectedStatusFilter,
            feeTypeFilter = selectedTypeFilter,
            studentIdFilter = studentIdFilter,
            searchQuery = searchQuery,
            entityLookup = entityLookup
        )
    }

    LaunchedEffect(
        searchQuery,
        allSessions,
        datePreset,
        customFromDateIso,
        customToDateIso,
        selectedClassFilter,
        selectedModeFilter,
        selectedStatusFilter,
        selectedTypeFilter,
        studentIdFilter
    ) {
        visibleCount = FEE_REGISTER_PAGE_SIZE
    }

    val triggerReceiptPdf: (FeeReceiptRecord) -> Unit = { receipt ->
        if (onOpenReceiptPdf != null) {
            onOpenReceiptPdf(receipt)
        } else {
            viewModel?.generateFeeReceiptPdfPreview(receipt)
        }
    }

    val hasActiveFilter = searchQuery.isNotBlank() ||
        allSessions ||
        datePreset != FeeRegisterDatePreset.ALL_DATES ||
        customFromDateIso.isNotBlank() ||
        customToDateIso.isNotBlank() ||
        selectedClassFilter != null ||
        selectedModeFilter != null ||
        selectedStatusFilter != FeeRegisterStatusFilter.ALL ||
        selectedTypeFilter != FeeRegisterTypeFilter.ALL ||
        !studentIdFilter.isNullOrBlank()

    ScreenScaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("fee_register_screen"),
        topBar = {
            AppTopBar(
                title = p10Label(isHindi, "शुल्क रजिस्टर", "Fee Register"),
                subtitle = if (allSessions) p10Label(isHindi, "सभी सत्र", "All Sessions") else "${p10Label(isHindi, "सत्र", "Session")} $session",
                onBack = onBack,
                backTestTag = "fee_register_back_button",
                planStatus = if (uiState.isInitialized) uiState.orgPlanStatus else null,
                isPlanLoaded = uiState.isInitialized,
                isHindi = isHindi
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineBanner(
                isOffline = !uiState.isOnline,
                isHindi = isHindi,
                modifier = Modifier.padding(
                    horizontal = DesignTokens.Spacing.lg,
                    vertical = DesignTokens.Spacing.xs
                )
            )

            if (!canViewFees) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(spacing.lg)
                        .testTag("fee_register_no_access_state"),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = p10Label(isHindi, "शुल्क रजिस्टर की अनुमति नहीं है", "Fee Register Access Restricted"),
                        message = p10Label(
                            isHindi,
                            "आपकी वर्तमान भूमिका को शुल्क रजिस्टर देखने की अनुमति नहीं है।",
                            "Your current role does not have permission to view the Fee Register."
                        ),
                        icon = Icons.Default.Lock
                    )
                }
                return@Column
            }

            val pagedRows = remember(summary.rows, visibleCount) {
                summary.rows.take(visibleCount)
            }
            val remainingCount = (summary.rows.size - pagedRows.size).coerceAtLeast(0)

            val scrollBottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("fee_register_list"),
                contentPadding = PaddingValues(
                    start = spacing.lg,
                    end = spacing.lg,
                    top = spacing.sm,
                    bottom = scrollBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                if (!canEditFees) {
                    item(key = "view_only_banner") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fee_register_view_only_banner"),
                            intensity = GlassIntensity.Subtle,
                            tintOverride = colors.secondaryContainer
                        ) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "केवल देखने की अनुमति — आप सभी शुल्क रसीदें खोज सकते हैं और PDF पुनः प्रिंट कर सकते हैं।",
                                    "View-only access — you can search all fee receipts, inspect totals, and reprint PDFs."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSecondaryContainer
                            )
                        }
                    }
                }

                item(key = "summary_stat_cards") {
                    val animCollected = rememberAnimatedCountUp(summary.totalNetCollected, key = summary)
                    val animActiveCount = rememberAnimatedCountUp(summary.activeCount, key = summary)
                    val animCancelledAmt = rememberAnimatedCountUp(summary.totalCancelledAmount, key = summary)
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val stackCards = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.3f
                        if (stackCards) {
                            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)) {
                                StatCard(
                                    value = formatIndianRupees(animCollected),
                                    label = p10Label(isHindi, "कुल संग्रह", "Total Collected"),
                                    icon = Icons.Default.AccountBalanceWallet,
                                    trendText = "$animActiveCount ${p10Label(isHindi, "सक्रिय", "active")}",
                                    trendTone = StatusTone.SUCCESS,
                                    isHindi = isHindi
                                )
                                if (summary.cancelledCount > 0) {
                                    StatCard(
                                        value = formatIndianRupees(animCancelledAmt),
                                        label = p10Label(isHindi, "रद्द (${summary.cancelledCount})", "Cancelled (${summary.cancelledCount})"),
                                        icon = Icons.Default.Cancel,
                                        trendTone = StatusTone.ERROR,
                                        isHindi = isHindi
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                            ) {
                                StatCard(
                                    value = formatIndianRupees(animCollected),
                                    label = p10Label(isHindi, "कुल संग्रह", "Total Collected"),
                                    icon = Icons.Default.AccountBalanceWallet,
                                    trendTone = StatusTone.SUCCESS,
                                    isHindi = isHindi,
                                    modifier = Modifier.weight(1.2f)
                                )
                                StatCard(
                                    value = "$animActiveCount",
                                    label = p10Label(isHindi, "सक्रिय रसीदें", "Active Receipts"),
                                    icon = Icons.Default.ReceiptLong,
                                    trendTone = StatusTone.INFO,
                                    isHindi = isHindi,
                                    modifier = Modifier.weight(0.9f)
                                )
                                StatCard(
                                    value = formatIndianRupees(animCancelledAmt),
                                    label = p10Label(isHindi, "रद्द (${summary.cancelledCount})", "Cancelled (${summary.cancelledCount})"),
                                    icon = Icons.Default.Cancel,
                                    trendTone = if (summary.cancelledCount > 0) StatusTone.ERROR else StatusTone.NEUTRAL,
                                    isHindi = isHindi,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                item(key = "search_and_filters_card") {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        intensity = GlassIntensity.Regular
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            SectionHeader(
                                title = p10Label(
                                    isHindi,
                                    "विद्यालय शुल्क रसीद रजिस्टर",
                                    "School-Wide Fee Receipt Register"
                                ),
                                subtitle = p10Label(
                                    isHindi,
                                    "रसीद संख्या, छात्र का नाम, प्रवेश संख्या, पिता का नाम, फ़ोन नंबर या राशि से खोजें",
                                    "Search by receipt no, student name, adm no, father name, phone, or amount"
                                )
                            )

                            FormField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = p10Label(
                                    isHindi,
                                    "रसीद #, नाम, प्रवेश #, पिता का नाम, फ़ोन या राशि...",
                                    "Search receipt #, student, adm no, father, phone, amount..."
                                ),
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                trailingIcon = if (searchQuery.isNotBlank()) {
                                    {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("fee_register_clear_search_btn")
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                } else null,
                                fieldTestTag = "fee_register_search_input",
                                isHindi = isHindi
                            )

                            if (!studentIdFilter.isNullOrBlank()) {
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        studentIdFilter = null
                                        studentLabelFilter = null
                                    },
                                    label = {
                                        Text(
                                            text = p10Label(
                                                isHindi,
                                                "छात्र फ़िल्टर: ${studentLabelFilter ?: studentIdFilter} • हटाएं",
                                                "Student: ${studentLabelFilter ?: studentIdFilter} • Clear"
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("fee_register_student_filter_chip")
                                )
                            }

                            // Session + Date Preset chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सत्र $session", "Session $session"),
                                    selected = !allSessions,
                                    onClick = { allSessions = false },
                                    modifier = Modifier.testTag("fee_register_session_current")
                                )
                                GlassChip(
                                    label = p10Label(isHindi, "सभी सत्र", "All sessions"),
                                    selected = allSessions,
                                    onClick = { allSessions = true },
                                    modifier = Modifier.testTag("fee_register_session_all")
                                )
                                FeeRegisterDatePreset.entries.forEach { preset ->
                                    GlassChip(
                                        label = if (isHindi) preset.labelHi else preset.labelEn,
                                        selected = datePreset == preset,
                                        onClick = { datePreset = preset },
                                        modifier = Modifier.testTag("fee_register_date_${preset.name.lowercase()}")
                                    )
                                }
                            }

                            if (datePreset == FeeRegisterDatePreset.CUSTOM_RANGE) {
                                val fontScale = LocalDensity.current.fontScale
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val stackDateFields = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                                    if (stackDateFields) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                        ) {
                                            FormField(
                                                value = customFromDateIso,
                                                onValueChange = { customFromDateIso = it },
                                                label = p10Label(isHindi, "प्रारंभ तिथि", "From Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-01" else "e.g. 2026-04-01",
                                                fieldTestTag = "fee_register_from_date_input",
                                                isHindi = isHindi
                                            )
                                            FormField(
                                                value = customToDateIso,
                                                onValueChange = { customToDateIso = it },
                                                label = p10Label(isHindi, "अंतिम तिथि", "To Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-30" else "e.g. 2026-04-30",
                                                fieldTestTag = "fee_register_to_date_input",
                                                isHindi = isHindi
                                            )
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                        ) {
                                            FormField(
                                                value = customFromDateIso,
                                                onValueChange = { customFromDateIso = it },
                                                label = p10Label(isHindi, "प्रारंभ तिथि", "From Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-01" else "e.g. 2026-04-01",
                                                modifier = Modifier.weight(1f),
                                                fieldTestTag = "fee_register_from_date_input",
                                                isHindi = isHindi
                                            )
                                            FormField(
                                                value = customToDateIso,
                                                onValueChange = { customToDateIso = it },
                                                label = p10Label(isHindi, "अंतिम तिथि", "To Date"),
                                                placeholder = if (isHindi) "उदा. 2026-04-30" else "e.g. 2026-04-30",
                                                modifier = Modifier.weight(1f),
                                                fieldTestTag = "fee_register_to_date_input",
                                                isHindi = isHindi
                                            )
                                        }
                                    }
                                }
                            }

                            // Status & Fee Type chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                FeeRegisterStatusFilter.entries.forEach { st ->
                                    GlassChip(
                                        label = if (isHindi) st.labelHi else st.labelEn,
                                        selected = selectedStatusFilter == st,
                                        onClick = { selectedStatusFilter = st },
                                        modifier = Modifier.testTag("fee_register_status_${st.name.lowercase()}")
                                    )
                                }
                                FeeRegisterTypeFilter.entries.forEach { ft ->
                                    GlassChip(
                                        label = if (isHindi) ft.labelHi else ft.labelEn,
                                        selected = selectedTypeFilter == ft,
                                        onClick = { selectedTypeFilter = ft },
                                        modifier = Modifier.testTag("fee_register_type_${ft.name.lowercase()}")
                                    )
                                }
                            }

                            // Payment Mode chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सभी माध्यम", "All Modes"),
                                    selected = selectedModeFilter == null,
                                    onClick = { selectedModeFilter = null },
                                    modifier = Modifier.testTag("fee_register_mode_all")
                                )
                                PaymentMode.entries.forEach { mode ->
                                    GlassChip(
                                        label = mode.label,
                                        selected = selectedModeFilter == mode,
                                        onClick = {
                                            selectedModeFilter = if (selectedModeFilter == mode) null else mode
                                        },
                                        modifier = Modifier.testTag("fee_register_mode_${mode.wireValue.lowercase()}")
                                    )
                                }
                            }

                            // Class Filter chips
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सभी कक्षाएं", "All Classes"),
                                    selected = selectedClassFilter == null,
                                    onClick = { selectedClassFilter = null },
                                    modifier = Modifier.testTag("fee_register_class_all")
                                )
                                val classesToShow = if (showClassChips || availableClasses.size <= 8) {
                                    availableClasses
                                } else {
                                    availableClasses.take(6)
                                }
                                classesToShow.forEach { cls ->
                                    val safeTag = cls.replace(" ", "_").lowercase()
                                    GlassChip(
                                        label = cls,
                                        selected = selectedClassFilter.equals(cls, ignoreCase = true),
                                        onClick = {
                                            selectedClassFilter =
                                                if (selectedClassFilter.equals(cls, ignoreCase = true)) null else cls
                                        },
                                        modifier = Modifier.testTag("fee_register_class_$safeTag")
                                    )
                                }
                                if (availableClasses.size > 8) {
                                    GlassChip(
                                        label = if (showClassChips) {
                                            p10Label(isHindi, "कम कक्षाएं", "Less Classes")
                                        } else {
                                            p10Label(isHindi, "सभी कक्षाएं दिखाएं", "More Classes (+${availableClasses.size - 6})")
                                        },
                                        selected = showClassChips,
                                        onClick = { showClassChips = !showClassChips },
                                        modifier = Modifier.testTag("fee_register_toggle_classes")
                                    )
                                }
                            }

                            HorizontalDivider()

                            // Result Count + Clear Filters
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "${summary.rows.size} रसीदें मिलीं (${summary.activeCount} सक्रिय, ${summary.cancelledCount} रद्द)",
                                        "${summary.rows.size} receipt(s) found (${summary.activeCount} active, ${summary.cancelledCount} cancelled)"
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.primaryAccent,
                                    modifier = Modifier
                                        .padding(vertical = 4.dp)
                                        .testTag("fee_register_result_count_text")
                                )
                                if (hasActiveFilter) {
                                    GlassChip(
                                        label = p10Label(isHindi, "फ़िल्टर साफ़ करें", "Clear Filters"),
                                        selected = false,
                                        onClick = {
                                            searchQuery = ""
                                            allSessions = false
                                            datePreset = FeeRegisterDatePreset.ALL_DATES
                                            customFromDateIso = ""
                                            customToDateIso = ""
                                            selectedClassFilter = null
                                            selectedModeFilter = null
                                            selectedStatusFilter = FeeRegisterStatusFilter.ALL
                                            selectedTypeFilter = FeeRegisterTypeFilter.ALL
                                            studentIdFilter = null
                                            studentLabelFilter = null
                                        },
                                        modifier = Modifier.testTag("fee_register_clear_filters_btn")
                                    )
                                }
                            }
                        }
                    }
                }

                if (!uiState.isInitialized && allReceipts.isEmpty()) {
                    item(key = "loading_skeleton") {
                        SkeletonList(count = 4)
                    }
                } else if (summary.rows.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fee_register_empty_state")
                        ) {
                            EmptyState(
                                title = p10Label(
                                    isHindi,
                                    "कोई शुल्क रसीद नहीं मिली",
                                    "No Fee Receipts Found"
                                ),
                                message = if (hasActiveFilter) {
                                    p10Label(
                                        isHindi,
                                        "वर्तमान खोज या फ़िल्टर से कोई रसीद मेल नहीं खाती। 'सभी सत्र' या 'फ़िल्टर साफ़ करें' चुनें।",
                                        "No receipts match the active search or filters. Try 'All sessions' or tap 'Clear Filters'."
                                    )
                                } else {
                                    p10Label(
                                        isHindi,
                                        "इस सत्र के लिए अभी तक कोई शुल्क रसीद जारी नहीं की गई है।",
                                        "No fee receipts have been issued for this session yet."
                                    )
                                },
                                icon = Icons.Default.Description
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = pagedRows,
                        key = { _, row ->
                            row.receipt.id.ifBlank {
                                "${row.receipt.session}_${row.receipt.receiptNumber}"
                            }
                        }
                    ) { index, row ->
                        FeeRegisterRowCard(
                            row = row,
                            isHindi = isHindi,
                            modifier = Modifier.staggerEnterOnce(index = index),
                            onOpenReceiptPdf = { triggerReceiptPdf(row.receipt) }
                        )
                    }

                    if (remainingCount > 0) {
                        item(key = "load_more_pagination") {
                            GlassButton(
                                text = p10Label(
                                    isHindi,
                                    "और रसीदें दिखाएं ($remainingCount शेष)",
                                    "Load More Receipts ($remainingCount remaining)"
                                ),
                                variant = GlassButtonVariant.Secondary,
                                onClick = { visibleCount += FEE_REGISTER_PAGE_SIZE },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("fee_register_load_more_button")
                            )
                        }
                    }
                }
            }

            FeeRegisterFooterTotalsBar(
                summary = summary,
                isHindi = isHindi
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeeRegisterRowCard(
    row: FeeRegisterRow,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    onOpenReceiptPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val rcp = row.receipt
    val isCancelled = rcp.isCancelled
    val fontScale = LocalDensity.current.fontScale
    val cancelledColors = semanticColorsFor(StatusTone.ERROR)

    InfoCard(
        onClick = onOpenReceiptPdf,
        modifier = modifier
            .fillMaxWidth()
            .testTag("fee_register_row_${rcp.receiptNumber}")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                // Header row: Receipt Number + Date + Mode & Status Badges
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rcp.receiptNumber,
                            style = MaterialTheme.typography.titleSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (isCancelled) cancelledColors.content else colors.primaryAccent
                        )
                        Text(
                            text = "• ${formatIstDateDdMmmYyyy(rcp.receiptDateIso)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusChip(
                            label = rcp.paymentMode.label,
                            tone = StatusTone.NEUTRAL,
                            isHindi = isHindi
                        )
                        row.feeTypes.forEach { ft ->
                            StatusChip(
                                label = if (isHindi) ft.labelHi else ft.labelEn,
                                tone = StatusTone.INFO,
                                isHindi = isHindi
                            )
                        }
                        if (isCancelled) {
                            StatusChip(
                                label = p10Label(isHindi, "रद्द", "CANCELLED"),
                                tone = StatusTone.ERROR,
                                leadingIcon = Icons.Default.Cancel,
                                isHindi = isHindi,
                                modifier = Modifier.testTag("fee_register_cancelled_badge_${rcp.receiptNumber}")
                            )
                        } else {
                            StatusChip(
                                label = p10Label(isHindi, "जारी", "Issued"),
                                tone = StatusTone.SUCCESS,
                                leadingIcon = Icons.Default.CheckCircle,
                                isHindi = isHindi
                            )
                        }
                    }
                }

                if (isTight) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FeeRegisterStudentDetailsBlock(row = row, isHindi = isHindi)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FeeRegisterAmountText(rcp = rcp, isHindi = isHindi)
                            FeeRegisterReprintButton(
                                receiptNumber = rcp.receiptNumber,
                                isHindi = isHindi,
                                onClick = onOpenReceiptPdf
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            FeeRegisterStudentDetailsBlock(row = row, isHindi = isHindi)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            FeeRegisterAmountText(rcp = rcp, isHindi = isHindi)
                            Spacer(modifier = Modifier.height(4.dp))
                            FeeRegisterReprintButton(
                                receiptNumber = rcp.receiptNumber,
                                isHindi = isHindi,
                                onClick = onOpenReceiptPdf
                            )
                        }
                    }
                }

                if (isCancelled && rcp.cancelReason.isNotBlank()) {
                    Text(
                        text = p10Label(
                            isHindi,
                            "रद्द करने का कारण: ${rcp.cancelReason}",
                            "Cancel Reason: ${rcp.cancelReason}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.negativeAmount
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeeRegisterStudentDetailsBlock(
    row: FeeRegisterRow,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val rcp = row.receipt

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${row.resolvedStudentName.ifBlank { "Student" }} (${row.resolvedClassSection.ifBlank { rcp.className }})",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (rcp.studentAdmNo.isNotBlank()) {
                Text(
                    text = p10Label(isHindi, "प्रवेश #: ${rcp.studentAdmNo}", "Adm: ${rcp.studentAdmNo}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (row.resolvedFatherName.isNotBlank()) {
                Text(
                    text = p10Label(isHindi, "पिता: ${row.resolvedFatherName}", "Father: ${row.resolvedFatherName}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            if (row.resolvedLivePhone.isNotBlank()) {
                Text(
                    text = "📞 ${row.resolvedLivePhone}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primaryAccent
                )
            }
        }
        if (rcp.lineItems.isNotEmpty()) {
            val lineSummary = rcp.lineItems.joinToString(", ") { "${it.title} (${formatIndianRupees(it.paidAllocated)})" }
            Text(
                text = lineSummary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeeRegisterAmountText(
    rcp: FeeReceiptRecord,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = formatIndianRupees(rcp.amountPaid),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textDecoration = if (rcp.isCancelled) TextDecoration.LineThrough else TextDecoration.None,
            color = if (rcp.isCancelled) colors.negativeAmount else colors.primaryAccent
        )
        if (rcp.concessionAmount > 0) {
            Text(
                text = p10Label(
                    isHindi,
                    "छूट: ${formatIndianRupees(rcp.concessionAmount)}",
                    "Conc: ${formatIndianRupees(rcp.concessionAmount)}"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun FeeRegisterReprintButton(
    receiptNumber: String,
    isHindi: Boolean,
    onClick: () -> Unit
) {
    GlassButton(
        text = p10Label(isHindi, "रसीद पीडीएफ़", "Receipt PDF"),
        leadingIcon = Icons.Default.PictureAsPdf,
        variant = GlassButtonVariant.Secondary,
        onClick = onClick,
        modifier = Modifier.testTag("fee_register_pdf_btn_$receiptNumber")
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeeRegisterFooterTotalsBar(
    summary: FeeRegisterSummary,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val density = LocalDensity.current
    val floatingClearance = if (com.example.ui.designsystem.LocalBottomOverlayConsumedByHost.current) {
        0.dp
    } else {
        com.example.ui.designsystem.LocalFloatingBottomBarClearance.current +
            com.example.ui.designsystem.LocalBottomAdClearance.current
    }
    val inEdgeToEdgeShell = com.example.ui.designsystem.LocalInEdgeToEdgeShell.current
    val navBottomInset = with(density) {
        WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).getBottom(this).toDp()
    }
    val bottomNavPadding = if (floatingClearance == 0.dp && inEdgeToEdgeShell && !com.example.ui.designsystem.LocalBottomOverlayConsumedByHost.current) {
        navBottomInset
    } else {
        0.dp
    }
    Surface(
        tonalElevation = com.example.ui.design.DesignTokens.Elevation.floatingActionBar,
        shadowElevation = com.example.ui.design.DesignTokens.Elevation.floatingActionBar,
        color = colors.solidSurface,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (floatingClearance > 0.dp) Modifier.padding(bottom = floatingClearance)
                else Modifier
            )
            .testTag("fee_register_footer_totals")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = spacing.lg,
                    top = spacing.sm,
                    end = spacing.lg,
                    bottom = spacing.sm + bottomNavPadding
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "सक्रिय रसीदें: ${summary.activeCount}",
                        "Active Receipts: ${summary.activeCount}"
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("fee_register_footer_active_count")
                )
                Text(
                    text = p10Label(
                        isHindi,
                        "कुल संग्रह: ${formatIndianRupees(summary.totalNetCollected)}",
                        "Total Collected: ${formatIndianRupees(summary.totalNetCollected)}"
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryAccent,
                    modifier = Modifier.testTag("fee_register_footer_total_collected")
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = p10Label(
                        isHindi,
                        "रद्द: ${summary.cancelledCount} (${formatIndianRupees(summary.totalCancelledAmount)}) • संग्रह से बाहर",
                        "Cancelled: ${summary.cancelledCount} (${formatIndianRupees(summary.totalCancelledAmount)}) • Excluded"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (summary.cancelledCount > 0) colors.negativeAmount else colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_cancelled_summary")
                )

                val cashAmt = summary.totalByMode[PaymentMode.CASH] ?: 0
                val upiAmt = summary.totalByMode[PaymentMode.UPI] ?: 0
                val chequeAmt = summary.totalByMode[PaymentMode.CHEQUE] ?: 0
                val otherAmt = summary.totalByMode[PaymentMode.OTHER] ?: 0
                Text(
                    text = "Cash ${formatIndianRupees(cashAmt)} • UPI ${formatIndianRupees(upiAmt)} • Chq ${formatIndianRupees(chequeAmt)}" +
                        if (otherAmt > 0) " • Oth ${formatIndianRupees(otherAmt)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_mode_breakdown")
                )
            }
            if (summary.totalLateFineCollected > 0 || summary.totalOneTimeCollected > 0 || summary.totalRefundableCautionCollected > 0) {
                val policyFooter = buildList {
                    if (summary.totalLateFineCollected > 0) {
                        add(p10Label(isHindi, "विलंब शुल्क: ${formatIndianRupees(summary.totalLateFineCollected)}", "Late Fine: ${formatIndianRupees(summary.totalLateFineCollected)}"))
                    }
                    if (summary.totalOneTimeCollected > 0) {
                        add(p10Label(isHindi, "एकमुश्त: ${formatIndianRupees(summary.totalOneTimeCollected)}", "One-Time: ${formatIndianRupees(summary.totalOneTimeCollected)}"))
                    }
                    if (summary.totalRefundableCautionCollected > 0) {
                        add(p10Label(isHindi, "वापसी धरोहर: ${formatIndianRupees(summary.totalRefundableCautionCollected)}", "Refundable Caution: ${formatIndianRupees(summary.totalRefundableCautionCollected)}"))
                    }
                }.joinToString(" • ")
                Text(
                    text = policyFooter,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("fee_register_footer_policy_breakdown")
                )
            }
        }
    }
}

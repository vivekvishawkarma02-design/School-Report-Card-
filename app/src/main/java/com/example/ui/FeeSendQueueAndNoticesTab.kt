package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CircularTemplateKind
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeHeadType
import com.example.domain.FeeMessageType
import com.example.domain.FeeReportsAndQueueEngine
import com.example.domain.LeaveSubDateUtils
import com.example.domain.PhoneValidationResult
import com.example.domain.SendQueueGuardianRow
import com.example.domain.StudentDueCellBreakdown
import com.example.domain.StudentDuesListRow
import com.example.domain.TransportEngine
import com.example.domain.WhatsAppBulkQueueEngine
import com.example.domain.WhatsAppBulkQueueItem
import com.example.domain.WhatsAppBulkQueueState
import com.example.domain.WhatsAppMessageType
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState as DesignEmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateTime
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme
import com.example.util.WhatsAppIntentLauncher

// =============================================================================
// SEND QUEUE & SCHOOL NOTICE MAKER TAB (UI-M3 Batch 2 Split)
// =============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeeSendQueueAndNoticesTab(
    viewModel: SchoolViewModel,
    initialMessageType: FeeMessageType? = null,
    initialMonthFilter: String? = null,
    initialRouteIdFilter: String? = null,
    initialOpenTemplatesDialog: Boolean = false,
    onJumpConsumed: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val waController = rememberWhatsAppShareController(uiState, viewModel)
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val isHindi = uiState.phase10HindiLabels

    val schoolDocId = uiState.activeSchoolDocId
    val session = uiState.filter.session
    val canEditFees = FeeAccessEvaluator.canEditFees(uiState.accessProfile, schoolDocId) || uiState.canEditFees

    val structure = remember(uiState.feeStructures, schoolDocId, session, uiState.activeSchoolClassNames) {
        uiState.feeStructureForSchool(schoolDocId, session)
    }
    val schoolRoutes = remember(uiState.transportRoutes, schoolDocId) {
        uiState.transportRoutes.filter { it.schoolId == schoolDocId }.sortedBy { it.routeName.lowercase() }
    }

    var showNoticesMode by remember { mutableStateOf(false) }

    var queueMessageType by remember {
        mutableStateOf(
            if (initialMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                FeeMessageType.TRANSPORT_DUE_REMINDER
            } else {
                FeeMessageType.FEE_DUE_REMINDER
            }
        )
    }
    var filterClass by remember { mutableStateOf<String?>(null) }
    var filterMonth by remember { mutableStateOf(initialMonthFilter) }
    var filterRouteId by remember { mutableStateOf(initialRouteIdFilter) }
    var minDueAmountText by remember { mutableStateOf("1") }
    var showPendingOnly by remember { mutableStateOf(false) }
    var showEditTemplatesDialog by remember { mutableStateOf(initialOpenTemplatesDialog) }

    LaunchedEffect(initialMessageType, initialMonthFilter, initialRouteIdFilter, initialOpenTemplatesDialog) {
        if (initialMessageType != null || initialMonthFilter != null || initialRouteIdFilter != null || initialOpenTemplatesDialog) {
            showNoticesMode = false
            if (initialMessageType != null) queueMessageType = initialMessageType
            if (initialMonthFilter != null) filterMonth = initialMonthFilter
            filterRouteId = initialRouteIdFilter
            if (initialOpenTemplatesDialog) showEditTemplatesDialog = true
            onJumpConsumed()
        }
    }

    var pendingReturnSentRow by remember { mutableStateOf<SendQueueGuardianRow?>(null) }
    var bulkQueueState by remember { mutableStateOf<WhatsAppBulkQueueState?>(null) }

    var noticeTitle by remember { mutableStateOf("") }
    var noticeDateIso by remember { mutableStateOf(LeaveSubDateUtils.todayIso()) }
    var noticeBody by remember { mutableStateOf("") }

    val activeStudentsWithDocIds = remember(uiState.allStudents, uiState.studentDocIdByLongId, uiState.activeSchool.id, session) {
        uiState.allStudents
            .filter {
                it.schoolId == uiState.activeSchool.id &&
                    it.session.equals(session, ignoreCase = true) &&
                    com.example.domain.StudentLifecycle.isActive(it)
            }
            .mapNotNull { st ->
                val docId = uiState.studentDocIdFor(st.id)
                if (docId.isBlank()) null else docId to st
            }
    }
    val overridesByStudentDocId = remember(uiState.studentFeeOverrides, schoolDocId, session) {
        uiState.studentFeeOverrides
            .filter { it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true) }
            .associateBy { it.studentId }
    }

    val allQueueRowsUnfilteredBySent = remember(
        activeStudentsWithDocIds,
        overridesByStudentDocId,
        uiState.feeReceipts,
        structure,
        uiState.activeSchool.name,
        uiState.feeMessageSentLogs,
        schoolRoutes,
        queueMessageType,
        filterClass,
        filterMonth,
        filterRouteId,
        minDueAmountText
    ) {
        val minDue = (minDueAmountText.toIntOrNull() ?: 1).coerceAtLeast(1)
        if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
            val targetMonth = filterMonth ?: currentSessionMonthCode().let { cur ->
                if (structure.monthOrder.any { it.equals(cur, ignoreCase = true) }) cur
                else structure.monthOrder.firstOrNull() ?: "APR"
            }
            val tDues = TransportEngine.computeTransportDuesForMonth(
                monthCode = targetMonth,
                studentsWithDocIds = activeStudentsWithDocIds,
                routes = schoolRoutes,
                structure = structure,
                overridesByStudentDocId = overridesByStudentDocId,
                receipts = uiState.feeReceipts,
                routeIdFilter = filterRouteId,
                classNameFilter = filterClass
            )
            val mappedRows = tDues.rows
                .filter { it.dueRs >= minDue }
                .map { row ->
                    StudentDuesListRow(
                        schoolDocId = schoolDocId,
                        schoolName = uiState.activeSchool.name,
                        studentDocId = row.studentDocId,
                        student = row.student,
                        dueBreakdowns = listOf(
                            StudentDueCellBreakdown(
                                monthCode = row.monthCode,
                                headType = FeeHeadType.TRANSPORT,
                                label = "${row.routeName} (${row.monthCode})",
                                dueAmount = row.dueRs
                            )
                        ),
                        dueByHead = mapOf(FeeHeadType.TRANSPORT to row.dueRs),
                        dueMonths = listOf(row.monthCode),
                        totalDueAmount = row.dueRs
                    )
                }
            FeeReportsAndQueueEngine.buildSendQueue(
                duesRows = mappedRows,
                schoolName = uiState.activeSchool.name,
                templates = structure.messageTemplates,
                messageType = FeeMessageType.TRANSPORT_DUE_REMINDER,
                contextDateOrMonthKey = targetMonth,
                sentLogs = uiState.feeMessageSentLogs.filter {
                    it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
                },
                showPendingOnly = false
            )
        } else {
            val duesRows = FeeReportsAndQueueEngine.buildDuesList(
                studentsWithDocIds = activeStudentsWithDocIds,
                schoolDocId = schoolDocId,
                schoolName = uiState.activeSchool.name,
                structure = structure,
                overridesByStudentDocId = overridesByStudentDocId,
                receipts = uiState.feeReceipts,
                classNameFilter = filterClass,
                monthFilter = filterMonth,
                minimumDueAmount = minDue
            )
            val ctxKey = filterMonth ?: LeaveSubDateUtils.todayIso().take(7)
            FeeReportsAndQueueEngine.buildSendQueue(
                duesRows = duesRows,
                schoolName = uiState.activeSchool.name,
                templates = structure.messageTemplates,
                messageType = FeeMessageType.FEE_DUE_REMINDER,
                contextDateOrMonthKey = ctxKey,
                sentLogs = uiState.feeMessageSentLogs.filter {
                    it.schoolId == schoolDocId && it.session.equals(session, ignoreCase = true)
                },
                showPendingOnly = false
            )
        }
    }

    val displayedQueueRows = remember(allQueueRowsUnfilteredBySent, showPendingOnly) {
        if (showPendingOnly) allQueueRowsUnfilteredBySent.filter { !it.isSent } else allQueueRowsUnfilteredBySent
    }
    val totalMatchingCount = allQueueRowsUnfilteredBySent.size
    val sentCount = allQueueRowsUnfilteredBySent.count { it.isSent }
    val pendingCount = totalMatchingCount - sentCount
    val invalidPhoneCount = allQueueRowsUnfilteredBySent.count { it.phoneValidation is PhoneValidationResult.Invalid }

    val schoolNotices = remember(uiState.schoolNotices, schoolDocId) {
        uiState.schoolNotices.filter { it.schoolId == schoolDocId }
    }

    val queueBottomPadding = rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_send_queue_and_notices_tab"),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.screenHorizontal,
            top = DesignTokens.Spacing.md,
            end = DesignTokens.Spacing.screenHorizontal,
            bottom = queueBottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                verticalArrangement = Arrangement.spacedBy(spacing.xs)
            ) {
                GlassChip(
                    label = p10Label(isHindi, "भेजें कतार ($pendingCount/$sentCount)", "Send Queue ($pendingCount/$sentCount)"),
                    selected = !showNoticesMode,
                    onClick = { showNoticesMode = false },
                    modifier = Modifier.testTag("phase9_mode_send_queue")
                )
                GlassChip(
                    label = p10Label(isHindi, "सूचना निर्माता (${schoolNotices.size})", "Notice Maker (${schoolNotices.size})"),
                    selected = showNoticesMode,
                    onClick = { showNoticesMode = true },
                    modifier = Modifier.testTag("phase9_mode_notice_maker")
                )
            }
        }

        if (!showNoticesMode) {
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "अभिभावक व्हाट्सएप कतार", "Guardian WhatsApp Queue"),
                    subtitle = p10Label(
                        isHindi,
                        "अभिभावक +91 और तैयार रिमाइंडर के साथ व्हाट्सएप खोलता है",
                        "Opens WhatsApp with guardian +91 & prefilled reminder"
                    ),
                    leadingIcon = Icons.AutoMirrored.Filled.Send,
                    keyLabel = p10Label(isHindi, "लंबित रिमाइंडर", "Pending Reminders"),
                    keyValue = p10Label(isHindi, "$pendingCount लंबित", "$pendingCount Pending"),
                    isWarning = pendingCount > 0,
                    details = listOf(
                        SummaryDetailMetric(p10Label(isHindi, "कुल", "Total"), "$totalMatchingCount"),
                        SummaryDetailMetric(p10Label(isHindi, "भेजे गए", "Sent"), "$sentCount", accentColor = colors.positiveAmount),
                        SummaryDetailMetric(
                            p10Label(isHindi, "अमान्य मोबाइल", "Invalid Mobile"),
                            "$invalidPhoneCount",
                            accentColor = if (invalidPhoneCount > 0) colors.negativeAmount else null
                        )
                    ),
                    extraContent = {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                Text(
                                    p10Label(isHindi, "केवल लंबित", "Pending Only"),
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelLarge, isHindi = isHindi)
                                )
                                Switch(
                                    checked = showPendingOnly,
                                    onCheckedChange = { showPendingOnly = it },
                                    modifier = Modifier.testTag("send_queue_pending_only_switch")
                                )
                            }
                            val hasValidTargets = displayedQueueRows.any { it.phoneValidation is PhoneValidationResult.Valid }
                            if (hasValidTargets) {
                                val hasPaused = bulkQueueState?.hasResumableProgress == true
                                PrimaryButton(
                                    text = if (hasPaused) {
                                        p10Label(
                                            isHindi,
                                            "कतार फिर शुरू करें (${bulkQueueState?.progressLabel(isHindi)})",
                                            "Resume Queue (${bulkQueueState?.progressLabel(isHindi)})"
                                        )
                                    } else {
                                        p10Label(
                                            isHindi,
                                            "गाइडेड कतार (${displayedQueueRows.count { !it.isSent }})",
                                            "Guided Queue (${displayedQueueRows.count { !it.isSent }})"
                                        )
                                    },
                                    leadingIcon = Icons.AutoMirrored.Filled.Send,
                                    isHindi = isHindi,
                                    onClick = {
                                        val paused = bulkQueueState
                                        if (paused != null && paused.hasResumableProgress) {
                                            bulkQueueState = WhatsAppBulkQueueEngine.resumeQueue(paused)
                                        } else {
                                            val waType = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                WhatsAppMessageType.TRANSPORT_DUE_REMINDER
                                            } else {
                                                WhatsAppMessageType.FEE_DUE_REMINDER
                                            }
                                            val items = displayedQueueRows.map { r ->
                                                WhatsAppBulkQueueItem(
                                                    id = "${r.studentDocId}_${r.contextKey}",
                                                    studentDocId = r.studentDocId,
                                                    studentName = r.student.name,
                                                    classSection = "${r.student.className}-${r.student.section}",
                                                    guardianName = r.guardianName,
                                                    rawMobile = r.rawMobile,
                                                    messageType = waType,
                                                    contextKey = r.contextKey,
                                                    messageText = r.messageText,
                                                    alreadySentBeforeStart = r.isSent
                                                )
                                            }
                                            bulkQueueState = WhatsAppBulkQueueEngine.startQueue(
                                                titleEn = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                    "Transport Due WhatsApp Queue"
                                                } else {
                                                    "Fee Due WhatsApp Queue"
                                                },
                                                titleHi = if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                                    "परिवहन शुल्क व्हाट्सएप कतार"
                                                } else {
                                                    "बकाया शुल्क व्हाट्सएप कतार"
                                                },
                                                items = items,
                                                skipAlreadySent = showPendingOnly
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("send_queue_start_guided_btn")
                                )
                            }
                            if (uiState.isOwner || canEditFees) {
                                SecondaryButton(
                                    text = if (uiState.isOwner) {
                                        p10Label(isHindi, "टेम्पलेट बदलें", "Edit Templates")
                                    } else {
                                        p10Label(isHindi, "टेम्पलेट देखें", "View Templates")
                                    },
                                    leadingIcon = Icons.Default.Edit,
                                    isHindi = isHindi,
                                    onClick = { showEditTemplatesDialog = true },
                                    modifier = Modifier.testTag("send_queue_edit_templates_button")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी शुल्क बकाया", "All Fee Dues"),
                                selected = queueMessageType == FeeMessageType.FEE_DUE_REMINDER,
                                onClick = {
                                    queueMessageType = FeeMessageType.FEE_DUE_REMINDER
                                    filterRouteId = null
                                },
                                modifier = Modifier.testTag("send_queue_type_fee")
                            )
                            GlassChip(
                                label = p10Label(isHindi, "परिवहन बकाया", "Transport Dues"),
                                selected = queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER,
                                onClick = { queueMessageType = FeeMessageType.TRANSPORT_DUE_REMINDER },
                                modifier = Modifier.testTag("send_queue_type_transport")
                            )
                        }

                        if (queueMessageType == FeeMessageType.TRANSPORT_DUE_REMINDER && schoolRoutes.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                GlassChip(
                                    label = p10Label(isHindi, "सभी रूट", "All Routes"),
                                    selected = filterRouteId == null,
                                    onClick = { filterRouteId = null }
                                )
                                schoolRoutes.forEach { rt ->
                                    GlassChip(
                                        label = rt.routeName,
                                        selected = filterRouteId == rt.id,
                                        onClick = { filterRouteId = if (filterRouteId == rt.id) null else rt.id }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                                selected = filterClass == null,
                                onClick = { filterClass = null }
                            )
                            uiState.activeSchoolClassNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = filterClass.equals(cls, ignoreCase = true),
                                    onClick = {
                                        filterClass = if (filterClass.equals(cls, ignoreCase = true)) null else cls
                                    }
                                )
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                            if (tight) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassChip(
                                            label = p10Label(isHindi, "सभी माह", "All Months"),
                                            selected = filterMonth == null,
                                            onClick = { filterMonth = null }
                                        )
                                        structure.monthOrder.forEach { mCode ->
                                            GlassChip(
                                                label = mCode,
                                                selected = filterMonth.equals(mCode, ignoreCase = true),
                                                onClick = {
                                                    filterMonth = if (filterMonth.equals(mCode, ignoreCase = true)) null else mCode
                                                }
                                            )
                                        }
                                    }
                                    GlassTextField(
                                        value = minDueAmountText,
                                        onValueChange = { minDueAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                        label = p10Label(isHindi, "न्यूनतम बकाया (₹)", "Min Due (₹)"),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.testTag("send_queue_min_due_input")
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1.4f)
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        GlassChip(
                                            label = p10Label(isHindi, "सभी माह", "All Months"),
                                            selected = filterMonth == null,
                                            onClick = { filterMonth = null }
                                        )
                                        structure.monthOrder.forEach { mCode ->
                                            GlassChip(
                                                label = mCode,
                                                selected = filterMonth.equals(mCode, ignoreCase = true),
                                                onClick = {
                                                    filterMonth = if (filterMonth.equals(mCode, ignoreCase = true)) null else mCode
                                                }
                                            )
                                        }
                                    }
                                    Box(modifier = Modifier.weight(0.8f)) {
                                        GlassTextField(
                                            value = minDueAmountText,
                                            onValueChange = { minDueAmountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                            label = p10Label(isHindi, "न्यूनतम बकाया (₹)", "Min Due (₹)"),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.testTag("send_queue_min_due_input")
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }

            if (displayedQueueRows.isEmpty()) {
                item {
                    DesignEmptyState(
                        title = p10Label(isHindi, "कतार खाली है", "Queue is Clear"),
                        message = p10Label(
                            isHindi,
                            "चयनित फ़िल्टर से कोई लंबित रिमाइंडर मेल नहीं खाता।",
                            "No students match the current due reminder filters."
                        ),
                        icon = Icons.Default.CheckCircle,
                        isHindi = isHindi
                    )
                }
            } else {
                items(displayedQueueRows.size, key = { idx -> displayedQueueRows[idx].studentDocId }) { idx ->
                    val row = displayedQueueRows[idx]
                    val validPhone = row.phoneValidation as? PhoneValidationResult.Valid
                    val invalidPhone = row.phoneValidation as? PhoneValidationResult.Invalid

                    InfoCard(
                        modifier = Modifier.testTag("send_queue_row_${row.student.admNo}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${row.student.name} (${row.student.className}-${row.student.section})",
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.titleSmall, isHindi = isHindi),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "अभिभावक: ${row.guardianName} • बकाया: ${formatIndianRupees(row.dueAmount)} (${row.dueMonthsSummary})",
                                        "Guardian: ${row.guardianName} • Due: ${formatIndianRupees(row.dueAmount)} (${row.dueMonthsSummary})"
                                    ),
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                                    fontWeight = FontWeight.SemiBold,
                                    color = semanticColorsFor(StatusTone.ERROR).content
                                )
                            }
                            if (row.isSent && row.sentLog != null) {
                                val sentStr = formatIstDateTime(row.sentLog.sentAtMs, isHindi)
                                StatusChip(
                                    label = p10Label(
                                        isHindi,
                                        "भेजा $sentStr",
                                        "Sent $sentStr"
                                    ),
                                    tone = StatusTone.SUCCESS,
                                    leadingIcon = Icons.Default.CheckCircle,
                                    isHindi = isHindi
                                )
                            }
                        }

                        if (validPhone != null) {
                            Text(
                                text = "${p10Label(isHindi, "मोबाइल", "Mobile")}: ${validPhone.e164WithPlus}",
                                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                color = colors.primaryAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                val errTint = semanticColorsFor(StatusTone.ERROR).content
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = errTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = invalidPhone?.reason ?: p10Label(isHindi, "अमान्य मोबाइल नंबर", "Invalid mobile number"),
                                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.labelSmall, isHindi = isHindi),
                                    color = errTint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Text(
                            text = row.messageText,
                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                            color = colors.textSecondary
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            SecondaryButton(
                                text = p10Label(isHindi, "कॉपी", "Copy"),
                                leadingIcon = Icons.Default.ContentCopy,
                                isHindi = isHindi,
                                onClick = {
                                    WhatsAppIntentLauncher.copyToClipboard(context, "Fee Reminder", row.messageText)
                                    viewModel.emitMessage(
                                        p10Label(
                                            isHindi,
                                            "${row.student.name} के लिए संदेश कॉपी हुआ",
                                            "Copied message for ${row.student.name}"
                                        )
                                    )
                                }
                            )
                            SecondaryButton(
                                text = "SMS",
                                leadingIcon = Icons.Default.Sms,
                                isHindi = isHindi,
                                onClick = {
                                    val targetMob = validPhone?.e164WithPlus ?: row.student.mobile
                                    val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("smsto:${Uri.encode(targetMob)}")
                                        putExtra("sms_body", row.messageText)
                                    }
                                    runCatching { context.startActivity(smsIntent) }
                                }
                            )
                            PrimaryButton(
                                text = if (row.isSent) {
                                    p10Label(isHindi, "फिर से भेजें", "Resend on WhatsApp")
                                } else {
                                    p10Label(isHindi, "व्हाट्सऐप भेजें", "Send on WhatsApp")
                                },
                                leadingIcon = Icons.AutoMirrored.Filled.Send,
                                enabled = validPhone != null && !row.waMeUrl.isNullOrBlank(),
                                isHindi = isHindi,
                                onClick = {
                                    val waType = if (row.messageType == FeeMessageType.TRANSPORT_DUE_REMINDER) {
                                        WhatsAppMessageType.TRANSPORT_DUE_REMINDER
                                    } else {
                                        WhatsAppMessageType.FEE_DUE_REMINDER
                                    }
                                    waController.share(
                                        WhatsAppShareRequest(
                                            schoolDocId = schoolDocId,
                                            studentDocId = row.studentDocId,
                                            studentName = row.student.name,
                                            className = row.student.className,
                                            section = row.student.section,
                                            guardianName = row.guardianName,
                                            rawMobile = validPhone?.e164WithPlus ?: row.rawMobile,
                                            messageType = waType,
                                            contextDetail = row.contextKey,
                                            initialMessage = row.messageText,
                                            sentConfirmTestTag = "send_queue_confirm_sent_button"
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("send_queue_whatsapp_button_${row.student.admNo}")
                            )
                        }
                    }
                }
            }
            if (uiState.hasMoreFeeMessageSentLogs) {
                item(key = "fee_message_sent_logs_load_more") {
                    SecondaryButton(
                        text = if (uiState.isLoadingMoreFeeMessageSentLogs) {
                            p10Label(isHindi, "लोड हो रहा है...", "Loading...")
                        } else {
                            p10Label(isHindi, "पुराने भेजे गए लॉग लोड करें", "Load older sent logs")
                        },
                        onClick = { viewModel.loadMoreFeeMessageSentLogs() },
                        enabled = !uiState.isLoadingMoreFeeMessageSentLogs,
                        isHindi = isHindi,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Notice Maker Screen
            item {
                InfoCard {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "स्कूल सूचना निर्माता", "School Notice Maker"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = p10Label(
                            isHindi,
                            "कक्षा समूहों के साथ WhatsApp पर कॉपी या शेयर करने के लिए सूचना लिखें, आधिकारिक A4 PDF बनाएँ और इतिहास सुरक्षित रखें।",
                            "Pick a quick template or write a circular to export as official A4 PDF, share on WhatsApp, and archive in history."
                        ),
                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi),
                        color = colors.textSecondary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        CircularTemplateKind.entries.forEach { tpl ->
                            GlassChip(
                                label = p10Label(isHindi, tpl.chipLabelHi, tpl.chipLabelEn),
                                selected = false,
                                onClick = {
                                    noticeTitle = p10Label(isHindi, tpl.titleHi, tpl.titleEn)
                                    noticeBody = p10Label(isHindi, tpl.bodyHi, tpl.bodyEn)
                                },
                                modifier = Modifier.testTag("notice_tpl_${tpl.id}")
                            )
                        }
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                GlassTextField(
                                    value = noticeTitle,
                                    onValueChange = { noticeTitle = it },
                                    label = p10Label(isHindi, "सूचना शीर्षक *", "Notice Title *"),
                                    placeholder = p10Label(isHindi, "उदा. अवकाश सूचना / अभिभावक बैठक", "e.g., Holiday Notice / PTM"),
                                    modifier = Modifier.testTag("notice_maker_title_input")
                                )
                                GlassTextField(
                                    value = noticeDateIso,
                                    onValueChange = { noticeDateIso = it },
                                    label = p10Label(isHindi, "तिथि (वैकल्पिक)", "Date (optional)")
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Box(modifier = Modifier.weight(1.4f)) {
                                    GlassTextField(
                                        value = noticeTitle,
                                        onValueChange = { noticeTitle = it },
                                        label = p10Label(isHindi, "सूचना शीर्षक *", "Notice Title *"),
                                        placeholder = p10Label(isHindi, "उदा. अवकाश सूचना / अभिभावक बैठक", "e.g., Holiday Notice / PTM"),
                                        modifier = Modifier.testTag("notice_maker_title_input")
                                    )
                                }
                                Box(modifier = Modifier.weight(0.9f)) {
                                    GlassTextField(
                                        value = noticeDateIso,
                                        onValueChange = { noticeDateIso = it },
                                        label = p10Label(isHindi, "तिथि (वैकल्पिक)", "Date (optional)")
                                    )
                                }
                            }
                        }
                    }

                    GlassTextField(
                        value = noticeBody,
                        onValueChange = { noticeBody = it },
                        label = p10Label(isHindi, "सूचना विवरण *", "Notice Text *"),
                        singleLine = false,
                        maxLines = 6,
                        modifier = Modifier.testTag("notice_maker_body_input")
                    )

                    val formattedNoticeText = remember(uiState.activeSchool.name, noticeTitle, noticeDateIso, noticeBody) {
                        buildString {
                            appendLine("*${uiState.activeSchool.name.uppercase()}*")
                            if (noticeTitle.isNotBlank()) appendLine("*Notice: ${noticeTitle.trim()}*")
                            if (noticeDateIso.isNotBlank()) appendLine("Date: ${noticeDateIso.trim()}")
                            appendLine()
                            append(noticeBody.trim())
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        SecondaryButton(
                            text = p10Label(isHindi, "कॉपी करें", "Copy Notice"),
                            leadingIcon = Icons.Default.ContentCopy,
                            enabled = noticeBody.isNotBlank(),
                            isHindi = isHindi,
                            onClick = {
                                WhatsAppIntentLauncher.copyToClipboard(context, noticeTitle.ifBlank { "School Notice" }, formattedNoticeText)
                                viewModel.emitMessage(
                                    p10Label(isHindi, "सूचना क्लिपबोर्ड पर कॉपी हुई", "Notice copied to clipboard")
                                )
                            },
                            modifier = Modifier.testTag("notice_maker_copy_button")
                        )

                        SecondaryButton(
                            text = p10Label(isHindi, "शेयर करें", "Share Notice"),
                            leadingIcon = Icons.Default.Share,
                            enabled = noticeBody.isNotBlank(),
                            isHindi = isHindi,
                            onClick = {
                                waController.share(
                                    WhatsAppShareRequest(
                                        schoolDocId = schoolDocId,
                                        studentName = noticeTitle.ifBlank { "School Notice" },
                                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                        contextDetail = noticeDateIso.ifBlank { LeaveSubDateUtils.todayIso() },
                                        initialMessage = formattedNoticeText,
                                        allowDirectShareWithoutPhone = true,
                                        promptSentConfirmation = false
                                    )
                                )
                            },
                            modifier = Modifier.testTag("notice_maker_share_button")
                        )

                        SecondaryButton(
                            text = p10Label(isHindi, "A4 परिपत्र PDF", "Official A4 PDF"),
                            leadingIcon = Icons.Default.PictureAsPdf,
                            enabled = noticeTitle.isNotBlank() && noticeBody.isNotBlank(),
                            isHindi = isHindi,
                            onClick = {
                                viewModel.generateOfficialCircularPdfPreview(
                                    schoolDocId = schoolDocId,
                                    title = noticeTitle,
                                    body = noticeBody,
                                    noticeDateIso = noticeDateIso
                                )
                            },
                            modifier = Modifier.testTag("notice_maker_pdf_button")
                        )

                        if (canEditFees) {
                            PrimaryButton(
                                text = p10Label(isHindi, "इतिहास में सेव करें", "Save to History"),
                                leadingIcon = Icons.Default.Save,
                                enabled = noticeTitle.isNotBlank() && noticeBody.isNotBlank(),
                                isHindi = isHindi,
                                onClick = {
                                    viewModel.saveSchoolNotice(
                                        schoolDocId = schoolDocId,
                                        title = noticeTitle,
                                        bodyText = noticeBody,
                                        noticeDateIso = noticeDateIso
                                    ) { ok, _ ->
                                        if (ok) {
                                            noticeTitle = ""
                                            noticeBody = ""
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("notice_maker_save_button")
                            )
                        }
                    }
                }
            }

            item {
                InfoCard {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "पिछली सूचनाओं का इतिहास (${schoolNotices.size})", "Past Notices History (${schoolNotices.size})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (schoolNotices.isEmpty()) {
                        DesignEmptyState(
                            title = p10Label(isHindi, "कोई सेव सूचना नहीं", "No Saved Notices"),
                            message = p10Label(
                                isHindi,
                                "पुनः उपयोग के लिए ऊपर सूचना लिखकर सेव करें।",
                                "Save notices above to keep a reusable history."
                            ),
                            icon = Icons.Default.Campaign,
                            isHindi = isHindi
                        )
                    } else {
                        schoolNotices.forEach { notice ->
                            val fullText = "*${uiState.activeSchool.name.uppercase()}*\n*Notice: ${notice.title}*\nDate: ${notice.noticeDateIso}\n\n${notice.bodyText}"
                            GlassSurface(
                                shape = RoundedCornerShape(DesignTokens.Radius.card),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(spacing.md),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${notice.title} (${notice.noticeDateIso})",
                                            style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodyMedium, isHindi = isHindi),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (canEditFees && uiState.isAdmin) {
                                            IconButton(
                                                onClick = { viewModel.deleteSchoolNotice(notice.id) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete notice",
                                                    tint = semanticColorsFor(StatusTone.ERROR).content
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        notice.bodyText,
                                        style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi)
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                                    ) {
                                        SecondaryButton(
                                            text = p10Label(isHindi, "कॉपी", "Copy"),
                                            leadingIcon = Icons.Default.ContentCopy,
                                            isHindi = isHindi,
                                            onClick = {
                                                WhatsAppIntentLauncher.copyToClipboard(context, notice.title, fullText)
                                                viewModel.emitMessage(
                                                    p10Label(isHindi, "'${notice.title}' कॉपी हुआ", "Copied '${notice.title}'")
                                                )
                                            }
                                        )
                                        SecondaryButton(
                                            text = p10Label(isHindi, "शेयर", "Share"),
                                            leadingIcon = Icons.Default.Share,
                                            isHindi = isHindi,
                                            onClick = {
                                                waController.share(
                                                    WhatsAppShareRequest(
                                                        schoolDocId = schoolDocId,
                                                        studentName = notice.title,
                                                        messageType = WhatsAppMessageType.GENERAL_ANNOUNCEMENT,
                                                        contextDetail = notice.noticeDateIso.ifBlank { LeaveSubDateUtils.todayIso() },
                                                        initialMessage = fullText,
                                                        allowDirectShareWithoutPhone = true,
                                                        promptSentConfirmation = false
                                                    )
                                                )
                                            }
                                        )
                                        SecondaryButton(
                                            text = p10Label(isHindi, "संपादक में खोलें", "Load in Editor"),
                                            isHindi = isHindi,
                                            onClick = {
                                                noticeTitle = notice.title
                                                noticeDateIso = notice.noticeDateIso
                                                noticeBody = notice.bodyText
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val row = pendingReturnSentRow
    if (row != null) {
        val e164 = (row.phoneValidation as? PhoneValidationResult.Valid)?.e164WithPlus ?: row.rawMobile
        GlassDialog(
            onDismissRequest = { pendingReturnSentRow = null },
            title = p10Label(isHindi, "भेजा गया?", "Sent?"),
            confirmLabel = p10Label(isHindi, "हाँ, भेजा गया चिह्नित करें", "Yes, Mark Sent"),
            dismissLabel = p10Label(isHindi, "अभी नहीं", "Not Yet"),
            confirmTestTag = "send_queue_confirm_sent_button",
            onConfirm = {
                viewModel.markFeeQueueMessageSent(
                    schoolDocId = schoolDocId,
                    studentDocId = row.studentDocId,
                    studentName = row.student.name,
                    className = row.student.className,
                    section = row.student.section,
                    guardianName = row.guardianName,
                    guardianMobileE164 = e164,
                    messageType = row.messageType,
                    contextKey = row.contextKey,
                    messageText = row.messageText
                )
                pendingReturnSentRow = null
            }
        ) {
            Text(
                p10Label(
                    isHindi,
                    "क्या आपने ${row.student.name} के लिए ${row.guardianName} ($e164) को WhatsApp शुल्क रिमाइंडर भेज दिया है?",
                    "Did you send the WhatsApp fee reminder to ${row.guardianName} ($e164) for ${row.student.name}? Mark as Sent to record the date and time."
                ),
                style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi = isHindi)
            )
        }
    }

    val activeBulkQueue = bulkQueueState
    if (activeBulkQueue != null && activeBulkQueue.isActive) {
        WhatsAppBulkQueueDialog(
            queueState = activeBulkQueue,
            sentLogs = uiState.feeMessageSentLogs,
            isHindi = isHindi,
            onUpdateState = { bulkQueueState = it },
            onMarkItemSent = { item, finalText ->
                viewModel.logWhatsAppMessageSent(
                    schoolDocId = schoolDocId,
                    studentDocId = item.studentDocId,
                    studentName = item.studentName,
                    className = item.classSection.substringBefore("-"),
                    section = item.classSection.substringAfter("-", ""),
                    guardianName = item.guardianName,
                    rawMobile = item.rawMobile,
                    messageType = item.messageType,
                    contextDetail = item.contextKey,
                    messageText = finalText
                )
            },
            onDismiss = { bulkQueueState = null }
        )
    }

    if (showEditTemplatesDialog) {
        SchoolWhatsAppTemplatesDialog(
            initialTemplates = structure.messageTemplates,
            isOwner = uiState.isOwner,
            isHindi = isHindi,
            onSaveTemplates = { updatedTemplates, onDone ->
                viewModel.saveOwnerWhatsAppTemplates(
                    schoolDocId = schoolDocId,
                    session = session,
                    templates = updatedTemplates
                ) { ok, _ -> onDone(ok) }
            },
            onDismiss = { showEditTemplatesDialog = false }
        )
    }
}

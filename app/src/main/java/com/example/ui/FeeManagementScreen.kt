package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.StudentEntity
import com.example.domain.FeeAccessEvaluator
import com.example.domain.FeeMessageType
import com.example.ui.design.AppTopBar
import com.example.ui.design.DesignTokens
import com.example.ui.design.OfflineBanner
import com.example.ui.design.ScreenScaffold
import com.example.ui.design.StatusTone
import com.example.ui.design.semanticColorsFor
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassScrollableTabStrip

@Composable
fun FeeManagementScreen(
    viewModel: SchoolViewModel,
    initialTab: Int = 0,
    preselectedStudent: StudentEntity? = null,
    initialQueueMessageType: FeeMessageType? = null,
    initialQueueMonthFilter: String? = null,
    initialQueueRouteIdFilter: String? = null,
    initialOpenTemplatesDialog: Boolean = false,
    initialReportsSubView: Int? = null,
    onQueueJumpConsumed: () -> Unit = {},
    onOpenStudentRegister: () -> Unit = {},
    onOpenTransport: () -> Unit = {},
    onOpenStudentProfile: (StudentEntity) -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pdfState by viewModel.timetablePdfState.collectAsStateWithLifecycle()
    val isHindi = uiState.phase10HindiLabels

    val activeSchool = uiState.activeSchool
    val activeSchoolDocId = uiState.activeSchoolDocId
    val canEditFees = FeeAccessEvaluator.canEditFees(uiState.accessProfile, activeSchoolDocId) || uiState.canEditFees

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }

    if (pdfState.isGenerating || pdfState.generatedFile != null || pdfState.error != null) {
        TimetablePdfPreviewDialog(
            pdfState = pdfState,
            onSavePdfToUri = viewModel::saveTimetablePdfToUri,
            onSaveZipToUri = viewModel::saveTimetableZipToUri,
            onDismiss = viewModel::clearTimetablePdfPreview
        )
    }

    ScreenScaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_management_screen"),
        topBar = {
            AppTopBar(
                title = p10Label(isHindi, "शुल्क प्रबंधन", "Fee Management"),
                subtitle = "${activeSchool.name} • ${p10Label(isHindi, "सत्र", "Session")} ${uiState.filter.session}",
                onBack = onBack,
                backTestTag = "fees_back_button",
                planStatus = if (uiState.isInitialized) uiState.orgPlanStatus else null,
                isPlanLoaded = uiState.isInitialized,
                isHindi = isHindi,
                actions = {
                    if (uiState.canViewStudentRegister) {
                        androidx.compose.material3.IconButton(
                            onClick = onOpenStudentRegister,
                            modifier = Modifier
                                .size(DesignTokens.Spacing.minTouchTarget)
                                .testTag("fees_open_student_register_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Badge,
                                contentDescription = p10Label(isHindi, "छात्र रजिस्टर खोलें", "Open Student Register")
                            )
                        }
                    }
                }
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

            // Multi-School Switcher Strip
            if (uiState.schools.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                ) {
                    uiState.schools.forEach { sch ->
                        GlassChip(
                            label = sch.name,
                            selected = sch.id == activeSchool.id,
                            onClick = { viewModel.selectSchool(sch.id) }
                        )
                    }
                }
            }

            // View-Only Safety Banner
            if (!canEditFees) {
                val warnPalette = semanticColorsFor(StatusTone.WARNING)
                Surface(
                    shape = RoundedCornerShape(DesignTokens.Radius.card),
                    color = warnPalette.container,
                    border = BorderStroke(1.dp, warnPalette.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = DesignTokens.Spacing.md,
                            vertical = DesignTokens.Spacing.sm
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = p10Label(isHindi, "केवल देखने की अनुमति", "View only access"),
                            tint = warnPalette.content,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = p10Label(
                                isHindi,
                                "केवल देखने की अनुमति: आप छात्र शुल्क खाते, बकाया व रिपोर्ट देख सकते हैं, पर रसीद जारी या रद्द नहीं कर सकते।",
                                "View-Only Access: You can view student fee accounts, dues, and reports, but cannot issue or cancel fee receipts."
                            ),
                            style = DesignTokens.Type.scaledTextStyle(
                                MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                isHindi = isHindi
                            ),
                            color = warnPalette.content,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 4-Tab Navigation Strip
            GlassScrollableTabStrip(
                selectedTabIndex = selectedTab,
                tabs = listOf(
                    p10Label(isHindi, "संग्रह व खाता", "Collect & Account") to "fees_tab_collect",
                    p10Label(isHindi, "शुल्क संरचना", "Fee Structure") to "fees_tab_structure",
                    p10Label(isHindi, "रिपोर्ट व बकाया", "Reports & Dues") to "fees_tab_reports",
                    p10Label(isHindi, "सूचना कतार", "Send Queue & Notices") to "fees_tab_send_queue"
                ),
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.lg, vertical = DesignTokens.Spacing.xs)
            )

            Spacer(modifier = Modifier.height(2.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> FeeCollectAndAccountTab(
                        viewModel = viewModel,
                        preselectedStudent = preselectedStudent,
                        onOpenStudentRegister = onOpenStudentRegister,
                        onOpenTransport = onOpenTransport,
                        onOpenStudentProfile = onOpenStudentProfile
                    )
                    1 -> FeeStructureTab(
                        viewModel = viewModel
                    )
                    2 -> FeeReportsTab(
                        viewModel = viewModel,
                        initialSubViewIndex = initialReportsSubView,
                        onInitialSubViewConsumed = onQueueJumpConsumed
                    )
                    3 -> FeeSendQueueAndNoticesTab(
                        viewModel = viewModel,
                        initialMessageType = initialQueueMessageType,
                        initialMonthFilter = initialQueueMonthFilter,
                        initialRouteIdFilter = initialQueueRouteIdFilter,
                        initialOpenTemplatesDialog = initialOpenTemplatesDialog,
                        onJumpConsumed = onQueueJumpConsumed
                    )
                }
            }
        }
    }
}

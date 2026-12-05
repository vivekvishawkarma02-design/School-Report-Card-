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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.designsystem.AdaptiveActionItem
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.GlassBackdropCanvas
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassScrollableTabStrip
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTopBar
import com.example.ui.theme.AppTheme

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
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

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

    GlassBackdropCanvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("phase9_fee_management_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Fee Management",
                subtitle = "${activeSchool.name} • Session ${uiState.filter.session} • Node ${uiState.deviceNodeCode}",
                onNavigationClick = onBack,
                backTestTag = "fees_back_button",
                titleTestTag = "fees_header_title",
                applyStatusBarInsets = false,
                adaptiveActions = if (uiState.canViewStudentRegister) {
                    listOf(
                        AdaptiveActionItem(
                            id = "student_register",
                            label = "Student Register",
                            icon = Icons.Default.Badge,
                            onClick = onOpenStudentRegister,
                            variant = GlassButtonVariant.Secondary,
                            testTag = "fees_open_student_register_button"
                        )
                    )
                } else emptyList()
            )

            // Multi-School Switcher Strip
            if (uiState.schools.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.xs)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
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
                GlassSurface(
                    shape = RoundedCornerShape(radii.md),
                    intensity = GlassIntensity.Regular,
                    tintOverride = colors.warningMoneyDueContainer,
                    borderOverride = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.md, vertical = spacing.xs)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "View only access",
                            tint = colors.warningMoneyDue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "View-Only Access: You can view student fee accounts, dues, and reports, but cannot issue or cancel fee receipts.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.warningMoneyDue,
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
                    "Collect & Account" to "fees_tab_collect",
                    "Fee Structure" to "fees_tab_structure",
                    "Reports & Dues" to "fees_tab_reports",
                    "Send Queue & Notices" to "fees_tab_send_queue"
                ),
                onSelectTab = { selectedTab = it }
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

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.cloud.ParentAdoptionFlags
import com.example.data.cloud.PromotionContinuityFlags
import com.example.domain.ChildParentLinkState
import com.example.domain.ParentAdoptionClassSummary
import com.example.domain.ParentAdoptionHubPlanner
import com.example.domain.ParentAdoptionLinkStatus
import com.example.domain.ParentAdoptionStudentRow
import com.example.domain.ParentBridgeAccessPolicy
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reuses the existing [SchoolViewModel.parentLinkRepo] `fetchChildLinkState` API (zero new
 * Firestore call sites) to check unverified students in bounded batches (<= 200 per tap).
 */
fun SchoolViewModel.refreshParentAdoptionLinkStates(
    childKeys: List<String>,
    onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    onComplete: (fetchedCount: Int) -> Unit = {}
) {
    val state = uiState.value
    val schoolDocId = state.activeSchoolDocId
    if (!ParentAdoptionFlags.isHubEnabled() ||
        !ParentBridgeAccessPolicy.canGenerateOrRevokeLinkCode(state.accessProfile, schoolDocId) ||
        orgId.isBlank() ||
        childKeys.isEmpty()
    ) {
        onComplete(0)
        return
    }
    val boundedKeys = childKeys.distinct().take(ParentAdoptionHubPlanner.MAX_REFRESH_BATCH)
    val canListCodes = ParentBridgeAccessPolicy.canListLinkCodes(state.accessProfile, schoolDocId)
    viewModelScope.launch {
        val updated = LinkedHashMap<String, ChildParentLinkState>(_childLinkStates.value)
        val nowMs = System.currentTimeMillis()
        var fetchedCount = 0
        for ((index, childKey) in boundedKeys.withIndex()) {
            val res = withContext(Dispatchers.IO) {
                parentLinkRepo.fetchChildLinkState(
                    orgId = orgId,
                    childKey = childKey,
                    nowMs = nowMs,
                    canListCodes = canListCodes,
                    accessProfile = state.accessProfile,
                    schoolDocId = schoolDocId
                )
            }
            res.onSuccess { fetched ->
                updated[childKey] = fetched
                fetchedCount++
            }
            onProgress(index + 1, boundedKeys.size)
        }
        _childLinkStates.value = updated
        onComplete(fetchedCount)
    }
}

/**
 * School-wide Parent Adoption Hub dialog (Main app).
 *
 * Uses [GlassDialog] (zero AlertDialog), string resources in both Hindi & English,
 * fontScale-safe wrapping layouts, and >= 48dp touch targets via design-system controls.
 * Reuses [ParentInviteSlipsDialog] via [onOpenInviteSlips] callback (no nested dialogs,
 * no duplicated slip/code/PDF generation logic).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentAdoptionHubDialog(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel?,
    onOpenInviteSlips: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val schoolDocId = uiState.activeSchoolDocId
    val adoptionFlags by ParentAdoptionFlags.state.collectAsStateWithLifecycle()
    val promotionFlags by PromotionContinuityFlags.state.collectAsStateWithLifecycle()
    val childLinkStates = viewModel?.childLinkStates?.collectAsStateWithLifecycle()?.value ?: emptyMap()

    val permitted = remember(adoptionFlags.hubEnabled, uiState.accessProfile, schoolDocId) {
        ParentAdoptionHubPlanner.shouldShowEntry(
            flagEnabled = adoptionFlags.hubEnabled,
            accessProfile = uiState.accessProfile,
            schoolDocId = schoolDocId
        )
    }
    val canOpenInviteSlips = remember(promotionFlags.inviteSlipsEnabled, uiState.accessProfile, schoolDocId) {
        shouldShowParentInviteSlipsEntry(
            flagEnabled = promotionFlags.inviteSlipsEnabled,
            accessProfile = uiState.accessProfile,
            schoolDocId = schoolDocId
        )
    }

    val activeSession = remember(uiState.activeOrg, uiState.settings) {
        uiState.activeOrg?.settings?.currentSession?.ifBlank { uiState.settings.currentSession }
            ?: uiState.settings.currentSession
    }
    val schoolStudents = remember(uiState.allStudents, uiState.activeSchool.id) {
        uiState.allStudents.filter { it.schoolId == uiState.activeSchool.id }
    }
    val nowMs = remember(childLinkStates) { System.currentTimeMillis() }
    val summary = remember(
        schoolStudents,
        uiState.studentDocIdByLongId,
        uiState.schoolCertificates,
        childLinkStates,
        schoolDocId,
        activeSession,
        nowMs
    ) {
        ParentAdoptionHubPlanner.computeSummary(
            allSchoolStudents = schoolStudents,
            studentDocIdByLongId = uiState.studentDocIdByLongId,
            certificates = uiState.schoolCertificates,
            childLinkStatesByKey = childLinkStates,
            schoolDocId = schoolDocId,
            activeSession = activeSession,
            nowMs = nowMs
        )
    }

    var onlyUnlinked by remember { mutableStateOf(false) }
    var selectedClassSection by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }
    var refreshDone by remember { mutableIntStateOf(0) }
    var refreshTotal by remember { mutableIntStateOf(0) }
    var lastRefreshFetched by remember { mutableStateOf<Int?>(null) }

    val filteredRows = remember(summary.rows, onlyUnlinked, selectedClassSection) {
        ParentAdoptionHubPlanner.filterRows(
            rows = summary.rows,
            onlyUnlinked = onlyUnlinked,
            selectedClassSection = selectedClassSection
        )
    }
    val keysToVerify = remember(summary.rows, selectedClassSection) {
        ParentAdoptionHubPlanner.selectKeysToVerify(
            rows = summary.rows,
            selectedClassSection = selectedClassSection
        )
    }

    GlassDialog(
        onDismissRequest = { if (!isRefreshing) onDismiss() },
        title = stringResource(R.string.parent_adoption_title),
        subtitle = stringResource(R.string.parent_adoption_subtitle),
        icon = Icons.Default.Groups,
        confirmLabel = stringResource(R.string.parent_adoption_close_action),
        confirmEnabled = !isRefreshing,
        dismissLabel = null,
        onDismiss = null,
        confirmTestTag = "parent_adoption_close_button",
        onConfirm = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("parent_adoption_dialog_content"),
            verticalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            if (!permitted) {
                Text(
                    text = stringResource(R.string.parent_adoption_denied_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.negativeAmount,
                    modifier = Modifier.testTag("parent_adoption_denied_text")
                )
            } else {
                // Summary KPI cards (FlowRow wraps cleanly at fontScale 2.0)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdoptionKpiCard(
                        label = stringResource(R.string.parent_adoption_kpi_total),
                        value = summary.totalStudents.toString(),
                        testTag = "parent_adoption_kpi_total",
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AdoptionKpiCard(
                        label = stringResource(R.string.parent_adoption_kpi_linked),
                        value = summary.linkedCount.toString(),
                        testTag = "parent_adoption_kpi_linked",
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AdoptionKpiCard(
                        label = stringResource(R.string.parent_adoption_kpi_unlinked),
                        value = summary.unlinkedCount.toString(),
                        testTag = "parent_adoption_kpi_unlinked",
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AdoptionKpiCard(
                        label = stringResource(R.string.parent_adoption_kpi_percent),
                        value = "${summary.adoptionPercent}%",
                        testTag = "parent_adoption_kpi_percent",
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                // Progress bar showing verified linked proportion
                val fraction = if (summary.totalStudents > 0) {
                    (summary.linkedCount.toFloat() / summary.totalStudents.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("parent_adoption_progress_bar")
                )

                // Honest count of unverified / unsynced rows if any
                if (summary.unverifiedCount > 0 || summary.unsyncedCount > 0) {
                    Text(
                        text = stringResource(
                            R.string.parent_adoption_status_note,
                            summary.unverifiedCount,
                            summary.unsyncedCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("parent_adoption_status_note")
                    )
                }

                // Actions: Refresh link states & Open existing Print Slips dialog
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (viewModel != null && keysToVerify.isNotEmpty()) {
                        GlassButton(
                            text = if (isRefreshing) {
                                stringResource(
                                    R.string.parent_adoption_refreshing_progress,
                                    refreshDone,
                                    refreshTotal
                                )
                            } else {
                                stringResource(R.string.parent_adoption_refresh_action)
                            },
                            onClick = {
                                if (!isRefreshing) {
                                    isRefreshing = true
                                    refreshDone = 0
                                    refreshTotal = keysToVerify.size
                                    lastRefreshFetched = null
                                    viewModel.refreshParentAdoptionLinkStates(
                                        childKeys = keysToVerify,
                                        onProgress = { done, total ->
                                            refreshDone = done
                                            refreshTotal = total
                                        },
                                        onComplete = { fetched ->
                                            isRefreshing = false
                                            lastRefreshFetched = fetched
                                        }
                                    )
                                }
                            },
                            enabled = !isRefreshing,
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.Refresh,
                            modifier = Modifier.testTag("parent_adoption_refresh_button")
                        )
                    }

                    if (canOpenInviteSlips) {
                        GlassButton(
                            text = stringResource(R.string.parent_adoption_print_slips_action),
                            onClick = onOpenInviteSlips,
                            enabled = !isRefreshing,
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier.testTag("parent_adoption_open_slips_button")
                        )
                    }
                }

                if (!canOpenInviteSlips) {
                    Text(
                        text = stringResource(R.string.parent_adoption_slips_disabled_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("parent_adoption_slips_disabled_note")
                    )
                }

                if (lastRefreshFetched != null) {
                    Text(
                        text = stringResource(R.string.parent_adoption_refresh_done, lastRefreshFetched ?: 0),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("parent_adoption_refresh_done_text")
                    )
                }

                // Filters: Unlinked only + class/section chips
                if (summary.totalStudents == 0) {
                    Text(
                        text = stringResource(R.string.parent_adoption_empty_students),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("parent_adoption_empty_text")
                    )
                } else {
                    Text(
                        text = stringResource(R.string.parent_adoption_filter_heading),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassChip(
                            label = stringResource(R.string.parent_adoption_filter_unlinked_only),
                            selected = onlyUnlinked,
                            onClick = { onlyUnlinked = !onlyUnlinked },
                            modifier = Modifier.testTag("parent_adoption_filter_unlinked_chip")
                        )
                        GlassChip(
                            label = stringResource(R.string.parent_adoption_filter_all_classes),
                            selected = selectedClassSection.isEmpty(),
                            onClick = { selectedClassSection = "" },
                            modifier = Modifier.testTag("parent_adoption_filter_all_classes_chip")
                        )
                        summary.byClassSection.forEach { cls ->
                            GlassChip(
                                label = cls.classSection,
                                selected = selectedClassSection == cls.classSection,
                                onClick = {
                                    selectedClassSection = if (selectedClassSection == cls.classSection) {
                                        ""
                                    } else {
                                        cls.classSection
                                    }
                                },
                                modifier = Modifier.testTag("parent_adoption_class_chip_${cls.classSection}")
                            )
                        }
                    }

                    // Class/section breakdown
                    Text(
                        text = stringResource(R.string.parent_adoption_breakdown_heading),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = spacing.xs)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_adoption_class_breakdown"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        summary.byClassSection.forEach { cls ->
                            ClassAdoptionRow(summary = cls)
                        }
                    }

                    // Student list matching active filters (bounded display for smooth dialog scroll)
                    Text(
                        text = stringResource(
                            R.string.parent_adoption_students_heading,
                            filteredRows.size
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(top = spacing.xs)
                    )
                    if (filteredRows.isEmpty()) {
                        Text(
                            text = if (onlyUnlinked && summary.unverifiedCount > 0) {
                                stringResource(R.string.parent_adoption_no_verified_unlinked_yet)
                            } else {
                                stringResource(R.string.parent_adoption_no_matching_students)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.testTag("parent_adoption_no_matching_text")
                        )
                    } else {
                        val shownRows = filteredRows.take(MAX_PREVIEW_ROWS)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("parent_adoption_student_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            shownRows.forEach { row ->
                                StudentAdoptionRow(row = row)
                            }
                            if (filteredRows.size > shownRows.size) {
                                Text(
                                    text = stringResource(
                                        R.string.parent_adoption_more_rows_note,
                                        filteredRows.size - shownRows.size
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val MAX_PREVIEW_ROWS = 40

@Composable
private fun AdoptionKpiCard(
    label: String,
    value: String,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        intensity = GlassIntensity.Subtle,
        borderOverride = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = modifier.testTag(testTag)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun ClassAdoptionRow(summary: ParentAdoptionClassSummary) {
    val colors = AppTheme.colors
    GlassCard(
        intensity = GlassIntensity.Subtle,
        borderOverride = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_adoption_class_row_${summary.classSection}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.classSection,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${summary.adoptionPercent}%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = stringResource(
                    R.string.parent_adoption_class_counts,
                    summary.linkedCount,
                    summary.totalStudents,
                    summary.unlinkedCount,
                    summary.unverifiedCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun StudentAdoptionRow(row: ParentAdoptionStudentRow) {
    val colors = AppTheme.colors
    val statusText = when (row.status) {
        ParentAdoptionLinkStatus.LINKED -> stringResource(
            R.string.parent_adoption_badge_linked,
            row.guardianCount
        )
        ParentAdoptionLinkStatus.UNLINKED -> if (row.hasUsableCode) {
            stringResource(R.string.parent_adoption_badge_unlinked_code_ready)
        } else {
            stringResource(R.string.parent_adoption_badge_unlinked)
        }
        ParentAdoptionLinkStatus.UNVERIFIED -> stringResource(R.string.parent_adoption_badge_unverified)
        ParentAdoptionLinkStatus.UNSYNCED -> stringResource(R.string.parent_adoption_badge_unsynced)
    }
    val statusColor = when (row.status) {
        ParentAdoptionLinkStatus.LINKED -> MaterialTheme.colorScheme.primary
        ParentAdoptionLinkStatus.UNLINKED -> colors.warningMoneyDue
        ParentAdoptionLinkStatus.UNVERIFIED -> colors.textSecondary
        ParentAdoptionLinkStatus.UNSYNCED -> colors.negativeAmount
    }
    GlassCard(
        intensity = GlassIntensity.Subtle,
        borderOverride = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("parent_adoption_student_row_${row.studentId}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = row.studentName.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Text(
                text = "${row.classSection.ifBlank { "—" }} • $statusText",
                style = MaterialTheme.typography.bodySmall,
                color = statusColor
            )
        }
    }
}

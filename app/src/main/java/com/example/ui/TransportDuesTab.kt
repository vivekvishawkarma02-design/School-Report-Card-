package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.FeeReceiptRecord
import com.example.domain.FeeStructureConfig
import com.example.domain.StudentFeeOverride
import com.example.domain.TransportEngine
import com.example.domain.TransportRouteRecord
import com.example.domain.TransportSchoolSummary
import com.example.ui.design.DesignTokens
import com.example.ui.design.formatIndianRupees
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.CollapsibleGlassSection
import com.example.ui.designsystem.EmptyState
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.KeyNumberSummaryCard
import com.example.ui.designsystem.StickyGlassActionBar
import com.example.ui.designsystem.SummaryDetailMetric
import com.example.ui.designsystem.rememberScrollBottomPadding
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransportDuesTab(
    isHindi: Boolean,
    canViewFees: Boolean,
    allRoutesForSchool: List<TransportRouteRecord>,
    studentsWithDocIds: List<Pair<String, StudentEntity>>,
    schoolSummary: TransportSchoolSummary,
    classNames: List<String>,
    structure: FeeStructureConfig,
    overridesByStudentDocId: Map<String, StudentFeeOverride>,
    receipts: List<FeeReceiptRecord>,
    viewModel: SchoolViewModel? = null,
    onJumpToNeedsAttentionStudents: () -> Unit,
    onOpenSendQueueForTransportDues: (monthCode: String, routeIdFilter: String?) -> Unit
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii

    val defaultMonth = remember(structure.monthOrder) {
        val cur = currentSessionMonthCode()
        if (structure.monthOrder.any { it.equals(cur, ignoreCase = true) }) cur
        else structure.monthOrder.firstOrNull() ?: "APR"
    }
    var selectedMonth by remember(defaultMonth) { mutableStateOf(defaultMonth) }
    var selectedRouteId by remember { mutableStateOf<String?>(null) }
    var selectedClass by remember { mutableStateOf<String?>(null) }

    val duesSummary = remember(
        selectedMonth,
        studentsWithDocIds,
        allRoutesForSchool,
        structure,
        overridesByStudentDocId,
        receipts,
        selectedRouteId,
        selectedClass
    ) {
        TransportEngine.computeTransportDuesForMonth(
            monthCode = selectedMonth,
            studentsWithDocIds = studentsWithDocIds,
            routes = allRoutesForSchool,
            structure = structure,
            overridesByStudentDocId = overridesByStudentDocId,
            receipts = receipts,
            routeIdFilter = selectedRouteId,
            classNameFilter = selectedClass
        )
    }

    val scrollBottomPad = rememberScrollBottomPadding()
    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("transport_dues_list"),
            contentPadding = PaddingValues(
                start = DesignTokens.Spacing.lg,
                end = DesignTokens.Spacing.lg,
                top = DesignTokens.Spacing.sm,
                bottom = scrollBottomPad
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    Text(
                        p10Label(isHindi, "महीना चुनें:", "Select Month:"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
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
                                selected = selectedMonth.equals(mCode, ignoreCase = true),
                                onClick = { selectedMonth = mCode }
                            )
                        }
                    }

                    CollapsibleGlassSection(
                        title = p10Label(isHindi, "रूट व कक्षा फ़िल्टर", "Route & Class Filters"),
                        badgeText = listOfNotNull(
                            if (selectedRouteId == "__NO_ROUTE__") "No Route"
                            else allRoutesForSchool.firstOrNull { it.id == selectedRouteId }?.routeName,
                            selectedClass
                        ).joinToString(" • ").ifBlank { p10Label(isHindi, "सभी", "All") },
                        initiallyExpanded = selectedRouteId != null || selectedClass != null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी रूट", "All Routes"),
                                selected = selectedRouteId == null,
                                onClick = { selectedRouteId = null }
                            )
                            GlassChip(
                                label = p10Label(isHindi, "बिना रूट", "No Route"),
                                selected = selectedRouteId == "__NO_ROUTE__",
                                onClick = { selectedRouteId = if (selectedRouteId == "__NO_ROUTE__") null else "__NO_ROUTE__" }
                            )
                            allRoutesForSchool.forEach { rt ->
                                GlassChip(
                                    label = rt.routeName,
                                    selected = selectedRouteId == rt.id,
                                    onClick = { selectedRouteId = if (selectedRouteId == rt.id) null else rt.id }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            GlassChip(
                                label = p10Label(isHindi, "सभी कक्षा", "All Classes"),
                                selected = selectedClass == null,
                                onClick = { selectedClass = null }
                            )
                            classNames.forEach { cls ->
                                GlassChip(
                                    label = cls,
                                    selected = selectedClass.equals(cls, ignoreCase = true),
                                    onClick = { selectedClass = if (selectedClass.equals(cls, ignoreCase = true)) null else cls }
                                )
                            }
                        }
                    }
                }
            }

            // Key Number Summary Card (preserves exact TransportEngine values)
            item {
                KeyNumberSummaryCard(
                    title = p10Label(isHindi, "${duesSummary.monthCode} बकाया सारांश", "${duesSummary.monthCode} Transport Dues"),
                    keyValue = formatIndianRupees(duesSummary.totalDueRs),
                    badgeText = "${duesSummary.totalStudentsDue} due",
                    leadingIcon = Icons.Default.Payments,
                    isWarning = duesSummary.totalDueRs > 0,
                    keyValueTestTag = "transport_dues_total_value",
                    details = listOf(
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "अनुमानित", "Expected"),
                            value = formatIndianRupees(duesSummary.totalExpectedRs),
                            testTag = "transport_dues_expected_value"
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "जमा", "Collected"),
                            value = formatIndianRupees(duesSummary.totalCollectedRs),
                            accentColor = colors.positiveAmount,
                            testTag = "transport_dues_collected_value"
                        ),
                        SummaryDetailMetric(
                            label = p10Label(isHindi, "बकाया छात्र", "Students Due"),
                            value = "${duesSummary.totalStudentsDue}"
                        )
                    ),
                    extraContent = if (duesSummary.dueByRouteName.isNotEmpty()) {
                        {
                            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.55f))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalArrangement = Arrangement.spacedBy(spacing.xs)
                            ) {
                                duesSummary.dueByRouteName.forEach { (rName, amt) ->
                                    Surface(
                                        shape = RoundedCornerShape(radii.sm),
                                        color = colors.glassTintSubtle
                                    ) {
                                        Text(
                                            text = "$rName: ${formatIndianRupees(amt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xs)
                                        )
                                    }
                                }
                            }
                        }
                    } else null
                )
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
                            verticalArrangement = Arrangement.spacedBy(spacing.xs)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.warningMoneyDue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = p10Label(
                                        isHindi,
                                        "${schoolSummary.unassignedTransportStudents.size} ट्रांसपोर्ट छात्रों का रूट तय नहीं है।",
                                        "${schoolSummary.unassignedTransportStudents.size} transport student(s) have no route assigned."
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.warningMoneyDue
                                )
                            }
                            GlassButton(
                                text = p10Label(isHindi, "छात्र टैब में ठीक करें", "Fix in Students Tab"),
                                onClick = onJumpToNeedsAttentionStudents,
                                variant = GlassButtonVariant.Secondary
                            )
                        }
                    }
                }
            }

            if (duesSummary.rows.isEmpty()) {
                item {
                    EmptyState(
                        title = p10Label(isHindi, "कोई बकाया नहीं", "All Dues Cleared"),
                        message = p10Label(
                            isHindi,
                            "${duesSummary.monthCode} के लिए कोई बकाया नहीं है।",
                            "No pending transport dues for ${duesSummary.monthCode}."
                        ),
                        icon = Icons.Default.Payments
                    )
                }
            } else {
                items(duesSummary.rows, key = { "${it.studentDocId}_${it.monthCode}" }) { row ->
                    val resolvedRouteStop = remember(row.student, allRoutesForSchool) {
                        com.example.domain.EntityLookup(
                            transportRoutes = allRoutesForSchool
                        ).resolveStudentTransport(row.student)
                    }
                    val displayRouteLabel = if (resolvedRouteStop.isRouteRemoved) {
                        resolvedRouteStop.routeNameWithStatus
                    } else {
                        row.routeName
                    }
                    val displayStopLabel = if (resolvedRouteStop.isStopRemoved) {
                        resolvedRouteStop.stopNameWithStatus
                    } else {
                        row.stopName
                    }
                    GlassCard(intensity = GlassIntensity.Regular) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                AdaptiveTitleText(
                                    text = "${row.student.name} (${row.student.className}-${row.student.section})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 2
                                )
                                Text(
                                    text = "$displayRouteLabel • $displayStopLabel • ${row.tripType.label(isHindi)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = "${p10Label(isHindi, "मोबाइल", "Mob")}: ${row.student.mobile.ifBlank { row.student.secondMobile.ifBlank { "-" } }} • ${p10Label(isHindi, "शुल्क", "Fee")} ${formatIndianRupees(row.scheduledRs)} / ${p10Label(isHindi, "जमा", "Paid")} ${formatIndianRupees(row.paidRs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(spacing.sm))
                            Text(
                                text = formatIndianRupees(row.dueRs),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.negativeAmount,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        StickyGlassActionBar(
            summaryText = p10Label(isHindi, "${duesSummary.monthCode} बकाया (${duesSummary.totalStudentsDue})", "${duesSummary.monthCode} Due (${duesSummary.totalStudentsDue})"),
            summaryValue = formatIndianRupees(duesSummary.totalDueRs),
            applyNavigationBarInsets = false
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                if (isTight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "बकाया व शुल्क PDF", "Dues & Fee Schedule PDF"),
                            onClick = {
                                viewModel?.generateTransportDuesReportPdf(
                                    duesSummary = duesSummary,
                                    unassignedStudents = schoolSummary.unassignedTransportStudents,
                                    routes = allRoutesForSchool
                                )
                            },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_dues_pdf_button")
                        )
                        GlassButton(
                            text = p10Label(isHindi, "WhatsApp कतार में भेजें", "Send to WhatsApp Queue"),
                            onClick = {
                                if (canViewFees) {
                                    onOpenSendQueueForTransportDues(duesSummary.monthCode, selectedRouteId)
                                } else {
                                    viewModel?.emitMessage(
                                        p10Label(
                                            isHindi,
                                            "WhatsApp कतार खोलने के लिए 'Fees' मॉड्यूल की अनुमति आवश्यक है। आप ऊपर से PDF साझा कर सकते हैं।",
                                            "Fees module access is needed to open the WhatsApp queue. You can export the Dues PDF instead."
                                        )
                                    )
                                }
                            },
                            enabled = duesSummary.rows.isNotEmpty(),
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = Icons.AutoMirrored.Filled.Send,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("transport_send_whatsapp_queue_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        GlassButton(
                            text = p10Label(isHindi, "बकाया व शुल्क PDF", "Dues & Fee Schedule PDF"),
                            onClick = {
                                viewModel?.generateTransportDuesReportPdf(
                                    duesSummary = duesSummary,
                                    unassignedStudents = schoolSummary.unassignedTransportStudents,
                                    routes = allRoutesForSchool
                                )
                            },
                            variant = GlassButtonVariant.Secondary,
                            leadingIcon = Icons.Default.PictureAsPdf,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("transport_dues_pdf_button")
                        )
                        GlassButton(
                            text = p10Label(isHindi, "WhatsApp कतार में भेजें", "Send to WhatsApp Queue"),
                            onClick = {
                                if (canViewFees) {
                                    onOpenSendQueueForTransportDues(duesSummary.monthCode, selectedRouteId)
                                } else {
                                    viewModel?.emitMessage(
                                        p10Label(
                                            isHindi,
                                            "WhatsApp कतार खोलने के लिए 'Fees' मॉड्यूल की अनुमति आवश्यक है। आप ऊपर से PDF साझा कर सकते हैं।",
                                            "Fees module access is needed to open the WhatsApp queue. You can export the Dues PDF instead."
                                        )
                                    )
                                }
                            },
                            enabled = duesSummary.rows.isNotEmpty(),
                            variant = GlassButtonVariant.Primary,
                            leadingIcon = Icons.AutoMirrored.Filled.Send,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("transport_send_whatsapp_queue_button")
                        )
                    }
                }
            }
        }
    }
}

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import com.example.data.StudentEntity
import com.example.domain.ReportCalculations
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassTextField
import com.example.ui.theme.AppTheme

enum class DashboardStatusFilter(val label: String, val labelHi: String) {
    ALL("All", "सभी"),
    PASS("Pass", "उत्तीर्ण"),
    NEEDS_ATTENTION("Needs Attention", "ध्यान दें"),
    PENDING("Pending", "लंबित")
}

@Composable
fun StudentDashboardHeaderControls(
    totalCount: Int,
    passCount: Int,
    needsAttentionCount: Int,
    pendingCount: Int,
    activeClassLabel: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    statusFilter: DashboardStatusFilter,
    onStatusFilterSelected: (DashboardStatusFilter) -> Unit,
    onlyActiveClass: Boolean,
    onToggleOnlyActiveClass: () -> Unit,
    onManageAllStudents: () -> Unit,
    showManageButton: Boolean = true,
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val stackManage = showManageButton && AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            if (stackManage) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AdaptiveTitleText(
                        text = p10Label(isHindi, "छात्र निर्देशिका व स्थिति", "Student Directory & Status"),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.primaryAccent
                    )
                    Text(
                        text = p10Label(isHindi, "अंक, उपस्थिति या A4 रिपोर्ट पर जाने के लिए किसी भी छात्र पर टैप करें", "Tap any student to jump directly to marks, attendance, or A4 report"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    GlassButton(
                        text = p10Label(isHindi, "प्रबंधित करें", "Manage"),
                        onClick = onManageAllStudents,
                        variant = GlassButtonVariant.Text,
                        modifier = Modifier.testTag("dashboard_manage_students_button")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "छात्र निर्देशिका व स्थिति", "Student Directory & Status"),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.primaryAccent
                        )
                        Text(
                            text = p10Label(isHindi, "अंक, उपस्थिति या A4 रिपोर्ट पर जाने के लिए किसी भी छात्र पर टैप करें", "Tap any student to jump directly to marks, attendance, or A4 report"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    if (showManageButton) {
                        GlassButton(
                            text = p10Label(isHindi, "प्रबंधित करें", "Manage"),
                            onClick = onManageAllStudents,
                            variant = GlassButtonVariant.Text,
                            modifier = Modifier.testTag("dashboard_manage_students_button")
                        )
                    }
                }
            }
        }

        GlassTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = p10Label(isHindi, "छात्र खोजें", "Search students"),
            placeholder = p10Label(isHindi, "नाम, कक्षा, रोल नं. या प्रवेश सं. खोजें", "Search student, class, roll no., or Adm No."),
            leadingIcon = Icons.Default.Search,
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = p10Label(com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi", "छात्र खोज साफ़ करें", "Clear student search"))
                    }
                }
            } else null,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_student_search")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassChip(
                label = if (onlyActiveClass) p10Fmt(isHindi, "केवल कक्षा {0}", "Class {0} Only", activeClassLabel) else p10Label(isHindi, "सभी कक्षाएँ", "All Classes"),
                selected = onlyActiveClass,
                onClick = onToggleOnlyActiveClass,
                modifier = Modifier.testTag("dashboard_scope_class_chip")
            )

            DashboardStatusFilter.entries.forEach { filter ->
                val count = when (filter) {
                    DashboardStatusFilter.ALL -> totalCount
                    DashboardStatusFilter.PASS -> passCount
                    DashboardStatusFilter.NEEDS_ATTENTION -> needsAttentionCount
                    DashboardStatusFilter.PENDING -> pendingCount
                }
                val selected = statusFilter == filter
                GlassChip(
                    label = "${p10Label(isHindi, filter.labelHi, filter.label)} ($count)",
                    selected = selected,
                    onClick = { onStatusFilterSelected(filter) },
                    modifier = Modifier.testTag("dashboard_status_chip_${filter.name}")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudentSummaryDashboardCard(
    summary: StudentDashboardSummary,
    isCurrentlySelected: Boolean,
    onOpenMarks: (StudentEntity) -> Unit,
    onOpenCoScholastic: (StudentEntity) -> Unit,
    onOpenReport: (StudentEntity) -> Unit,
    onOpenProfile: ((StudentEntity) -> Unit)? = null,
    canOpenMarks: Boolean = true,
    canOpenCoScholastic: Boolean = true,
    canOpenReport: Boolean = true,
    modifier: Modifier = Modifier,
    isHindi: Boolean = com.example.domain.RegionalLanguageRegistry.activeLanguageCode.value == "hi"
) {
    val st = summary.student
    val colors = AppTheme.colors
    val (statusBg, statusFg, statusIcon, statusText) = when (summary.status) {
        StudentAcademicStatus.PASS -> QuadStatusStyle(
            bg = colors.positiveAmountContainer,
            fg = colors.onSuccessContainer,
            icon = Icons.Default.CheckCircle,
            label = "${p10Label(isHindi, "उत्तीर्ण", "PASS")}  •  ${ReportCalculations.formatPercent(summary.overallPercent)}% (${summary.overallGrade})"
        )
        StudentAcademicStatus.NEEDS_ATTENTION -> QuadStatusStyle(
            bg = colors.negativeAmountContainer,
            fg = colors.onDangerContainer,
            icon = Icons.Default.ErrorOutline,
            label = "${p10Label(isHindi, "अनुत्तीर्ण", "FAIL")}  •  ${ReportCalculations.formatPercent(summary.overallPercent)}% (${summary.overallGrade})"
        )
        StudentAcademicStatus.PENDING -> QuadStatusStyle(
            bg = colors.warningMoneyDueContainer,
            fg = colors.onWarningContainer,
            icon = Icons.Default.HourglassEmpty,
            label = p10Label(isHindi, "लंबित  •  कोई अंक नहीं", "PENDING  •  No Marks")
        )
    }

    val cardClick: (() -> Unit)? = when {
        onOpenProfile != null -> ({ onOpenProfile(st) })
        canOpenReport -> ({ onOpenReport(st) })
        canOpenMarks -> ({ onOpenMarks(st) })
        canOpenCoScholastic -> ({ onOpenCoScholastic(st) })
        else -> null
    }

    GlassCard(
        onClick = cardClick,
        borderOverride = if (isCurrentlySelected) {
            BorderStroke(1.5.dp, colors.primaryAccent)
        } else null,
        modifier = modifier.testTag("dashboard_student_card_${st.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Class & Section Pill Badge
            Surface(
                shape = RoundedCornerShape(AppTheme.radii.sm),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.widthIn(max = 104.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${st.className}-${st.section}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = p10Fmt(isHindi, "रोल {0}", "Roll {0}", st.rollNo),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.primaryAccent,
                        maxLines = 1,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Name + Metadata
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = st.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(2.dp))
                val metaText = buildString {
                    if (summary.classGroupLabel.isNotBlank()) {
                        append(summary.classGroupLabel)
                    } else {
                        append(summary.schoolName)
                    }
                    if (st.admNo.isNotBlank()) append("  •  ${p10Fmt(isHindi, "प्रवेश {0}", "Adm {0}", st.admNo)}")
                    if (summary.classRank != null) append("  •  ${p10Fmt(isHindi, "रैंक #{0}", "Rank #{0}", summary.classRank)}")
                }
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
            }
        }

        // Overall Academic Status Pill
        Surface(
            shape = RoundedCornerShape(AppTheme.radii.sm),
            color = statusBg,
            border = BorderStroke(1.dp, statusFg.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = summary.status.label,
                    tint = statusFg,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusFg,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2
                )
            }
        }

        if (onOpenProfile != null || canOpenMarks || canOpenCoScholastic || canOpenReport) {
            HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))

            // Quick Navigation Action Strip (wraps cleanly on narrow screens & large fonts)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onOpenProfile != null) {
                    StudentQuickNavChip(
                        label = p10Label(isHindi, "प्रोफ़ाइल", "Profile"),
                        icon = Icons.Default.Person,
                        tint = colors.primaryAccent,
                        onClick = { onOpenProfile(st) },
                        modifier = Modifier.testTag("dashboard_student_profile_${st.id}")
                    )
                }
                if (canOpenMarks) {
                    StudentQuickNavChip(
                        label = p10Label(isHindi, "अंक", "Marks"),
                        icon = Icons.Default.EditNote,
                        tint = colors.primaryAccent,
                        onClick = { onOpenMarks(st) },
                        modifier = Modifier.testTag("dashboard_student_marks_${st.id}")
                    )
                }
                if (canOpenCoScholastic) {
                    StudentQuickNavChip(
                        label = p10Label(isHindi, "उपस्थिति", "Attendance"),
                        icon = Icons.Default.FactCheck,
                        tint = colors.secondaryAccent,
                        onClick = { onOpenCoScholastic(st) },
                        modifier = Modifier.testTag("dashboard_student_coschol_${st.id}")
                    )
                }
                if (canOpenReport) {
                    StudentQuickNavChip(
                        label = p10Label(isHindi, "रिपोर्ट", "Report"),
                        icon = Icons.Default.Description,
                        tint = colors.primaryAccent,
                        onClick = { onOpenReport(st) },
                        modifier = Modifier.testTag("dashboard_student_report_${st.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentQuickNavChip(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(AppTheme.radii.sm),
        color = colors.solidSubtleSurface,
        border = BorderStroke(1.dp, colors.solidBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StudentDashboardEmptyCard(
    hasAnySessionStudents: Boolean,
    onClearFilters: () -> Unit,
    onNavigateToStudents: () -> Unit,
    canManageStudents: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        EmptyStatePanel(
            icon = Icons.Default.Groups,
            title = if (hasAnySessionStudents) "No matching students" else "No students in this session yet",
            message = if (hasAnySessionStudents) {
                "Try clearing your search or switching the status/class filter."
            } else if (canManageStudents) {
                "Add students or import a class CSV roster to start tracking academic status."
            } else {
                "No students have been added to this session yet."
            },
            actionLabel = when {
                hasAnySessionStudents -> "Reset Filters"
                canManageStudents -> "Add Students"
                else -> null
            },
            onAction = when {
                hasAnySessionStudents -> onClearFilters
                canManageStudents -> onNavigateToStudents
                else -> null
            }
        )
    }
}

private data class QuadStatusStyle(
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val label: String
)

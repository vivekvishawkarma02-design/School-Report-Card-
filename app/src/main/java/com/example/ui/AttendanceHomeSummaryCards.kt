package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayCalendarStatus
import com.example.domain.LeaveSubDateUtils
import com.example.domain.SchoolCalendarEngine
import com.example.domain.SchoolTodayAttendanceSummary
import com.example.domain.SectionDailyAttendanceStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme

/**
 * Class Teacher Home Card:
 * Shows each section where the signed-in teacher is Class Teacher, whether today's
 * student attendance has been taken, and a prominent 1-tap "Take Attendance" button.
 */
@Composable
fun ClassTeacherAttendanceHomeCard(
    uiState: SchoolUiState,
    onTakeAttendance: (schoolDocId: String, className: String, section: String, dateIso: String) -> Unit
) {
    val todayIso = LeaveSubDateUtils.todayIso()
    val ctCards: List<SectionDailyAttendanceStatus> = uiState.computeClassTeacherTodayCards(todayIso)
    if (ctCards.isEmpty()) return
    val isHindi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val fontScale = LocalDensity.current.fontScale

    GlassCard(
        modifier = Modifier.testTag("class_teacher_attendance_home_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.FactCheck,
                contentDescription = null,
                tint = colors.primaryAccent
            )
            Column(modifier = Modifier.weight(1f)) {
                AdaptiveTitleText(
                    text = p10Label(isHindi, "मेरी कक्षा उपस्थिति (आज)", "My Class Attendance (Today)"),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = SchoolCalendarEngine.formatShortHumanDate(todayIso),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
        }

        ctCards.forEachIndexed { idx, card ->
            if (idx > 0) HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))
            val cal = uiState.calendarForSchool(card.schoolDocId, uiState.filter.session)
            val dayStatus = SchoolCalendarEngine.dayStatus(cal, todayIso)
            val isHoliday = dayStatus is DayCalendarStatus.NonWorking

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val shouldStack = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)

                @Composable
                fun SectionInfo(infoModifier: Modifier) {
                    Column(modifier = infoModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AdaptiveTitleText(
                            text = p10Label(isHindi, "कक्षा ${card.className}-${card.section}", "Class ${card.className}-${card.section}"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = card.schoolName,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        when {
                            isHoliday -> {
                                val reason = (dayStatus as DayCalendarStatus.NonWorking).reasonTitle
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            card.taken -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = p10Label(isHindi, "ली गई", "Taken"),
                                        tint = colors.positiveAmount,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "ली गई • ${card.presentEquivalent} उप. / ${card.absentCount} अनु. (${card.presentPercent}%)",
                                            "Taken • ${card.presentEquivalent} P / ${card.absentCount} A (${card.presentPercent}%)"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.positiveAmount,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            else -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = p10Label(isHindi, "शेष", "Pending"),
                                        tint = colors.negativeAmount,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = p10Label(
                                            isHindi,
                                            "अभी नहीं ली गई • ${card.totalStudents} छात्र",
                                            "Not taken yet • ${card.totalStudents} student(s)"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.negativeAmount,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                @Composable
                fun ActionButton(buttonModifier: Modifier) {
                    if (card.taken) {
                        GlassButton(
                            text = p10Label(isHindi, "देखें / बदलें", "View / Edit"),
                            onClick = { onTakeAttendance(card.schoolDocId, card.className, card.section, todayIso) },
                            variant = GlassButtonVariant.Secondary,
                            modifier = buttonModifier.testTag("ct_view_attendance_${card.className}_${card.section}")
                        )
                    } else {
                        GlassButton(
                            text = if (isHoliday) {
                                p10Label(isHindi, "खोलें", "Open")
                            } else {
                                p10Label(isHindi, "उपस्थिति लें", "Take Attendance")
                            },
                            onClick = { onTakeAttendance(card.schoolDocId, card.className, card.section, todayIso) },
                            variant = GlassButtonVariant.Primary,
                            modifier = buttonModifier.testTag("ct_take_attendance_${card.className}_${card.section}")
                        )
                    }
                }

                if (shouldStack) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionInfo(Modifier.fillMaxWidth())
                        ActionButton(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        SectionInfo(Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        ActionButton(Modifier)
                    }
                }
            }
        }
    }
}

/**
 * Admin / Attendance Viewer Home Summary Tile:
 * Shows today's student attendance summary per school: sections taken / total and present %.
 */
@Composable
fun AdminStudentAttendanceSummaryCard(
    uiState: SchoolUiState,
    onOpenStudentAttendance: (schoolDocId: String, dateIso: String) -> Unit
) {
    if (!uiState.canAccessStudentAttendance) return
    val todayIso = LeaveSubDateUtils.todayIso()
    val summaries: List<SchoolTodayAttendanceSummary> = uiState.computeTodayAttendanceSummaries(todayIso)
    if (summaries.isEmpty()) return
    val isHindi = uiState.phase10HindiLabels
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val fontScale = LocalDensity.current.fontScale

    GlassCard(
        modifier = Modifier.testTag("admin_student_attendance_summary_card")
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val shouldStack = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
            if (shouldStack) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventAvailable,
                            contentDescription = null,
                            tint = colors.primaryAccent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "आज की छात्र उपस्थिति", "Today's Student Attendance"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${SchoolCalendarEngine.formatShortHumanDate(todayIso)} • ${p10Label(isHindi, "सत्र", "Session")} ${uiState.filter.session}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                    GlassButton(
                        text = p10Label(isHindi, "खोलें", "Open"),
                        onClick = { onOpenStudentAttendance(uiState.activeSchoolDocId, todayIso) },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_student_attendance_btn")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventAvailable,
                            contentDescription = null,
                            tint = colors.primaryAccent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "आज की छात्र उपस्थिति", "Today's Student Attendance"),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${SchoolCalendarEngine.formatShortHumanDate(todayIso)} • ${p10Label(isHindi, "सत्र", "Session")} ${uiState.filter.session}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                    GlassButton(
                        text = p10Label(isHindi, "खोलें", "Open"),
                        onClick = { onOpenStudentAttendance(uiState.activeSchoolDocId, todayIso) },
                        variant = GlassButtonVariant.Secondary,
                        modifier = Modifier.testTag("open_student_attendance_btn")
                    )
                }
            }
        }

        summaries.forEach { summary ->
            val isHoliday = summary.dayStatus is DayCalendarStatus.NonWorking
            GlassSurface(
                shape = RoundedCornerShape(radii.md),
                intensity = GlassIntensity.Subtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                    .clickable { onOpenStudentAttendance(summary.schoolDocId, todayIso) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = summary.schoolName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subLine = when (val ds = summary.dayStatus) {
                            is DayCalendarStatus.NonWorking -> ds.reasonTitle
                            is DayCalendarStatus.Working -> {
                                val halfTag = if (ds.isHalfWorkingDay) p10Label(isHindi, " • हाफ डे", " • Half Day") else ""
                                p10Label(
                                    isHindi,
                                    "ली गई कक्षाएँ: ${summary.sectionsTaken}/${summary.totalSections}$halfTag",
                                    "Sections taken: ${summary.sectionsTaken}/${summary.totalSections}$halfTag"
                                )
                            }
                        }
                        Text(
                            text = subLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }

                    if (!isHoliday && summary.sectionsTaken > 0) {
                        StatusChip(
                            label = p10Label(isHindi, "${summary.presentPercent}% उप.", "${summary.presentPercent}% Present"),
                            tone = StatusTone.SUCCESS
                        )
                    } else if (!isHoliday) {
                        StatusChip(
                            label = p10Label(isHindi, "0/${summary.totalSections} ली गई", "0/${summary.totalSections} Taken"),
                            tone = StatusTone.ERROR
                        )
                    } else {
                        StatusChip(
                            label = p10Label(isHindi, "अवकाश", "Off"),
                            tone = StatusTone.NEUTRAL
                        )
                    }
                }
            }
        }
    }
}

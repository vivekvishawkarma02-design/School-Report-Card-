package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.SchoolCalendarEngine
import com.example.domain.StudentLifecycle
import com.example.ui.design.ConfirmDialog
import com.example.ui.design.DesignTokens
import com.example.ui.design.EmptyState
import com.example.ui.design.InfoCard
import com.example.ui.design.PrimaryButton
import com.example.ui.design.ProgressRing
import com.example.ui.design.SecondaryButton
import com.example.ui.design.StatusChip
import com.example.ui.design.StatusTone
import com.example.ui.design.TextActionButton
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.staggerEnterOnce
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.AppIcons
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.StatusMessageBox
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import java.util.Locale

// =============================================================================
// TAB 3: TERM SUMMARY & REPORT CARD AUTO-FILL / RECALCULATE
// =============================================================================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermAttendanceSummaryTab(
    uiState: SchoolUiState,
    viewModel: SchoolViewModel,
    selectedSchoolDocId: String,
    selectedClassName: String,
    selectedSection: String
) {
    val isHindi = uiState.phase10HindiLabels
    val radii = AppTheme.radii
    var selectedTerm by remember { mutableIntStateOf(1) }
    var confirmSectionRecalc by remember { mutableStateOf(false) }
    var confirmStudentRecalc by remember { mutableStateOf<StudentEntity?>(null) }

    LaunchedEffect(uiState.filter.session) {
        viewModel.ensureFullSessionStudentAttendanceLoaded(uiState.filter.session)
    }

    val schoolRec = uiState.schoolRecordsByDocId[selectedSchoolDocId]
    val schLongId = schoolRec?.stableId ?: uiState.activeSchool.id
    val autoFillOn = schoolRec?.autoFillReportAttendance ?: false
    val normSec = selectedSection.trim().uppercase().ifBlank { "A" }
    val canRecalc = uiState.canEditSectionAttendance(selectedSchoolDocId, selectedClassName, normSec) ||
        uiState.canEditCoScholasticForSection(selectedClassName, normSec)

    val cal = uiState.calendarForSchool(selectedSchoolDocId, uiState.filter.session)
    val (termStart, termEnd) = SchoolCalendarEngine.termDateRange(cal, selectedTerm)
    val termWorkingDays = SchoolCalendarEngine.countWorkingDaysInRange(cal, termStart, termEnd).workingDays

    val students = remember(uiState.allStudents, schLongId, uiState.filter.session, selectedClassName, normSec) {
        uiState.allStudents
            .filter {
                it.schoolId == schLongId &&
                    it.session == uiState.filter.session &&
                    !StudentLifecycle.isArchived(it) &&
                    it.className.equals(selectedClassName, ignoreCase = true) &&
                    it.section.equals(normSec, ignoreCase = true)
            }
            .sortedWith(compareBy({ it.rollNo }, { it.name.lowercase() }))
    }

    val manualCountInSection = remember(students, selectedTerm, uiState.allTermInfos, uiState.termInfoManualOverrideByStudentTerm, autoFillOn) {
        students.count { st ->
            uiState.effectiveTermAttendanceForStudent(st.id, selectedTerm).isManual
        }
    }

    val bottomPadding = com.example.ui.designsystem.rememberScrollBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.Spacing.lg,
            end = DesignTokens.Spacing.lg,
            top = DesignTokens.Spacing.md,
            bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
    ) {
        item {
            InfoCard {
                AdaptiveTitleText(
                    text = "${p10Label(isHindi, "सत्र उपस्थिति — कक्षा", "Term Attendance — Class")} $selectedClassName-$normSec",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                ) {
                    listOf(1 to p10Label(isHindi, "सत्र-I", "Term-I"), 2 to p10Label(isHindi, "सत्र-II", "Term-II")).forEach { (termNo, label) ->
                        GlassChip(
                            label = label,
                            selected = selectedTerm == termNo,
                            onClick = { selectedTerm = termNo },
                            modifier = Modifier.testTag("term_summary_chip_$termNo")
                        )
                    }
                }

                Text(
                    text = "${formatIstDateDdMmmYyyy(termStart)} – ${formatIstDateDdMmmYyyy(termEnd)} • ${p10Label(isHindi, "कार्य दिवस", "Calendar Working Days")}: $termWorkingDays",
                    style = DesignTokens.Type.scaledTextStyle(MaterialTheme.typography.bodySmall, isHindi),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                StatusMessageBox(
                    tone = if (autoFillOn) StatusMessageTone.SUCCESS else StatusMessageTone.WARNING,
                    message = if (autoFillOn) {
                        p10Label(
                            isHindi,
                            "${schoolRec?.name ?: uiState.activeSchool.name} के लिए रिपोर्ट कार्ड ऑटो-भरण चालू है। दैनिक योग (P=1, Lt=1, H=0.5, A/L=0) अपने आप भरते हैं।",
                            "Report Card Auto-Fill is ON for ${schoolRec?.name ?: uiState.activeSchool.name}. Daily totals (P=1, Lt=1, H=0.5, A/L=0) fill report cards automatically while manually typed values stay protected."
                        )
                    } else {
                        p10Label(
                            isHindi,
                            "रिपोर्ट कार्ड ऑटो-भरण बंद है। मैन्युअल मान उपयोग होते हैं जब तक आप सेटिंग्स में चालू न करें या नीचे पुनः गणना करें।",
                            "Report Card Auto-Fill is OFF (default). Report cards use manually typed attendance until you enable the switch in Settings or tap Recalculate below."
                        )
                    },
                    cornerRadius = radii.sm,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("term_attendance_autofill_status_box")
                )

                if (canRecalc && students.isNotEmpty()) {
                    PrimaryButton(
                        text = p10Label(isHindi, "अनुभाग सत्र-$selectedTerm की पुनः गणना करें", "Recalculate Section Term-$selectedTerm"),
                        onClick = { confirmSectionRecalc = true },
                        leadingIcon = Icons.Filled.Refresh,
                        isHindi = isHindi,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recalc_section_term_button")
                    )
                }
            }
        }

        if (students.isEmpty()) {
            item {
                EmptyState(
                    icon = AppIcons.Attendance,
                    title = p10Label(isHindi, "कोई छात्र नहीं मिला", "No Students Found"),
                    message = p10Label(
                        isHindi,
                        "सत्र ${uiState.filter.session} के लिए कक्षा $selectedClassName-$normSec में कोई छात्र नहीं है।",
                        "No students in Class $selectedClassName-$normSec for session ${uiState.filter.session}."
                    ),
                    isHindi = isHindi
                )
            }
        } else {
            itemsIndexed(students, key = { _, st -> "ts_${st.id}_$selectedTerm" }) { idx, st ->
                val comp = uiState.computeStudentTermAttendance(st.id, selectedTerm)
                val eff = uiState.effectiveTermAttendanceForStudent(st.id, selectedTerm)
                val pctStr = String.format(Locale.US, "%.0f%%", comp.attendancePercent)
                val ringTone = when {
                    comp.attendancePercent >= 75.0 -> StatusTone.SUCCESS
                    comp.attendancePercent >= 50.0 -> StatusTone.WARNING
                    else -> StatusTone.ERROR
                }

                InfoCard(modifier = Modifier.staggerEnterOnce(index = idx, key = "ts_${st.id}_$selectedTerm")) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
                    ) {
                        ProgressRing(
                            progress = (comp.attendancePercent.toFloat() / 100f).coerceIn(0f, 1f),
                            label = pctStr,
                            size = 56.dp,
                            strokeWidth = 5.dp,
                            tone = ringTone,
                            isHindi = isHindi
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Roll ${st.rollNo} • ${st.name}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${p10Label(isHindi, "दैनिक", "Daily")}: ${comp.formattedRawDaysPresent()}/${comp.totalWorkingDays} • P:${comp.presentCount} Lt:${comp.lateCount} H:${comp.halfDayCount} L:${comp.leaveCount} A:${comp.absentCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusChip(
                            label = when {
                                eff.isManual -> p10Label(isHindi, "मैन्युअल", "Manual")
                                eff.isAutoFilled -> p10Label(isHindi, "स्वतः", "Auto")
                                else -> p10Label(isHindi, "सहेजा", "Saved")
                            },
                            tone = when {
                                eff.isManual -> StatusTone.WARNING
                                eff.isAutoFilled -> StatusTone.SUCCESS
                                else -> StatusTone.NEUTRAL
                            },
                            isHindi = isHindi
                        )
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val tight = AdaptiveLayoutRules.isTightLayout(maxWidth, LocalDensity.current.fontScale)
                        if (tight) {
                            Column(verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)) {
                                Text(
                                    text = "${p10Label(isHindi, "रिपोर्ट कार्ड मान", "Report Card Value")}: ${eff.daysPresent} / ${eff.workingDays}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (canRecalc) {
                                    SecondaryButton(
                                        text = p10Label(isHindi, "पुनः गणना", "Recalculate"),
                                        onClick = {
                                            if (eff.isManual) {
                                                confirmStudentRecalc = st
                                            } else {
                                                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
                                            }
                                        },
                                        leadingIcon = Icons.Filled.Refresh,
                                        isHindi = isHindi,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("recalc_student_${st.id}")
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${p10Label(isHindi, "रिपोर्ट कार्ड मान", "Report Card Value")}: ${eff.daysPresent} / ${eff.workingDays}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (canRecalc) {
                                    TextActionButton(
                                        text = p10Label(isHindi, "पुनः गणना", "Recalculate"),
                                        onClick = {
                                            if (eff.isManual) {
                                                confirmStudentRecalc = st
                                            } else {
                                                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
                                            }
                                        },
                                        leadingIcon = Icons.Filled.Refresh,
                                        isHindi = isHindi,
                                        modifier = Modifier.testTag("recalc_student_${st.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmSectionRecalc) {
        val manualNote = if (manualCountInSection > 0) {
            p10Label(
                isHindi,
                "इससे कक्षा $selectedClassName-$normSec के $manualCountInSection छात्र(ों) के मैन्युअल मान बदल जाएँगे।",
                "This will overwrite manually typed attendance values for $manualCountInSection student(s) in Class $selectedClassName-$normSec."
            )
        } else null
        ConfirmDialog(
            title = p10Label(isHindi, "सत्र-$selectedTerm उपस्थिति पुनः गणना करें?", "Recalculate Term-$selectedTerm Attendance?"),
            message = p10Label(
                isHindi,
                "दैनिक उपस्थिति शीट से सभी ${students.size} छात्र(ों) की सत्र-$selectedTerm रिपोर्ट कार्ड उपस्थिति अपडेट करें?",
                "Update Term-$selectedTerm report card attendance for all ${students.size} student(s) from daily attendance sheets?"
            ),
            consequenceNote = manualNote,
            confirmLabel = p10Label(isHindi, "सभी पुनः गणना करें", "Recalculate All"),
            destructive = manualCountInSection > 0,
            isHindi = isHindi,
            onConfirm = {
                confirmSectionRecalc = false
                viewModel.recalculateSectionTermAttendance(
                    schoolDocId = selectedSchoolDocId,
                    className = selectedClassName,
                    section = normSec,
                    termNo = selectedTerm
                )
            },
            onDismiss = { confirmSectionRecalc = false }
        )
    }

    confirmStudentRecalc?.let { st ->
        ConfirmDialog(
            title = p10Label(isHindi, "मैन्युअल उपस्थिति बदलें?", "Overwrite Manual Attendance?"),
            message = p10Label(
                isHindi,
                "${st.name} के लिए सत्र-$selectedTerm उपस्थिति मैन्युअल रूप से दर्ज की गई है।",
                "${st.name} has a manually entered Term-$selectedTerm attendance value."
            ),
            consequenceNote = p10Label(
                isHindi,
                "यह दैनिक उपस्थिति योग से पुराने मैन्युअल मान को बदल देगा।",
                "Replacing it will overwrite the manual entry with the calculated daily attendance total."
            ),
            confirmLabel = p10Label(isHindi, "बदलें", "Overwrite"),
            destructive = true,
            isHindi = isHindi,
            onConfirm = {
                confirmStudentRecalc = null
                viewModel.recalculateStudentTermAttendance(st.id, selectedTerm)
            },
            onDismiss = { confirmStudentRecalc = null }
        )
    }
}

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ExamInvigilatorDutyRecord
import com.example.domain.HomeDailyWorkSnapshot
import com.example.domain.MyDayPeriodItem
import com.example.domain.SalaryMonthlyRecord
import com.example.domain.SalarySlipPageSize
import com.example.domain.SectionDailyAttendanceStatus
import com.example.domain.TeacherMyDaySummary
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

// ============================================================================
// TEACHER DAILY WORK HOME SECTION
// Shows: Take attendance for my class, My periods today, Substitutions today,
// Pending marks for my subjects, My exam duties, Class diary, own profile/slips.
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeacherDailyWorkSection(
    snapshot: HomeDailyWorkSnapshot,
    myDay: TeacherMyDaySummary?,
    classTeacherCards: List<SectionDailyAttendanceStatus>,
    ownExamDuties: List<ExamInvigilatorDutyRecord>,
    ownSalarySlips: List<SalaryMonthlyRecord>,
    canViewClassDiary: Boolean,
    canViewMarks: Boolean,
    isHindi: Boolean,
    onTakeAttendanceSection: (String, String, String, String) -> Unit,
    onOpenAttendanceOverview: () -> Unit,
    onOpenPendingMarks: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenSubstitutionsToday: () -> Unit,
    onOpenExamDuties: () -> Unit,
    onOpenClassDiary: () -> Unit,
    onEditOwnProfile: () -> Unit,
    onPrintSalarySlip: (SalaryMonthlyRecord, SalarySlipPageSize) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val todayIso = snapshot.dateIso
    val pendingCtCard = classTeacherCards.firstOrNull { !it.taken } ?: classTeacherCards.firstOrNull()
    val pendingMarksCount = myDay?.pendingMarksTasks?.size ?: 0
    val regularPeriods = myDay?.todayRegularPeriods.orEmpty()
    val subPeriods = myDay?.todaySubstitutions.orEmpty()
    val todayDuties = ownExamDuties.filter { it.dateIso == todayIso }
    val upcomingDuties = ownExamDuties.filter { it.dateIso >= todayIso }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("teacher_today_hero_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Primary Action: Take attendance for my class
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .calmEnterOnce(0),
            intensity = GlassIntensity.Prominent,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(AppTheme.radii.md),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.HowToReg,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "मेरी कक्षा की हाज़िरी" else "My class attendance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    val attSubtitle = when {
                        classTeacherCards.isEmpty() -> if (isHindi) "आज की हाज़िरी खोलें" else "Open today's student attendance"
                        pendingCtCard != null && !pendingCtCard.taken -> if (isHindi) {
                            "कक्षा ${pendingCtCard.className}-${pendingCtCard.section} बाकी है (${pendingCtCard.totalStudents} छात्र)"
                        } else {
                            "Class ${pendingCtCard.className}-${pendingCtCard.section} not marked yet (${pendingCtCard.totalStudents} students)"
                        }
                        else -> if (isHindi) {
                            "आज की हाज़िरी दर्ज है (${classTeacherCards.count { it.taken }}/${classTeacherCards.size})"
                        } else {
                            "Marked for today (${classTeacherCards.count { it.taken }}/${classTeacherCards.size})"
                        }
                    }
                    Text(
                        text = attSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            GlassButton(
                text = if (pendingCtCard != null) {
                    if (isHindi) {
                        if (pendingCtCard.taken) "हाज़िरी देखें (${pendingCtCard.className}-${pendingCtCard.section})"
                        else "हाज़िरी लें (${pendingCtCard.className}-${pendingCtCard.section})"
                    } else {
                        if (pendingCtCard.taken) "View attendance (${pendingCtCard.className}-${pendingCtCard.section})"
                        else "Take attendance (${pendingCtCard.className}-${pendingCtCard.section})"
                    }
                } else {
                    if (isHindi) "हाज़िरी लें" else "Take attendance"
                },
                leadingIcon = Icons.Default.HowToReg,
                variant = GlassButtonVariant.Primary,
                onClick = {
                    if (pendingCtCard != null) {
                        onTakeAttendanceSection(
                            pendingCtCard.schoolDocId,
                            pendingCtCard.className,
                            pendingCtCard.section,
                            todayIso
                        )
                    } else {
                        onOpenAttendanceOverview()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teacher_big_take_attendance_button")
            )
        }

        // 2. Teacher Status Tiles: Pending marks, Exam duties, Class diary
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .calmEnterOnce(1),
            intensity = GlassIntensity.Regular,
            contentPadding = PaddingValues(14.dp)
        ) {
            SectionHeader(
                title = if (isHindi) "मेरा दैनिक काम" else "My daily work",
                subtitle = if (isHindi) "अंक, ड्यूटी और कक्षा डायरी" else "Marks, duties & class diary"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canViewMarks) {
                    RoleActionRow(
                        icon = Icons.Default.AssignmentLate,
                        accent = if (pendingMarksCount > 0) colors.warningMoneyDue else colors.positiveAmount,
                        title = if (isHindi) "मेरे विषयों के बकाया अंक" else "Pending marks for my subjects",
                        subtitle = if (pendingMarksCount > 0) {
                            if (isHindi) "$pendingMarksCount विषय में अंक भरना बाकी" else "$pendingMarksCount subject(s) waiting for entry"
                        } else {
                            if (isHindi) "सभी अंक दर्ज हैं" else "All assigned marks up to date"
                        },
                        badgeText = pendingMarksCount.toString(),
                        onClick = onOpenPendingMarks,
                        testTag = "teacher_today_pending_marks"
                    )
                }

                RoleActionRow(
                    icon = Icons.Default.FactCheck,
                    accent = if (todayDuties.isNotEmpty()) MaterialTheme.colorScheme.primary else colors.textSecondary,
                    title = if (isHindi) "मेरी परीक्षा ड्यूटी" else "My exam duties",
                    subtitle = when {
                        todayDuties.isNotEmpty() -> {
                            val first = todayDuties.first()
                            if (isHindi) "आज ${todayDuties.size} • ${first.roomName} (${first.startTime})"
                            else "${todayDuties.size} today • ${first.roomName} (${first.startTime})"
                        }
                        upcomingDuties.isNotEmpty() -> if (isHindi) {
                            "आगामी ${upcomingDuties.size} ड्यूटी"
                        } else {
                            "${upcomingDuties.size} upcoming duty(s)"
                        }
                        else -> if (isHindi) "आज कोई परीक्षा ड्यूटी नहीं" else "No exam duty assigned today"
                    },
                    badgeText = todayDuties.size.toString(),
                    onClick = onOpenExamDuties,
                    testTag = "teacher_today_exam_duties"
                )

                if (canViewClassDiary) {
                    val diarySub = if (snapshot.diaryTotalCountForTeacher > 0) {
                        if (isHindi) {
                            "आज ${snapshot.diaryWrittenCountForTeacher}/${snapshot.diaryTotalCountForTeacher} कक्षा की डायरी लिखी गई"
                        } else {
                            "${snapshot.diaryWrittenCountForTeacher}/${snapshot.diaryTotalCountForTeacher} class diary written today"
                        }
                    } else {
                        if (isHindi) "आज का होमवर्क व कक्षा डायरी लिखें" else "Write or view today's homework & diary"
                    }
                    RoleActionRow(
                        icon = Icons.Default.MenuBook,
                        accent = MaterialTheme.colorScheme.secondary,
                        title = if (isHindi) "कक्षा डायरी" else "Class diary",
                        subtitle = diarySub,
                        badgeText = if (snapshot.diaryTotalCountForTeacher > 0) {
                            "${snapshot.diaryWrittenCountForTeacher}/${snapshot.diaryTotalCountForTeacher}"
                        } else null,
                        onClick = onOpenClassDiary,
                        testTag = "teacher_today_class_diary"
                    )
                }
            }
        }

        // 3. My Periods Today & Substitutions
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .calmEnterOnce(2)
                .testTag("teacher_today_periods_card"),
            intensity = GlassIntensity.Regular,
            contentPadding = PaddingValues(14.dp)
        ) {
            SectionHeader(
                title = if (isHindi) "आज के पीरियड व प्रतिस्थापन" else "My periods & substitutions today",
                subtitle = if (isHindi) {
                    "${regularPeriods.size} नियमित • ${subPeriods.size} प्रतिस्थापन"
                } else {
                    "${regularPeriods.size} regular • ${subPeriods.size} substitution(s)"
                }
            )

            if (regularPeriods.isEmpty() && subPeriods.isEmpty()) {
                Text(
                    text = if (isHindi) "आज कोई निर्धारित पीरियड नहीं मिला" else "No scheduled periods found for today",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (subPeriods + regularPeriods).take(6).forEachIndexed { idx, period ->
                        TeacherPeriodRow(
                            period = period,
                            isHindi = isHindi,
                            onClick = if (period.isSubstitution) onOpenSubstitutionsToday else onOpenTimetable,
                            testTag = if (period.isSubstitution) "teacher_today_sub_$idx" else "teacher_today_period_$idx"
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AdaptiveLabel(
                    fullText = if (isHindi) "पूरा टाइमटेबल" else "Full timetable",
                    shortText = if (isHindi) "टाइमटेबल" else "Timetable",
                    icon = Icons.Default.CalendarMonth,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = onOpenTimetable,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("teacher_open_full_timetable")
                )
                AdaptiveLabel(
                    fullText = if (isHindi) "मेरी प्रोफ़ाइल" else "My profile",
                    shortText = if (isHindi) "प्रोफ़ाइल" else "Profile",
                    icon = Icons.Default.Person,
                    contentColor = colors.textPrimary,
                    onClick = onEditOwnProfile,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("teacher_open_own_profile")
                )
                val latestSlip = ownSalarySlips.firstOrNull()
                if (latestSlip != null) {
                    AdaptiveLabel(
                        fullText = if (isHindi) "सैलरी स्लिप" else "Latest salary slip",
                        shortText = if (isHindi) "स्लिप" else "Salary slip",
                        icon = Icons.Default.ReceiptLong,
                        contentColor = colors.positiveAmount,
                        onClick = { onPrintSalarySlip(latestSlip, SalarySlipPageSize.A5) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("teacher_open_salary_slip")
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherPeriodRow(
    period: MyDayPeriodItem,
    isHindi: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val accent = if (period.isSubstitution) colors.warningMoneyDue else MaterialTheme.colorScheme.primary
    val rowShape = RoundedCornerShape(radii.md)
    Surface(
        shape = rowShape,
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(rowShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (period.isSubstitution) Icons.Default.SwapHoriz else Icons.Default.EventNote,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Class ${period.className}-${period.section} • ${period.subjectName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = if (period.isSubstitution && period.replacingTeacherName.isNotBlank()) {
                    if (isHindi) "प्रतिस्थापन (${period.replacingTeacherName} की जगह)" else "Substitution for ${period.replacingTeacherName}"
                } else {
                    period.schoolName
                }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = period.slotLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

// ============================================================================
// FEE CLERK DAILY WORK HOME SECTION
// Shows: Collect fee, Today's collection, Dues list, Send queue
// (Top search box + Recent receipts are shared above/below)
// ============================================================================

@Composable
fun FeeClerkDailyWorkSection(
    snapshot: HomeDailyWorkSnapshot,
    isLoading: Boolean,
    isHindi: Boolean,
    onCollectFee: () -> Unit,
    onOpenTodayCollection: () -> Unit,
    onOpenDuesList: () -> Unit,
    onOpenSendQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val density = LocalDensity.current
    val kpi = snapshot.kpi

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("fee_clerk_today_hero_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary CTA: Collect fee
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .calmEnterOnce(0),
            intensity = GlassIntensity.Prominent,
            contentPadding = PaddingValues(14.dp)
        ) {
            SectionHeader(
                title = if (isHindi) "फीस काउंटर" else "Fee desk",
                subtitle = if (isHindi) "छात्र चुनें या सीधे फीस वसूली खोलें" else "Search a student above or open fee collection"
            )
            GlassButton(
                text = if (isHindi) "फीस लें (नई रसीद)" else "Collect fee",
                leadingIcon = Icons.Default.Payments,
                variant = GlassButtonVariant.Primary,
                onClick = onCollectFee,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fee_clerk_collect_fee_cta")
            )
        }

        // 2 Money KPI Cards: Today's collection + Dues list
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useSingleCol = maxWidth < 340.dp && density.fontScale >= 1.35f
            val todayCard: @Composable (Modifier) -> Unit = { mod ->
                GlassCard(
                    modifier = mod
                        .calmEnterOnce(1)
                        .testTag("fee_clerk_today_collection"),
                    onClick = if (isLoading) null else onOpenTodayCollection,
                    intensity = GlassIntensity.Regular,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = colors.positiveAmount,
                        modifier = Modifier.size(20.dp)
                    )
                    AnimatedSummaryNumber(
                        targetValue = kpi.feesCollectedTodayRs,
                        formatter = { formatHomeRupees(it) },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        key = "fee_clerk_today_collection"
                    )
                    Text(
                        text = if (isHindi) "आज की वसूली" else "Today's collection",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isHindi) "${kpi.feesCollectedReceiptCount} रसीद" else "${kpi.feesCollectedReceiptCount} receipt(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
            val duesCard: @Composable (Modifier) -> Unit = { mod ->
                GlassCard(
                    modifier = mod
                        .calmEnterOnce(2)
                        .testTag("fee_clerk_dues_list"),
                    onClick = if (isLoading) null else onOpenDuesList,
                    intensity = GlassIntensity.Regular,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CurrencyRupee,
                        contentDescription = null,
                        tint = if (kpi.totalDuesRs > 0) colors.warningMoneyDue else colors.positiveAmount,
                        modifier = Modifier.size(20.dp)
                    )
                    AnimatedSummaryNumber(
                        targetValue = kpi.totalDuesRs,
                        formatter = { formatHomeRupees(it) },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        key = "fee_clerk_dues_list"
                    )
                    Text(
                        text = if (isHindi) "बकाया सूची" else "Dues list",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isHindi) "${kpi.studentsWithDuesCount} छात्र" else "${kpi.studentsWithDuesCount} student(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
            }
            if (useSingleCol) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    todayCard(Modifier.fillMaxWidth())
                    duesCard(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    todayCard(Modifier.weight(1f))
                    duesCard(Modifier.weight(1f))
                }
            }
        }

        // Send Queue Card
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .calmEnterOnce(3)
                .testTag("fee_clerk_unsent_dues"),
            onClick = onOpenSendQueue,
            intensity = GlassIntensity.Regular,
            contentPadding = PaddingValues(14.dp)
        ) {
            val queueTone = if (snapshot.feeClerkUnsentQueueCount > 0) colors.warningMoneyDue else colors.positiveAmount
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(AppTheme.radii.md),
                    color = queueTone.copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (snapshot.feeClerkUnsentQueueCount > 0) {
                                Icons.Default.NotificationsActive
                            } else {
                                Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = queueTone,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "बकाया रिमाइंडर कतार" else "Send queue (dues reminders)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (snapshot.feeClerkUnsentQueueCount > 0) {
                            if (isHindi) {
                                "${snapshot.feeClerkUnsentQueueCount} छात्र • ${formatHomeRupees(snapshot.feeClerkUnsentQueueRs)} भेजना बाकी"
                            } else {
                                "${snapshot.feeClerkUnsentQueueCount} pending • ${formatHomeRupees(snapshot.feeClerkUnsentQueueRs)}"
                            }
                        } else {
                            if (isHindi) "सभी रिमाइंडर भेजे जा चुके हैं" else "All reminders sent for this month"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RoleActionRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    badgeText: String?,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val rowShape = RoundedCornerShape(radii.md)
    Surface(
        shape = rowShape,
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(rowShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(radii.sm),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.StudentEntity
import com.example.domain.FeeReceiptRecord
import com.example.domain.FirstTimeGuideState
import com.example.domain.FirstTimeGuideStepId
import com.example.domain.HomeAttentionItem
import com.example.domain.HomeAttentionType
import com.example.domain.HomeRecentReceiptItem
import com.example.domain.HomeRecentStudentItem
import com.example.domain.HomeScheduleItem
import com.example.domain.HomeScheduleType
import com.example.ui.design.DesignTokens
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.SectionHeader
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce

// ============================================================================
// 5. NEEDS ATTENTION (Hide whole section when empty -> calm "All caught up")
// ============================================================================

@Composable
fun HomeNeedsAttentionSection(
    items: List<HomeAttentionItem>,
    isHindi: Boolean,
    onAttentionClick: (HomeAttentionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    if (items.isEmpty()) {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("home_needs_attention_all_caught_up"),
            intensity = GlassIntensity.Subtle,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = colors.positiveAmount,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isHindi) "सब कार्य पूरे हैं — आज कोई लंबित ध्यान देने योग्य काम नहीं" else "All caught up — nothing urgent needs attention right now",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
        return
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_needs_attention_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "ध्यान देने योग्य" else "Needs attention",
            subtitle = if (isHindi) "${items.size} विषय बाकी" else "${items.size} item(s) to check"
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { idx, item ->
                val icon = when (item.type) {
                    HomeAttentionType.MISSING_ATTENDANCE -> Icons.Default.HowToReg
                    HomeAttentionType.PENDING_MARKS -> Icons.Default.AssignmentLate
                    HomeAttentionType.PENDING_JOIN_REQUESTS -> Icons.Default.Groups
                    HomeAttentionType.TRANSPORT_DOCS_EXPIRING -> Icons.Default.DirectionsBus
                    HomeAttentionType.TODAY_BIRTHDAYS -> Icons.Default.Cake
                    HomeAttentionType.FEE_FOLLOWUPS_DUE -> Icons.Default.Payments
                    HomeAttentionType.ENQUIRY_FOLLOWUPS_DUE -> Icons.Default.ContactPhone
                    HomeAttentionType.LOW_STOCK_ITEMS -> Icons.Default.Inventory2
                }
                val tone = if (item.isUrgent) colors.warningMoneyDue else MaterialTheme.colorScheme.primary
                val badgeContainer = if (item.isUrgent) colors.warningMoneyDueContainer else colors.infoContainer
                val badgeText = if (item.isUrgent) colors.onWarningContainer else colors.onInfoContainer
                val itemShape = RoundedCornerShape(radii.md)
                Surface(
                    shape = itemShape,
                    color = colors.glassTintSubtle,
                    border = BorderStroke(1.dp, colors.glassSubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(itemShape)
                        .clickable { onAttentionClick(item) }
                        .calmEnterOnce(idx)
                        .testTag(item.testTag)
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
                            color = badgeContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = tone,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) item.titleHi else item.titleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) item.subtitleHi else item.subtitleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = badgeContainer
                        ) {
                            Text(
                                text = item.count.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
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
        }
    }
}

// ============================================================================
// 6. TODAY'S SCHEDULE (Exams, PTM, Duties, Substitutions)
// ============================================================================

@Composable
fun HomeTodayScheduleCard(
    items: List<HomeScheduleItem>,
    isHindi: Boolean,
    onScheduleItemClick: (HomeScheduleItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_today_schedule_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "आज का कार्यक्रम" else "Today's schedule",
            subtitle = if (isHindi) "परीक्षा, PTM, ड्यूटी व प्रतिस्थापन" else "Exams, PTM, duties & substitutions"
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                val (icon, badgeLabel) = when (item.type) {
                    HomeScheduleType.EXAM -> Icons.Default.EventNote to (if (isHindi) "परीक्षा" else "Exam")
                    HomeScheduleType.PTM -> Icons.AutoMirrored.Filled.Assignment to "PTM"
                    HomeScheduleType.EXAM_DUTY -> Icons.Default.FactCheck to (if (isHindi) "ड्यूटी" else "Duty")
                    HomeScheduleType.SUBSTITUTION -> Icons.Default.SwapHoriz to (if (isHindi) "प्रतिस्थापन" else "Sub")
                }
                val itemShape = RoundedCornerShape(radii.md)
                Surface(
                    shape = itemShape,
                    color = colors.glassTintSubtle,
                    border = BorderStroke(1.dp, colors.glassSubtleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(itemShape)
                        .clickable { onScheduleItemClick(item) }
                        .testTag(item.testTag)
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = badgeLabel,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) item.titleHi else item.titleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) item.subtitleHi else item.subtitleEn,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.timeLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(radii.sm),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = item.timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
        }
    }
}

// ============================================================================
// 7. RECENT ACTIVITY (Last 5 receipts + Last 5 added students)
// ============================================================================

@Composable
fun HomeRecentActivityCard(
    recentReceipts: List<HomeRecentReceiptItem>,
    recentStudents: List<HomeRecentStudentItem>,
    isHindi: Boolean,
    onOpenReceipt: (FeeReceiptRecord) -> Unit,
    onOpenStudentProfile: (StudentEntity, String) -> Unit,
    onOpenFeeRegister: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (recentReceipts.isEmpty() && recentStudents.isEmpty()) return
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val rowShape = RoundedCornerShape(radii.md)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_recent_activity_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        SectionHeader(
            title = if (isHindi) "हाल की गतिविधि" else "Recent activity",
            subtitle = if (isHindi) "रसीद या छात्र प्रोफ़ाइल खोलने के लिए टैप करें" else "Tap a receipt or student to open"
        )

        if (recentReceipts.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isHindi) "अंतिम रसीदें (${recentReceipts.size})" else "Recent receipts (${recentReceipts.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                if (onOpenFeeRegister != null) {
                    GlassChip(
                        label = if (isHindi) "शुल्क रजिस्टर" else "Fee Register",
                        selected = false,
                        onClick = onOpenFeeRegister,
                        modifier = Modifier.testTag("home_recent_receipts_open_fee_register")
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentReceipts.forEach { item ->
                    val r = item.receipt
                    val formattedReceiptDate = remember(r.receiptDateIso, isHindi) {
                        AppDateFormatter.formatDisplayDate(r.receiptDateIso, isHindi)
                    }
                    Surface(
                        shape = rowShape,
                        color = colors.glassTintSubtle,
                        border = BorderStroke(1.dp, colors.glassSubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(rowShape)
                            .clickable { onOpenReceipt(r) }
                            .testTag("home_recent_receipt_${r.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(AppTheme.radii.sm),
                                color = colors.positiveAmountContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.ReceiptLong,
                                        contentDescription = null,
                                        tint = colors.positiveAmount,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = item.resolvedStudentName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildList {
                                        if (r.receiptNumber.isNotBlank()) add(r.receiptNumber)
                                        if (item.resolvedClassSection.isNotBlank()) add(item.resolvedClassSection)
                                    }.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (formattedReceiptDate.isNotBlank()) {
                                    Text(
                                        text = formattedReceiptDate,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("home_recent_receipt_date_${r.id}")
                                    )
                                }
                            }
                            Text(
                                text = formatHomeRupees(r.amountPaid),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.positiveAmount,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("home_recent_receipt_amount_${r.id}")
                            )
                        }
                    }
                }
            }
        }

        if (recentReceipts.isNotEmpty() && recentStudents.isNotEmpty()) {
            HorizontalDivider(
                color = colors.glassSubtleBorder,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        if (recentStudents.isNotEmpty()) {
            Text(
                text = if (isHindi) "नए जोड़े गए छात्र (${recentStudents.size})" else "Recently added students (${recentStudents.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentStudents.forEach { item ->
                    val st = item.student
                    Surface(
                        shape = rowShape,
                        color = colors.glassTintSubtle,
                        border = BorderStroke(1.dp, colors.glassSubtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clip(rowShape)
                            .clickable { onOpenStudentProfile(st, item.studentDocId) }
                            .testTag("home_recent_student_${st.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(AppTheme.radii.sm),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = st.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildList {
                                    if (item.resolvedClassSection.isNotBlank()) add(item.resolvedClassSection)
                                    if (st.admNo.isNotBlank()) add(if (isHindi) "प्रवेश ${st.admNo}" else "Adm ${st.admNo}")
                                }.joinToString(" • ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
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
            }
        }
    }
}

// ============================================================================
// 8. EMPTY SCHOOL SETUP GUIDE & COMPACT SETUP PROGRESS CARD
// ============================================================================

@Composable
fun HomeEmptySchoolSetupCard(
    hasClasses: Boolean,
    hasFeeStructure: Boolean,
    isHindi: Boolean,
    showSkipButton: Boolean,
    onAddClasses: () -> Unit,
    onAddStudents: () -> Unit,
    onSetFees: () -> Unit,
    onSkipGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val doneCount = listOf(hasClasses, false, hasFeeStructure).count { it }
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_empty_school_guide"),
        intensity = GlassIntensity.Prominent,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("first_time_setup_guide_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "अपना स्कूल शुरू करें" else "Set up your school",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isHindi) {
                            "दैनिक काम शुरू करने के लिए ये 3 आसान चरण पूरे करें"
                        } else {
                            "Complete these 3 quick steps to start daily work"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (showSkipButton) {
                    Text(
                        text = if (isHindi) "बाद में" else "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(radii.sm))
                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                            .clickable(onClick = onSkipGuide)
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .testTag("skip_setup_guide_button")
                    )
                }
            }

            LinearProgressIndicator(
                progress = { doneCount / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )

            EmptySchoolStepRow(
                stepNumber = 1,
                title = if (isHindi) "कक्षाएँ जोड़ें" else "Add classes",
                subtitle = if (hasClasses) {
                    if (isHindi) "कक्षाएँ तैयार हैं" else "Classes configured"
                } else {
                    if (isHindi) "स्कूल की कक्षाएँ और सेक्शन बनाएँ" else "Create classes and sections for your school"
                },
                completed = hasClasses,
                onClick = onAddClasses,
                testTag = "home_empty_step_classes"
            )
            EmptySchoolStepRow(
                stepNumber = 2,
                title = if (isHindi) "छात्र जोड़ें" else "Add students",
                subtitle = if (isHindi) "छात्र रजिस्टर में नाम जोड़ें या Excel से आयात करें" else "Add students one by one or import in bulk",
                completed = false,
                onClick = onAddStudents,
                testTag = "home_empty_step_students"
            )
            EmptySchoolStepRow(
                stepNumber = 3,
                title = if (isHindi) "फीस संरचना सेट करें" else "Set fees",
                subtitle = if (hasFeeStructure) {
                    if (isHindi) "फीस सेट है" else "Fee structure saved"
                } else {
                    if (isHindi) "मासिक ट्यूशन व परीक्षा शुल्क तय करें" else "Configure monthly tuition and exam fees"
                },
                completed = hasFeeStructure,
                onClick = onSetFees,
                testTag = "home_empty_step_fees"
            )
        }
    }
}

@Composable
private fun EmptySchoolStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    completed: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = AppTheme.colors
    val rowShape = RoundedCornerShape(AppTheme.radii.md)
    Surface(
        shape = rowShape,
        color = colors.glassTintSubtle,
        border = BorderStroke(1.dp, colors.glassSubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(rowShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (completed) colors.positiveAmountContainer else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (completed) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = colors.positiveAmount,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(
                            text = stepNumber.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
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
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Compact setup progress strip shown for Owner/Admin when the school already has students
 * but still has unfinished onboarding steps (and the user hasn't skipped the guide).
 * Preserves setup guide test tags (`first_time_setup_guide_card`, `skip_setup_guide_button`)
 * without crowding daily work cards.
 */
@Composable
fun HomeCompactSetupProgressCard(
    guide: FirstTimeGuideState,
    isHindi: Boolean,
    onStepClick: (FirstTimeGuideStepId) -> Unit,
    onSkipGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val nextStep = guide.steps.firstOrNull { !it.isCompleted } ?: return
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("first_time_setup_guide_card"),
        intensity = GlassIntensity.Subtle,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(radii.sm))
                    .clickable { onStepClick(nextStep.id) }
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = if (isHindi) {
                        "सेटअप ${guide.completedCount}/${guide.totalCount} • अगला: ${nextStep.titleHi}"
                    } else {
                        "Setup ${guide.completedCount}/${guide.totalCount} • Next: ${nextStep.titleEn}"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (isHindi) "हटाएँ" else "Skip",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(radii.sm))
                    .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                    .clickable(onClick = onSkipGuide)
                    .padding(horizontal = 10.dp, vertical = 14.dp)
                    .testTag("skip_setup_guide_button")
            )
        }
    }
}

// ============================================================================
// 9. NO-ACCESS CALM STATE (Users with zero module permissions assigned yet)
// ============================================================================

@Composable
fun HomeNoAccessCard(
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_no_access_card"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(DesignTokens.Spacing.minTouchTarget)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Text(
                text = if (isHindi) "अभी कोई मॉड्यूल आवंटित नहीं है" else "No modules assigned yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isHindi) {
                    "कृपया अपने स्कूल स्वामी से अनुमति देने का अनुरोध करें।"
                } else {
                    "Ask your school Owner to assign your role or modules."
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

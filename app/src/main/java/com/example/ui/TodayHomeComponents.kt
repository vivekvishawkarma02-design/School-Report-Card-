package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.domain.FirstTimeGuideState
import com.example.domain.FirstTimeGuideStep
import com.example.domain.FirstTimeGuideStepId
import com.example.domain.MissingAttendanceSectionItem
import com.example.domain.OwnerAdminTodayTiles
import com.example.domain.SyncStatus
import com.example.domain.SyncUiState
import com.example.domain.TodayHomePersona
import com.example.ui.design.DesignTokens
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.theme.AppTheme
import com.example.ui.theme.calmEnterOnce
import com.example.ui.theme.rememberCountUpOnce
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

internal fun formatRs(amount: Int): String =
    com.example.ui.design.formatIndianRupees(amount)

private fun formatReadableDate(dateIso: String, isHindi: Boolean): String {
    return try {
        val parsed = java.time.LocalDate.parse(dateIso.trim())
        val outFmt = java.time.format.DateTimeFormatter.ofPattern(
            "EEE, d MMM yyyy",
            if (isHindi) Locale("hi", "IN") else Locale.ENGLISH
        )
        parsed.atStartOfDay(java.time.ZoneId.of("Asia/Kolkata")).format(outFmt)
    } catch (_: Exception) {
        dateIso
    }
}

fun syncStatusFriendlyLabel(syncUiState: SyncUiState, isHindi: Boolean): String {
    return when (syncUiState.status) {
        SyncStatus.ONLINE -> p10Label(isHindi, "ऑनलाइन • सब सिंक है", "Online • Synced")
        SyncStatus.OFFLINE -> {
            if (syncUiState.pendingCount > 0) {
                p10Label(
                    isHindi,
                    "ऑफ़लाइन • ${syncUiState.pendingCount} बदलाव बाकी",
                    "Offline • ${syncUiState.pendingCount} pending"
                )
            } else {
                p10Label(isHindi, "ऑफ़लाइन • लोकल कैश चालू", "Offline • Cached mode")
            }
        }
        SyncStatus.SYNCING -> {
            if (syncUiState.pendingCount > 0) {
                p10Label(
                    isHindi,
                    "सिंक हो रहा है (${syncUiState.pendingCount})…",
                    "Syncing (${syncUiState.pendingCount})…"
                )
            } else {
                p10Label(isHindi, "सिंक हो रहा है…", "Syncing…")
            }
        }
        SyncStatus.ERROR -> p10Label(isHindi, "सिंक समस्या • टैप करें", "Sync issue • Tap for help")
    }
}

// ============================================================================
// 1. TODAY HERO HEADER (School + Date + Role + Bilingual Sync Status + Language Toggle)
// ============================================================================

@Composable
fun TodayHeroHeaderCard(
    activeSchool: SchoolEntity,
    activeClassLabel: String,
    session: String,
    dateIso: String,
    persona: TodayHomePersona,
    syncUiState: SyncUiState,
    isHindi: Boolean,
    guideState: FirstTimeGuideState,
    onToggleLanguage: () -> Unit,
    onSyncStatusClick: () -> Unit,
    onReopenSetupGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val personaLabel = when (persona) {
        TodayHomePersona.OWNER_ADMIN -> p10Label(isHindi, "आज का डैशबोर्ड", "Today • School Owner")
        TodayHomePersona.TEACHER -> p10Label(isHindi, "आज का शिक्षक होम", "Today • Teacher")
        TodayHomePersona.FEE_CLERK -> p10Label(isHindi, "आज का फीस काउंटर", "Today • Fee Counter")
        TodayHomePersona.GENERAL_STAFF -> p10Label(isHindi, "आज का कार्य", "Today • Staff")
    }

    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val (syncBg, syncFg, syncIcon) = when (syncUiState.status) {
        SyncStatus.ONLINE -> Triple(colors.positiveAmountContainer, colors.onSuccessContainer, Icons.Filled.CloudDone)
        SyncStatus.OFFLINE -> Triple(colors.warningMoneyDueContainer, colors.onWarningContainer, Icons.Filled.CloudOff)
        SyncStatus.SYNCING -> Triple(colors.infoContainer, colors.onInfoContainer, Icons.Filled.CloudSync)
        SyncStatus.ERROR -> Triple(colors.negativeAmountContainer, colors.onDangerContainer, Icons.Filled.ErrorOutline)
    }

    Surface(
        shape = RoundedCornerShape(radii.xl),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier
            .fillMaxWidth()
            .testTag("today_hero_header_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SchoolLogoAvatar(
                    school = activeSchool,
                    size = 54.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = personaLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    AdaptiveTitleText(
                        text = com.example.ui.designsystem.SchoolIdentityLabels.schoolDisplayName(activeSchool, isHindi),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "${formatReadableDate(dateIso, isHindi)}  •  $session",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Status & Quick Utility Row (Sync Status + Class badge + Reopen Guide pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = syncBg,
                    border = BorderStroke(1.dp, syncFg.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onSyncStatusClick)
                        .testTag("today_sync_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = syncIcon,
                            contentDescription = syncStatusFriendlyLabel(syncUiState, isHindi),
                            tint = syncFg,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = syncStatusFriendlyLabel(syncUiState, isHindi),
                            style = MaterialTheme.typography.labelSmall,
                            color = syncFg,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (activeClassLabel.isNotBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = activeClassLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                if (guideState.shouldShowReopenChip) {
                    Surface(
                        shape = CircleShape,
                        color = colors.warningMoneyDueContainer,
                        border = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onReopenSetupGuide)
                            .testTag("reopen_setup_guide_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Checklist,
                                contentDescription = p10Label(isHindi, "सेटअप गाइड खोलें", "Open setup guide"),
                                tint = colors.onWarningContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "सेटअप गाइड (${guideState.completedCount}/${guideState.totalCount})",
                                    "Setup Guide (${guideState.completedCount}/${guideState.totalCount})"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onWarningContainer,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. FIRST-TIME SETUP GUIDE CHECKLIST (8 Auto-Ticking Steps, Skippable + Undo)
// ============================================================================

@Composable
fun FirstTimeSetupGuideCard(
    guideState: FirstTimeGuideState,
    isHindi: Boolean,
    onStepClick: (FirstTimeGuideStepId) -> Unit,
    onSkipGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (guideState.totalCount > 0) {
        guideState.completedCount.toFloat() / guideState.totalCount.toFloat()
    } else 0f
    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("first_time_setup_guide_card"),
        intensity = GlassIntensity.Prominent
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                val titleRow: @Composable (Modifier) -> Unit = { mod ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = mod
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            AdaptiveTitleText(
                                text = p10Label(isHindi, "शुरुआती सेटअप गाइड", "First-Time Setup Guide"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryAccent
                            )
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "${guideState.completedCount}/${guideState.totalCount} कदम पूरे • काम पूरा होते ही अपने आप टिक होगा",
                                    "${guideState.completedCount}/${guideState.totalCount} steps done • Auto-ticks when completed"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
                if (isTight) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleRow(Modifier.fillMaxWidth())
                        GlassButton(
                            text = p10Label(isHindi, "अभी छोड़ें", "Skip"),
                            onClick = onSkipGuide,
                            variant = GlassButtonVariant.Text,
                            modifier = Modifier.testTag("skip_setup_guide_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        titleRow(Modifier.weight(1f))
                        GlassButton(
                            text = p10Label(isHindi, "अभी छोड़ें", "Skip"),
                            onClick = onSkipGuide,
                            variant = GlassButtonVariant.Text,
                            modifier = Modifier.testTag("skip_setup_guide_button")
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(DesignTokens.Spacing.xs)),
                color = colors.positiveAmount,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )

            val nextStepId = guideState.nextPendingStep?.id

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                guideState.steps.forEachIndexed { idx, step ->
                    FirstTimeGuideStepRow(
                        step = step,
                        isNextHighlighted = step.id == nextStepId,
                        isHindi = isHindi,
                        onClick = { onStepClick(step.id) },
                        modifier = Modifier.calmEnterOnce(index = idx)
                    )
                }
            }
        }
    }
}

@Composable
private fun FirstTimeGuideStepRow(
    step: FirstTimeGuideStep,
    isNextHighlighted: Boolean,
    isHindi: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val bgColor = when {
        step.isCompleted -> colors.positiveAmountContainer
        isNextHighlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> colors.glassTintSubtle
    }
    val borderColor = when {
        step.isCompleted -> colors.positiveAmount.copy(alpha = 0.45f)
        isNextHighlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else -> colors.glassSubtleBorder
    }

    Surface(
        shape = RoundedCornerShape(radii.md),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(radii.md))
            .clickable(enabled = step.canOpen, onClick = onClick)
            .testTag("guide_step_${step.id.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step.isCompleted) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = p10Label(isHindi, "पूरा हुआ", "Completed"),
                    tint = colors.onSuccessContainer,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Surface(
                    shape = CircleShape,
                    color = if (isNextHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = step.stepNumber.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isNextHighlighted) MaterialTheme.colorScheme.onPrimary else colors.textPrimary
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = p10Label(isHindi, step.titleHi, step.titleEn),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isNextHighlighted) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (step.isCompleted) colors.textSecondary else colors.textPrimary,
                    textDecoration = if (step.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                if (!step.isCompleted) {
                    Text(
                        text = p10Label(isHindi, step.hintHi, step.hintEn),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (step.canOpen && !step.isCompleted) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = p10Label(isHindi, "खोलें", "Open"),
                    tint = colors.primaryAccent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

// ============================================================================
// 3. OWNER & ADMIN "TODAY" TILES SECTION (Strictly Permission-Gated)
// ============================================================================

@Composable
fun OwnerAdminTodaySection(
    tiles: OwnerAdminTodayTiles,
    dateIso: String,
    isHindi: Boolean,
    onOpenStudentAttendance: (String?, String?) -> Unit,
    onTakeAttendanceForSection: (MissingAttendanceSectionItem) -> Unit,
    onOpenFeeCollection: () -> Unit,
    onOpenFeeDuesReport: () -> Unit,
    onOpenCashBook: () -> Unit,
    onOpenTeacherSubstitutions: () -> Unit,
    onOpenTeacherAttendance: () -> Unit,
    onOpenEnquiry: () -> Unit,
    onOpenStock: () -> Unit,
    onOpenExams: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasAnyTile = tiles.showAttendanceTile ||
        tiles.showFeeCollectionTile ||
        tiles.showExpensesTile ||
        tiles.showGuardiansDuesTile ||
        tiles.showTeacherAbsenceTile ||
        tiles.showEnquiryFollowUpTile ||
        tiles.showLowStockTile ||
        tiles.showUpcomingExamsTile

    if (!hasAnyTile) return

    val fontScale = LocalDensity.current.fontScale
    val colors = AppTheme.colors
    val radii = AppTheme.radii

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("owner_admin_today_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AdaptiveTitleText(
            text = p10Label(isHindi, "आज का सारांश (टैप करके सीधे खोलें)", "Today at a Glance (Tap any card)"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )

        // 1. Today's Student Attendance per School + Missing Sections
        if (tiles.showAttendanceTile) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("today_tile_attendance")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isTight = AdaptiveLayoutRules.isTightLayout(maxWidth, fontScale)
                        val titleRow: @Composable (Modifier) -> Unit = { mod ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = mod
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = colors.primaryAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                AdaptiveTitleText(
                                    text = p10Label(isHindi, "आज की छात्र हाज़िरी", "Today's Student Attendance"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            }
                        }
                        val statusBadge: @Composable () -> Unit = {
                            Surface(
                                shape = RoundedCornerShape(radii.md),
                                color = if (tiles.missingAttendanceSections.isEmpty() && tiles.totalSectionsAcrossSchools > 0) {
                                    colors.positiveAmountContainer
                                } else {
                                    colors.warningMoneyDueContainer
                                }
                            ) {
                                Text(
                                    text = "${tiles.totalSectionsTakenAcrossSchools}/${tiles.totalSectionsAcrossSchools} " +
                                        p10Label(isHindi, "सेक्शन", "sections"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (tiles.missingAttendanceSections.isEmpty() && tiles.totalSectionsAcrossSchools > 0) {
                                        colors.onSuccessContainer
                                    } else {
                                        colors.onWarningContainer
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (isTight) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                titleRow(Modifier.fillMaxWidth())
                                statusBadge()
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                titleRow(Modifier.weight(1f))
                                statusBadge()
                            }
                        }
                    }

                    if (tiles.schoolAttendanceSummaries.isEmpty()) {
                        Text(
                            text = p10Label(
                                isHindi,
                                "अभी कोई सेक्शन उपलब्ध नहीं है। पहले कक्षा और छात्र जोड़ें।",
                                "No sections found yet. Add classes and students first."
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    } else {
                        tiles.schoolAttendanceSummaries.forEach { sch ->
                            val pctText = if (sch.sectionsTaken == 0) {
                                p10Label(isHindi, "अभी नहीं ली गई", "Not taken yet")
                            } else {
                                "${sch.presentPercent}% " + p10Label(isHindi, "उपस्थित", "present")
                            }
                            GlassSurface(
                                shape = RoundedCornerShape(radii.md),
                                intensity = GlassIntensity.Subtle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(radii.md))
                                    .minimumInteractiveComponentSize()
                                    .clickable { onOpenStudentAttendance(sch.schoolDocId, dateIso) }
                                    .testTag("today_attendance_school_${sch.schoolDocId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        AdaptiveTitleText(
                                            text = sch.schoolName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${sch.sectionsTaken}/${sch.totalSections} " +
                                                p10Label(isHindi, "सेक्शन पूरे", "sections taken"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = pctText,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sch.sectionsTaken == 0) colors.warningMoneyDue else colors.positiveAmount,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Classes where attendance is NOT yet taken
                    if (tiles.missingAttendanceSections.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("today_missing_attendance_card")
                        ) {
                            Text(
                                text = p10Label(
                                    isHindi,
                                    "हाज़िरी बाकी (${tiles.missingAttendanceSections.size}) — लेने के लिए टैप करें:",
                                    "Attendance not taken yet (${tiles.missingAttendanceSections.size}) — tap to take:"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.warningMoneyDue
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                tiles.missingAttendanceSections.take(12).forEach { sec ->
                                    Surface(
                                        shape = RoundedCornerShape(radii.md),
                                        color = colors.warningMoneyDueContainer,
                                        border = BorderStroke(1.dp, colors.warningMoneyDue.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(radii.md))
                                            .minimumInteractiveComponentSize()
                                            .clickable { onTakeAttendanceForSection(sec) }
                                            .testTag("missing_att_${sec.className}_${sec.section}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "${sec.className}-${sec.section} (${sec.studentCount})",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.onWarningContainer,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = colors.onWarningContainer,
                                                modifier = Modifier.size(14.dp)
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

        // 2. Metric Tile Grid (strictly only permitted tiles are added!)
        val metricTiles = buildList<@Composable (Modifier) -> Unit> {
            if (tiles.showFeeCollectionTile) {
                add { mod ->
                    val animatedRs = rememberCountUpOnce(tiles.todayFeeCollectionRs)
                    TodayMetricTile(
                        title = p10Label(isHindi, "आज की फीस वसूली", "Today's Fee Collection"),
                        bigValue = formatRs(animatedRs),
                        subtitle = p10Label(
                            isHindi,
                            "${tiles.todayFeeReceiptCount} रसीद कटी",
                            "${tiles.todayFeeReceiptCount} receipt(s)"
                        ),
                        icon = Icons.Filled.AccountBalanceWallet,
                        accentColor = colors.positiveAmount,
                        containerTint = null,
                        onClick = onOpenFeeCollection,
                        modifier = mod.testTag("today_tile_fee_collection")
                    )
                }
            }
            if (tiles.showExpensesTile) {
                add { mod ->
                    val animatedExp = rememberCountUpOnce(tiles.todayExpensesRs)
                    TodayMetricTile(
                        title = p10Label(isHindi, "आज का खर्च", "Today's Expenses"),
                        bigValue = formatRs(animatedExp),
                        subtitle = p10Label(
                            isHindi,
                            "${tiles.todayExpenseCount} प्रविष्टियाँ",
                            "${tiles.todayExpenseCount} entr(y/ies)"
                        ),
                        icon = Icons.Filled.AccountBalance,
                        accentColor = colors.negativeAmount,
                        containerTint = null,
                        onClick = onOpenCashBook,
                        modifier = mod.testTag("today_tile_expenses")
                    )
                }
            }
            if (tiles.showGuardiansDuesTile) {
                add { mod ->
                    val animatedDuesCount = rememberCountUpOnce(tiles.guardiansWithDuesCount)
                    TodayMetricTile(
                        title = p10Label(isHindi, "बकाया वाले अभिभावक", "Guardians with Dues"),
                        bigValue = animatedDuesCount.toString(),
                        subtitle = if (tiles.guardiansWithDuesCount > 0) {
                            p10Label(isHindi, "कुल ${formatRs(tiles.totalDuesAmountRs)} बकाया", "Total ${formatRs(tiles.totalDuesAmountRs)} due")
                        } else {
                            p10Label(isHindi, "कोई बकाया नहीं", "All fees cleared")
                        },
                        icon = Icons.Filled.Payments,
                        accentColor = if (tiles.guardiansWithDuesCount > 0) colors.warningMoneyDue else colors.positiveAmount,
                        containerTint = null,
                        onClick = onOpenFeeDuesReport,
                        modifier = mod.testTag("today_tile_guardians_dues")
                    )
                }
            }
            if (tiles.showTeacherAbsenceTile) {
                add { mod ->
                    val hasUrgent = tiles.pendingSubstitutionsTodayCount > 0 || tiles.absentTeachersTodayCount > 0
                    TodayMetricTile(
                        title = p10Label(isHindi, "अनुपस्थित शिक्षक / विकल्प", "Absent Staff & Subs"),
                        bigValue = "${tiles.absentTeachersTodayCount} / ${tiles.pendingSubstitutionsTodayCount}",
                        subtitle = p10Label(
                            isHindi,
                            "${tiles.absentTeachersTodayCount} अनुपस्थित • ${tiles.pendingSubstitutionsTodayCount} विकल्प बाकी",
                            "${tiles.absentTeachersTodayCount} absent • ${tiles.pendingSubstitutionsTodayCount} subs pending"
                        ),
                        icon = Icons.Filled.HowToReg,
                        accentColor = if (tiles.pendingSubstitutionsTodayCount > 0) colors.negativeAmount else if (hasUrgent) colors.warningMoneyDue else colors.positiveAmount,
                        containerTint = null,
                        onClick = {
                            if (tiles.pendingSubstitutionsTodayCount > 0) onOpenTeacherSubstitutions()
                            else onOpenTeacherAttendance()
                        },
                        modifier = mod.testTag("today_tile_teacher_absence")
                    )
                }
            }
            if (tiles.showEnquiryFollowUpTile) {
                add { mod ->
                    val animatedFollowUps = rememberCountUpOnce(tiles.enquiryFollowUpsDueCount)
                    TodayMetricTile(
                        title = p10Label(isHindi, "आज के पूछताछ फ़ॉलो-अप", "Enquiry Follow-Ups"),
                        bigValue = animatedFollowUps.toString(),
                        subtitle = if (tiles.enquiryFollowUpsDueCount > 0) {
                            p10Label(
                                isHindi,
                                "${tiles.enquiryOverdueCount} विलंबित • ${tiles.enquiryDueTodayCount} आज",
                                "${tiles.enquiryOverdueCount} overdue • ${tiles.enquiryDueTodayCount} today"
                            )
                        } else {
                            p10Label(isHindi, "आज कोई कॉल बाकी नहीं", "No follow-ups due")
                        },
                        icon = Icons.Filled.ContactPhone,
                        accentColor = if (tiles.enquiryOverdueCount > 0) colors.negativeAmount else colors.primaryAccent,
                        containerTint = null,
                        onClick = onOpenEnquiry,
                        modifier = mod.testTag("today_tile_enquiry_followups")
                    )
                }
            }
            if (tiles.showLowStockTile) {
                add { mod ->
                    val animatedLowStock = rememberCountUpOnce(tiles.lowStockItemCount)
                    val sub = if (tiles.lowStockItemCount > 0) {
                        tiles.lowStockTopNames.joinToString(", ")
                    } else {
                        p10Label(isHindi, "सभी स्टॉक पर्याप्त हैं", "All stock levels healthy")
                    }
                    TodayMetricTile(
                        title = p10Label(isHindi, "कम स्टॉक सामान", "Low-Stock Items"),
                        bigValue = animatedLowStock.toString(),
                        subtitle = sub,
                        icon = Icons.Filled.Inventory2,
                        accentColor = if (tiles.lowStockItemCount > 0) colors.warningMoneyDue else colors.positiveAmount,
                        containerTint = null,
                        onClick = onOpenStock,
                        modifier = mod.testTag("today_tile_low_stock")
                    )
                }
            }
            if (tiles.showUpcomingExamsTile) {
                add { mod ->
                    val papers = tiles.upcomingExamEntriesThisWeek.size
                    val animatedPapers = rememberCountUpOnce(papers)
                    val duties = tiles.upcomingExamDutiesThisWeekCount
                    val nextDate = tiles.upcomingExamEntriesThisWeek.firstOrNull()?.dateIso
                    val sub = when {
                        papers > 0 && nextDate != null -> p10Label(
                            isHindi,
                            "अगला: $nextDate • $duties ड्यूटी",
                            "Next: $nextDate • $duties duties"
                        )
                        duties > 0 -> p10Label(isHindi, "$duties ड्यूटी इस सप्ताह", "$duties duties this week")
                        else -> p10Label(isHindi, "इस सप्ताह कोई परीक्षा नहीं", "No exams this week")
                    }
                    TodayMetricTile(
                        title = p10Label(isHindi, "इस सप्ताह परीक्षा व ड्यूटी", "Exams This Week"),
                        bigValue = animatedPapers.toString(),
                        subtitle = sub,
                        icon = Icons.Filled.EventNote,
                        accentColor = colors.primaryAccent,
                        containerTint = null,
                        onClick = onOpenExams,
                        modifier = mod.testTag("today_tile_upcoming_exams")
                    )
                }
            }
        }

        // Stack to 1 column on very narrow + large font displays so large rupee figures never clip
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val singleColumn = maxWidth < 340.dp && fontScale >= 1.3f
            if (singleColumn) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    metricTiles.forEachIndexed { idx, renderTile ->
                        renderTile(Modifier.fillMaxWidth().calmEnterOnce(index = idx))
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    metricTiles.chunked(2).forEachIndexed { rowIdx, rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowTiles.forEachIndexed { colIdx, renderTile ->
                                renderTile(
                                    Modifier
                                        .weight(1f)
                                        .calmEnterOnce(index = rowIdx * 2 + colIdx)
                                )
                            }
                            if (rowTiles.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TodayMetricTile(
    title: String,
    bigValue: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerTint: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val radii = AppTheme.radii
    val glass = AppTheme.glass
    val resolvedTint = containerTint ?: if (glass.glassEnabled) colors.glassTint else colors.solidSurface
    val resolvedBorder = if (containerTint != null) accentColor.copy(alpha = 0.35f) else {
        if (glass.glassEnabled) colors.glassBorder else colors.solidBorder
    }

    Surface(
        shape = RoundedCornerShape(radii.lg),
        color = resolvedTint,
        border = BorderStroke(1.dp, resolvedBorder),
        modifier = modifier
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(radii.lg))
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = bigValue,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            AdaptiveTitleText(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


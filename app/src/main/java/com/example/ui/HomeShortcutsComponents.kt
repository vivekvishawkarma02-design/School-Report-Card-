package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AssignmentLate
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.domain.HomeDailyWorkEngine
import com.example.domain.HomeShortcutId
import com.example.domain.HomeStudentSearchResult
import com.example.domain.HomeTodayKpiMetrics
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.SyncStatus
import com.example.ui.design.DesignTokens
import com.example.ui.design.SkeletonBlock
import com.example.ui.designsystem.AdaptiveLabel
import com.example.ui.designsystem.AdaptiveLayoutRules
import com.example.ui.designsystem.AppDateFormatter
import com.example.ui.designsystem.AppWindowWidthClass
import com.example.ui.designsystem.GlassButton
import com.example.ui.designsystem.GlassButtonVariant
import com.example.ui.designsystem.GlassCard
import com.example.ui.designsystem.GlassChip
import com.example.ui.designsystem.GlassDialog
import com.example.ui.designsystem.GlassIntensity
import com.example.ui.designsystem.GlassSurface
import com.example.ui.designsystem.GlassTextField
import com.example.ui.designsystem.SectionHeader
import com.example.ui.designsystem.UniversalSchoolHeader
import com.example.ui.theme.AnimatedSummaryNumber
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ThemeDashboardLayout
import com.example.ui.theme.architectureCardDecoration
import com.example.ui.theme.calmEnterOnce
import com.example.ui.theme.shapeForArchitecture
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import com.example.domain.i18n.suiteUiStr
import com.example.domain.i18n.suiteUiFmt

@Composable
fun HomeShortcutsGridCard(
    shortcuts: List<HomeShortcutId>,
    canEditShortcuts: Boolean,
    isHindi: Boolean,
    onShortcutClick: (HomeShortcutId) -> Unit,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (shortcuts.isEmpty() && !canEditShortcuts) return
    val colors = AppTheme.colors
    val density = LocalDensity.current

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_shortcuts_section"),
        intensity = GlassIntensity.Regular,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = suiteUiStr(isHindi, "त्वरित कार्य", "Shortcuts"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (canEditShortcuts) {
                AdaptiveLabel(
                    fullText = suiteUiStr(isHindi, "बदलें", "Edit"),
                    shortText = suiteUiStr(isHindi, "बदलें", "Edit"),
                    icon = Icons.Default.Edit,
                    contentColor = MaterialTheme.colorScheme.primary,
                    onClick = onEditClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("home_edit_shortcuts_button")
                )
            }
        }

        if (shortcuts.isEmpty()) {
            Text(
                text = suiteUiStr(isHindi, "कोई शॉर्टकट पिन नहीं है — जोड़ने के लिए 'बदलें' दबाएँ", "No shortcuts pinned — tap Edit to pin up to 8"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("phase13_quick_actions_bar")
            ) {
                val containerWidth = maxWidth
                val dashLayout = AppTheme.architecture.dashboardLayout
                val columns = when {
                    containerWidth >= 540.dp && density.fontScale <= 1.25f -> 4
                    containerWidth < 260.dp || (density.fontScale >= 1.75f && containerWidth < 380.dp) -> 1
                    dashLayout == ThemeDashboardLayout.LEDGER_REGISTER ||
                        dashLayout == ThemeDashboardLayout.SWISS_INDEX_COLUMNS -> 1
                    dashLayout == ThemeDashboardLayout.BENTO_ASYMMETRIC &&
                        containerWidth >= 340.dp &&
                        density.fontScale <= 1.25f -> 3
                    else -> 2
                }
                val rows = shortcuts.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEachIndexed { colIdx, item ->
                                val idx = rowIdx * columns + colIdx
                                HomeShortcutTile(
                                    shortcut = item,
                                    isHindi = isHindi,
                                    compactLabel = containerWidth < 360.dp || density.fontScale >= 1.25f,
                                    onClick = { onShortcutClick(item) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .calmEnterOnce(idx)
                                )
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeShortcutTile(
    shortcut: HomeShortcutId,
    isHindi: Boolean,
    compactLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val label = if (compactLabel) {
        suiteUiStr(isHindi, shortcut.shortTitleHi, shortcut.shortTitleEn)
    } else {
        suiteUiStr(isHindi, shortcut.titleHi, shortcut.titleEn)
    }
    val tileShape = shapeForArchitecture(arch, arch.cornerButtonDp)
    val badgeShape = shapeForArchitecture(arch, arch.cornerSmallDp)
    val isListMode = arch.dashboardLayout == ThemeDashboardLayout.LEDGER_REGISTER ||
        arch.dashboardLayout == ThemeDashboardLayout.SWISS_INDEX_COLUMNS
    Surface(
        shape = tileShape,
        color = palette.subtleSurface,
        border = BorderStroke(arch.borderWidthDp.dp, palette.border.copy(alpha = 0.72f)),
        modifier = modifier
            .heightIn(min = if (isListMode) 56.dp else 72.dp)
            .architectureCardDecoration(arch, palette)
            .clip(tileShape)
            .clickable(onClick = onClick)
            .testTag(shortcut.testTag)
    ) {
        if (isListMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassSurface(
                    shape = badgeShape,
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForHomeShortcut(shortcut),
                            contentDescription = label,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) {
                GlassSurface(
                    shape = badgeShape,
                    intensity = GlassIntensity.Subtle,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconForHomeShortcut(shortcut),
                            contentDescription = label,
                            tint = colors.primaryAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun EditHomeShortcutsDialog(
    availableShortcuts: List<HomeShortcutId>,
    currentPinned: List<HomeShortcutId>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<HomeShortcutId>) -> Unit,
    onResetToDefaults: () -> Unit
) {
    val colors = AppTheme.colors
    val pinned = remember(currentPinned) {
        mutableStateListOf<HomeShortcutId>().apply {
            addAll(currentPinned.filter { it in availableShortcuts }.distinct().take(HomeShortcutId.MAX_PINNED_SHORTCUTS))
        }
    }
    val unpinned = availableShortcuts.filter { it !in pinned }

    GlassDialog(
        onDismissRequest = onDismiss,
        title = suiteUiStr(isHindi, "शॉर्टकट बदलें", "Edit shortcuts"),
        subtitle = suiteUiFmt(isHindi, "{0}/{1} पिन किए गए", "{0}/{1} pinned — reorder or toggle", pinned.size, HomeShortcutId.MAX_PINNED_SHORTCUTS),
        confirmLabel = suiteUiStr(isHindi, "सहेजें", "Save"),
        onConfirm = { onSave(pinned.toList()) },
        dismissLabel = suiteUiStr(isHindi, "रद्द करें", "Cancel"),
        confirmTestTag = "home_shortcut_save_button",
        dismissTestTag = "home_shortcut_cancel_button",
        modifier = Modifier.testTag("home_edit_shortcuts_dialog")
    ) {
        GlassButton(
            text = suiteUiStr(isHindi, "डिफ़ॉल्ट रीसेट करें", "Reset to defaults"),
            onClick = {
                onResetToDefaults()
                onDismiss()
            },
            variant = GlassButtonVariant.Secondary,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_shortcut_reset_defaults")
        )

        if (pinned.isNotEmpty()) {
            Text(
                text = suiteUiStr(isHindi, "पिन किए गए (क्रम बदलें)", "Pinned (tap arrows to reorder)"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
            pinned.forEachIndexed { index, shortcut ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Checkbox(
                        checked = true,
                        onCheckedChange = { pinned.remove(shortcut) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_toggle_${shortcut.wireKey}")
                    )
                    Icon(
                        imageVector = iconForHomeShortcut(shortcut),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = suiteUiStr(isHindi, shortcut.titleHi, shortcut.titleEn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = index > 0,
                        onClick = {
                            if (index > 0) {
                                val item = pinned.removeAt(index)
                                pinned.add(index - 1, item)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_move_up_${shortcut.wireKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowUpward,
                            contentDescription = suiteUiStr(isHindi, "ऊपर", "Move up"))
                    }
                    IconButton(
                        enabled = index < pinned.lastIndex,
                        onClick = {
                            if (index < pinned.lastIndex) {
                                val item = pinned.removeAt(index)
                                pinned.add(index + 1, item)
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_move_down_${shortcut.wireKey}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ArrowDownward,
                            contentDescription = suiteUiStr(isHindi, "नीचे", "Move down"))
                    }
                }
            }
        }

        if (unpinned.isNotEmpty()) {
            HorizontalDivider(color = colors.glassSubtleBorder)
            Text(
                text = suiteUiStr(isHindi, "अन्य उपलब्ध शॉर्टकट", "More available shortcuts"),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            unpinned.forEach { shortcut ->
                val canPinMore = pinned.size < HomeShortcutId.MAX_PINNED_SHORTCUTS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = canPinMore) {
                            if (canPinMore) pinned.add(shortcut)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = false,
                        enabled = canPinMore,
                        onCheckedChange = { checked ->
                            if (checked && canPinMore) pinned.add(shortcut)
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_shortcut_toggle_${shortcut.wireKey}")
                    )
                    Icon(
                        imageVector = iconForHomeShortcut(shortcut),
                        contentDescription = null,
                        tint = if (canPinMore) colors.textSecondary else colors.textSecondary.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = suiteUiStr(isHindi, shortcut.titleHi, shortcut.titleEn),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (canPinMore) colors.textPrimary else colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}


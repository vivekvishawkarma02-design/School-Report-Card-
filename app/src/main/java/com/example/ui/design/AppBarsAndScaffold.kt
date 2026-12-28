package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.OrgPlanStatusSnapshot

/**
 * Consistent top app bar with school/screen title on the left, optional compact top-right plan badge,
 * optional notifications icon, and optional extra actions.
 *
 * Intentionally never renders a language toggle — language selection lives exclusively in Settings.
 */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    planStatus: OrgPlanStatusSnapshot? = null,
    isPlanLoaded: Boolean = false,
    onPlanClick: (() -> Unit)? = null,
    onNotificationsClick: (() -> Unit)? = null,
    notificationCount: Int = 0,
    isHindi: Boolean = false,
    backTestTag: String = "app_top_bar_back",
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(
        color = androidx.compose.ui.graphics.Color.Transparent,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(
                    horizontal = DesignTokens.Spacing.sm,
                    vertical = DesignTokens.Spacing.xs
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(DesignTokens.Spacing.minTouchTarget)
                        .testTag(backTestTag)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (isHindi) "वापस जाएँ" else "Navigate back"
                    )
                }
            } else {
                Spacer(Modifier.size(DesignTokens.Spacing.sm))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodySmall,
                            isHindi = isHindi
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PlanStatusBadge(
                planStatus = planStatus,
                isLoaded = isPlanLoaded,
                isHindi = isHindi,
                onClick = onPlanClick,
                modifier = Modifier
                    .align(Alignment.Top)
                    .testTag("app_top_bar_plan_badge")
            )

            if (onNotificationsClick != null) {
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier
                        .size(DesignTokens.Spacing.minTouchTarget)
                        .testTag("app_top_bar_notifications")
                ) {
                    if (notificationCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(if (notificationCount > 99) "99+" else notificationCount.toString())
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = if (isHindi) {
                                    "सूचनाएँ ($notificationCount)"
                                } else {
                                    "Notifications ($notificationCount)"
                                }
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = if (isHindi) "सूचनाएँ" else "Notifications"
                        )
                    }
                }
            }

            actions()
        }
    }
}

/**
 * Raised floating action bar (20 dp corner radius, 6 dp elevation, 16 dp margin all sides,
 * optional navigation-bar + IME safe padding) so action buttons never stick flush to the bottom edge.
 * Automatically stacks primary above secondary on very narrow screens or >= 1.6x font scale.
 */
@Composable
fun FloatingActionBar(
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
    primaryLoading: Boolean = false,
    primaryIcon: ImageVector? = null,
    destructivePrimary: Boolean = false,
    secondaryLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    secondaryEnabled: Boolean = true,
    secondaryIcon: ImageVector? = null,
    isHindi: Boolean = false,
    primaryTestTag: String? = null,
    secondaryTestTag: String? = null,
    applyWindowInsets: Boolean = true,
    outerPadding: Dp = DesignTokens.Spacing.lg,
    actionBarTestTag: String = "floating_action_bar"
) {
    val fontScale = LocalDensity.current.fontScale
    val hasSecondary = !secondaryLabel.isNullOrBlank() && onSecondaryClick != null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (applyWindowInsets) {
                    Modifier
                        .navigationBarsPadding()
                        .imePadding()
                } else {
                    Modifier
                }
            )
            .padding(outerPadding)
            .testTag(actionBarTestTag)
    ) {
        Surface(
            shape = RoundedCornerShape(DesignTokens.Radius.floatingActionBar),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = DesignTokens.Elevation.floatingActionBar,
            tonalElevation = DesignTokens.Elevation.floatingActionBar,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.Spacing.md, vertical = DesignTokens.Spacing.sm)
            ) {
                val stackButtons = hasSecondary && (maxWidth < 260.dp || (fontScale >= 1.6f && maxWidth < 360.dp))
                if (stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap)
                    ) {
                        FloatingActionPrimaryButton(
                            label = primaryLabel,
                            onClick = onPrimaryClick,
                            enabled = primaryEnabled,
                            loading = primaryLoading,
                            icon = primaryIcon,
                            destructive = destructivePrimary,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (primaryTestTag != null) Modifier.testTag(primaryTestTag) else Modifier)
                        )
                        SecondaryButton(
                            text = secondaryLabel.orEmpty(),
                            onClick = { onSecondaryClick?.invoke() },
                            enabled = secondaryEnabled,
                            leadingIcon = secondaryIcon,
                            isHindi = isHindi,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (secondaryTestTag != null) Modifier.testTag(secondaryTestTag) else Modifier)
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.adjacentButtonGap),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasSecondary) {
                            SecondaryButton(
                                text = secondaryLabel.orEmpty(),
                                onClick = { onSecondaryClick?.invoke() },
                                enabled = secondaryEnabled,
                                leadingIcon = secondaryIcon,
                                isHindi = isHindi,
                                modifier = Modifier
                                    .weight(1f)
                                    .then(if (secondaryTestTag != null) Modifier.testTag(secondaryTestTag) else Modifier)
                            )
                        }
                        FloatingActionPrimaryButton(
                            label = primaryLabel,
                            onClick = onPrimaryClick,
                            enabled = primaryEnabled,
                            loading = primaryLoading,
                            icon = primaryIcon,
                            destructive = destructivePrimary,
                            isHindi = isHindi,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (primaryTestTag != null) Modifier.testTag(primaryTestTag) else Modifier)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingActionPrimaryButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    icon: ImageVector?,
    destructive: Boolean,
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (destructive) {
        DestructiveButton(
            text = label,
            onClick = onClick,
            enabled = enabled,
            loading = loading,
            leadingIcon = icon,
            isHindi = isHindi,
            modifier = modifier
        )
    } else {
        PrimaryButton(
            text = label,
            onClick = onClick,
            enabled = enabled,
            loading = loading,
            leadingIcon = icon,
            isHindi = isHindi,
            modifier = modifier
        )
    }
}

/**
 * Edge-to-edge screen scaffold that handles status-bar, navigation-bar, display-cutout,
 * and IME insets consistently across Android versions (including targetSdk 36).
 */
@Composable
fun ScreenScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = topBar,
        bottomBar = bottomBar,
        content = content
    )
}

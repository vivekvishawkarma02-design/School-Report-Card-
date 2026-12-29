package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.architectureCardDecoration
import com.example.ui.theme.cardShapeForArchitecture
import com.example.ui.theme.chipShapeForArchitecture
import com.example.ui.theme.shapeForArchitecture

/**
 * Pill-shaped semantic status chip using WCAG AA contrast colors for [tone].
 */
@Composable
fun StatusChip(
    label: String,
    tone: StatusTone = StatusTone.NEUTRAL,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    isHindi: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val palette = semanticColorsFor(tone)
    val arch = AppTheme.architecture
    val chipShape = chipShapeForArchitecture(arch)
    val content: @Composable () -> Unit = {
        Surface(
            shape = chipShape,
            color = palette.container,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = palette.content,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = label,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        isHindi = isHindi
                    ),
                    color = palette.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (onClick != null) {
        Box(
            modifier = modifier
                .heightIn(min = DesignTokens.Spacing.minTouchTarget)
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            content()
        }
    }
}

/**
 * Standard elevated information card (16 dp radius, 1 dp elevation, 16 dp padding).
 */
@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val arch = AppTheme.architecture
    val archPalette = AppTheme.palette
    val shape = cardShapeForArchitecture(arch)
    val colors = CardDefaults.cardColors(
        containerColor = archPalette.surface,
        contentColor = archPalette.textPrimary
    )
    val elevation = CardDefaults.cardElevation(
        defaultElevation = if (arch.offsetShadowDp == 0f && arch.supportsLiquidGlass) DesignTokens.Elevation.card else 0.dp
    )
    val border = BorderStroke(arch.borderWidthDp.dp, archPalette.border)
    val chromeMod = Modifier
        .fillMaxWidth()
        .architectureCardDecoration(arch, archPalette)

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val scale = rememberPressScale(interactionSource, enabled = true)
        Card(
            onClick = onClick,
            interactionSource = interactionSource,
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            modifier = modifier
                .then(chromeMod)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(arch.cardPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                content = content
            )
        }
    } else {
        Card(
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            modifier = modifier.then(chromeMod)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(arch.cardPaddingDp.dp),
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.sm),
                content = content
            )
        }
    }
}

/**
 * KPI / metric stat card showing a prominent value, descriptive label, and optional trend chip.
 */
@Composable
fun StatCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    trendText: String? = null,
    trendTone: StatusTone = StatusTone.INFO,
    icon: ImageVector? = null,
    isHindi: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    InfoCard(
        modifier = modifier.heightIn(min = 92.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.labelMedium,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = value,
            style = DesignTokens.Type.scaledTextStyle(
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                isHindi = isHindi
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!trendText.isNullOrBlank()) {
            StatusChip(
                label = trendText,
                tone = trendTone,
                isHindi = isHindi
            )
        }
    }
}

/**
 * Compact clickable action tile with leading icon, title, and optional subtitle.
 */
@Composable
fun ActionCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeTone: StatusTone = StatusTone.INFO,
    isHindi: Boolean = false
) {
    InfoCard(
        modifier = modifier.heightIn(min = 72.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.md)
        ) {
            Surface(
                shape = shapeForArchitecture(AppTheme.architecture, AppTheme.architecture.cornerSmallDp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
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
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!badgeText.isNullOrBlank()) {
                StatusChip(label = badgeText, tone = badgeTone, isHindi = isHindi)
            }
        }
    }
}


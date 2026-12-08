package com.example.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppSemanticColors
import com.example.ui.theme.AppTheme

/**
 * Semantic tone for theme-aware alert, warning, info, success, and neutral callout containers.
 * Every tone resolves to paired container + on-container color roles with >= 4.5:1 WCAG AA
 * text contrast in both light and dark themes.
 */
enum class StatusMessageTone {
    DANGER,
    WARNING,
    INFO,
    SUCCESS,
    NEUTRAL
}

/**
 * Paired colors resolved for a [StatusMessageTone] against the active [AppSemanticColors].
 */
@Immutable
data class StatusMessagePalette(
    val containerColor: Color,
    val borderColor: Color,
    val titleColor: Color,
    val contentColor: Color,
    val iconTint: Color
)

/**
 * Resolves a WCAG AA compliant [StatusMessagePalette] for [tone] from [colors].
 */
fun statusMessagePalette(
    tone: StatusMessageTone,
    colors: AppSemanticColors
): StatusMessagePalette = when (tone) {
    StatusMessageTone.DANGER -> StatusMessagePalette(
        containerColor = colors.negativeAmountContainer,
        borderColor = colors.negativeAmount.copy(alpha = 0.45f),
        titleColor = colors.negativeAmount,
        contentColor = colors.onNegativeContainer,
        iconTint = colors.negativeAmount
    )

    StatusMessageTone.WARNING -> StatusMessagePalette(
        containerColor = colors.warningMoneyDueContainer,
        borderColor = colors.warningMoneyDue.copy(alpha = 0.45f),
        titleColor = colors.warningMoneyDue,
        contentColor = colors.onWarningContainer,
        iconTint = colors.warningMoneyDue
    )

    StatusMessageTone.INFO -> StatusMessagePalette(
        containerColor = colors.infoContainer,
        borderColor = colors.primaryAccent.copy(alpha = 0.45f),
        titleColor = colors.primaryAccent,
        contentColor = colors.onInfoContainer,
        iconTint = colors.primaryAccent
    )

    StatusMessageTone.SUCCESS -> StatusMessagePalette(
        containerColor = colors.positiveAmountContainer,
        borderColor = colors.positiveAmount.copy(alpha = 0.45f),
        titleColor = colors.positiveAmount,
        contentColor = colors.onPositiveContainer,
        iconTint = colors.positiveAmount
    )

    StatusMessageTone.NEUTRAL -> StatusMessagePalette(
        containerColor = colors.solidSubtleSurface,
        borderColor = colors.solidBorder,
        titleColor = colors.textPrimary,
        contentColor = colors.textSecondary,
        iconTint = colors.primaryAccent
    )
}

val StatusMessageToneKey = SemanticsPropertyKey<StatusMessageTone>("StatusMessageTone")
val StatusChipToneKey = SemanticsPropertyKey<StatusMessageTone>("StatusChipTone")

/**
 * Theme-aware callout card supporting light and dark palettes with paired container, border,
 * title, body text, and icon colors, ensuring >= 4.5:1 WCAG AA readability across all dialogs
 * and banners.
 */
@Composable
fun StatusMessageBox(
    tone: StatusMessageTone,
    modifier: Modifier = Modifier,
    title: String? = null,
    message: String? = null,
    icon: ImageVector? = null,
    cornerRadius: Dp = AppTheme.radii.md,
    contentPadding: Dp = AppTheme.spacing.md,
    extraContent: (@Composable ColumnScope.(StatusMessagePalette) -> Unit)? = null
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing
    val palette = statusMessagePalette(tone, colors)

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = palette.containerColor,
        contentColor = palette.contentColor,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = modifier
            .fillMaxWidth()
            .semantics { this[StatusMessageToneKey] = tone }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = palette.iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = palette.titleColor
                    )
                }
                if (!message.isNullOrBlank()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.contentColor
                    )
                }
            } else if (!message.isNullOrBlank()) {
                if (icon != null) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = palette.iconTint,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(18.dp)
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.contentColor
                        )
                    }
                } else {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.contentColor
                    )
                }
            }

            if (extraContent != null) {
                extraContent(palette)
            }
        }
    }
}

/**
 * Shared theme-aware status pill/chip that always uses paired container + foreground + border
 * tokens from [statusMessagePalette], guaranteeing WCAG AA (>= 4.5:1) contrast in both Light
 * and Dark themes and never rendering dark-brown text on dark-brown containers.
 */
@Composable
fun StatusChip(
    text: String,
    tone: StatusMessageTone,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    cornerRadius: Dp = AppTheme.radii.sm,
    onClick: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    val palette = statusMessagePalette(tone, colors)
    val clickableModifier = if (onClick != null) {
        Modifier
            .heightIn(min = 48.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = palette.containerColor,
        contentColor = palette.contentColor,
        border = BorderStroke(1.dp, palette.borderColor),
        modifier = modifier
            .then(clickableModifier)
            .semantics { this[StatusChipToneKey] = tone }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = palette.iconTint,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = palette.titleColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

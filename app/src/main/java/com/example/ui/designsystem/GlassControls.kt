package com.example.ui.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CalmFlatPressIndication
import com.example.ui.theme.buttonShapeForArchitecture
import com.example.ui.theme.calmPressFeedback
import com.example.ui.theme.chipShapeForArchitecture

/**
 * Variants supported by [GlassButton].
 */
enum class GlassButtonVariant {
    Primary,
    Secondary,
    Text
}

/**
 * Accessible button enforcing >= 48dp minimum touch height, 100–150ms calm press feedback,
 * safe label wrapping, and high-contrast glass/solid surfaces.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: GlassButtonVariant = GlassButtonVariant.Primary,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val shape = buttonShapeForArchitecture(arch)
    val allowTwoLineLabels = LocalDensity.current.fontScale >= 1.5f

    when (variant) {
        GlassButtonVariant.Primary -> {
            val containerColor = if (isDestructive) colors.negativeAmount else MaterialTheme.colorScheme.primary
            val contentColor = if (isDestructive) colors.onNegativeAmount else MaterialTheme.colorScheme.onPrimary
            Button(
                onClick = onClick,
                enabled = enabled,
                interactionSource = interactionSource,
                shape = shape,
                contentPadding = PaddingValues(horizontal = spacing.lg, vertical = spacing.md),
                colors = ButtonDefaults.buttonColors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = modifier
                    .heightIn(min = 48.dp)
                    .calmPressFeedback(interactionSource = interactionSource, enabled = enabled)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(spacing.sm))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (allowTwoLineLabels) 2 else 1,
                    softWrap = allowTwoLineLabels,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        GlassButtonVariant.Secondary -> {
            val fillColor = when {
                isDestructive -> colors.negativeAmountContainer
                glass.glassEnabled -> colors.glassTintElevated
                else -> colors.solidSurface
            }
            val labelColor = if (isDestructive) colors.negativeAmount else colors.primaryAccent
            val border = if (isDestructive) {
                BorderStroke(arch.borderWidthDp.dp, colors.negativeAmount.copy(alpha = 0.55f))
            } else if (glass.glassEnabled && arch.supportsLiquidGlass) {
                BorderStroke(arch.borderWidthDp.dp, colors.glassSubtleBorder)
            } else {
                BorderStroke(arch.borderWidthDp.dp, palette.border)
            }

            GlassSurface(
                shape = shape,
                intensity = GlassIntensity.Regular,
                tintOverride = fillColor,
                borderOverride = border,
                modifier = modifier
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .calmPressFeedback(interactionSource = interactionSource, enabled = enabled)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = CalmFlatPressIndication,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick
                    )
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = spacing.lg, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val resolvedTint = if (enabled) labelColor else MaterialTheme.colorScheme.onSurfaceVariant
                    if (leadingIcon != null) {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = resolvedTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(spacing.sm))
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = resolvedTint,
                        maxLines = if (allowTwoLineLabels) 2 else 1,
                        softWrap = allowTwoLineLabels,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        GlassButtonVariant.Text -> {
            val contentColor = if (isDestructive) colors.negativeAmount else colors.primaryAccent
            TextButton(
                onClick = onClick,
                enabled = enabled,
                interactionSource = interactionSource,
                shape = shape,
                contentPadding = PaddingValues(horizontal = spacing.md, vertical = spacing.sm),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = contentColor,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = modifier
                    .heightIn(min = 48.dp)
                    .calmPressFeedback(interactionSource = interactionSource, enabled = enabled)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(spacing.xs))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = if (allowTwoLineLabels) 2 else 1,
                    softWrap = allowTwoLineLabels,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Filter/selection chip enforcing >= 48dp minimum touch height, single-line label with ellipsis,
 * and accessible text contrast.
 */
@Composable
fun GlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isWarning: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val spacing = AppTheme.spacing
    val radii = AppTheme.radii
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val interactionSource = remember { MutableInteractionSource() }
    val shape = chipShapeForArchitecture(arch)

    val containerColor = when {
        !enabled -> colors.solidSubtleSurface
        selected && isWarning -> colors.warningMoneyDueContainer
        selected -> MaterialTheme.colorScheme.primary
        glass.glassEnabled -> colors.glassTintSubtle
        else -> colors.solidSurface
    }
    val textColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        selected && isWarning -> colors.warningMoneyDue
        selected -> MaterialTheme.colorScheme.onPrimary
        isWarning -> colors.warningMoneyDue
        else -> colors.textPrimary
    }
    val border = when {
        !enabled && selected -> BorderStroke(arch.borderWidthDp.dp, MaterialTheme.colorScheme.outline)
        !enabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        selected && isWarning -> BorderStroke(arch.borderWidthDp.dp, colors.warningMoneyDue.copy(alpha = 0.6f))
        selected -> BorderStroke(arch.borderWidthDp.dp, palette.primary)
        glass.glassEnabled && arch.supportsLiquidGlass -> BorderStroke(1.dp, colors.glassSubtleBorder)
        else -> BorderStroke(arch.borderWidthDp.dp, palette.border)
    }

    Surface(
        shape = shape,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = border,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .calmPressFeedback(interactionSource = interactionSource, enabled = enabled)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = CalmFlatPressIndication,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(horizontal = spacing.lg, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 2,
                softWrap = true,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Form input field styled cleanly over translucent liquid-glass or solid surfaces.
 */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 5,
    minLines: Int = 1,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    val radii = AppTheme.radii
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val fieldShape = RoundedCornerShape(radii.md)

    val containerBg = if (glass.glassEnabled) {
        colors.glassTintElevated
    } else {
        colors.solidSurface
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        placeholder = placeholder?.let {
            {
                val allowMultilinePlaceholder = !singleLine || LocalDensity.current.fontScale >= 1.5f
                Text(
                    text = it,
                    color = colors.textSecondary,
                    maxLines = if (allowMultilinePlaceholder) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        supportingText = supportingText?.let {
            {
                Text(
                    text = it,
                    color = if (isError) colors.negativeAmount else colors.textSecondary
                )
            }
        },
        isError = isError,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = if (singleLine) 1 else minLines.coerceIn(1, maxLines.coerceAtLeast(1)),
        enabled = enabled,
        readOnly = readOnly,
        leadingIcon = leadingIcon?.let {
            {
                Icon(
                    imageVector = it,
                    contentDescription = null,
                    tint = if (isError) colors.negativeAmount else colors.primaryAccent
                )
            }
        },
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        shape = fieldShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = containerBg,
            unfocusedContainerColor = containerBg,
            disabledContainerColor = colors.solidSubtleSurface,
            disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
            disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedBorderColor = colors.primaryAccent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = colors.negativeAmount,
            errorLabelColor = colors.negativeAmount,
            focusedLabelColor = colors.primaryAccent,
            unfocusedLabelColor = colors.textSecondary
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
    )
}

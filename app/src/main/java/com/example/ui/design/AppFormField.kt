package com.example.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ui.theme.LocalMotionConfig

/**
 * Helper to move focus to the first field whose validation failed.
 */
fun focusFirstInvalidField(fieldsInOrder: List<Pair<Boolean, FocusRequester>>) {
    val firstInvalid = fieldsInOrder.firstOrNull { (isInvalid, _) -> isInvalid }?.second
    if (firstInvalid != null) {
        runCatching { firstInvalid.requestFocus() }
    }
}

/**
 * Form input field with inline red validation message directly beneath the field,
 * subtle horizontal shake on error appearance (skipped when reduced motion is active),
 * and optional [focusRequester] for auto-focusing the first invalid field.
 */
@Composable
fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    helperText: String? = null,
    errorText: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    focusRequester: FocusRequester? = null,
    fieldTestTag: String? = null,
    isHindi: Boolean = false
) {
    val isError = !errorText.isNullOrBlank()
    val errorColors = semanticColorsFor(StatusTone.ERROR)
    val motion = LocalMotionConfig.current
    val skipShake = motion.reduceMotion || motion.isLowRamDevice || LocalIsLowRamDevice.current
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(errorText, skipShake) {
        if (!errorText.isNullOrBlank() && !skipShake) {
            val offsets = listOf(-10f, 10f, -6f, 6f, 0f)
            offsets.forEach { target ->
                shakeOffset.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 36)
                )
            }
        } else {
            shakeOffset.snapTo(0f)
        }
    }

    val fieldModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = DesignTokens.Spacing.minTouchTarget)
        .then(if (!fieldTestTag.isNullOrBlank()) Modifier.testTag(fieldTestTag) else Modifier)
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .graphicsLayer { translationX = shakeOffset.value }
        .then(
            if (isError) {
                Modifier.semantics { error(errorText.orEmpty()) }
            } else {
                Modifier
            }
        )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.xs)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = {
                Text(
                    text = label,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.bodyMedium,
                        isHindi = isHindi
                    )
                )
            },
            placeholder = placeholder?.let {
                {
                    Text(
                        text = it,
                        style = DesignTokens.Type.scaledTextStyle(
                            MaterialTheme.typography.bodyMedium,
                            isHindi = isHindi
                        )
                    )
                }
            },
            isError = isError,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            maxLines = maxLines,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            shape = RoundedCornerShape(DesignTokens.Radius.button),
            colors = OutlinedTextFieldDefaults.colors(
                errorBorderColor = errorColors.solid,
                errorLabelColor = errorColors.content,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                disabledBorderColor = MaterialTheme.colorScheme.outlineVariant,
                disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            modifier = fieldModifier
        )

        if (isError) {
            Text(
                text = errorText.orEmpty(),
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    isHindi = isHindi
                ),
                color = errorColors.content,
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.xs)
            )
        } else if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.bodySmall,
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = DesignTokens.Spacing.xs)
            )
        }
    }
}

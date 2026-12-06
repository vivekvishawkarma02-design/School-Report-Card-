package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Translate
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.ui.designsystem.GlassChip

/**
 * Hindi-friendly label helper with instant English toggle.
 * When [isHindi] is true, shows crisp Hindi-first label (with familiar English term where helpful);
 * when false, shows clean English label.
 */
internal fun p10Label(isHindi: Boolean, hindi: String, english: String): String =
    if (isHindi) hindi else english

fun standardLanguageToggleLabel(isHindi: Boolean): String =
    if (isHindi) "हिं / EN" else "EN / हिं"

@Composable
internal fun BilingualLanguageToggleChip(
    isHindi: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassChip(
        label = standardLanguageToggleLabel(isHindi),
        selected = isHindi,
        onClick = onToggle,
        leadingIcon = Icons.Default.Translate,
        modifier = modifier.testTag("phase10_lang_toggle_chip")
    )
}

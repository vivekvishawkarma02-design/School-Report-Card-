package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.designsystem.AdaptiveTitleText
import com.example.ui.designsystem.GlassCard
import com.example.ui.theme.AppTheme
import com.example.ui.theme.AppearanceSettings

/**
 * Settings > Appearance card containing ONLY two switches:
 * 1. Dark mode (On / Off)
 * 2. Liquid glass (On / Off)
 */
@Composable
fun AppearanceSettingsCard(
    settings: AppearanceSettings,
    onDarkModeChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    isHindi: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    val spacing = AppTheme.spacing

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_appearance_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm)
        ) {
            Icon(
                imageVector = Icons.Default.Palette,
                contentDescription = null,
                tint = colors.primaryAccent
            )
            AdaptiveTitleText(
                text = if (isHindi) "दिखावट" else "Appearance",
                style = MaterialTheme.typography.titleMedium,
                color = colors.primaryAccent,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        AppearanceToggleRow(
            title = if (isHindi) "डार्क मोड" else "Dark mode",
            helperText = if (isHindi) {
                "कम रोशनी में आराम से पढ़ने के लिए डार्क रंग"
            } else {
                "Dark colours for comfortable low-light reading"
            },
            checked = settings.darkMode,
            onCheckedChange = onDarkModeChange,
            switchTag = "appearance_dark_mode_switch"
        )

        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))

        val liquidGlassHelper = when {
            !settings.isBlurSupportedByDevice && isHindi ->
                "बिना ब्लर के पारदर्शी सतह; बंद पर ठोस सतह"
            !settings.isBlurSupportedByDevice ->
                "Translucent surfaces without blur; off uses solid surfaces"
            isHindi ->
                "पारदर्शी ग्लास सतह; बंद करने पर ठोस सतह"
            else ->
                "Frosted translucent surfaces; off uses solid surfaces"
        }

        AppearanceToggleRow(
            title = if (isHindi) "लिक्विड ग्लास" else "Liquid glass",
            helperText = liquidGlassHelper,
            checked = settings.liquidGlass,
            onCheckedChange = onLiquidGlassChange,
            switchTag = "appearance_liquid_glass_switch"
        )
    }
}

@Composable
private fun AppearanceToggleRow(
    title: String,
    helperText: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(com.example.ui.design.DesignTokens.Spacing.md))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp)
            .testTag(switchTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

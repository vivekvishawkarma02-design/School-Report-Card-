package com.example.ui.designsystem

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.GlassStyleConfig

/**
 * Intensity presets controlling glass tint opacity and visual elevation.
 */
enum class GlassIntensity {
    Subtle,
    Regular,
    Prominent
}

val GlassBlurActiveKey = SemanticsPropertyKey<Boolean>("GlassBlurActive")
val GlassLiquidEnabledKey = SemanticsPropertyKey<Boolean>("GlassLiquidEnabled")

var SemanticsPropertyReceiver.glassBlurActive by GlassBlurActiveKey
var SemanticsPropertyReceiver.glassLiquidEnabled by GlassLiquidEnabledKey

/**
 * Returns true only when Liquid glass is enabled AND the Android platform supports
 * RenderEffect blur (Android 12 / API 31+).
 */
fun isGlassBlurActive(
    glassStyle: GlassStyleConfig,
    sdkInt: Int = Build.VERSION.SDK_INT
): Boolean = GlassCapability.isBlurActive(glassStyle, sdkInt)

/**
 * Ambient neutral + deep-blue/teal gradient backdrop designed to sit softly behind glass surfaces.
 * Always paints an opaque canvas base first so the cold-start launch window drawable
 * (`splash_background`) can NEVER bleed through behind app screens.
 */
@Composable
fun GlassBackdropCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val opaqueCanvasBase = MaterialTheme.colorScheme.background
    val overlayBrush = if (glass.glassEnabled) {
        Brush.linearGradient(
            colors = listOf(
                colors.backdropOrbPrimary.copy(alpha = 0.22f),
                colors.solidSubtleSurface.copy(alpha = 0.65f),
                colors.backdropOrbSecondary.copy(alpha = 0.20f)
            ),
            start = Offset.Zero,
            end = Offset(1200f, 1600f)
        )
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(opaqueCanvasBase)
            .then(
                if (overlayBrush != null) {
                    Modifier.background(overlayBrush)
                } else {
                    Modifier.background(colors.solidSubtleSurface)
                }
            ),
        content = content
    )
}

/**
 * Core translucent "liquid glass" container with automatic solid & API < 31 fallbacks:
 * - Renders ONE smooth, noise-free tinted surface + gentle top specular sheen + crisp 1dp border
 *   so cards, chips, and pills never exhibit GPU blur quantization speckles or double-border haze.
 * - Liquid glass OFF (or low-RAM default): renders a clean opaque solid surface.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(AppTheme.radii.lg),
    intensity: GlassIntensity = GlassIntensity.Regular,
    tintOverride: Color? = null,
    borderOverride: BorderStroke? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val blurActive = isGlassBlurActive(glass)

    val surfaceFill = tintOverride ?: if (glass.glassEnabled) {
        when (intensity) {
            GlassIntensity.Subtle -> colors.glassTintSubtle
            GlassIntensity.Regular -> colors.glassTint
            GlassIntensity.Prominent -> colors.glassTintElevated
        }
    } else {
        when (intensity) {
            GlassIntensity.Subtle -> colors.solidSubtleSurface
            GlassIntensity.Regular -> colors.solidSurface
            GlassIntensity.Prominent -> colors.solidSurface
        }
    }

    val borderStroke = borderOverride ?: if (glass.glassEnabled) {
        BorderStroke(1.dp, colors.glassBorder)
    } else {
        BorderStroke(1.dp, colors.solidBorder)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .semantics {
                glassBlurActive = blurActive
                glassLiquidEnabled = glass.liquidGlass
            },
        propagateMinConstraints = true
    ) {
        // Single smooth noise-free tint + optional gentle top specular sheen + crisp 1dp rim
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .background(surfaceFill, shape)
                .then(
                    if (glass.glassEnabled && tintOverride == null) {
                        Modifier.background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    colors.glassHighlight.copy(alpha = 0.45f),
                                    Color.Transparent
                                )
                            ),
                            shape = shape
                        )
                    } else {
                        Modifier
                    }
                )
                .border(borderStroke, shape)
        )

        CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
            Box(content = content)
        }
    }
}

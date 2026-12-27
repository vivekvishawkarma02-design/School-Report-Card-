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
 * Smooth, uniform opaque canvas backdrop designed to sit cleanly behind glass and solid surfaces.
 *
 * Always paints a single flat opaque canvas color without low-delta full-screen gradients so
 * Android's Skia/HWUI renderer never introduces 8-bit ordered dithering speckle behind cards or
 * lets the cold-start launch window drawable (`splash_background`) bleed through.
 */
@Composable
fun GlassBackdropCanvas(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val opaqueCanvasBase = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(opaqueCanvasBase),
        content = content
    )
}

/**
 * Core smooth surface container with automatic glass and solid fallback modes:
 * - Renders ONE uniform, noise-free tinted fill + ONE crisp 1dp border so cards, list rows,
 *   chips, and pills render identically with zero GPU blur quantization speckles, zero gradient
 *   dither grain, and zero double-border haze across both glass and solid-fallback paths.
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

    val surfaceFill = tintOverride ?: if (glass.glassEnabled && glass.uiPattern != com.example.domain.SuiteUiPattern.CLEAN_PAPER) {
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

    val strokeWidth = when (glass.uiPattern) {
        com.example.domain.SuiteUiPattern.ROYAL_CAMPUS -> 1.5.dp
        com.example.domain.SuiteUiPattern.CLEAN_PAPER -> 1.25.dp
        com.example.domain.SuiteUiPattern.AURORA_GLASS -> 1.dp
    }
    val borderStroke = borderOverride ?: if (glass.glassEnabled && glass.uiPattern != com.example.domain.SuiteUiPattern.CLEAN_PAPER) {
        BorderStroke(strokeWidth, colors.glassBorder)
    } else {
        BorderStroke(strokeWidth, colors.solidBorder)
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
        // Single uniform noise-free fill + single crisp 1dp border (zero gradient dithering)
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .background(surfaceFill, shape)
                .border(borderStroke, shape)
        )

        CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
            Box(content = content)
        }
    }
}

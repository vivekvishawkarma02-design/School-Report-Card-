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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.GlassStyleConfig
import com.example.ui.theme.architectureCardDecoration
import com.example.ui.theme.cardShapeForArchitecture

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
    shape: Shape = cardShapeForArchitecture(AppTheme.architecture),
    intensity: GlassIntensity = GlassIntensity.Regular,
    tintOverride: Color? = null,
    borderOverride: BorderStroke? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = AppTheme.colors
    val glass = AppTheme.glass
    val arch = AppTheme.architecture
    val palette = AppTheme.palette
    val blurActive = isGlassBlurActive(glass)
    val useGlassLook = glass.glassEnabled && arch.supportsLiquidGlass

    val surfaceFill = tintOverride ?: if (useGlassLook) {
        when (intensity) {
            GlassIntensity.Subtle -> colors.glassTintSubtle
            GlassIntensity.Regular -> colors.glassTint
            GlassIntensity.Prominent -> colors.glassTintElevated
        }
    } else {
        when (intensity) {
            GlassIntensity.Subtle -> palette.subtleSurface
            GlassIntensity.Regular -> palette.surface
            GlassIntensity.Prominent -> palette.surfaceVariant
        }
    }

    val strokeWidth = arch.borderWidthDp.dp
    val borderStroke = borderOverride ?: if (useGlassLook) {
        BorderStroke(strokeWidth, colors.glassBorder)
    } else {
        BorderStroke(strokeWidth, palette.border)
    }
    val applyChrome = tintOverride == null && shape != RectangleShape

    Box(
        modifier = modifier
            .then(if (applyChrome) Modifier.architectureCardDecoration(arch, palette) else Modifier)
            .clip(shape)
            .semantics {
                glassBlurActive = blurActive
                glassLiquidEnabled = glass.liquidGlass
            },
        propagateMinConstraints = true
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(shape)
                .background(surfaceFill, shape)
                .border(borderStroke, shape)
        )

        CompositionLocalProvider(LocalContentColor provides colors.textPrimary) {
            Box(
                propagateMinConstraints = true,
                content = content
            )
        }
    }
}

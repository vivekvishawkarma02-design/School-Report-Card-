package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.SuiteUiPattern

/**
 * Consistent spacing scale on the 4dp grid: 4 / 8 / 12 / 16 / 24 dp.
 */
@Immutable
data class AppSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 28.dp
)

/**
 * Shared corner radii tokens across cards, controls, chips, and sheets.
 */
@Immutable
data class AppRadii(
    val xs: Dp = 6.dp,
    val sm: Dp = 10.dp,
    val md: Dp = 14.dp,
    val lg: Dp = 18.dp,
    val xl: Dp = 24.dp,
    val pill: Dp = 999.dp
)

/**
 * Elevation scale for solid fallbacks and subtle layered depth.
 */
@Immutable
data class AppElevation(
    val none: Dp = 0.dp,
    val subtle: Dp = 1.dp,
    val card: Dp = 3.dp,
    val bar: Dp = 4.dp,
    val overlay: Dp = 8.dp
)

/**
 * Blur radii applied to glass backdrop layers on Android 12+ (API 31+) when Liquid glass is on.
 */
@Immutable
data class AppBlurTokens(
    val none: Dp = 0.dp,
    val subtle: Dp = 12.dp,
    val regular: Dp = 18.dp,
    val prominent: Dp = 24.dp,
    val windowBlurRadiusPx: Int = 36
)

/**
 * Semantic and surface tokens tuned for >= 4.5:1 text contrast on both glass and solid surfaces.
 */
@Immutable
data class AppSemanticColors(
    val isDark: Boolean,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val warningMoneyDue: Color,
    val onWarningMoneyDue: Color,
    val warningMoneyDueContainer: Color,
    val onWarningContainer: Color,
    val negativeAmount: Color,
    val onNegativeAmount: Color,
    val negativeAmountContainer: Color,
    val onNegativeContainer: Color,
    val positiveAmount: Color,
    val positiveAmountContainer: Color,
    val onPositiveContainer: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    val glassTintSubtle: Color,
    val glassTint: Color,
    val glassTintElevated: Color,
    val glassBorder: Color,
    val glassSubtleBorder: Color,
    val glassHighlight: Color,
    val solidSurface: Color,
    val solidSubtleSurface: Color,
    val solidBorder: Color,
    val backdropOrbPrimary: Color,
    val backdropOrbSecondary: Color
) {
    val onSuccessContainer: Color get() = onPositiveContainer
    val onDangerContainer: Color get() = onNegativeContainer
}

/**
 * Resolved glass rendering configuration for the current device & Appearance preference.
 */
@Immutable
data class GlassStyleConfig(
    val liquidGlass: Boolean = true,
    val blurSupportedByDevice: Boolean = true,
    val isLowRamDevice: Boolean = false,
    val uiPattern: SuiteUiPattern = SuiteUiPattern.AURORA_GLASS
) {
    /** True when translucent liquid-glass styling is active. */
    val glassEnabled: Boolean get() = liquidGlass

    /** True only when real RenderEffect/Modifier.blur should be applied on API 31+ with Liquid glass on. */
    val useBackdropBlur: Boolean get() = glassEnabled && blurSupportedByDevice
}

fun lightAppSemanticColors(): AppSemanticColors = AppSemanticColors(
    isDark = false,
    primaryAccent = GlassBrandDeepBlue,
    secondaryAccent = GlassBrandTeal,
    secondaryContainer = GlassBrandTealContainer,
    onSecondaryContainer = GlassOnBrandTealContainer,
    textPrimary = GlassTextPrimaryLight,
    textSecondary = GlassTextSecondaryLight,
    warningMoneyDue = DueWarningTextLight,
    onWarningMoneyDue = DueWarningOnSolidLight,
    warningMoneyDueContainer = DueWarningContainerLight,
    onWarningContainer = DueWarningOnContainerLight,
    negativeAmount = NegativeAmountTextLight,
    onNegativeAmount = NegativeAmountOnSolidLight,
    negativeAmountContainer = NegativeAmountContainerLight,
    onNegativeContainer = NegativeOnContainerLight,
    positiveAmount = PositiveAmountTextLight,
    positiveAmountContainer = PositiveAmountContainerLight,
    onPositiveContainer = PositiveOnContainerLight,
    infoContainer = GlassBrandBlueContainer,
    onInfoContainer = GlassOnBrandBlueContainer,
    glassTintSubtle = GlassTintSubtleLight,
    glassTint = GlassTintLight,
    glassTintElevated = GlassTintElevatedLight,
    glassBorder = GlassBorderLight,
    glassSubtleBorder = GlassHairlineBorderLight,
    glassHighlight = GlassHighlightLight,
    solidSurface = GlassSolidSurfaceLight,
    solidSubtleSurface = GlassSolidSubtleLight,
    solidBorder = GlassOutlineSubtleLight,
    backdropOrbPrimary = GlassOrbPrimaryLight,
    backdropOrbSecondary = GlassOrbSecondaryLight
)

fun darkAppSemanticColors(): AppSemanticColors = AppSemanticColors(
    isDark = true,
    primaryAccent = GlassBrandBlueDark,
    secondaryAccent = GlassBrandTealDark,
    secondaryContainer = GlassBrandTealContainerDark,
    onSecondaryContainer = GlassOnBrandTealContainerDark,
    textPrimary = GlassTextPrimaryDark,
    textSecondary = GlassTextSecondaryDark,
    warningMoneyDue = DueWarningTextDark,
    onWarningMoneyDue = DueWarningOnSolidDark,
    warningMoneyDueContainer = DueWarningContainerDark,
    onWarningContainer = DueWarningOnContainerDark,
    negativeAmount = NegativeAmountTextDark,
    onNegativeAmount = NegativeAmountOnSolidDark,
    negativeAmountContainer = NegativeAmountContainerDark,
    onNegativeContainer = NegativeOnContainerDark,
    positiveAmount = PositiveAmountTextDark,
    positiveAmountContainer = PositiveAmountContainerDark,
    onPositiveContainer = PositiveOnContainerDark,
    infoContainer = GlassBrandBlueContainerDark,
    onInfoContainer = GlassOnBrandBlueContainerDark,
    glassTintSubtle = GlassTintSubtleDark,
    glassTint = GlassTintDark,
    glassTintElevated = GlassTintElevatedDark,
    glassBorder = GlassBorderDark,
    glassSubtleBorder = GlassHairlineBorderDark,
    glassHighlight = GlassHighlightDark,
    solidSurface = GlassSolidSurfaceDark,
    solidSubtleSurface = GlassSolidSubtleDark,
    solidBorder = GlassOutlineSubtleDark,
    backdropOrbPrimary = GlassOrbPrimaryDark,
    backdropOrbSecondary = GlassOrbSecondaryDark
)

fun radiiForPattern(pattern: SuiteUiPattern): AppRadii {
    val spec = architectureSpecFor(pattern)
    return AppRadii(
        xs = (spec.cornerSmallDp / 2).coerceAtLeast(1).dp,
        sm = spec.cornerSmallDp.dp,
        md = spec.cornerMediumDp.dp,
        lg = spec.cornerLargeDp.dp,
        xl = (spec.cornerLargeDp + 6).coerceAtMost(32).dp,
        pill = if (spec.cornerNavDp == 0) 4.dp else 999.dp
    )
}

fun semanticColorsForPattern(dark: Boolean, pattern: SuiteUiPattern): AppSemanticColors {
    val base = if (dark) darkAppSemanticColors() else lightAppSemanticColors()
    val spec = architectureSpecFor(pattern)
    val palette = resolvedArchitecturePalette(spec, dark)
    val glassAlphaSubtle = if (dark) 0.84f else 0.88f
    val glassAlphaSurface = if (dark) 0.90f else 0.94f
    return base.copy(
        primaryAccent = palette.primary,
        secondaryAccent = palette.secondary,
        secondaryContainer = palette.secondaryContainer,
        onSecondaryContainer = palette.onSecondaryContainer,
        textPrimary = palette.textPrimary,
        textSecondary = palette.textSecondary,
        infoContainer = palette.primaryContainer,
        onInfoContainer = palette.onPrimaryContainer,
        glassTintSubtle = if (spec.supportsLiquidGlass) palette.subtleSurface.copy(alpha = glassAlphaSubtle) else palette.subtleSurface,
        glassTint = if (spec.supportsLiquidGlass) palette.surface.copy(alpha = glassAlphaSurface) else palette.surface,
        glassTintElevated = palette.surface,
        solidSurface = palette.surface,
        solidSubtleSurface = palette.subtleSurface,
        glassBorder = palette.border.copy(alpha = 0.55f),
        glassSubtleBorder = palette.border.copy(alpha = 0.35f),
        solidBorder = palette.border
    )
}

val LocalAppSpacing = staticCompositionLocalOf { AppSpacing() }
val LocalAppRadii = staticCompositionLocalOf { AppRadii() }
val LocalAppElevation = staticCompositionLocalOf { AppElevation() }
val LocalAppBlurTokens = staticCompositionLocalOf { AppBlurTokens() }
val LocalAppSemanticColors = staticCompositionLocalOf { lightAppSemanticColors() }
val LocalGlassStyle = staticCompositionLocalOf { GlassStyleConfig() }
val LocalSuiteUiPattern = staticCompositionLocalOf { SuiteUiPattern.AURORA_GLASS }

/**
 * Convenience accessor for all Task D1 design tokens inside any Composable.
 */
object AppTheme {
    val spacing: AppSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalAppSpacing.current

    val radii: AppRadii
        @Composable
        @ReadOnlyComposable
        get() = LocalAppRadii.current

    val elevation: AppElevation
        @Composable
        @ReadOnlyComposable
        get() = LocalAppElevation.current

    val blur: AppBlurTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalAppBlurTokens.current

    val colors: AppSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalAppSemanticColors.current

    val glass: GlassStyleConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassStyle.current

    val motion: MotionConfig
        @Composable
        @ReadOnlyComposable
        get() = LocalMotionConfig.current

    val architecture: ThemeArchitectureSpec
        @Composable
        @ReadOnlyComposable
        get() = LocalThemeArchitecture.current

    val palette: ArchitecturePalette
        @Composable
        @ReadOnlyComposable
        get() = LocalArchitecturePalette.current
}

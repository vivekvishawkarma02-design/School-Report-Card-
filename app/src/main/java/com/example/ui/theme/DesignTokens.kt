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
    val xl: Dp = 24.dp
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

fun radiiForPattern(pattern: SuiteUiPattern): AppRadii = when (pattern) {
    SuiteUiPattern.AURORA_GLASS -> AppRadii()
    SuiteUiPattern.CLEAN_PAPER -> AppRadii(xs = 4.dp, sm = 6.dp, md = 10.dp, lg = 12.dp, xl = 16.dp, pill = 999.dp)
    SuiteUiPattern.ROYAL_CAMPUS -> AppRadii(xs = 6.dp, sm = 8.dp, md = 12.dp, lg = 16.dp, xl = 20.dp, pill = 999.dp)
}

fun semanticColorsForPattern(dark: Boolean, pattern: SuiteUiPattern): AppSemanticColors {
    val base = if (dark) darkAppSemanticColors() else lightAppSemanticColors()
    return when (pattern) {
        SuiteUiPattern.AURORA_GLASS -> base
        SuiteUiPattern.CLEAN_PAPER -> base.copy(
            glassTintSubtle = if (dark) Color(0xFF162032) else Color(0xFFF8FAFC),
            glassTint = if (dark) Color(0xFF0F172A) else Color(0xFFFFFFFF),
            glassTintElevated = if (dark) Color(0xFF1E293B) else Color(0xFFFFFFFF),
            solidSurface = if (dark) Color(0xFF0F172A) else Color(0xFFFFFFFF),
            solidSubtleSurface = if (dark) Color(0xFF162032) else Color(0xFFF8FAFC),
            glassBorder = if (dark) Color(0xFF475569) else Color(0xFF94A3B8),
            solidBorder = if (dark) Color(0xFF475569) else Color(0xFF94A3B8)
        )
        SuiteUiPattern.ROYAL_CAMPUS -> base.copy(
            primaryAccent = if (dark) Color(0xFF7CB2FF) else Color(0xFF15437D),
            glassTintSubtle = if (dark) Color(0xE018223A) else Color(0xEBFDF9EE),
            glassTint = if (dark) Color(0xEC141D33) else Color(0xF5FFFCF3),
            glassTintElevated = if (dark) Color(0xF51A2540) else Color(0xFFFFFDF7),
            solidSurface = if (dark) Color(0xFF141D33) else Color(0xFFFFFCF3),
            solidSubtleSurface = if (dark) Color(0xFF1A2540) else Color(0xFFF8F1DE),
            glassBorder = if (dark) Color(0xFFD9B25F) else Color(0xFFB48228),
            solidBorder = if (dark) Color(0xFFD9B25F) else Color(0xFFB48228)
        )
    }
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
}

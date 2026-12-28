package com.example.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.SuiteUiPattern

private val LightColorScheme = lightColorScheme(
    primary = GlassBrandDeepBlue,
    onPrimary = Color.White,
    primaryContainer = GlassBrandBlueContainer,
    onPrimaryContainer = GlassOnBrandBlueContainer,
    secondary = GlassBrandTeal,
    onSecondary = Color.White,
    secondaryContainer = GlassBrandTealContainer,
    onSecondaryContainer = GlassOnBrandTealContainer,
    tertiary = AcademicGold,
    onTertiary = Color.White,
    tertiaryContainer = AcademicGoldContainer,
    onTertiaryContainer = OnAcademicGoldContainer,
    background = GlassCanvasLight,
    onBackground = GlassTextPrimaryLight,
    surface = GlassSolidSurfaceLight,
    onSurface = GlassTextPrimaryLight,
    surfaceVariant = GlassSolidSubtleLight,
    onSurfaceVariant = GlassTextSecondaryLight,
    outline = GlassOutlineLight,
    outlineVariant = GlassOutlineSubtleLight,
    error = NegativeAmountTextLight,
    onError = NegativeAmountOnSolidLight,
    errorContainer = NegativeAmountContainerLight,
    onErrorContainer = NegativeAmountTextLight
)

private val DarkColorScheme = darkColorScheme(
    primary = GlassBrandBlueDark,
    onPrimary = GlassOnBrandBlueDark,
    primaryContainer = GlassBrandBlueContainerDark,
    onPrimaryContainer = GlassOnBrandBlueContainerDark,
    secondary = GlassBrandTealDark,
    onSecondary = GlassOnBrandTealDark,
    secondaryContainer = GlassBrandTealContainerDark,
    onSecondaryContainer = GlassOnBrandTealContainerDark,
    tertiary = Color(0xFFEBC066),
    onTertiary = Color(0xFF3E2900),
    tertiaryContainer = Color(0xFF593D00),
    onTertiaryContainer = Color(0xFFFFF0CC),
    background = GlassCanvasDark,
    onBackground = GlassTextPrimaryDark,
    surface = GlassSolidSurfaceDark,
    onSurface = GlassTextPrimaryDark,
    surfaceVariant = GlassSolidSubtleDark,
    onSurfaceVariant = GlassTextSecondaryDark,
    outline = GlassOutlineDark,
    outlineVariant = GlassOutlineSubtleDark,
    error = NegativeAmountTextDark,
    onError = NegativeAmountOnSolidDark,
    errorContainer = NegativeAmountContainerDark,
    onErrorContainer = Color(0xFFFFDAD6)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/**
 * Root theme wrapping Material 3 color scheme, typography, shapes, and Task D1 tokens
 * (spacing, radii, blur, semantic colors, glass mode, and reduce-motion settings).
 */
@Composable
fun SchoolAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    liquidGlass: Boolean? = null,
    reduceMotion: Boolean? = null,
    hapticsEnabled: Boolean? = null,
    uiPattern: SuiteUiPattern? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val appearanceController = LocalAppearanceController.current
    val appearanceSettings = appearanceController?.settings?.collectAsState()?.value
    val resolvedDark = darkTheme
    val resolvedPattern = uiPattern ?: appearanceSettings?.uiPattern ?: SuiteUiPattern.AURORA_GLASS

    val capability = remember(context) { DeviceCapabilityDetector.inspectDevice(context) }
    val resolvedLiquidGlass = liquidGlass ?: capability.defaultLiquidGlass
    val glassStyle = remember(resolvedLiquidGlass, capability, resolvedPattern) {
        GlassStyleConfig(
            liquidGlass = resolvedLiquidGlass,
            blurSupportedByDevice = capability.blurSupportedByDevice,
            isLowRamDevice = capability.isLowRamDevice,
            uiPattern = resolvedPattern
        )
    }

    val resolvedHaptics = hapticsEnabled ?: appearanceSettings?.vibrationFeedback ?: true
    val resolvedRadii = remember(resolvedPattern) { radiiForPattern(resolvedPattern) }
    val patternShapes = remember(resolvedRadii) {
        Shapes(
            small = RoundedCornerShape(resolvedRadii.sm),
            medium = RoundedCornerShape(resolvedRadii.md),
            large = RoundedCornerShape(resolvedRadii.lg),
            extraLarge = RoundedCornerShape(resolvedRadii.xl)
        )
    }

    val semanticColors = remember(resolvedDark, resolvedPattern) {
        semanticColorsForPattern(resolvedDark, resolvedPattern)
    }
    val motionConfig = rememberMotionConfig(
        overrideReduceMotion = reduceMotion,
        isLowRamDevice = capability.isLowRamDevice
    )
    val baseScheme = if (resolvedDark) DarkColorScheme else LightColorScheme
    val colorScheme = remember(baseScheme, resolvedDark, resolvedPattern) {
        when (resolvedPattern) {
            SuiteUiPattern.AURORA_GLASS -> baseScheme
            SuiteUiPattern.CLEAN_PAPER -> if (resolvedDark) {
                baseScheme.copy(
                    background = baseScheme.surface,
                    surfaceVariant = baseScheme.surfaceContainerHigh
                )
            } else {
                baseScheme.copy(
                    background = Color.White,
                    surface = Color.White,
                    surfaceVariant = GlassSolidSubtleLight,
                    outlineVariant = GlassOutlineLight
                )
            }
            SuiteUiPattern.ROYAL_CAMPUS -> baseScheme.copy(
                background = baseScheme.primaryContainer.copy(alpha = if (resolvedDark) 0.16f else 0.12f),
                surfaceVariant = baseScheme.primaryContainer.copy(alpha = if (resolvedDark) 0.34f else 0.24f),
                outlineVariant = baseScheme.primary.copy(alpha = 0.28f)
            )
        }
    }

    CompositionLocalProvider(
        LocalAppSpacing provides AppSpacing(),
        LocalAppRadii provides resolvedRadii,
        LocalAppElevation provides AppElevation(),
        LocalAppBlurTokens provides AppBlurTokens(),
        LocalAppSemanticColors provides semanticColors,
        LocalGlassStyle provides glassStyle,
        LocalSuiteUiPattern provides resolvedPattern,
        LocalMotionConfig provides motionConfig,
        com.example.ui.design.LocalIsLowRamDevice provides capability.isLowRamDevice,
        com.example.ui.design.LocalHapticsEnabled provides resolvedHaptics
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = patternShapes
        ) {
            CompositionLocalProvider(LocalIndication provides CalmFlatPressIndication) {
                content()
            }
        }
    }
}

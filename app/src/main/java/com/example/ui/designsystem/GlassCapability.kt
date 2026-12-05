package com.example.ui.designsystem

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import com.example.ui.theme.AppTheme
import com.example.ui.theme.DeviceCapabilityDetector
import com.example.ui.theme.DeviceCapabilitySnapshot
import com.example.ui.theme.GlassStyleConfig

/**
 * Shared capability snapshot for Apple-like liquid-glass surfaces (Task N6F-1 & N6F-2).
 *
 * - High-capability phones (Android 12+ / API 31+ `RenderEffect` support, sufficient RAM >= ~2 GB,
 *   and user preference enabled): renders translucent liquid glass with backdrop blur, specular
 *   top highlight, and subtle rim border.
 * - Low-capability or older phones (API < 31, low-RAM device, or user turned Liquid glass off):
 *   renders the exact same layout with high-contrast solid light/dark surfaces and zero blur cost.
 */
@Immutable
data class GlassCapabilityState(
    val liquidGlassEnabled: Boolean,
    val backdropBlurActive: Boolean,
    val blurSupportedByDevice: Boolean,
    val isLowRamDevice: Boolean
)

object GlassCapability {
    const val MIN_CAPABLE_RAM_BYTES: Long = 2_000_000_000L

    /**
     * Pure capability check usable in both Compose and JVM unit tests.
     */
    fun isBlurActive(
        glassStyle: GlassStyleConfig,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): Boolean {
        return glassStyle.glassEnabled &&
            glassStyle.blurSupportedByDevice &&
            sdkInt >= Build.VERSION_CODES.S
    }

    /**
     * Evaluates full [GlassCapabilityState] from the active theme [GlassStyleConfig].
     */
    fun evaluate(
        glassStyle: GlassStyleConfig,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): GlassCapabilityState {
        val blurActive = isBlurActive(glassStyle, sdkInt)
        return GlassCapabilityState(
            liquidGlassEnabled = glassStyle.glassEnabled,
            backdropBlurActive = blurActive,
            blurSupportedByDevice = glassStyle.blurSupportedByDevice && sdkInt >= Build.VERSION_CODES.S,
            isLowRamDevice = glassStyle.isLowRamDevice
        )
    }

    /**
     * Evaluates raw hardware/OS parameters directly (for unit tests and startup detection).
     */
    fun evaluateHardware(
        sdkInt: Int = Build.VERSION.SDK_INT,
        isLowRamFlag: Boolean = false,
        totalMemoryBytes: Long = 0L,
        userLiquidGlassEnabled: Boolean? = null
    ): GlassCapabilityState {
        val lowRam = isLowRamFlag || (totalMemoryBytes in 1L until MIN_CAPABLE_RAM_BYTES)
        val blurApiSupported = sdkInt >= Build.VERSION_CODES.S
        val defaultGlass = blurApiSupported && !lowRam
        val resolvedGlass = (userLiquidGlassEnabled ?: defaultGlass) && !lowRam
        val blurActive = resolvedGlass && blurApiSupported && !lowRam
        return GlassCapabilityState(
            liquidGlassEnabled = resolvedGlass,
            backdropBlurActive = blurActive,
            blurSupportedByDevice = blurApiSupported,
            isLowRamDevice = lowRam
        )
    }

    /**
     * Inspects the host Android device via [DeviceCapabilityDetector].
     */
    fun inspectDevice(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): DeviceCapabilitySnapshot = DeviceCapabilityDetector.inspectDevice(context, sdkInt)

    /**
     * Composable helper returning the current [GlassCapabilityState] for N6F-1 banners/dialogs/loaders
     * and N6F-2 floating navigation pill.
     */
    @Composable
    fun current(sdkInt: Int = Build.VERSION.SDK_INT): GlassCapabilityState {
        val glass = AppTheme.glass
        return remember(glass, sdkInt) {
            evaluate(glassStyle = glass, sdkInt = sdkInt)
        }
    }
}

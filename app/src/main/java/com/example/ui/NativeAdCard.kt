package com.example.ui

import android.graphics.drawable.Drawable
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.ads.AdDiagnosticsStore
import com.example.ads.NativeAdDisplayAssets
import com.example.ads.NativeAdPool
import com.example.ads.toDisplayAssets
import com.example.domain.AdFormat
import com.example.domain.AdUnitIdsConfig
import com.example.domain.NativeAdPlacementPolicy
import com.example.ui.designsystem.StatusChip
import com.example.ui.designsystem.StatusMessageTone
import com.example.ui.theme.AppTheme
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

/**
 * Remembers a [NativeAdPool] scoped to the hosting browse-only list screen, triggers loading
 * only when eligible + consented, and destroys all loaded NativeAd instances on dispose.
 */
@Composable
fun rememberNativeAdPool(
    listKey: String,
    targetCount: Int,
    eligible: Boolean,
    canRequestAds: Boolean,
    unitIds: AdUnitIdsConfig
): List<NativeAd> {
    val context = LocalContext.current
    val pool = remember(context, listKey, unitIds.nativeId) {
        NativeAdPool(context = context, unitIds = unitIds, listKey = listKey)
    }
    DisposableEffect(pool) {
        onDispose { pool.destroy() }
    }
    LaunchedEffect(pool, targetCount, eligible, canRequestAds) {
        pool.loadIfNeeded(
            targetCount = targetCount.coerceIn(0, NativeAdPlacementPolicy.MAX_ADS_PER_LIST),
            eligible = eligible,
            canRequestAds = canRequestAds
        )
    }
    val ads by pool.ads.collectAsStateWithLifecycle()
    return ads
}

/**
 * Visually distinct in-list Native Advanced ad card built in Compose using Material 3 theme colour roles.
 * - Prominent "Ad / विज्ञापन" badge so it is never mistaken for a student or fee row.
 * - Wraps content inside [NativeAdView] in live runtime so Google Mobile Ads SDK registers clicks & impressions.
 * - Supports pure Compose rendering via [assetsOverride] in Robolectric tests.
 */
@Composable
fun NativeListAdCard(
    nativeAd: NativeAd?,
    isHindi: Boolean,
    modifier: Modifier = Modifier,
    assetsOverride: NativeAdDisplayAssets? = null,
    testTag: String = "native_list_ad_card"
) {
    val assets = assetsOverride ?: nativeAd?.toDisplayAssets() ?: return
    if (assets.headline.isBlank()) return

    if (nativeAd != null && assetsOverride == null) {
        val parentComposition = rememberCompositionContext()
        AndroidView(
            modifier = modifier
                .fillMaxWidth()
                .testTag(testTag),
            factory = { ctx ->
                NativeAdView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    val composeView = ComposeView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        setParentCompositionContext(parentComposition)
                        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                    }
                    addView(composeView)
                    headlineView = composeView
                    callToActionView = composeView
                    tag = composeView
                }
            },
            update = { adView ->
                val composeView = adView.tag as? ComposeView
                composeView?.setContent {
                    NativeAdCardTemplate(
                        assets = assets,
                        isHindi = isHindi,
                        nativeAd = nativeAd,
                        testTag = "${testTag}_content"
                    )
                }
                runCatching { adView.setNativeAd(nativeAd) }
            }
        )
    } else {
        NativeAdCardTemplate(
            assets = assets,
            isHindi = isHindi,
            nativeAd = null,
            modifier = modifier.testTag(testTag),
            testTag = "${testTag}_content"
        )
    }
}

@Composable
internal fun NativeAdCardTemplate(
    assets: NativeAdDisplayAssets,
    isHindi: Boolean,
    nativeAd: NativeAd?,
    modifier: Modifier = Modifier,
    testTag: String = "native_ad_card_content"
) {
    val colors = AppTheme.colors
    val colorScheme = MaterialTheme.colorScheme
    val adBadgeText = if (isHindi) "विज्ञापन" else "Ad"
    val sponsoredLabel = if (isHindi) "प्रायोजित" else "Sponsored"
    val iconBitmap = remember(assets.iconDrawable) {
        drawableToImageBitmapOrNull(assets.iconDrawable)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "$adBadgeText: ${assets.headline}"
            }
            .testTag(testTag),
        shape = RoundedCornerShape(com.example.ui.design.DesignTokens.Radius.button),
        color = colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.solidBorder),
        tonalElevation = com.example.ui.design.DesignTokens.Elevation.flat
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusChip(
                    text = adBadgeText,
                    tone = StatusMessageTone.INFO,
                    modifier = Modifier.testTag("${testTag}_badge")
                )
                Text(
                    text = assets.advertiser?.takeIf { it.isNotBlank() } ?: sponsoredLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(AppTheme.radii.sm))
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = assets.headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("${testTag}_headline")
                    )
                    if (!assets.body.isNullOrBlank()) {
                        Text(
                            text = assets.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("${testTag}_body")
                        )
                    }
                }
            }

            if (nativeAd != null && assets.mediaContent != null) {
                AndroidView(
                    factory = { ctx ->
                        MediaView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            )
                            mediaContent = assets.mediaContent
                        }
                    },
                    update = { mv -> mv.mediaContent = assets.mediaContent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(AppTheme.radii.sm))
                        .testTag("${testTag}_media")
                )
            } else if (assets.hasMediaPlaceholder) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(AppTheme.radii.sm))
                        .background(colorScheme.surfaceContainerHighest)
                        .testTag("${testTag}_media"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = adBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary
                    )
                }
            }

            if (!assets.callToAction.isNullOrBlank()) {
                Button(
                    onClick = { /* NativeAdView handles SDK ad click dispatch */ },
                    enabled = true,
                    shape = RoundedCornerShape(AppTheme.radii.sm),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_cta")
                ) {
                    Text(
                        text = assets.callToAction,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun drawableToImageBitmapOrNull(drawable: Drawable?) = try {
    drawable?.toBitmap(width = 96, height = 96)?.asImageBitmap()
} catch (_: Throwable) {
    null
}

/**
 * Debug-only per-format ad diagnostics block shown in Settings -> About/Diagnostics.
 * Strictly compiled/rendered ONLY in BuildConfig.DEBUG builds (zero visibility in release).
 */
@Composable
fun DebugAdsDiagnosticsSection(
    isHindi: Boolean,
    modifier: Modifier = Modifier
) {
    if (!BuildConfig.DEBUG) return

    val diagnostics by AdDiagnosticsStore.diagnostics.collectAsStateWithLifecycle()
    val colors = AppTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("debug_ads_diagnostics_section"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(color = colors.solidBorder.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (isHindi) {
                "विज्ञापन डायग्नोस्टिक्स (केवल Debug)"
            } else {
                "Ad Diagnostics (Debug Only)"
            },
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        listOf(
            AdFormat.BANNER,
            AdFormat.INTERSTITIAL,
            AdFormat.APP_OPEN,
            AdFormat.NATIVE
        ).forEach { fmt ->
            val snap = diagnostics[fmt]
            val line = "${fmt.displayName}: ${snap?.formatStatusLine() ?: "HIDDEN (IDLE)"}"
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("debug_ad_diag_${fmt.name.lowercase()}")
            )
        }
    }
}

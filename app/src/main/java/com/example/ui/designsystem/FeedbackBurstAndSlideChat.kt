package com.example.ui.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FeedbackEffectSpec
import com.example.domain.FeedbackEmotion
import com.example.domain.FeedbackParticleStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.example.domain.i18n.suiteUiStr

/**
 * Smooth celebration burst / farewell falling particle overlay.
 * Solid primitive shapes only — respects reduce-motion and avoids heavy allocations.
 */
@Composable
fun FeedbackBurstOverlay(
    effect: FeedbackEffectSpec?,
    isHindi: Boolean,
    reduceMotion: Boolean = false,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = remember(effect?.id) { Animatable(0f) }
    LaunchedEffect(effect?.id) {
        if (effect != null) {
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 450 else effect.durationMs,
                    easing = FastOutSlowInEasing
                )
            )
            onFinished()
        }
    }
    if (effect == null) return

    val p = progress.value
    val fade = (1f - ((p - 0.72f).coerceAtLeast(0f) / 0.28f)).coerceIn(0f, 1f)
    val c1 = Color(effect.primaryColorHex)
    val c2 = Color(effect.accentColorHex)

    Box(modifier = modifier.fillMaxSize()) {
        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val count = effect.particleCount.coerceIn(8, 56)
                val cx = size.width * 0.5f
                val isFalling = effect.emotion == FeedbackEmotion.FAREWELL_SAD ||
                    effect.particleStyle == FeedbackParticleStyle.RAINDROPS ||
                    effect.particleStyle == FeedbackParticleStyle.FALLING_LEAVES

                for (i in 0 until count) {
                    val seed = (i * 137.5f)
                    val color = if (i % 2 == 0) c1.copy(alpha = fade * 0.9f) else c2.copy(alpha = fade * 0.85f)
                    if (isFalling) {
                        val x = ((seed % 100f) / 100f) * size.width + sin(p * 4f + i) * 18f
                        val y = (size.height * 0.08f) + p * size.height * (0.45f + (i % 5) * 0.08f)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, y),
                            size = Size(if (effect.particleStyle == FeedbackParticleStyle.RAINDROPS) 5f else 14f, if (effect.particleStyle == FeedbackParticleStyle.RAINDROPS) 18f else 8f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    } else {
                        val angle = ((i.toFloat() / count) * 2f * PI.toFloat()) + (i % 3) * 0.12f
                        val dist = p * size.minDimension * (0.18f + (i % 7) * 0.045f)
                        val x = cx + cos(angle) * dist
                        val y = size.height * 0.24f + sin(angle) * dist + p * p * 140f
                        val r = (10f - p * 4f).coerceAtLeast(3f)
                        if (effect.particleStyle == FeedbackParticleStyle.CONFETTI) {
                            drawRoundRect(color, Offset(x, y), Size(r * 1.4f, r * 0.9f), CornerRadius(3f, 3f))
                        } else {
                            drawCircle(color = color, radius = r, center = Offset(x, y))
                        }
                    }
                }
            }
        }

        val burstTextColor = if (c1.luminance() > 0.5f) com.example.ui.theme.AppTheme.colors.textPrimary else Color.White
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = c1.copy(alpha = 0.95f * fade),
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 24.dp, end = 24.dp)
        ) {
            Text(
                text = suiteUiStr(isHindi, effect.labelHi, effect.labelEn),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = burstTextColor,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * Animated right-edge Sliding Chat Drawer used across Main, Parent, and Transport apps.
 */
@Composable
fun SlideChatDrawerOverlay(
    visible: Boolean,
    title: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val reduce = com.example.ui.theme.LocalMotionConfig.current.reduceMotion
    androidx.activity.compose.BackHandler(enabled = visible, onBack = onDismiss)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduce) 0 else 180)),
        exit = fadeOut(tween(if (reduce) 0 else 180))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f))
                .clickable(onClick = onDismiss)
        )
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(if (reduce) 0 else 240)) { fullWidth -> fullWidth },
            exit = slideOutHorizontally(tween(if (reduce) 0 else 200)) { fullWidth -> fullWidth }
        ) {
            GlassSurface(
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                intensity = GlassIntensity.Prominent,
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.88f)
                    .widthIn(max = 420.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = suiteUiStr(isHindi, "बंद करें", "Close")
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                        if (visible) content()
                    }
                }
            }
        }
    }
}

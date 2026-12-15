package com.example.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMotionConfig
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
private val IST_DD_MMM_YYYY: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

/**
 * Circular flat progress ring for attendance percentages and summary KPIs.
 * Uses solid flat strokes (no gradients or blurs) and respects reduced-motion
 * and low-RAM settings.
 */
@Composable
fun ProgressRing(
    progress: Float,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    strokeWidth: Dp = 7.dp,
    tone: StatusTone = StatusTone.INFO,
    subLabel: String? = null,
    description: String? = null,
    isHindi: Boolean = false
) {
    val clampedTarget = progress.coerceIn(0f, 1f)
    val motion = LocalMotionConfig.current
    val isLowRam = LocalIsLowRamDevice.current || motion.isLowRamDevice
    val animate = !motion.reduceMotion && !isLowRam
    val animatedProgress = remember(clampedTarget, animate) {
        Animatable(if (animate) 0f else clampedTarget)
    }

    LaunchedEffect(clampedTarget, animate) {
        if (animate) {
            animatedProgress.animateTo(
                targetValue = clampedTarget,
                animationSpec = tween(
                    durationMillis = DesignTokens.Motion.COUNT_UP_MS,
                    easing = DesignTokens.Motion.standardEasing
                )
            )
        } else {
            animatedProgress.snapTo(clampedTarget)
        }
    }

    val toneColors = semanticColorsFor(tone)
    val trackColor = toneColors.container
    val indicatorColor = toneColors.solid
    val semanticsText = description ?: buildString {
        append(label)
        if (!subLabel.isNullOrBlank()) {
            append(", ")
            append(subLabel)
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = semanticsText
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(
                width = (this.size.width - strokePx).coerceAtLeast(1f),
                height = (this.size.height - strokePx).coerceAtLeast(1f)
            )
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            val sweep = 360f * animatedProgress.value.coerceIn(0f, 1f)
            if (sweep > 0f) {
                drawArc(
                    color = indicatorColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = DesignTokens.Type.scaledTextStyle(
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    isHindi = isHindi
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
            if (!subLabel.isNullOrBlank()) {
                Text(
                    text = subLabel,
                    style = DesignTokens.Type.scaledTextStyle(
                        MaterialTheme.typography.labelSmall,
                        isHindi = isHindi
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Counts an integer summary metric up over [DesignTokens.Motion.COUNT_UP_MS] (600 ms).
 * Returns [target] immediately when reduced motion or low-RAM mode is active.
 */
@Composable
fun rememberAnimatedCountUp(
    target: Int,
    key: Any = Unit
): Int {
    val motion = LocalMotionConfig.current
    val isLowRam = LocalIsLowRamDevice.current || motion.isLowRamDevice
    val shouldAnimate = !motion.reduceMotion && !isLowRam
    var displayValue by remember(key) { mutableIntStateOf(target) }
    val animatable = remember(key) { Animatable(if (shouldAnimate) 0f else target.toFloat()) }

    LaunchedEffect(target, key, shouldAnimate) {
        if (!shouldAnimate) {
            animatable.snapTo(target.toFloat())
            displayValue = target
        } else {
            animatable.animateTo(
                targetValue = target.toFloat(),
                animationSpec = tween(
                    durationMillis = DesignTokens.Motion.COUNT_UP_MS,
                    easing = DesignTokens.Motion.standardEasing
                )
            ) {
                displayValue = value.roundToInt()
            }
            displayValue = target
        }
    }
    return if (!shouldAnimate) target else displayValue
}

/**
 * Formats integer rupee amounts using Indian 2-2-3 digit grouping, e.g.
 * `0` -> `₹0`, `125000` -> `₹1,25,000`, `-2500` -> `-₹2,500`.
 */
fun formatIndianRupees(amount: Int, showPlusSign: Boolean = false): String =
    formatIndianRupees(amount.toLong(), showPlusSign = showPlusSign)

/**
 * Formats rupee amounts using Indian 2-2-3 digit grouping, e.g.
 * `0L` -> `₹0`, `125000L` -> `₹1,25,000`, `-2500L` -> `-₹2,500`.
 */
fun formatIndianRupees(amount: Long, showPlusSign: Boolean = false): String {
    val sign = when {
        amount < 0L -> "-"
        showPlusSign && amount > 0L -> "+"
        else -> ""
    }
    val digits = if (amount == Long.MIN_VALUE) {
        "9223372036854775808"
    } else {
        abs(amount).toString()
    }
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        val lastThree = digits.takeLast(3)
        val leading = digits.dropLast(3)
        val leadingGrouped = leading.reversed().chunked(2).joinToString(",").reversed()
        "$leadingGrouped,$lastThree"
    }
    return "${sign}₹$grouped"
}

/**
 * Formats an ISO-8601 date (`YYYY-MM-DD`) in IST style `DD MMM YYYY` (e.g. `14 Dec 2026`).
 * Accepts `YYYY-MM-DD` or `DD-MM-YYYY` or `DD/MM/YYYY`, returning trimmed input if unparseable.
 */
fun formatIstDateDdMmmYyyy(rawDate: String): String {
    val trimmed = rawDate.trim()
    if (trimmed.isBlank()) return ""
    val parsed = runCatching {
        when {
            Regex("\\d{4}-\\d{2}-\\d{2}").matches(trimmed) -> LocalDate.parse(trimmed)
            Regex("\\d{4}-\\d{1,2}-\\d{1,2}").matches(trimmed) -> {
                val p = trimmed.split('-')
                LocalDate.of(p[0].toInt(), p[1].toInt(), p[2].toInt())
            }
            Regex("\\d{2}-\\d{2}-\\d{4}").matches(trimmed) -> {
                val p = trimmed.split('-')
                LocalDate.of(p[2].toInt(), p[1].toInt(), p[0].toInt())
            }
            Regex("\\d{2}/\\d{2}/\\d{4}").matches(trimmed) -> {
                val p = trimmed.split('/')
                LocalDate.of(p[2].toInt(), p[1].toInt(), p[0].toInt())
            }
            else -> null
        }
    }.getOrNull() ?: return trimmed
    return parsed.atStartOfDay(IST_ZONE).format(IST_DD_MMM_YYYY)
}

/**
 * Formats an epoch millisecond timestamp in `Asia/Kolkata` (IST) as `DD MMM YYYY`.
 */
fun formatIstDateDdMmmYyyy(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return Instant.ofEpochMilli(epochMs).atZone(IST_ZONE).toLocalDate().format(IST_DD_MMM_YYYY)
}

/**
 * Formats an ISO-8601 date (`YYYY-MM-DD`) in `Asia/Kolkata` in the selected language ONLY
 * (`"15 दिसंबर 2026"` in Hindi or `"15 Dec 2026"` in English).
 */
fun formatIstDateLocalized(rawDate: String, isHindi: Boolean): String =
    formatIsoDateForFormDisplay(rawDate, isHindi)

/**
 * Formats a `YYYY-MM` year-month code in the selected language ONLY
 * (`"दिसंबर 2026"` in Hindi or `"Dec 2026"` in English).
 */
fun formatIstMonthYear(yearMonth: String, isHindi: Boolean): String {
    val clean = yearMonth.trim()
    val match = Regex("^(\\d{4})-(\\d{1,2})$").matchEntire(clean) ?: return clean
    val year = match.groupValues[1]
    val monthIdx = (match.groupValues[2].toIntOrNull() ?: return clean) - 1
    if (monthIdx !in 0..11) return clean
    val hiMonths = arrayOf(
        "जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून",
        "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर"
    )
    val enMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    return "${if (isHindi) hiMonths[monthIdx] else enMonths[monthIdx]} $year"
}

/**
 * Formats an epoch millisecond timestamp in `Asia/Kolkata` (IST) as a 12-hour time string
 * (`"02:35 PM"` in English; `"दोपहर 2:35"` in Hindi).
 */
fun formatIstTimeHhMm12h(epochMs: Long, isHindi: Boolean = false): String {
    if (epochMs <= 0L) return ""
    val zoned = Instant.ofEpochMilli(epochMs).atZone(IST_ZONE)
    if (!isHindi) {
        return zoned.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH))
    }
    val hour24 = zoned.hour
    val periodHi = when (hour24) {
        in 4..11 -> "सुबह"
        in 12..15 -> "दोपहर"
        in 16..19 -> "शाम"
        else -> "रात"
    }
    val hour12 = when (val h = hour24 % 12) {
        0 -> 12
        else -> h
    }
    val minute = zoned.minute.toString().padStart(2, '0')
    return "$periodHi $hour12:$minute"
}

/**
 * Formats an epoch millisecond timestamp in `Asia/Kolkata` (IST) as date + 12-hour time
 * (`"15 Dec 2026, 02:35 PM"` in English; `"15 दिसंबर 2026, दोपहर 2:35"` in Hindi).
 */
fun formatIstDateTime(epochMs: Long, isHindi: Boolean = false): String {
    if (epochMs <= 0L) return ""
    val zoned = Instant.ofEpochMilli(epochMs).atZone(IST_ZONE)
    val isoDate = zoned.toLocalDate().toString()
    val dateLabel = formatIsoDateForFormDisplay(isoDate, isHindi)
    val timeLabel = formatIstTimeHhMm12h(epochMs, isHindi)
    return "$dateLabel, $timeLabel"
}


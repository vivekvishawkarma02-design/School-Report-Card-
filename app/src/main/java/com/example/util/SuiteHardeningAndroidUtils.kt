package com.example.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.domain.SuiteHardeningRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/**
 * Debounces rapid search-box typing by [delayMs] when [enabled] is true so expensive list
 * filters don't recompute on every keystroke, while clearing (`""`) resolves immediately.
 * When [enabled] is false, passes [rawQuery] straight through unchanged.
 */
@Composable
fun rememberDebouncedSearchQuery(
    rawQuery: String,
    enabled: Boolean,
    delayMs: Long = 260L
): String {
    if (!enabled || rawQuery.isBlank()) {
        return rawQuery
    }
    var debounced by remember { mutableStateOf(rawQuery) }
    LaunchedEffect(rawQuery, enabled, delayMs) {
        delay(delayMs.coerceIn(50L, 1000L))
        debounced = rawQuery
    }
    return debounced
}

/**
 * Wraps an async network/PDF/sync task in a bounded timeout ([timeoutMs]) and records
 * non-PII execution timing into [SuiteHardeningRuntime.latencyTracker] for p50/p95 monitoring.
 */
suspend fun <T> withSafeOperationTimeout(
    operationName: String,
    timeoutMs: Long = 15_000L,
    block: suspend () -> T
): Result<T> {
    val startNs = System.nanoTime()
    return try {
        val value = withTimeout(timeoutMs.coerceAtLeast(1_000L)) {
            block()
        }
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        SuiteHardeningRuntime.latencyTracker.recordDurationMs(operationName, elapsedMs)
        Result.success(value)
    } catch (t: TimeoutCancellationException) {
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        SuiteHardeningRuntime.latencyTracker.recordDurationMs("${operationName}_timeout", elapsedMs)
        CrashReporter.recordNonFatal(t, operationName.take(32))
        Result.failure(t)
    } catch (c: CancellationException) {
        throw c
    } catch (t: Throwable) {
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        SuiteHardeningRuntime.latencyTracker.recordDurationMs("${operationName}_err", elapsedMs)
        CrashReporter.recordNonFatal(t, operationName.take(32))
        Result.failure(t)
    }
}

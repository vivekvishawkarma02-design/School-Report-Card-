package com.example.domain

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

/**
 * Prevents accidental rapid double-taps or duplicate submissions (idempotency + client throttle)
 * for fee collection, receipt generation, and heavy exports.
 */
class ActionIdempotencyGuard(
    private val defaultCooldownMs: Long = 1500L,
    private val nowProvider: () -> Long = System::currentTimeMillis
) {
    private data class LockState(val inFlight: Boolean, val lastAcceptedMs: Long)

    private val entries = ConcurrentHashMap<String, LockState>()

    /**
     * Attempts to acquire execution permission for [actionKey].
     * Returns `true` if allowed, `false` if an identical action is already running or within cooldown.
     */
    fun tryAcquire(actionKey: String, cooldownMs: Long = defaultCooldownMs): Boolean {
        val key = actionKey.trim()
        if (key.isEmpty()) return true
        val now = nowProvider()
        var granted = false
        entries.compute(key) { _, prev ->
            if (prev != null && (prev.inFlight || (now - prev.lastAcceptedMs) < cooldownMs.coerceAtLeast(0L))) {
                prev
            } else {
                granted = true
                LockState(inFlight = true, lastAcceptedMs = now)
            }
        }
        return granted
    }

    /**
     * Marks an acquired action as finished while retaining [lastAcceptedMs] for cooldown deduping.
     */
    fun markFinished(actionKey: String) {
        val key = actionKey.trim()
        if (key.isEmpty()) return
        entries.computeIfPresent(key) { _, prev ->
            prev.copy(inFlight = false)
        }
    }

    /**
     * Fully clears the key so an explicit user retry after failure can run immediately.
     */
    fun releaseImmediately(actionKey: String) {
        val key = actionKey.trim()
        if (key.isEmpty()) return
        entries.remove(key)
    }
}

data class LatencyStatsSnapshot(
    val operationKey: String,
    val sampleCount: Int,
    val p50Ms: Long,
    val p95Ms: Long,
    val maxMs: Long
)

/**
 * Lightweight thread-safe client latency ring-buffer tracking p50/p95 durations
 * for PDF exports, batch sync, and cold-path operations (zero PII stored).
 */
class ActionLatencyTracker(
    private val maxSamplesPerKey: Int = 100
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun recordDurationMs(operationKey: String, durationMs: Long) {
        val key = operationKey.trim().take(48)
        if (key.isEmpty() || durationMs < 0L) return
        val deque = buckets.getOrPut(key) { ArrayDeque() }
        synchronized(deque) {
            if (deque.size >= maxSamplesPerKey.coerceAtLeast(10)) {
                deque.removeFirst()
            }
            deque.addLast(durationMs)
        }
    }

    fun snapshot(operationKey: String): LatencyStatsSnapshot? {
        val key = operationKey.trim().take(48)
        val deque = buckets[key] ?: return null
        val sorted = synchronized(deque) { deque.sorted() }
        if (sorted.isEmpty()) return null
        return LatencyStatsSnapshot(
            operationKey = key,
            sampleCount = sorted.size,
            p50Ms = percentile(sorted, 50),
            p95Ms = percentile(sorted, 95),
            maxMs = sorted.last()
        )
    }

    fun allSnapshots(): List<LatencyStatsSnapshot> =
        buckets.keys.sorted().mapNotNull { snapshot(it) }

    fun clear() {
        buckets.clear()
    }

    private fun percentile(sorted: List<Long>, p: Int): Long {
        if (sorted.isEmpty()) return 0L
        val idx = (ceil((p / 100.0) * sorted.size).toInt() - 1).coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}

object SuiteHardeningRuntime {
    val actionGuard = ActionIdempotencyGuard()
    val latencyTracker = ActionLatencyTracker()
}

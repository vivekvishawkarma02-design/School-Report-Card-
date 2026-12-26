package com.example

import android.graphics.Bitmap
import com.example.data.cloud.SuiteHardeningFlagPolicy
import com.example.data.cloud.SuiteHardeningFlagValues
import com.example.data.cloud.SuiteHardeningFlags
import com.example.domain.ActionIdempotencyGuard
import com.example.domain.ActionLatencyTracker
import com.example.util.ImageUtils
import com.example.util.withSafeOperationTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SuiteHardening32PtTest {

    @After
    fun tearDown() {
        SuiteHardeningFlags.resetForTest()
    }

    @Test
    fun `flag defaults true with kill-switch and idempotency guard blocks double-tap cleanly`() {
        SuiteHardeningFlags.resetForTest()
        assertTrue(SuiteHardeningFlagPolicy.DEFAULT_SUITE_HARDENING_V1_ENABLED)
        assertTrue(SuiteHardeningFlags.isEnabled())

        SuiteHardeningFlags.setForTest(SuiteHardeningFlagValues(suiteHardeningV1Enabled = false))
        assertFalse(SuiteHardeningFlags.isEnabled())

        SuiteHardeningFlags.setForTest(SuiteHardeningFlagValues(suiteHardeningV1Enabled = true))
        assertTrue(SuiteHardeningFlags.isEnabled())

        var clockMs = 10_000L
        val guard = ActionIdempotencyGuard(defaultCooldownMs = 1500L) { clockMs }

        assertTrue(guard.tryAcquire("fee_collect_stu_1"))
        // Double tap while still in-flight -> blocked
        assertFalse(guard.tryAcquire("fee_collect_stu_1"))
        guard.markFinished("fee_collect_stu_1")
        // Tap within cooldown window -> blocked
        clockMs += 600L
        assertFalse(guard.tryAcquire("fee_collect_stu_1"))
        // Distinct key allowed immediately
        assertTrue(guard.tryAcquire("fee_collect_stu_2"))
        guard.markFinished("fee_collect_stu_2")
        // After cooldown elapses -> allowed again
        clockMs += 1000L
        assertTrue(guard.tryAcquire("fee_collect_stu_1"))
    }

    @Test
    fun `ActionLatencyTracker computes p50 and p95 percentiles cleanly`() {
        val tracker = ActionLatencyTracker(maxSamplesPerKey = 100)
        for (ms in 1L..100L) {
            tracker.recordDurationMs("pdf_export", ms)
        }
        val snap = tracker.snapshot("pdf_export")
        assertNotNull(snap)
        val nonNull = requireNotNull(snap)
        assertEquals(100, nonNull.sampleCount)
        assertEquals(50L, nonNull.p50Ms)
        assertEquals(95L, nonNull.p95Ms)
        assertEquals(100L, nonNull.maxMs)
    }

    @Test
    fun `withSafeOperationTimeout fails gracefully on slow operation and encodeBitmap prefers WebP cleanly`() = runBlocking {
        val timedOut = withSafeOperationTimeout(operationName = "slow_sync", timeoutMs = 1_000L) {
            delay(1_500L)
            "ok"
        }
        assertTrue(timedOut.isFailure)

        val ok = withSafeOperationTimeout(operationName = "fast_sync", timeoutMs = 2_000L) {
            delay(20L)
            "done"
        }
        assertEquals("done", ok.getOrNull())

        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val webpB64 = ImageUtils.encodeBitmapToBase64UnderLimit(
            source = bmp,
            maxBytes = ImageUtils.MAX_PROFILE_PHOTO_BYTES_V2,
            initialMaxDimPx = 128,
            preferWebp = true
        )
        assertNotNull(webpB64)
        val decoded = ImageUtils.decodeBase64ToBitmap(webpB64)
        assertNotNull(decoded)
    }
}

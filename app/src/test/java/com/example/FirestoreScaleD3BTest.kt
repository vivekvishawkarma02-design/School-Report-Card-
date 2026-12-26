package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.data.cloud.CollectionQueryLimits
import com.example.data.cloud.FirestoreScaleFlagPolicy
import com.example.data.cloud.FirestoreScaleFlagValues
import com.example.data.cloud.FirestoreScaleFlags
import com.example.util.ImageUtils
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreScaleD3BTest {

    @After
    fun tearDown() {
        FirestoreScaleFlags.resetForTest()
    }

    @Test
    fun `firestore_bounded_v2_enabled defaults false and controls session plus window query keys`() {
        FirestoreScaleFlags.resetForTest()
        assertFalse(FirestoreScaleFlagPolicy.DEFAULT_BOUNDED_V2_ENABLED)
        assertFalse(FirestoreScaleFlags.isBoundedV2Enabled())

        assertEquals(
            "ALL",
            CollectionQueryLimits.resolveStudentSessionQueryKey(
                boundedV2Enabled = false,
                activeSession = "2026-2027"
            )
        )
        assertEquals(
            "ALL",
            CollectionQueryLimits.resolveRollingWindowQueryKey(
                boundedV2Enabled = false,
                prefix = "since_60d",
                cutoffValue = "2026-10-27"
            )
        )

        FirestoreScaleFlags.setForTest(FirestoreScaleFlagValues(boundedV2Enabled = true))
        assertTrue(FirestoreScaleFlags.isBoundedV2Enabled())
        assertEquals(
            "session_2026-2027",
            CollectionQueryLimits.resolveStudentSessionQueryKey(
                boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
                activeSession = " 2026-2027 "
            )
        )
        assertEquals(
            "session_2025-2026",
            CollectionQueryLimits.resolveStudentSessionQueryKey(
                boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
                activeSession = "2025-2026"
            )
        )
        assertEquals(
            "since_60d_2026-10-27",
            CollectionQueryLimits.resolveRollingWindowQueryKey(
                boundedV2Enabled = FirestoreScaleFlags.isBoundedV2Enabled(),
                prefix = "since_60d",
                cutoffValue = "2026-10-27"
            )
        )
    }

    @Test
    fun `rollingDaysAgoIso and rollingMonthsAgoYearMonth handle year boundaries deterministically`() {
        assertEquals("2026-10-27", CollectionQueryLimits.rollingDaysAgoIso(60, "2026-12-26"))
        assertEquals("2025-12-27", CollectionQueryLimits.rollingDaysAgoIso(5, "2026-01-01"))
        assertEquals("2025-06", CollectionQueryLimits.rollingMonthsAgoYearMonth(18, "2026-12"))
        assertEquals("2025-11", CollectionQueryLimits.rollingMonthsAgoYearMonth(2, "2026-01"))
    }

    @Test
    fun `mergePagedById preserves exact sums and prevents double-counting across page boundaries`() {
        data class LedgerSlice(val id: String, val amountRs: Int, val tsMs: Long)

        val liveRecent = listOf(
            LedgerSlice("doc_103", 1500, 3000L),
            LedgerSlice("doc_102", 2200, 2000L) // Edited live in newest page
        )
        val olderPage = listOf(
            LedgerSlice("doc_102", 9999, 2000L), // Stale duplicate across boundary -> live must win
            LedgerSlice("doc_101", 1800, 1000L),
            LedgerSlice("doc_100", 500, 500L)
        )

        val merged = CollectionQueryLimits.mergePagedById(
            liveItems = liveRecent,
            pagedItems = olderPage,
            idSelector = { it.id },
            sortKeySelector = { it.tsMs }
        )

        assertEquals(4, merged.size)
        assertEquals(listOf("doc_103", "doc_102", "doc_101", "doc_100"), merged.map { it.id })
        assertEquals(6000, merged.sumOf { it.amountRs })
    }

    @Test
    fun `encodeBitmapToBase64Under40Kb compresses high-entropy bitmap cleanly to 40KB or less`() {
        val bmp = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint()
        val rng = Random(42)
        for (y in 0 until 640 step 8) {
            for (x in 0 until 640 step 8) {
                paint.color = Color.rgb(rng.nextInt(256), rng.nextInt(256), rng.nextInt(256))
                canvas.drawRect(x.toFloat(), y.toFloat(), (x + 8).toFloat(), (y + 8).toFloat(), paint)
            }
        }

        val encoded = ImageUtils.encodeBitmapToBase64Under40Kb(bmp)
        bmp.recycle()
        assertNotNull(encoded)
        val decodedBytes = ImageUtils.estimateDecodedBytes(encoded)
        assertTrue("Expected > 0 bytes, got $decodedBytes", decodedBytes > 0)
        assertTrue(
            "Expected decoded size <= 40960 bytes (40 KB), got $decodedBytes bytes",
            decodedBytes <= ImageUtils.MAX_PROFILE_PHOTO_BYTES_V2
        )
    }
}

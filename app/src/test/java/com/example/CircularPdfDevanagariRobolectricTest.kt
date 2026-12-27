package com.example

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.cloud.LaunchSuiteFeatureFlags
import com.example.data.cloud.LaunchSuiteFlagValues
import com.example.domain.CircularTemplateKind
import com.example.util.OfficialCircularPdfBundle
import com.example.util.OfficialCircularPdfGenerator
import com.example.util.PdfTypographyAndMoneyHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowWorkingPdfDocument::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CircularPdfDevanagariRobolectricTest {

    @After
    fun tearDown() {
        LaunchSuiteFeatureFlags.resetForTest()
    }

    @Test
    fun `D2 Hindi PDF engine preserves Devanagari matras and conjuncts in Circular wrap and fitText`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val paint = PdfTypographyAndMoneyHelper.paint(ctx, 11f, bold = false, color = Color.BLACK)
        val hindiText = "प्रधानाचार्य द्वारा कक्षाएँ व परीक्षाएँ हेतु विद्यालय सूचना — विद्यार्थियों एवं अभिभावकगण को सूचित किया जाता है।"

        val wrapped = PdfTypographyAndMoneyHelper.wrap(hindiText, paint, maxWidth = 140f)
        assertTrue("Expected multi-line Devanagari wrap, got ${wrapped.size}", wrapped.size >= 2)
        for (line in wrapped) {
            assertFalse("Wrapped Hindi line must never end with virama (halant): '$line'", line.endsWith('\u094D'))
        }

        val fitted = PdfTypographyAndMoneyHelper.fitText("प्रधानाचार्यसत्यापनसूचना", paint, maxWidth = 68f)
        assertTrue(fitted.endsWith("..."))
        val prefix = fitted.removeSuffix("...")
        if (prefix.isNotEmpty()) {
            assertFalse("fitText Hindi prefix must never end with virama", prefix.endsWith('\u094D'))
        }
    }

    @Test
    fun `OfficialCircularPdfGenerator renders Hindi and English A4 PDFs with D2 engine and gates live links`() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val school = SchoolEntity(
            id = 1L,
            name = "Adarsh Vidya Mandir",
            address = "Civil Lines",
            mobile = "9876543210"
        )
        val tpl = CircularTemplateKind.EXAM
        val hindiFile = OfficialCircularPdfGenerator.generate(
            context = ctx,
            bundle = OfficialCircularPdfBundle(
                school = school,
                title = tpl.titleHi,
                body = "${tpl.bodyHi}\nप्रधानाचार्य एवं परीक्षा नियंत्रक द्वारा हस्ताक्षरित।",
                noticeDateIso = "2026-12-26",
                isHindi = true,
                meetingUrl = "http://insecure.example.com"
            )
        )
        assertTrue(hindiFile.exists())
        assertTrue("Generated Hindi Circular PDF must be non-empty", hindiFile.length() > 80L)
        assertTrue(hindiFile.readText().startsWith("%PDF"))

        LaunchSuiteFeatureFlags.setForTest(LaunchSuiteFlagValues(liveClassLinksEnabled = true))
        val enFile = OfficialCircularPdfGenerator.generate(
            context = ctx,
            bundle = OfficialCircularPdfBundle(
                school = school,
                title = tpl.titleEn,
                body = tpl.bodyEn,
                noticeDateIso = "2026-12-26",
                isHindi = false,
                meetingUrl = "https://meet.google.com/abc-defg-hij"
            )
        )
        assertTrue(enFile.exists())
        assertTrue(enFile.length() > 80L)
        assertTrue(enFile.readText().startsWith("%PDF"))

        assertNull(OfficialCircularPdfGenerator.sanitizeOptionalMeetingUrl("http://meet.example.com"))
        assertNull(OfficialCircularPdfGenerator.sanitizeOptionalMeetingUrl("javascript:alert(1)"))
        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            OfficialCircularPdfGenerator.sanitizeOptionalMeetingUrl("  https://meet.google.com/abc-defg-hij ")
        )
    }
}

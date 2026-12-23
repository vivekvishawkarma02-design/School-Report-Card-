package com.example

import android.app.Application
import com.example.domain.ParentInviteSlipBatchSummary
import com.example.domain.ParentInviteSlipFailure
import com.example.domain.ParentInviteSlipItem
import com.example.domain.ParentInviteSlipPlanner
import com.example.util.ParentInviteSlipPdfGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, shadows = [ShadowWorkingPdfDocument::class])
class ParentInviteSlipPdfRobolectricTest {

    private fun slip(
        index: Int,
        childName: String,
        schoolCode: String = "AB123456",
        childCode: String = "WXYZ 2345"
    ) = ParentInviteSlipItem(
        childName = childName,
        classSection = "5-A",
        schoolName = "आदर्श पब्लिक स्कूल",
        schoolAddress = "स्टेशन रोड, वाराणसी",
        schoolCodeDisplay = schoolCode,
        childCodeDisplay = childCode,
        expiresAtMs = 1_798_600_000_000L,
        expiryDateIst = "30 Dec 2026",
        usesLeft = 4,
        maxUses = 4,
        reusedExistingCode = index % 2 == 0
    )

    @Test
    fun computeSlipCells_returns4NonOverlappingA4PortraitRects() {
        val cells = ParentInviteSlipPdfGenerator.computeSlipCells()
        assertEquals(4, cells.size)
        for (cell in cells) {
            assertTrue(cell.left >= 0f && cell.right <= ParentInviteSlipPdfGenerator.PAGE_WIDTH_PT)
            assertTrue(cell.top >= 0f && cell.bottom <= ParentInviteSlipPdfGenerator.PAGE_HEIGHT_PT)
            assertTrue(cell.width > 200f && cell.height > 300f)
        }
        // Check pairwise non-overlap
        for (i in cells.indices) {
            for (j in i + 1 until cells.size) {
                val a = cells[i]
                val b = cells[j]
                val overlaps = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
                assertFalse("Slip cells $i and $j must not overlap", overlaps)
            }
        }
    }

    @Test
    fun generateToStream_devanagariLegacyLongCodeAndSummary_succeeds() {
        val context = RuntimeEnvironment.getApplication()
        val slips = listOf(
            slip(1, "आरव शर्मा", schoolCode = "samplelegacyschool001orgcode", childCode = ParentInviteSlipPlanner.formatChildCode4x4("ABCD2345")),
            slip(2, "अनन्या वर्मा", schoolCode = "samplelegacyschool001orgcode", childCode = ParentInviteSlipPlanner.formatChildCode4x4("EFGH6789")),
            slip(3, "विवान गुप्ता", schoolCode = "samplelegacyschool001orgcode", childCode = ParentInviteSlipPlanner.formatChildCode4x4("JKLM3456")),
            slip(4, "काव्या मिश्रा", schoolCode = "samplelegacyschool001orgcode", childCode = ParentInviteSlipPlanner.formatChildCode4x4("NPQR7892")),
            slip(5, "दिव्यांश सिंह", schoolCode = "samplelegacyschool001orgcode", childCode = ParentInviteSlipPlanner.formatChildCode4x4("STUV4567"))
        )
        val summary = ParentInviteSlipBatchSummary(
            newlyIssuedCount = 3,
            reusedCount = 2,
            skippedAlreadyLinkedCount = 4,
            failures = listOf(
                ParentInviteSlipFailure("प्रतीक यादव", "नेटवर्क त्रुटि", "Network error")
            )
        )

        val out = ByteArrayOutputStream()
        val result = ParentInviteSlipPdfGenerator.generateToStream(
            context = context,
            outputStream = out,
            slips = slips,
            isHindi = true,
            classSectionLabel = "5-A",
            summary = summary,
            generatedAtMs = 1_798_000_000_000L
        )
        assertEquals(5, result.slipCount)
        assertEquals(2, result.slipPageCount)
        assertEquals(1, result.summaryPageCount)
        assertEquals(3, result.totalPageCount)
        val bytes = out.toByteArray()
        val pdfText = String(bytes, Charsets.UTF_8)
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.contains("/MediaBox [0 0 595 842]"))
        assertTrue(pdfText.contains("% pages=3"))
    }

    @Test
    fun strictPerChildIsolation_dataModelHasNoCrossStudentOrSensitiveFields() {
        val declaredFieldNames = ParentInviteSlipItem::class.java.declaredFields
            .map { it.name.lowercase() }
            .toSet()
        val forbidden = listOf("fee", "due", "mark", "score", "roll", "adm", "mobile", "phone", "guardian", "father", "mother", "sibling")
        for (token in forbidden) {
            assertFalse(
                "ParentInviteSlipItem must not contain sensitive/cross-student field matching '$token': $declaredFieldNames",
                declaredFieldNames.any { it.contains(token) }
            )
        }
    }

    @Test
    fun generateToStream_1600Students_400SlipPages_streamsWithoutOom() {
        val context = RuntimeEnvironment.getApplication()
        val slips = (1..1600).map { idx ->
            slip(idx, "छात्र $idx", schoolCode = "K1234567", childCode = "ABCD 2345")
        }
        val summary = ParentInviteSlipBatchSummary(
            newlyIssuedCount = 1200,
            reusedCount = 400
        )
        val out = ByteArrayOutputStream(256 * 1024)
        val result = ParentInviteSlipPdfGenerator.generateToStream(
            context = context,
            outputStream = out,
            slips = slips,
            isHindi = false,
            classSectionLabel = "ALL",
            summary = summary,
            generatedAtMs = 1_798_000_000_000L
        )
        assertEquals(400, result.slipPageCount)
        assertEquals(1, result.summaryPageCount)
        assertEquals(401, result.totalPageCount)
        assertEquals(1600, result.slipCount)
        val pdfText = String(out.toByteArray(), Charsets.UTF_8)
        assertTrue(pdfText.startsWith("%PDF-1.4"))
        assertTrue(pdfText.contains("/MediaBox [0 0 595 842]"))
        assertTrue(pdfText.contains("% pages=401"))
    }
}

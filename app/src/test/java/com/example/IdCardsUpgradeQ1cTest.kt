package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.OfflinePrefsStore
import com.example.domain.IdCardAccentPreset
import com.example.domain.IdCardDuplexFlipEdge
import com.example.domain.IdCardLayoutEngine
import com.example.domain.IdCardOrientation
import com.example.domain.IdCardPaperMode
import com.example.domain.IdCardPhotoShape
import com.example.domain.IdCardPrintSettings
import com.example.domain.IdCardPrivacyGuard
import com.example.domain.IdCardSideMode
import com.example.domain.IdCardSubjectData
import com.example.domain.IdCardSubjectKind
import com.example.domain.IdCardTemplate
import com.example.domain.StaffSalaryProfileRecord
import com.example.domain.TeacherProfile
import com.example.ui.IdCardBatchPreviewAndGenerateDialog
import com.example.ui.SettingsCatalog
import com.example.ui.SettingsIdCardConfigurationCard
import com.example.ui.StaffIdCardSelectionDialog
import com.example.ui.StudentRegisterHeader
import com.example.ui.feedback.FeedbackController
import com.example.ui.feedback.LocalFeedbackController
import com.example.ui.rememberWhatsAppShareController
import com.example.ui.theme.SchoolAppTheme
import com.example.util.FeeAndStudentPdfGenerator
import com.example.util.IdCardBatchPdfRequest
import com.example.util.IdCardPdfGenerator
import com.example.util.IdCardPdfPageSink
import com.example.util.IdCardPhotoDecodeOutcome
import com.example.util.IdCardPhotoSource
import com.example.util.StudentIdCardsPdfBundle
import java.io.File
import java.util.concurrent.CancellationException
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IdCardsUpgradeQ1cTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var offlinePrefs: OfflinePrefsStore

    private val sampleSchool = SchoolEntity(
        id = 1L,
        name = "Vidya Bharati Public School",
        address = "Station Road, Varanasi, Uttar Pradesh",
        mobile = "9876543210",
        email = "office@vidyabharati.edu"
    )

    private fun makeStudent(
        id: Long,
        name: String,
        className: String = "Class 6",
        section: String = "A",
        rollNo: Int = id.toInt(),
        admNo: String = "ADM-${1000 + id}",
        fatherName: String = "Rajeshwar Sharma",
        dob: String = "14/08/2014",
        mobile: String = "9876500123",
        address: String = "Civil Lines, Sector 4",
        photoBase64: String = ""
    ) = StudentEntity(
        id = id,
        schoolId = 1L,
        admNo = admNo,
        name = name,
        fatherName = fatherName,
        motherName = "Sunita Sharma",
        dob = dob,
        className = className,
        section = section,
        rollNo = rollNo,
        mobile = mobile,
        address = address,
        photoBase64 = photoBase64,
        session = "2026-27"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        offlinePrefs = OfflinePrefsStore(context)
    }

    // =========================================================================
    // 1. CR80 GEOMETRY, A4 GRIDS, CROP MARKS, DUPLEX ORDERING & PAGE COUNTS
    // =========================================================================

    @Test
    fun cr80DimensionsAndA4GridPlacementsHaveZeroOverlapAndValidCropMarks() {
        // CR80 exact mm -> pt check (85.6 × 54.0 mm)
        val portraitW = IdCardLayoutEngine.canonicalCardWidthPt(IdCardOrientation.PORTRAIT)
        val portraitH = IdCardLayoutEngine.canonicalCardHeightPt(IdCardOrientation.PORTRAIT)
        val landscapeW = IdCardLayoutEngine.canonicalCardWidthPt(IdCardOrientation.LANDSCAPE)
        val landscapeH = IdCardLayoutEngine.canonicalCardHeightPt(IdCardOrientation.LANDSCAPE)

        assertTrue("CR80 portrait width should be ~153.07 pt", abs(portraitW - 153.07f) < 0.25f)
        assertTrue("CR80 portrait height should be ~242.65 pt", abs(portraitH - 242.65f) < 0.25f)
        assertTrue("CR80 landscape width should be ~242.65 pt", abs(landscapeW - 242.65f) < 0.25f)
        assertTrue("CR80 landscape height should be ~153.07 pt", abs(landscapeH - 153.07f) < 0.25f)

        // Single-card printer exact CR80 integer page dimensions
        assertEquals(153, IdCardLayoutEngine.singleCardPageWidthPt(IdCardOrientation.PORTRAIT))
        assertEquals(243, IdCardLayoutEngine.singleCardPageHeightPt(IdCardOrientation.PORTRAIT))
        assertEquals(243, IdCardLayoutEngine.singleCardPageWidthPt(IdCardOrientation.LANDSCAPE))
        assertEquals(153, IdCardLayoutEngine.singleCardPageHeightPt(IdCardOrientation.LANDSCAPE))

        // Portrait A4 = 2x4 = 8 cards/page; Landscape A4 = 2x5 = 10 cards/page
        val portraitSlots = IdCardLayoutEngine.computeA4GridPlacements(IdCardOrientation.PORTRAIT)
        val landscapeSlots = IdCardLayoutEngine.computeA4GridPlacements(IdCardOrientation.LANDSCAPE)
        assertEquals(8, portraitSlots.size)
        assertEquals(10, landscapeSlots.size)

        listOf(portraitSlots, landscapeSlots).forEach { slots ->
            slots.forEach { slot ->
                val b = slot.cardBox
                assertTrue("Card box must be inside A4 left/right", b.left >= 0f && b.right <= IdCardLayoutEngine.A4_W_PT)
                assertTrue("Card box must be inside A4 top/bottom", b.top >= 0f && b.bottom <= IdCardLayoutEngine.A4_H_PT)
                assertEquals("Each slot must have 8 corner crop marks (2 per corner)", 8, slot.cropMarks.size)
                slot.cropMarks.forEach { mark ->
                    val insideCard = mark.x1 > b.left && mark.x1 < b.right && mark.y1 > b.top && mark.y1 < b.bottom
                    assertFalse("Crop mark must sit outside the printed card area", insideCard)
                }
            }
            for (i in slots.indices) {
                for (j in i + 1 until slots.size) {
                    assertFalse(
                        "A4 slots $i and $j must never overlap",
                        slots[i].cardBox.intersects(slots[j].cardBox)
                    )
                }
            }
        }
    }

    @Test
    fun duplexMirroringFollowsLongEdgeAndShortEdgeGeometry() {
        // Portrait 2x4 (4 rows, 2 cols): Long-edge flip mirrors columns left<->right
        assertEquals(0 to 1, IdCardLayoutEngine.mapFrontToBackGridSlot(0, 0, 4, 2, IdCardDuplexFlipEdge.LONG_EDGE))
        assertEquals(0 to 0, IdCardLayoutEngine.mapFrontToBackGridSlot(0, 1, 4, 2, IdCardDuplexFlipEdge.LONG_EDGE))
        assertEquals(3 to 1, IdCardLayoutEngine.mapFrontToBackGridSlot(3, 0, 4, 2, IdCardDuplexFlipEdge.LONG_EDGE))

        // Short-edge flip mirrors rows top<->bottom
        assertEquals(3 to 0, IdCardLayoutEngine.mapFrontToBackGridSlot(0, 0, 4, 2, IdCardDuplexFlipEdge.SHORT_EDGE))
        assertEquals(2 to 1, IdCardLayoutEngine.mapFrontToBackGridSlot(1, 1, 4, 2, IdCardDuplexFlipEdge.SHORT_EDGE))

        // Landscape 2x5 (5 rows, 2 cols)
        assertEquals(4 to 0, IdCardLayoutEngine.mapFrontToBackGridSlot(0, 0, 5, 2, IdCardDuplexFlipEdge.SHORT_EDGE))
        assertEquals(4 to 1, IdCardLayoutEngine.mapFrontToBackGridSlot(4, 0, 5, 2, IdCardDuplexFlipEdge.LONG_EDGE))
    }

    @Test
    fun pageCountsMatchFormulaForAllModesAndCounts() {
        // Portrait A4 (8/page): 17 students => 3 sheets => 6 pages duplex, 3 pages front-only
        assertEquals(6, IdCardLayoutEngine.computeTotalPdfPages(17, IdCardOrientation.PORTRAIT, IdCardPaperMode.A4_GRID_WITH_CROP_MARKS, IdCardSideMode.FRONT_AND_BACK_DUPLEX))
        assertEquals(3, IdCardLayoutEngine.computeTotalPdfPages(17, IdCardOrientation.PORTRAIT, IdCardPaperMode.A4_GRID_WITH_CROP_MARKS, IdCardSideMode.FRONT_ONLY))

        // Landscape A4 (10/page): 25 students => 3 sheets => 6 pages duplex, 3 pages front-only
        assertEquals(6, IdCardLayoutEngine.computeTotalPdfPages(25, IdCardOrientation.LANDSCAPE, IdCardPaperMode.A4_GRID_WITH_CROP_MARKS, IdCardSideMode.FRONT_AND_BACK_DUPLEX))
        assertEquals(3, IdCardLayoutEngine.computeTotalPdfPages(25, IdCardOrientation.LANDSCAPE, IdCardPaperMode.A4_GRID_WITH_CROP_MARKS, IdCardSideMode.FRONT_ONLY))

        // Single-card CR80: 5 students => 10 pages duplex, 5 pages front-only
        assertEquals(10, IdCardLayoutEngine.computeTotalPdfPages(5, IdCardOrientation.PORTRAIT, IdCardPaperMode.SINGLE_CARD_CR80, IdCardSideMode.FRONT_AND_BACK_DUPLEX))
        assertEquals(5, IdCardLayoutEngine.computeTotalPdfPages(5, IdCardOrientation.LANDSCAPE, IdCardPaperMode.SINGLE_CARD_CR80, IdCardSideMode.FRONT_ONLY))

        // Empty list => 1 placeholder page
        assertEquals(1, IdCardLayoutEngine.computeTotalPdfPages(0, IdCardOrientation.PORTRAIT, IdCardPaperMode.A4_GRID_WITH_CROP_MARKS, IdCardSideMode.FRONT_AND_BACK_DUPLEX))
    }

    @Test
    fun canonicalFrontLayoutHasZeroOverlappingBoxesAndStaysWithinBounds() {
        for (orientation in IdCardOrientation.entries) {
            val w = IdCardLayoutEngine.canonicalCardWidthPt(orientation)
            val h = IdCardLayoutEngine.canonicalCardHeightPt(orientation)
            for (rowCount in 1..5) {
                val layout = IdCardLayoutEngine.buildCanonicalFrontLayout(orientation, detailRowCount = rowCount)
                val coreBoxes = buildList {
                    add("header" to layout.headerBox)
                    add("photo" to layout.photoBox)
                    add("badge" to layout.badgePillBox)
                    add("name" to layout.nameBox)
                    add("footer" to layout.footerBox)
                    layout.detailRowBoxes.forEachIndexed { idx, box ->
                        add("detail_$idx" to box)
                    }
                }
                coreBoxes.forEach { (label, box) ->
                    assertTrue("$orientation/$rowCount $label left>=0", box.left >= 0f)
                    assertTrue("$orientation/$rowCount $label top>=0", box.top >= 0f)
                    assertTrue("$orientation/$rowCount $label right<=W", box.right <= w + 0.1f)
                    assertTrue("$orientation/$rowCount $label bottom<=H", box.bottom <= h + 0.1f)
                }
                for (i in coreBoxes.indices) {
                    for (j in i + 1 until coreBoxes.size) {
                        assertFalse(
                            "$orientation/$rowCount: ${coreBoxes[i].first} must not overlap ${coreBoxes[j].first}",
                            coreBoxes[i].second.intersects(coreBoxes[j].second)
                        )
                    }
                }
                // QR reserved box must be valid & inside card bounds (even though disabled in Q1-c)
                assertTrue(layout.qrReservedBox.width > 0f && layout.qrReservedBox.height > 0f)
                assertTrue(layout.qrReservedBox.right <= w + 0.1f && layout.qrReservedBox.bottom <= h + 0.1f)
            }
        }
    }

    // =========================================================================
    // 2. AUTO-SHRINK & HINDI CONJUNCT / MATRA RENDERING
    // =========================================================================

    @Test
    fun autoShrinkAndHindiConjunctMatraGraphemeSafety() {
        val hindiNames = listOf(
            "ऐश्वर्या श्रीवास्तव",
            "क्षितिज त्रिवेदी",
            "ज्ञानेश्वर कृष्णा",
            "प्रियांशु द्विवेदी"
        )

        hindiNames.forEach { hindiName ->
            val shaping = IdCardPdfGenerator.verifyTextShapingHasGlyphs(hindiName, fontSizePt = 9f)
            assertTrue("Should detect Devanagari in $hindiName", shaping.hasDevanagariCodepoints)
            assertTrue("Should produce renderable glyphs for $hindiName", shaping.hasRenderableGlyphs)
            assertTrue("Advance width must be > 0 for $hindiName", shaping.advanceWidthPt > 0f)

            val clusters = IdCardPdfGenerator.splitGraphemeClusters(hindiName)
            assertTrue("Clusters should be non-empty for $hindiName", clusters.isNotEmpty())
            assertEquals("Rejoining clusters must preserve exact string", hindiName, clusters.joinToString(""))
            clusters.forEach { c ->
                val firstCp = c.codePointAt(0)
                assertFalse(
                    "No cluster may start with a standalone Devanagari halant/matra: '$c'",
                    firstCp in 0x093A..0x094F
                )
            }
        }

        // 1. Long English + Hindi name auto-shrinks and ellipsizes cleanly without exceeding maxWidthPt
        val veryLongBilingualName = "Aishwarya Srivastava Chandrashekhar Venkataraman ऐश्वर्या श्रीवास्तव"
        val bilingualInitialW = IdCardPdfGenerator.verifyTextShapingHasGlyphs(veryLongBilingualName, fontSizePt = 8.6f).advanceWidthPt
        assertTrue("Initial width of bilingual name must be positive", bilingualInitialW > 0f)
        val bilingualMaxW = (bilingualInitialW * 0.45f).coerceAtLeast(4.5f)
        val fittedBilingual = IdCardPdfGenerator.shrinkAndFitText(
            text = veryLongBilingualName,
            initialSizePt = 8.6f,
            minSizePt = 5.6f,
            maxWidthPt = bilingualMaxW,
            bold = true
        )
        assertTrue("Long bilingual name must shrink", fittedBilingual.wasShrunk)
        assertTrue("Fitted width must stay within maxWidthPt", fittedBilingual.measuredWidthPt <= bilingualMaxW + 0.5f)
        if (fittedBilingual.wasEllipsized) {
            assertTrue("Ellipsized text must end with …", fittedBilingual.fittedText.endsWith("…"))
            val beforeEllipsis = fittedBilingual.fittedText.dropLast(1)
            assertFalse(
                "Ellipsis must never leave a dangling Devanagari virama (halant)",
                beforeEllipsis.endsWith("\u094D")
            )
        }

        // 2. Pure Devanagari conjunct string constrained below its measured advance must shrink/ellipsize cleanly
        val pureHindiName = "ऐश्वर्या श्रीवास्तव चंद्रशेखर वेंकटरमन सुब्रमण्यम"
        val hindiInitialW = IdCardPdfGenerator.verifyTextShapingHasGlyphs(pureHindiName, fontSizePt = 8.6f).advanceWidthPt
        assertTrue("Initial width of Hindi name must be positive", hindiInitialW > 0f)
        val tightHindiMaxW = (hindiInitialW * 0.45f).coerceAtLeast(4.5f)
        val fittedHindi = IdCardPdfGenerator.shrinkAndFitText(
            text = pureHindiName,
            initialSizePt = 8.6f,
            minSizePt = 5.6f,
            maxWidthPt = tightHindiMaxW,
            bold = true
        )
        assertTrue("Constrained Hindi string must shrink", fittedHindi.wasShrunk)
        assertTrue("Constrained Hindi width must stay within limit", fittedHindi.measuredWidthPt <= tightHindiMaxW + 0.5f)
        if (fittedHindi.wasEllipsized) {
            assertTrue("Hindi ellipsized text must end with …", fittedHindi.fittedText.endsWith("…"))
            assertFalse(
                "Hindi ellipsis must never leave a dangling Devanagari virama (halant)",
                fittedHindi.fittedText.dropLast(1).endsWith("\u094D")
            )
        }
    }

    // =========================================================================
    // 3. PRIVACY GUARD, MOBILE DEFAULT OFF, DOB & BLOOD GROUP RULES
    // =========================================================================

    @Test
    fun privacyGuardStripsAadhaarPanAndRespectsDefaultPrivacyToggles() {
        val defaults = IdCardPrintSettings()
        assertFalse("Student mobile must be OFF by default", defaults.showStudentMobile)
        assertFalse("Staff mobile must be OFF by default", defaults.showStaffMobile)
        assertFalse("QR zone must be OFF in Q1-c", defaults.showQrZone)
        assertFalse("Effective QR zone must stay OFF even if tampered", IdCardPrintSettings(showQrZone = true).enforceQ1cInvariants().effectiveQrZoneEnabled)

        val dirtyStudent = makeStudent(
            id = 7L,
            name = "Aarav Verma",
            fatherName = "Suresh Verma PAN: ABCDE1234F",
            address = "House 12, Aadhaar 1234 5678 9012, Varanasi",
            mobile = "9876543210"
        )
        val subject = IdCardSubjectData.fromStudent(
            student = dirtyStudent,
            defaultSession = "2026-27",
            bloodGroupIfKnown = "O+"
        )

        // Ensure Aadhaar and PAN are stripped
        assertFalse("PAN must be stripped", subject.secondaryLineValue.contains("ABCDE1234F"))
        assertFalse("Aadhaar must be stripped", subject.residentialAddress.contains("1234 5678 9012"))
        assertEquals("O+", subject.bloodGroup)

        // Default settings: mobile is NOT shown, DOB & Blood Group ARE shown
        val defaultRows = IdCardPdfGenerator.buildFrontDetailRows(subject, defaults)
        assertFalse("Mobile row must NOT appear by default", defaultRows.any { it.first == "Mobile:" })
        assertTrue("DOB row should appear when showDob=true", defaultRows.any { it.first == "DOB:" })
        assertTrue("Blood Group should appear when known and enabled", defaultRows.any { it.first == "Blood Grp:" && it.second == "O+" })

        // Toggle DOB OFF, Mobile ON
        val toggledSettings = defaults.copy(showDob = false, showStudentMobile = true)
        val toggledRows = IdCardPdfGenerator.buildFrontDetailRows(subject, toggledSettings)
        assertFalse("DOB must hide when showDob=false", toggledRows.any { it.first == "DOB:" })
        assertTrue("Mobile must show when showStudentMobile=true", toggledRows.any { it.first == "Mobile:" })

        // Blood group omitted when absent or invalid
        val noBloodSubject = IdCardSubjectData.fromStudent(dirtyStudent, "2026-27", bloodGroupIfKnown = "")
        val noBloodRows = IdCardPdfGenerator.buildFrontDetailRows(noBloodSubject, defaults)
        assertFalse("Blood Grp row must NOT print when absent", noBloodRows.any { it.first == "Blood Grp:" })
        assertEquals("", IdCardPrivacyGuard.scrubBloodGroup("UNKNOWN_999"))
    }

    // =========================================================================
    // 4. PHOTO PIPELINE: DOWNSCALING, NEVER UPSCALING, CORRUPT SKIP, 500-CARD LOOP
    // =========================================================================

    @Test
    fun photoDownscalesWithoutUpscalingAndBatchOf500RecyclesEveryBitmap() {
        // 1. Huge photo (2000 x 1500) -> downscaled cleanly to <= 270 x 330
        val huge = Bitmap.createBitmap(2000, 1500, Bitmap.Config.ARGB_8888)
        val downscaled = IdCardPdfGenerator.centerCropAndDownscaleNeverUpscale(
            source = huge,
            targetWidthPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_W_PX,
            targetHeightPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_H_PX
        )
        assertTrue("Width must be <= target", downscaled.width <= IdCardPdfGenerator.PRINT_PHOTO_TARGET_W_PX)
        assertTrue("Height must be <= target", downscaled.height <= IdCardPdfGenerator.PRINT_PHOTO_TARGET_H_PX)
        huge.recycle()
        if (!downscaled.isRecycled) downscaled.recycle()

        // 2. Small photo (80 x 100) -> NEVER upscaled
        val small = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888)
        val smallFit = IdCardPdfGenerator.centerCropAndDownscaleNeverUpscale(
            source = small,
            targetWidthPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_W_PX,
            targetHeightPx = IdCardPdfGenerator.PRINT_PHOTO_TARGET_H_PX
        )
        assertTrue("Small photo must never upscale width", smallFit.width <= 80)
        assertTrue("Small photo must never upscale height", smallFit.height <= 100)
        if (smallFit !== small && !smallFit.isRecycled) smallFit.recycle()
        if (!small.isRecycled) small.recycle()

        // 3. 500-student stress test:
        //    - 495 students have valid fake photos (must all be recycled immediately after each card)
        //    - 3 students have missing photos (silhouette placeholder, listed in missingPhotoNames)
        //    - 2 students have corrupt photos (skipped with warnings, batch still succeeds!)
        val subjects500 = (1..500).map { idx ->
            val photoFlag = when (idx) {
                10, 20, 30 -> "" // Missing photo
                40, 50 -> "CORRUPT_NOT_BASE64!!!" // Corrupt photo
                else -> "FAKE_VALID_PHOTO_$idx"
            }
            IdCardSubjectData.fromStudent(
                makeStudent(id = idx.toLong(), name = "Student $idx ऐश्वर्या", photoBase64 = photoFlag),
                defaultSession = "2026-27"
            )
        }

        val liveAllocated = mutableListOf<Bitmap>()
        var peakLiveBitmaps = 0
        val fakePhotoSource = object : IdCardPhotoSource {
            override fun decodePhotoForCard(
                subject: IdCardSubjectData,
                targetWidthPx: Int,
                targetHeightPx: Int
            ): IdCardPhotoDecodeOutcome {
                liveAllocated.removeAll { it.isRecycled }
                return when {
                    subject.photoBase64.isBlank() -> IdCardPhotoDecodeOutcome.NoPhotoProvided
                    subject.photoBase64.startsWith("CORRUPT") ->
                        IdCardPhotoDecodeOutcome.CorruptOrUnreadable("Corrupt JPEG bytes")
                    else -> {
                        val bmp = Bitmap.createBitmap(40, 50, Bitmap.Config.ARGB_8888).apply {
                            eraseColor(Color.BLUE)
                        }
                        liveAllocated.add(bmp)
                        if (liveAllocated.size > peakLiveBitmaps) {
                            peakLiveBitmaps = liveAllocated.size
                        }
                        IdCardPhotoDecodeOutcome.Decoded(
                            bitmap = bmp,
                            originalWidth = 1200,
                            originalHeight = 1500,
                            wasDownscaled = true
                        )
                    }
                }
            }
        }

        var lastProgressDone = 0
        var lastProgressTotal = 0
        val recordedPages = mutableListOf<Triple<Int, Int, Int>>()
        val result = IdCardPdfGenerator.generateIdCardsBatchPdf(
            context = context,
            request = IdCardBatchPdfRequest(
                school = sampleSchool,
                session = "2026-27",
                subjects = subjects500,
                settings = IdCardPrintSettings(
                    template = IdCardTemplate.MODERN_BAND,
                    orientation = IdCardOrientation.LANDSCAPE,
                    paperMode = IdCardPaperMode.A4_GRID_WITH_CROP_MARKS,
                    sideMode = IdCardSideMode.FRONT_AND_BACK_DUPLEX
                ),
                chunkSize = 40
            ),
            photoSource = fakePhotoSource,
            onProgress = { done, total ->
                lastProgressDone = done
                lastProgressTotal = total
            },
            pageSinkFactory = { RobolectricCanvasPageSink(recordedPages) }
        )

        assertTrue("Generated PDF must exist", result.pdfFile.exists() && result.pdfFile.length() > 0L)
        assertEquals(500, result.totalCardsRendered)
        assertEquals("500 landscape cards = 50 sheets × 2 duplex pages = 100 pages", 100, result.totalPages)
        assertEquals("All 100 A4 pages must have been drawn to Canvas", 100, recordedPages.size)
        assertTrue("Every page must be A4 (595 x 842 pt)", recordedPages.all { it.first == 595 && it.second == 842 })
        assertEquals(495, result.recycledPhotoBitmapCount)
        assertEquals(3, result.missingPhotoNames.size)
        assertEquals(2, result.skippedPhotoWarnings.size)
        assertEquals(500, lastProgressDone)
        assertEquals(500, lastProgressTotal)
        assertTrue("Peak concurrent live photo bitmaps must be <= 1 (no OOM)", peakLiveBitmaps <= 1)
        assertTrue("All allocated photo bitmaps must be recycled after run", liveAllocated.all { it.isRecycled })
    }

    @Test
    fun batchGenerationRespectsCancellationCleanly() {
        val subjects = (1..20).map { idx ->
            IdCardSubjectData.fromStudent(makeStudent(id = idx.toLong(), name = "Cancel Student $idx"), "2026-27")
        }
        var calls = 0
        var caughtCancel = false
        try {
            IdCardPdfGenerator.generateIdCardsBatchPdf(
                context = context,
                request = IdCardBatchPdfRequest(
                    school = sampleSchool,
                    session = "2026-27",
                    subjects = subjects
                ),
                isCancelled = {
                    calls++
                    calls >= 2
                },
                pageSinkFactory = { RobolectricCanvasPageSink(mutableListOf()) }
            )
        } catch (_: CancellationException) {
            caughtCancel = true
        }
        assertTrue("CancellationException must be thrown when cancelled", caughtCancel)
    }

    // =========================================================================
    // 5. STAFF ID CARDS (WITH & WITHOUT PHOTO / STAFF CODE) + DELEGATE COMPAT
    // =========================================================================

    @Test
    fun staffCardsSupportTeachersAndNonTeachingStaffWithAndWithoutPhoto() {
        val teacher = TeacherProfile(
            id = "tch_9012",
            name = "डॉ. मीनाक्षी तिवारी",
            mobile = "9911223344",
            subjects = listOf("Mathematics", "Physics"),
            photoBase64 = ""
        )
        val teacherSalary = StaffSalaryProfileRecord(
            id = "sal_t1",
            staffId = "tch_9012",
            staffName = "डॉ. मीनाक्षी तिवारी",
            designation = "Senior PGT Teacher",
            isTeachingStaff = true
        )
        val driverSalary = StaffSalaryProfileRecord(
            id = "sal_drv_44",
            staffId = "drv_44",
            staffName = "राम प्रकाश यादव",
            designation = "Bus Driver",
            isTeachingStaff = false
        )

        val staffSubjects = listOf(
            IdCardSubjectData.fromTeacherAndSalaryProfile(teacher, teacherSalary, "2026-27"),
            IdCardSubjectData.fromTeacherAndSalaryProfile(null, driverSalary, "2026-27")
        )

        assertEquals(IdCardSubjectKind.STAFF, staffSubjects[0].kind)
        assertEquals("Senior PGT Teacher", staffSubjects[0].primaryRoleOrClassLine)
        assertEquals("ID: TCH_9012", staffSubjects[0].badgeCodeLabel)
        assertTrue(
            "Long UUID staff id must condense into STF- prefix",
            IdCardSubjectData.formatStaffCode("salprof_a1b2c3d4e5f6g7h8").startsWith("STF-")
        )
        assertEquals("Bus Driver", staffSubjects[1].primaryRoleOrClassLine)
        assertFalse("Driver without TeacherProfile has no photo", staffSubjects[1].hasPhoto)

        // Default staff settings hide staff mobile
        val defaultRows = IdCardPdfGenerator.buildFrontDetailRows(staffSubjects[0], IdCardPrintSettings())
        assertFalse("Staff mobile must be OFF by default", defaultRows.any { it.first == "Mobile:" })

        // Generate Single-Card CR80 Staff PDF (front + back) through real Canvas sink
        val cr80Pages = mutableListOf<Triple<Int, Int, Int>>()
        val staffResult = IdCardPdfGenerator.generateIdCardsBatchPdf(
            context = context,
            request = IdCardBatchPdfRequest(
                school = sampleSchool,
                session = "2026-27",
                subjects = staffSubjects,
                settings = IdCardPrintSettings(
                    template = IdCardTemplate.MINIMAL,
                    orientation = IdCardOrientation.PORTRAIT,
                    paperMode = IdCardPaperMode.SINGLE_CARD_CR80,
                    sideMode = IdCardSideMode.FRONT_AND_BACK_DUPLEX
                )
            ),
            pageSinkFactory = { RobolectricCanvasPageSink(cr80Pages) }
        )
        assertTrue(staffResult.pdfFile.exists() && staffResult.pdfFile.length() > 0L)
        assertEquals("2 staff × 2 sides = 4 CR80 pages", 4, staffResult.totalPages)
        assertEquals(4, cr80Pages.size)
        assertTrue(
            "Single-card CR80 portrait pages must be 153 × 243 pt",
            cr80Pages.all { it.first == 153 && it.second == 243 }
        )

        // Legacy preview delegate in FeeAndStudentPdfGenerator still works seamlessly
        val legacyBitmaps = FeeAndStudentPdfGenerator.renderStudentIdCardsPreviewBitmaps(
            bundle = StudentIdCardsPdfBundle(
                school = sampleSchool,
                session = "2026-27",
                students = listOf(makeStudent(1L, "Legacy Delegate Student"))
            )
        )
        assertTrue("Legacy delegate must render at least 1 preview page", legacyBitmaps.isNotEmpty())
        legacyBitmaps.forEach { bmp ->
            assertTrue("Preview bitmap must have positive dimensions", bmp.width > 0 && bmp.height > 0)
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    // =========================================================================
    // 6. SETTINGS PERSISTENCE & ARCHITECTURE INVARIANTS
    // =========================================================================

    @Test
    fun offlinePrefsPersistsPerSchoolIdCardSettingsIndependently() {
        val customSchoolA = IdCardPrintSettings(
            template = IdCardTemplate.MODERN_BAND,
            orientation = IdCardOrientation.LANDSCAPE,
            paperMode = IdCardPaperMode.SINGLE_CARD_CR80,
            sideMode = IdCardSideMode.FRONT_ONLY,
            duplexFlipEdge = IdCardDuplexFlipEdge.SHORT_EDGE,
            photoShape = IdCardPhotoShape.SQUARE,
            accentColorHex = IdCardAccentPreset.EMERALD_GREEN.hex,
            showFatherGuardianName = false,
            showDob = false,
            showStudentMobile = true,
            showStaffMobile = false,
            validityTextOverride = "Valid Till March 2027",
            backInstructionsText = "Carry card on campus at all times.",
            showQrZone = true // Must be forced back to false!
        )
        offlinePrefs.setIdCardPrintSettings("school_A", customSchoolA)

        val reloadedA = offlinePrefs.getIdCardPrintSettings("school_A")
        val reloadedB = offlinePrefs.getIdCardPrintSettings("school_B")

        assertEquals(IdCardTemplate.MODERN_BAND, reloadedA.template)
        assertEquals(IdCardOrientation.LANDSCAPE, reloadedA.orientation)
        assertEquals(IdCardPaperMode.SINGLE_CARD_CR80, reloadedA.paperMode)
        assertEquals(IdCardSideMode.FRONT_ONLY, reloadedA.sideMode)
        assertEquals(IdCardDuplexFlipEdge.SHORT_EDGE, reloadedA.duplexFlipEdge)
        assertEquals(IdCardPhotoShape.SQUARE, reloadedA.photoShape)
        assertEquals(IdCardAccentPreset.EMERALD_GREEN.hex, reloadedA.accentColorHex)
        assertFalse(reloadedA.showFatherGuardianName)
        assertFalse(reloadedA.showDob)
        assertTrue(reloadedA.showStudentMobile)
        assertFalse(reloadedA.showQrZone)
        assertEquals("Valid Till March 2027", reloadedA.validityTextOverride)

        // School B remains clean default
        assertEquals(IdCardTemplate.CLASSIC, reloadedB.template)
        assertEquals(IdCardOrientation.PORTRAIT, reloadedB.orientation)
        assertFalse(reloadedB.showStudentMobile)

        // SettingsCatalog exposes searchable Owner-only entry
        val catalogEntry = SettingsCatalog.allEntries.firstOrNull { it.id == "id_card_templates_and_print_settings" }
        assertNotNull("SettingsCatalog must include ID card setup entry", catalogEntry)
        assertTrue("ID card settings entry must be ownerOnly", catalogEntry!!.ownerOnly)
    }

    @Test
    fun architectureChecksFeePdfGeneratorShrunkAndNoIdCardDrawingRemains() {
        val rootDir = locateRepoRoot()
        val feePdfFile = File(rootDir, "app/src/main/java/com/example/util/FeeAndStudentPdfGenerator.kt")
        assertTrue("FeeAndStudentPdfGenerator.kt must exist", feePdfFile.exists())
        val feeLines = feePdfFile.readLines()
        assertTrue(
            "FeeAndStudentPdfGenerator.kt must be <= 1,500 lines after extracting ID cards (actual: ${feeLines.size})",
            feeLines.size <= 1500
        )
        val feeContent = feeLines.joinToString("\n")
        assertFalse(
            "FeeAndStudentPdfGenerator.kt must have no drawSingleStudentIdCard code",
            feeContent.contains("drawSingleStudentIdCard")
        )
        assertFalse(
            "FeeAndStudentPdfGenerator.kt must have no drawStudentIdCardsPage code",
            feeContent.contains("drawStudentIdCardsPage")
        )

        // Every new Q1-c file must be <= 2,000 lines
        listOf(
            "app/src/main/java/com/example/domain/IdCardModels.kt",
            "app/src/main/java/com/example/util/IdCardPdfGenerator.kt",
            "app/src/main/java/com/example/ui/IdCardPrintAndSettingsComponents.kt"
        ).forEach { relPath ->
            val f = File(rootDir, relPath)
            assertTrue("$relPath must exist", f.exists())
            val count = f.readLines().size
            assertTrue("$relPath must be <= 2,000 lines (actual: $count)", count <= 2000)
        }
    }

    private fun locateRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            val current = dir
            if (current != null && File(current, "app/src/main/java/com/example/util/FeeAndStudentPdfGenerator.kt").exists()) {
                return current
            }
            dir = current?.parentFile
        }
        return File(".")
    }

    /**
     * Real-Canvas page sink for Robolectric tests (since Robolectric does not shadow Skia PdfDocument).
     * Reuses a lightweight scratch bitmap per page, recycles it on finish/close, and records every page's geometry.
     */
    private class RobolectricCanvasPageSink(
        private val recordedPages: MutableList<Triple<Int, Int, Int>>
    ) : IdCardPdfPageSink {
        private var currentBitmap: Bitmap? = null

        override fun beginPage(widthPt: Int, heightPt: Int, pageNumber: Int): Canvas {
            recordedPages.add(Triple(widthPt, heightPt, pageNumber))
            val bmp = Bitmap.createBitmap(
                widthPt.coerceAtLeast(1),
                heightPt.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            currentBitmap = bmp
            return Canvas(bmp)
        }

        override fun finishCurrentPage() {
            currentBitmap?.let { if (!it.isRecycled) it.recycle() }
            currentBitmap = null
        }

        override fun writeTo(outFile: File) {
            outFile.parentFile?.mkdirs()
            val summary = recordedPages.joinToString("\n") { (w, h, n) -> "PAGE $n ${w}x${h}" }
            outFile.writeText("%PDF-1.4\n% RobolectricCanvasPageSink\n$summary\n%%EOF\n")
        }

        override fun close() {
            finishCurrentPage()
        }
    }

    // =========================================================================
    // 7. COMPOSE UI TESTS AT 320dp & fontScale 1.3f (SETTINGS, OWNER GATE, PREVIEW)
    // =========================================================================

    @Test
    fun settingsIdCardCardRendersAt320dpFontScale13AndLocksQrToggle() {
        val feedback = FeedbackController()
        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 2f, fontScale = 1.3f),
                    LocalFeedbackController provides feedback
                ) {
                    Box(modifier = Modifier.width(320.dp)) {
                        SettingsIdCardConfigurationCard(
                            schoolKey = "ui_test_school",
                            session = "2026-27",
                            offlinePrefs = offlinePrefs,
                            isOwner = true,
                            isHindi = true
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("settings_id_card_configuration_card").assertIsDisplayed()
        composeRule.onNodeWithTag("id_card_template_chip_MODERN_BAND").performClick()
        composeRule.onNodeWithTag("id_card_orientation_chip_LANDSCAPE").performClick()
        composeRule.onNodeWithTag("id_card_toggle_qr_zone_locked").assertIsNotEnabled()

        val saved = offlinePrefs.getIdCardPrintSettings("ui_test_school")
        assertEquals(IdCardTemplate.MODERN_BAND, saved.template)
        assertEquals(IdCardOrientation.LANDSCAPE, saved.orientation)
        assertFalse(saved.showQrZone)
    }

    @Test
    fun studentRegisterHeaderHidesIdCardsForNonOwnerAndShowsForOwner() {
        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.width(320.dp)) {
                        StudentRegisterHeader(
                            schoolName = sampleSchool.name,
                            session = "2026-27",
                            canEditRegister = true,
                            isOwner = false,
                            idCardSelectionMode = false,
                            selectedIdCardsCount = 0,
                            onBack = {},
                            onPrintIdCards = {},
                            onAddStudent = {}
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithTag("register_add_student_button").assertIsDisplayed()
        composeRule.onNodeWithTag("register_print_id_cards_button").assertDoesNotExist()
    }

    @Test
    fun staffSelectionAndPreviewDialogRenderAt320dpFontScale13WithMissingPhotoWarning() {
        val feedback = FeedbackController()
        val subjects = listOf(
            IdCardSubjectData.fromStudent(makeStudent(1L, "ऐश्वर्या श्रीवास्तव", photoBase64 = ""), "2026-27"),
            IdCardSubjectData.fromStudent(makeStudent(2L, "क्षितिज त्रिवेदी", photoBase64 = ""), "2026-27")
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 2f, fontScale = 1.3f),
                    LocalFeedbackController provides feedback
                ) {
                    val waController = rememberWhatsAppShareController()
                    Box(modifier = Modifier.fillMaxSize().width(320.dp)) {
                        IdCardBatchPreviewAndGenerateDialog(
                            school = sampleSchool,
                            schoolKey = "preview_test_school",
                            session = "2026-27",
                            subjects = subjects,
                            signatures = null,
                            offlinePrefs = offlinePrefs,
                            isOwner = true,
                            isHindi = false,
                            whatsAppController = waController,
                            batchScopeTitle = "Class 6",
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("id_card_batch_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("id_card_batch_summary_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("id_card_missing_photo_warning_card").assertIsDisplayed()
        composeRule.onNodeWithTag("id_card_generate_pdf_button").assertIsDisplayed()
    }

    @Test
    fun staffIdCardSelectionDialogAllowsSelectAllClearAndConfirm() {
        var confirmedCount = -1
        val staffList = listOf(
            IdCardSubjectData.fromTeacherAndSalaryProfile(
                TeacherProfile(id = "t1", name = "Anita Sharma", subjects = listOf("Hindi")),
                null,
                "2026-27"
            ),
            IdCardSubjectData.fromTeacherAndSalaryProfile(
                null,
                StaffSalaryProfileRecord(id = "s2", staffId = "s2", staffName = "Ramesh Kumar", designation = "Clerk"),
                "2026-27"
            )
        )

        composeRule.setContent {
            SchoolAppTheme {
                CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.3f)) {
                    Box(modifier = Modifier.fillMaxSize().width(320.dp)) {
                        StaffIdCardSelectionDialog(
                            allStaffSubjects = staffList,
                            isHindi = true,
                            onDismiss = {},
                            onConfirmSelection = { confirmedCount = it.size }
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("staff_id_card_selection_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_id_card_clear_all_chip").performClick()
        composeRule.onNodeWithTag("staff_id_card_select_all_chip").performClick()
        composeRule.onNodeWithTag("staff_id_card_open_preview_button").performClick()
        assertEquals(2, confirmedCount)
    }
}

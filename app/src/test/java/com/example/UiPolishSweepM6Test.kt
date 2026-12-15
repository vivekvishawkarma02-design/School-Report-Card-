package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ReportCardRepository
import com.example.data.SchoolClassEntity
import com.example.data.SchoolEntity
import com.example.data.StudentEntity
import com.example.data.cloud.CloudMember
import com.example.data.cloud.CloudOrganisation
import com.example.data.cloud.CloudSchoolRecord
import com.example.data.cloud.LeavesAndSubstitutionsRepository
import com.example.data.cloud.NetworkConnectivityMonitor
import com.example.data.cloud.OfflinePrefsStore
import com.example.data.cloud.OrgAcademicRepository
import com.example.data.cloud.OrgCloudRepository
import com.example.data.cloud.StudentAttendanceRepository
import com.example.data.cloud.TeacherAttendanceAndScopeRepository
import com.example.data.cloud.TeachersAndSetupRepository
import com.example.data.cloud.TimetableRepository
import com.example.domain.CashBookEntryRecord
import com.example.domain.CashBookEntryType
import com.example.domain.ExamCategoryType
import com.example.domain.ExamScheduleEntry
import com.example.domain.ExamScheduleRecord
import com.example.domain.LeaveSubDateUtils
import com.example.domain.MemberPermissions
import com.example.domain.MemberStatus
import com.example.domain.OrgPlanStatusSnapshot
import com.example.domain.OrgRole
import com.example.domain.SchoolPlanState
import com.example.domain.SchoolPlanTier
import com.example.domain.TransportPlanPricingConfig
import com.example.ui.CashBookScreen
import com.example.ui.ChooseTransportPlanScreen
import com.example.ui.ExamsScreen
import com.example.ui.FilterSelection
import com.example.ui.ReportsScreen
import com.example.ui.SchoolUiState
import com.example.ui.SchoolViewModel
import com.example.ui.StudentRegisterScreen
import com.example.ui.design.FeedbackHostController
import com.example.ui.design.FeedbackKind
import com.example.ui.design.MotionPolicy
import com.example.ui.design.StatusTone
import com.example.ui.design.formatIndianRupees
import com.example.ui.design.formatIstDateDdMmmYyyy
import com.example.ui.design.formatIstDateLocalized
import com.example.ui.design.formatIstDateTime
import com.example.ui.design.formatIstMonthYear
import com.example.ui.design.formatIstTimeHhMm12h
import com.example.ui.design.semanticColorsFor
import com.example.ui.theme.DueWarningContainerDark
import com.example.ui.theme.DueWarningContainerLight
import com.example.ui.theme.DueWarningOnContainerDark
import com.example.ui.theme.DueWarningOnContainerLight
import com.example.ui.theme.DueWarningTextDark
import com.example.ui.theme.DueWarningTextLight
import com.example.ui.theme.GlassBrandBlueDark
import com.example.ui.theme.GlassBrandDeepBlue
import com.example.ui.theme.GlassBrandTeal
import com.example.ui.theme.GlassBrandTealDark
import com.example.ui.theme.GlassCanvasDark
import com.example.ui.theme.GlassCanvasLight
import com.example.ui.theme.GlassOnBrandBlueDark
import com.example.ui.theme.GlassOnBrandTealDark
import com.example.ui.theme.GlassOutlineDark
import com.example.ui.theme.GlassOutlineLight
import com.example.ui.theme.GlassSolidSubtleDark
import com.example.ui.theme.GlassSolidSubtleLight
import com.example.ui.theme.GlassSolidSurfaceDark
import com.example.ui.theme.GlassSolidSurfaceLight
import com.example.ui.theme.GlassTextPrimaryDark
import com.example.ui.theme.GlassTextPrimaryLight
import com.example.ui.theme.GlassTextSecondaryDark
import com.example.ui.theme.GlassTextSecondaryLight
import com.example.ui.theme.NegativeAmountContainerDark
import com.example.ui.theme.NegativeAmountContainerLight
import com.example.ui.theme.NegativeAmountTextDark
import com.example.ui.theme.NegativeAmountTextLight
import com.example.ui.theme.NegativeOnContainerDark
import com.example.ui.theme.NegativeOnContainerLight
import com.example.ui.theme.PositiveAmountContainerDark
import com.example.ui.theme.PositiveAmountContainerLight
import com.example.ui.theme.PositiveAmountTextDark
import com.example.ui.theme.PositiveAmountTextLight
import com.example.ui.theme.PositiveOnContainerDark
import com.example.ui.theme.PositiveOnContainerLight
import com.example.ui.theme.SchoolAppTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.max
import kotlin.math.min

/**
 * Verification tests for TASK UI-M6 consistency & polish sweep:
 * - Static code guards: zero raw AlertDialog(, zero "Phase <n>" filenames/labels,
 *   zero raw "YYYY-MM-DD" in UI strings, zero SimpleDateFormat in UI screens outside AppDatePickerField,
 *   zero disallowed Hindi+English concatenated labels, file size limit <= 2000 lines
 * - Localized IST date/time/month & Indian rupee formatters
 * - Light & Dark palette contrast (>= 4.5:1 text, >= 3.0:1 interactive outlines) & semantic tones
 * - MotionPolicy reduced-motion / low-RAM gating & single-slot FeedbackHostController
 * - 5-screen bottom scroll clearance at 320dp
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UiPolishSweepM6Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId("school-report-card-test")
                    .setApplicationId("1:1234567890:android:abcdef123456")
                    .setApiKey("AIzaSyDummyTestKeyForRobolectric000000")
                    .build()
            )
        }
    }

    private fun resolveAppRoot(): File {
        val candidates = listOf(
            File("."),
            File("app")
        )
        return candidates.firstOrNull { File(it, "src/main/java/com/example").exists() }
            ?: error("Could not locate app source root from ${File(".").absolutePath}")
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = fg.luminance().toDouble()
        val l2 = bg.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    // =========================================================================
    // 1. STATIC ARCHITECTURE & STRING GUARDS (ITEMS A, B, D)
    // =========================================================================

    @Test
    fun staticGuards_zeroRawAlertDialogs_zeroPhaseNames_zeroYyyyMmDdInUi_fileSizeCap() {
        val appRoot = resolveAppRoot()
        val srcRoot = File(appRoot, "src/main/java/com/example")
        val uiRoot = File(srcRoot, "ui")

        val allKt = srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin source files", allKt.size >= 50)

        val alertDialogHits = mutableListOf<String>()
        val phaseFileHits = mutableListOf<String>()
        val oversizedFiles = mutableListOf<String>()
        val sdfInUiHits = mutableListOf<String>()
        val rawDatePatternHits = mutableListOf<String>()
        val userFacingPhaseHits = mutableListOf<String>()

        val phaseUserStringRegex = Regex("\"[^\"]*\\bPhase\\s+\\d+\\b[^\"]*\"")
        val rawYyyyMmDdRegex = Regex("\"[^\"]*YYYY-MM-DD[^\"]*\"")

        allKt.forEach { file ->
            if (file.name.contains("Phase", ignoreCase = false)) {
                phaseFileHits += file.name
            }
            val lines = file.readLines()
            if (lines.size > 2000) {
                oversizedFiles += "${file.name} (${lines.size} lines)"
            }
            val isUiFile = file.absolutePath.startsWith(uiRoot.absolutePath)
            lines.forEachIndexed { idx, raw ->
                val trimmed = raw.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*") || trimmed.startsWith("/*")) {
                    return@forEachIndexed
                }
                val lineNo = idx + 1
                if (trimmed.contains("AlertDialog(")) {
                    alertDialogHits += "${file.name}:$lineNo"
                }
                if (isUiFile) {
                    if (file.name != "AppDatePickerField.kt" &&
                        trimmed.contains("SimpleDateFormat(")
                    ) {
                        sdfInUiHits += "${file.name}:$lineNo: $trimmed"
                    }
                    if (rawYyyyMmDdRegex.containsMatchIn(trimmed)) {
                        rawDatePatternHits += "${file.name}:$lineNo: $trimmed"
                    }
                    if (phaseUserStringRegex.containsMatchIn(trimmed)) {
                        userFacingPhaseHits += "${file.name}:$lineNo: $trimmed"
                    }
                }
            }
        }

        assertTrue("AlertDialog( count must stay 0, found: $alertDialogHits", alertDialogHits.isEmpty())
        assertTrue("No *Phase*.kt filenames allowed: $phaseFileHits", phaseFileHits.isEmpty())
        assertTrue("All .kt files must be <= 2000 lines: $oversizedFiles", oversizedFiles.isEmpty())
        assertTrue(
            "UI screens must use AppProgressAndFormatters/AppDatePickerField instead of SimpleDateFormat: $sdfInUiHits",
            sdfInUiHits.isEmpty()
        )
        assertTrue(
            "UI strings must not instruct users with raw YYYY-MM-DD: $rawDatePatternHits",
            rawDatePatternHits.isEmpty()
        )
        assertTrue(
            "User-facing UI strings must not contain 'Phase <n>': $userFacingPhaseHits",
            userFacingPhaseHits.isEmpty()
        )
    }

    @Test
    fun staticGuard_zeroDisallowedBilingualPairsInUiAndStringResources() {
        val appRoot = resolveAppRoot()
        val uiRoot = File(appRoot, "src/main/java/com/example/ui")
        val resRoot = File(appRoot, "src/main/res")

        // Allow-listed technical acronyms, statutory acts/terms, units, and paper sizes
        val allowListTokens = setOf(
            "PDF", "CSV", "PIN", "OTP", "UPI", "UDISE+", "UDISE", "DPDP", "DPO", "WhatsApp",
            "Google Play", "Play", "IFSC", "GPS", "CR80", "A4", "A5", "TC", "RTE", "EWS",
            "GST", "QR", "AdMob", "AI", "JSON", "XLSX", "ZIP", "SMS", "UTF-8", "ID", "CCTV",
            "Aadhaar", "UT1", "UT2", "UT-I", "UT-II", "LKG", "UKG", "PEN", "CWSN", "ISO",
            "SC", "ST", "OBC", "PTM", "APP", "SMS/WhatsApp", "Room 101", "Accountant", "₹",
            "PII", "CA", "EN", "v", "childBusStatus"
        )

        val interpolationRegex = Regex("\\$\\{[^}]*\\}|\\$[A-Za-z_][A-Za-z0-9_]*")
        val devanagariRegex = Regex("[\\u0900-\\u097F]")
        val latinParenInDevanagariRegex = Regex("([\\u0900-\\u097F][^\"\\n]{0,60})\\(([A-Za-z][A-Za-z0-9\\s/+.-]{1,35})\\)")
        val slashBilingualRegex = Regex("([\\u0900-\\u097F]{2,})\\s*/\\s*([A-Za-z]{2,})|([A-Za-z]{2,})\\s*/\\s*([\\u0900-\\u097F]{2,})")

        val violations = mutableListOf<String>()

        fun scanLine(fileName: String, lineNo: Int, rawText: String) {
            // Skip the Settings language-switcher pill itself
            if (fileName == "BilingualUiLabels.kt" && rawText.contains("\"हिं / EN\"")) return
            val text = interpolationRegex.replace(rawText, " ")
            if (!devanagariRegex.containsMatchIn(text)) return
            latinParenInDevanagariRegex.findAll(text).forEach { match ->
                val inner = match.groupValues[2].trim()
                val isAllowListed = allowListTokens.any { token ->
                    inner.equals(token, ignoreCase = true) ||
                        inner.split(" ", "/", ",").filter { it.isNotBlank() }.all { part ->
                            allowListTokens.any { tok -> part.equals(tok, ignoreCase = true) }
                        }
                }
                if (!isAllowListed && !inner.contains("%")) {
                    violations += "$fileName:$lineNo paren gloss '($inner)' in: ${rawText.take(120)}"
                }
            }
            slashBilingualRegex.findAll(text).forEach { match ->
                val candidate = match.value.trim()
                val parts = candidate.split("/").map { it.trim() }
                val isAllowListed = parts.any { part -> allowListTokens.any { it.equals(part, ignoreCase = true) } }
                if (!isAllowListed) {
                    violations += "$fileName:$lineNo slash pair '$candidate' in: ${rawText.take(120)}"
                }
            }
        }

        uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                    scanLine(file.name, idx + 1, trimmed)
                }
            }
        }

        resRoot.walkTopDown().filter { it.isFile && it.name == "strings.xml" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                scanLine("${file.parentFile?.name}/${file.name}", idx + 1, line)
            }
        }

        assertTrue(
            "Found disallowed Hindi+English bilingual labels:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    // =========================================================================
    // 2. INDIAN RUPEE & IST DATE/TIME FORMATTER TESTS (ITEM B)
    // =========================================================================

    @Test
    fun formatters_indianRupeesAndIstDatesAndTimes() {
        assertEquals("₹0", formatIndianRupees(0))
        assertEquals("₹500", formatIndianRupees(500))
        assertEquals("₹1,25,000", formatIndianRupees(125_000))
        assertEquals("₹1,00,00,000", formatIndianRupees(10_000_000L))
        assertEquals("-₹2,500", formatIndianRupees(-2_500))
        assertEquals("+₹4,500", formatIndianRupees(4_500, showPlusSign = true))

        assertEquals("15 Dec 2026", formatIstDateDdMmmYyyy("2026-12-15"))
        assertEquals("15 Dec 2026", formatIstDateDdMmmYyyy("15/12/2026"))
        assertEquals("15 दिसंबर 2026", formatIstDateLocalized("2026-12-15", isHindi = true))
        assertEquals("15 Dec 2026", formatIstDateLocalized("2026-12-15", isHindi = false))

        assertEquals("दिसंबर 2026", formatIstMonthYear("2026-12", isHindi = true))
        assertEquals("Dec 2026", formatIstMonthYear("2026-12", isHindi = false))

        val ist = ZoneId.of("Asia/Kolkata")
        val afternoonMs = ZonedDateTime.of(2026, 12, 15, 14, 35, 0, 0, ist).toInstant().toEpochMilli()
        val morningMs = ZonedDateTime.of(2026, 12, 15, 9, 5, 0, 0, ist).toInstant().toEpochMilli()
        val eveningMs = ZonedDateTime.of(2026, 12, 15, 18, 20, 0, 0, ist).toInstant().toEpochMilli()

        assertEquals("15 Dec 2026", formatIstDateDdMmmYyyy(afternoonMs))
        assertEquals("02:35 PM", formatIstTimeHhMm12h(afternoonMs, isHindi = false))
        assertEquals("दोपहर 2:35", formatIstTimeHhMm12h(afternoonMs, isHindi = true))
        assertEquals("सुबह 9:05", formatIstTimeHhMm12h(morningMs, isHindi = true))
        assertEquals("शाम 6:20", formatIstTimeHhMm12h(eveningMs, isHindi = true))
        assertEquals("15 Dec 2026, 02:35 PM", formatIstDateTime(afternoonMs, isHindi = false))
        assertEquals("15 दिसंबर 2026, दोपहर 2:35", formatIstDateTime(afternoonMs, isHindi = true))
    }

    // =========================================================================
    // 3. LIGHT & DARK THEME CONTRAST AUDIT (ITEM G)
    // =========================================================================

    @Test
    fun themeContrast_lightAndDarkTextAndInteractiveOutlinesMeetWcagAa() {
        val textChecks = listOf(
            "Light primary on surface" to (GlassTextPrimaryLight to GlassSolidSurfaceLight),
            "Light primary on canvas" to (GlassTextPrimaryLight to GlassCanvasLight),
            "Light secondary on surface" to (GlassTextSecondaryLight to GlassSolidSurfaceLight),
            "Light secondary on subtle" to (GlassTextSecondaryLight to GlassSolidSubtleLight),
            "Light white on BrandDeepBlue" to (Color.White to GlassBrandDeepBlue),
            "Light white on BrandTeal" to (Color.White to GlassBrandTeal),
            "Light negative on surface" to (NegativeAmountTextLight to GlassSolidSurfaceLight),
            "Light negative on container" to (NegativeOnContainerLight to NegativeAmountContainerLight),
            "Light positive on surface" to (PositiveAmountTextLight to GlassSolidSurfaceLight),
            "Light positive on container" to (PositiveOnContainerLight to PositiveAmountContainerLight),
            "Light warning on surface" to (DueWarningTextLight to GlassSolidSurfaceLight),
            "Light warning on container" to (DueWarningOnContainerLight to DueWarningContainerLight),

            "Dark primary on surface" to (GlassTextPrimaryDark to GlassSolidSurfaceDark),
            "Dark primary on canvas" to (GlassTextPrimaryDark to GlassCanvasDark),
            "Dark secondary on surface" to (GlassTextSecondaryDark to GlassSolidSurfaceDark),
            "Dark secondary on subtle" to (GlassTextSecondaryDark to GlassSolidSubtleDark),
            "Dark OnBrandBlue on BrandBlueDark" to (GlassOnBrandBlueDark to GlassBrandBlueDark),
            "Dark OnBrandTeal on BrandTealDark" to (GlassOnBrandTealDark to GlassBrandTealDark),
            "Dark negative on surface" to (NegativeAmountTextDark to GlassSolidSurfaceDark),
            "Dark negative on container" to (NegativeOnContainerDark to NegativeAmountContainerDark),
            "Dark positive on surface" to (PositiveAmountTextDark to GlassSolidSurfaceDark),
            "Dark positive on container" to (PositiveOnContainerDark to PositiveAmountContainerDark),
            "Dark warning on surface" to (DueWarningTextDark to GlassSolidSurfaceDark),
            "Dark warning on container" to (DueWarningOnContainerDark to DueWarningContainerDark)
        )

        textChecks.forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$label contrast must be >= 4.5:1 (got ${"%.2f".format(ratio)}:1)", ratio >= 4.5)
        }

        val uiOutlineChecks = listOf(
            "Light outline on surface" to (GlassOutlineLight to GlassSolidSurfaceLight),
            "Light outline on canvas" to (GlassOutlineLight to GlassCanvasLight),
            "Dark outline on surface" to (GlassOutlineDark to GlassSolidSurfaceDark),
            "Dark outline on canvas" to (GlassOutlineDark to GlassCanvasDark)
        )
        uiOutlineChecks.forEach { (label, pair) ->
            val ratio = contrastRatio(pair.first, pair.second)
            assertTrue("$label UI contrast must be >= 3.0:1 (got ${"%.2f".format(ratio)}:1)", ratio >= 3.0)
        }

        // Also check semanticColorsFor across all StatusTones inside both themes
        var lightFailures = mutableListOf<String>()
        var darkFailures = mutableListOf<String>()
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                StatusTone.entries.forEach { tone ->
                    val sem = semanticColorsFor(tone, isDark = false)
                    if (contrastRatio(sem.content, sem.container) < 4.5) {
                        lightFailures += "Light $tone content/container=${contrastRatio(sem.content, sem.container)}"
                    }
                    if (contrastRatio(sem.onSolid, sem.solid) < 4.5) {
                        lightFailures += "Light $tone onSolid/solid=${contrastRatio(sem.onSolid, sem.solid)}"
                    }
                }
            }
            SchoolAppTheme(darkTheme = true, reduceMotion = true) {
                StatusTone.entries.forEach { tone ->
                    val sem = semanticColorsFor(tone, isDark = true)
                    if (contrastRatio(sem.content, sem.container) < 4.5) {
                        darkFailures += "Dark $tone content/container=${contrastRatio(sem.content, sem.container)}"
                    }
                    if (contrastRatio(sem.onSolid, sem.solid) < 4.5) {
                        darkFailures += "Dark $tone onSolid/solid=${contrastRatio(sem.onSolid, sem.solid)}"
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue("Light semantic contrast failures: $lightFailures", lightFailures.isEmpty())
        assertTrue("Dark semantic contrast failures: $darkFailures", darkFailures.isEmpty())
    }

    // =========================================================================
    // 4. MOTION POLICY & SINGLE-HOST FEEDBACK CONTROLLER (ITEM H)
    // =========================================================================

    @Test
    fun motionAndFeedback_reduceMotionAndLowRamGating_singleHostNoStacking() {
        assertTrue(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = false, index = 0))
        assertTrue(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = false, index = 7))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = false, index = 8))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = true, isLowRamDevice = false, index = 0))
        assertFalse(MotionPolicy.shouldAnimateStagger(reduceMotion = false, isLowRamDevice = true, index = 0))
        assertEquals(0, MotionPolicy.staggerDelayMs(reduceMotion = true, isLowRamDevice = false, index = 3))
        assertEquals(120, MotionPolicy.staggerDelayMs(reduceMotion = false, isLowRamDevice = false, index = 3))
        assertFalse(MotionPolicy.shouldAnimateShimmer(reduceMotion = true, isLowRamDevice = false))
        assertFalse(MotionPolicy.shouldAnimateShimmer(reduceMotion = false, isLowRamDevice = true))
        assertTrue(MotionPolicy.shouldAnimateShimmer(reduceMotion = false, isLowRamDevice = false))

        val controller = FeedbackHostController()
        controller.showSuccess("Saved")
        val first = controller.currentMessage.value
        assertNotNull(first)
        assertEquals(FeedbackKind.SUCCESS, first?.kind)
        assertEquals("Saved", first?.text)

        // Single-host rule: second message immediately replaces first (never stacks)
        controller.showError("Network failed")
        val second = controller.currentMessage.value
        assertNotNull(second)
        assertEquals(FeedbackKind.ERROR, second?.kind)
        assertEquals("Network failed", second?.text)
        assertTrue("Second ID should replace first ID", (second?.id ?: 0L) > (first?.id ?: 0L))

        controller.dismiss()
        assertNull(controller.currentMessage.value)
    }

    // =========================================================================
    // 5. FIVE-SCREEN SCROLL-TO-BOTTOM CLEARANCE AT 320DP (ITEM F)
    // =========================================================================

    private fun buildRichOwnerUiState(
        studentCount: Int = 15,
        examPaperCount: Int = 15,
        expenseCount: Int = 15
    ): SchoolUiState {
        val schoolId = 1L
        val schoolDocId = "sch_m6"
        val todayIso = LeaveSubDateUtils.todayIso()

        val students = (1..studentCount).map { idx ->
            val padded = idx.toString().padStart(2, '0')
            StudentEntity(
                id = idx.toLong(),
                schoolId = schoolId,
                classId = 1L,
                session = "2026-2027",
                admNo = "ADM$padded",
                name = "Student Name $padded",
                fatherName = "Father $padded",
                motherName = "Mother $padded",
                dob = "2014-05-10",
                mobile = "98765432$padded".take(10),
                address = "Ward $idx, Jaipur",
                className = "1",
                section = "A",
                rollNo = idx
            )
        }
        val studentDocs = students.associate { it.id to "stu_${it.admNo}" }

        val papers = (1..examPaperCount).map { idx ->
            ExamScheduleEntry(
                entryId = "paper_$idx",
                className = "1",
                subjectName = "Subject $idx",
                dateIso = todayIso,
                startTime = "09:00",
                endTime = "12:00",
                maxMarks = 100
            )
        }
        val exam = ExamScheduleRecord(
            id = "exam_1",
            schoolId = schoolDocId,
            session = "2026-2027",
            examType = ExamCategoryType.HALF_YEARLY,
            title = "Half-Yearly Examination",
            entries = papers,
            clientEditedAtMs = 1_700_000_000_000L
        )

        val expenses = (1..expenseCount).map { idx ->
            CashBookEntryRecord(
                id = "exp_$idx",
                schoolId = schoolDocId,
                dateIso = todayIso,
                entryType = CashBookEntryType.EXPENSE,
                category = "Stationery",
                amount = 150 + idx,
                note = "Expense Note $idx"
            )
        }

        return SchoolUiState(
            isInitialized = true,
            phase10HindiLabels = false,
            activeOrg = CloudOrganisation(id = "org_m6", name = "Adarsh Vidyalaya", ownerUid = "u_owner"),
            currentMember = CloudMember(
                id = "u_owner",
                uid = "u_owner",
                name = "Owner User",
                email = "owner@school.test",
                role = OrgRole.OWNER.name,
                status = MemberStatus.ACTIVE.wireValue,
                allSchools = true,
                permissions = MemberPermissions.presetFor(OrgRole.OWNER).toFirestoreMap()
            ),
            schools = listOf(SchoolEntity(id = schoolId, name = "Adarsh Vidyalaya", active = true)),
            schoolRecordsByDocId = mapOf(
                schoolDocId to CloudSchoolRecord(
                    docId = schoolDocId,
                    stableId = schoolId,
                    name = "Adarsh Vidyalaya",
                    address = "Jaipur",
                    mobile = "9876543210",
                    email = "info@school.test",
                    logoBase64 = "",
                    active = true,
                    classGroups = emptyList(),
                    classes = emptyList()
                )
            ),
            schoolDocIdByLongId = mapOf(schoolId to schoolDocId),
            schoolClasses = listOf(SchoolClassEntity(id = 1L, schoolId = schoolId, classGroupId = 1L, name = "1", sortOrder = 1)),
            filter = FilterSelection(schoolId = schoolId, session = "2026-2027", className = "1", section = "A"),
            allStudents = students,
            studentDocIdByLongId = studentDocs,
            examSchedules = listOf(exam),
            cashBookEntries = expenses,
            orgPlanStatus = OrgPlanStatusSnapshot(
                currentPlan = SchoolPlanTier.AARAMBH,
                state = SchoolPlanState.FREE,
                activeChildCount = 1,
                currentLimit = 200
            )
        )
    }

    private fun buildTestViewModel(state: SchoolUiState = buildRichOwnerUiState()): SchoolViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val orgRepo = OrgCloudRepository(
            dbProvider = { throw IllegalStateException("Firestore unused in Robolectric UI test") },
            isOnlineProvider = { true }
        )
        return SchoolViewModel(
            appContext = app,
            orgId = "org_m6",
            currentUserId = "u_owner",
            orgRepo = orgRepo,
            academicRepo = OrgAcademicRepository(orgRepo),
            teachersSetupRepo = TeachersAndSetupRepository(orgRepo),
            timetableRepo = TimetableRepository(orgRepo),
            leavesSubsRepo = LeavesAndSubstitutionsRepository(orgRepo),
            teacherAttendanceRepo = TeacherAttendanceAndScopeRepository(orgRepo),
            studentAttendanceRepo = StudentAttendanceRepository(orgRepo),
            localRepo = ReportCardRepository(AppDatabase.getInstance(app).reportCardDao()),
            connectivityMonitor = NetworkConnectivityMonitor(app),
            offlinePrefs = OfflinePrefsStore(app),
            startCloudObservers = false,
            initialUiStateForTest = state
        )
    }

    @Test
    fun scrollToBottom_screen1_examsScreenAt320dp() {
        val state = buildRichOwnerUiState()
        val vm = buildTestViewModel(state)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                    ExamsScreen(uiState = state, viewModel = vm, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToNodeAction()).onFirst()
            .performScrollToNode(hasText("Subject 15", substring = true))
        composeRule.onNodeWithText("Subject 15", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("exams_add_paper_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scrollToBottom_screen2_reportsScreenAt320dp() {
        val state = buildRichOwnerUiState(studentCount = 4)
        val vm = buildTestViewModel(state)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                    ReportsScreen(uiState = state, viewModel = vm, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToNodeAction()).onFirst()
            .performScrollToNode(hasTestTag("reports_marksheet_issue_card"))
        composeRule.onNodeWithTag("reports_marksheet_issue_card").assertIsDisplayed()
        composeRule.onNodeWithTag("generate_pdf_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scrollToBottom_screen3_cashBookScreenAt320dp() {
        val state = buildRichOwnerUiState()
        val vm = buildTestViewModel(state)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                    CashBookScreen(uiState = state, viewModel = vm, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToNodeAction()).onFirst()
            .performScrollToNode(hasText("Expense Note 15", substring = true))
        val lastItemBounds = composeRule.onNodeWithText("Expense Note 15", substring = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("cashbook_compact_bottom_bar")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Last CashBook item should scroll cleanly above compact bottom bar",
            lastItemBounds.bottom <= barBounds.top + 2.dp
        )
        composeRule.onNodeWithTag("cashbook_add_expense_button").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scrollToBottom_screen4_chooseTransportPlanScreenAt320dp() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 1.3f)) {
                SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        ChooseTransportPlanScreen(
                            currentPlan = null,
                            pendingRequest = null,
                            routes = emptyList(),
                            pricing = TransportPlanPricingConfig(busSlotPriceRs = 99, vanSlotPriceRs = 59),
                            defaultOwnerPhone = "9876543210",
                            isHindi = false,
                            isSubmitting = false,
                            onSubmitRequest = { _, _, _, _, _, _ -> },
                            onBack = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("choose_plan_submit_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun scrollToBottom_screen5_studentRegisterScreenAt320dp() {
        val state = buildRichOwnerUiState(studentCount = 15)
        val vm = buildTestViewModel(state)
        composeRule.setContent {
            SchoolAppTheme(darkTheme = false, reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                    StudentRegisterScreen(viewModel = vm, onBack = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onAllNodes(hasScrollToNodeAction()).onFirst()
            .performScrollToNode(hasTestTag("register_student_card_ADM15"))
        composeRule.onNodeWithTag("register_student_card_ADM15").assertIsDisplayed()
    }
}
